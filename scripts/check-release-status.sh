#!/usr/bin/env bash
set -euo pipefail

# Checks owlcms, tracker, tracker-core, firmata, video, controlpanel, and cloud
# to determine whether HEAD matches the latest release tag / release.sh
# or whether newer commits (or uncommitted changes) mean a build is required.
#
# Usage:
#   ./scripts/check-release-status.sh [--fetch] [--root <dir>]

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPOS_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
DO_FETCH=false

while [[ $# -gt 0 ]]; do
  case "$1" in
    --fetch)
      DO_FETCH=true
      shift
      ;;
    --root)
      REPOS_ROOT="$2"
      shift 2
      ;;
    -h|--help)
      sed -n '4,10p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 2
      ;;
  esac
done

# owlcms_NN goes with tracker_NN/tracker and tracker_NN/tracker-core
OWLCMS_NAME="$(basename "$(dirname "${SCRIPT_DIR}")")"
VERSION_SUFFIX="${OWLCMS_NAME##*_}"

REPOS=(
  "${OWLCMS_NAME}"
  "tracker_${VERSION_SUFFIX}/tracker"
  "tracker_${VERSION_SUFFIX}/tracker-core"
  firmata
  video
  controlpanel
  cloud
)

extract_release_sh_tag() {
  local release_file="$1"
  local names="${2:-REVISION|VERSION|TAG}"
  local line value
  line="$(grep -m1 -E "^(${names})=" "${release_file}" || true)"
  if [[ -z "${line}" ]]; then
    echo ""
    return
  fi
  value="${line#*=}"
  value="${value%\"}"
  value="${value#\"}"
  value="${value%\'}"
  value="${value#\'}"
  # Unwrap nested ${VAR:-default} expressions such as ${TAG:-${1:-3.1.0}} or ${1:-3.2.1}
  while [[ "${value}" =~ ^\$\{[^:}]+:-(.*)\}$ ]]; do
    value="${BASH_REMATCH[1]}"
  done
  echo "${value}"
}

latest_release_tag() {
  local repo_dir="$1"
  git -C "${repo_dir}" tag --merged HEAD --sort=-creatordate \
    | grep -E '^[0-9]+\.[0-9]+\.[0-9]+([-.][A-Za-z0-9.]+)?$' \
    | head -n 1 || true
}

is_non_build_file() {
  local repo="$1"
  local path="$2"
  case "${path}" in
    release.sh|ReleaseNotes.md|*/ReleaseNotes.md|README.md|*/README.md)
      return 0
      ;;
    AGENTS.md|*/AGENTS.md|CLAUDE.md|*/CLAUDE.md|.github/*|.claude/*|specifications/*)
      return 0
      ;;
  esac
  if [[ "${repo}" == owlcms* && "${path}" == scripts/* ]]; then
    return 0
  fi
  return 1
}

# A pom.xml where only <revision> changed is the start of the next version: nothing to build.
# The remaining arguments are the git diff range to look at.
is_version_bump_only() {
  local repo_dir="$1"
  local path="$2"
  shift 2
  [[ "${path}" == "pom.xml" ]] || return 1
  local changed
  changed="$(git -C "${repo_dir}" diff --unified=0 "$@" -- "${path}" | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' || true)"
  [[ -n "${changed}" ]] || return 1
  ! grep -qvE '^[+-][[:space:]]*<revision>[^<]*</revision>[[:space:]]*$' <<<"${changed}"
}

# Prints, one per line, the commits since latest_tag that change at least one build file.
build_commits() {
  local repo="$1"
  local repo_dir="$2"
  local latest_tag="$3"
  local sha path
  while IFS= read -r sha; do
    while IFS= read -r path; do
      [[ -z "${path}" ]] && continue
      if ! is_non_build_file "${repo}" "${path}" \
        && ! is_version_bump_only "${repo_dir}" "${path}" "${sha}^" "${sha}"; then
        git -C "${repo_dir}" --no-pager log -1 --oneline "${sha}"
        break
      fi
    done < <(git -C "${repo_dir}" diff-tree --no-commit-id --name-only -r "${sha}")
  done < <(git -C "${repo_dir}" rev-list "${latest_tag}..HEAD")
}

commits_have_build_changes() {
  local repo="$1"
  local repo_dir="$2"
  local latest_tag="$3"
  local path
  while IFS= read -r path; do
    [[ -z "${path}" ]] && continue
    if ! is_non_build_file "${repo}" "${path}" \
      && ! is_version_bump_only "${repo_dir}" "${path}" "${latest_tag}..HEAD"; then
      return 0
    fi
  done < <(git -C "${repo_dir}" diff --name-only "${latest_tag}..HEAD")
  return 1
}

dirty_has_build_changes() {
  local repo="$1"
  local repo_dir="$2"
  local line path
  while IFS= read -r line; do
    [[ -z "${line}" ]] && continue
    path="${line:3}"
    if [[ "${path}" == *" -> "* ]]; then
      local old_path="${path%% -> *}"
      local new_path="${path#* -> }"
      if ! is_non_build_file "${repo}" "${old_path}" || ! is_non_build_file "${repo}" "${new_path}"; then
        return 0
      fi
    elif ! is_non_build_file "${repo}" "${path}" && ! is_version_bump_only "${repo_dir}" "${path}" HEAD; then
      return 0
    fi
  done < <(git -C "${repo_dir}" status --porcelain)
  return 1
}

printf "%-14s %-10s %-15s %-15s %-14s %-6s %-6s %s\n" \
  "REPO" "BRANCH" "RELEASE.SH" "LATEST TAG" "STATUS" "DIRTY" "AHEAD" "DETAILS"
printf "%-14s %-10s %-15s %-15s %-14s %-6s %-6s %s\n" \
  "--------------" "----------" "---------------" "---------------" "--------------" "------" "------" "------------------------------"

needs_build=0
details=()

for repo_path in "${REPOS[@]}"; do
  repo="${repo_path##*/}"
  repo_dir="${REPOS_ROOT}/${repo_path}"
  if [[ ! -d "${repo_dir}/.git" && ! -f "${repo_dir}/.git" ]]; then
    printf "%-14s %-10s %-15s %-15s %-14s %-6s %-6s %s\n" \
      "${repo}" "-" "-" "-" "MISSING" "-" "-" "${repo_dir}"
    needs_build=1
    continue
  fi

  if [[ "${DO_FETCH}" == "true" ]]; then
    git -C "${repo_dir}" fetch --tags --quiet
  fi

  branch="$(git -C "${repo_dir}" branch --show-current)"
  branch="${branch:-HEAD}"

  release_file="${repo_dir}/release.sh"
  release_tag=""
  if [[ -f "${release_file}" ]]; then
    release_tag="$(extract_release_sh_tag "${release_file}")"
  fi
  # tracker-core is normally released by tracker/release.sh, which passes it the version
  via_tracker=false
  tracker_release_file="${repo_dir%/*}/tracker/release.sh"
  if [[ "${repo}" == "tracker-core" && -f "${tracker_release_file}" ]]; then
    core_tag="$(extract_release_sh_tag "${tracker_release_file}" TRACKER_CORE)"
    if [[ -n "${core_tag}" ]]; then
      release_tag="${core_tag}"
      via_tracker=true
    fi
  fi

  latest_tag="$(latest_release_tag "${repo_dir}")"
  dirty_count="$(git -C "${repo_dir}" status --porcelain | wc -l | tr -d ' ')"

  ahead="-"
  if [[ -n "${latest_tag}" ]]; then
    ahead="$(git -C "${repo_dir}" rev-list --count "${latest_tag}..HEAD")"
  fi

  release_tag_exists=false
  if [[ -n "${release_tag}" ]] && git -C "${repo_dir}" rev-parse -q --verify "refs/tags/${release_tag}" >/dev/null 2>&1; then
    release_tag_exists=true
  fi
  # several tags can be on the same commit, with the same date: the one in release.sh is the one to compare with
  if [[ "${release_tag_exists}" == "true" && -n "${latest_tag}" ]] \
    && [[ "$(git -C "${repo_dir}" rev-parse "refs/tags/${release_tag}^{commit}")" == "$(git -C "${repo_dir}" rev-parse "refs/tags/${latest_tag}^{commit}")" ]]; then
    latest_tag="${release_tag}"
  fi

  commit_word="commits"
  if [[ "${ahead}" == "1" ]]; then
    commit_word="commit"
  fi
  file_word="files"
  if [[ "${dirty_count}" == "1" ]]; then
    file_word="file"
  fi

  status=""
  detail=""
  if [[ -z "${latest_tag}" ]]; then
    status="BUILD REQUIRED"
    detail="no release tag"
    needs_build=1
  elif [[ "${ahead}" -gt 0 ]]; then
    if commits_have_build_changes "${repo}" "${repo_dir}" "${latest_tag}"; then
      status="BUILD REQUIRED"
      commits="$(build_commits "${repo}" "${repo_dir}" "${latest_tag}")"
      build_count="$(printf '%s\n' "${commits}" | grep -c . || true)"
      build_word="commits"
      if [[ "${build_count}" == "1" ]]; then
        build_word="commit"
      fi
      detail="+${build_count} build ${build_word} since ${latest_tag}"
      if [[ -n "${release_tag}" && "${release_tag}" != "${latest_tag}" ]]; then
        if [[ "${release_tag_exists}" == "false" ]]; then
          detail="${detail}; release.sh=${release_tag} not tagged"
        else
          detail="${detail}; release.sh stale"
        fi
      fi
      needs_build=1
      header="=== ${repo} (${build_count} build ${build_word} since ${latest_tag}"
      if (( build_count < ahead )); then
        header="${header}; $((ahead - build_count)) metadata/scripting not listed"
      fi
      details+=("${header}) ==="$'\n'"${commits}")
    elif [[ "${dirty_count}" -gt 0 ]] && dirty_has_build_changes "${repo}" "${repo_dir}"; then
      status="DIRTY"
      detail="${dirty_count} uncommitted ${file_word}"
      needs_build=1
    else
      status="UP TO DATE"
      detail="+${ahead} metadata/scripting ${commit_word}"
    fi
  elif [[ "${dirty_count}" -gt 0 ]]; then
    if dirty_has_build_changes "${repo}" "${repo_dir}"; then
      status="DIRTY"
      detail="${dirty_count} uncommitted ${file_word}"
      needs_build=1
    else
      status="UP TO DATE"
      detail="only metadata/scripting files modified"
    fi
  elif [[ -n "${release_tag}" && "${release_tag}" != "${latest_tag}" ]]; then
    if [[ "${release_tag_exists}" == "false" ]]; then
      status="BUILD REQUIRED"
      detail="release.sh=${release_tag} not tagged"
      needs_build=1
    else
      status="UP TO DATE"
      detail="release.sh default stale"
    fi
  else
    status="UP TO DATE"
  fi

  if [[ "${via_tracker}" == "true" && "${release_tag_exists}" == "false" ]]; then
    detail="${detail}; released by tracker/release.sh"
  fi

  printf "%-14s %-10s %-15s %-15s %-14s %-6s %-6s %s\n" \
    "${repo}" "${branch}" "${release_tag:--}" "${latest_tag:--}" "${status}" "${dirty_count}" "${ahead}" "${detail}"
done

if (( ${#details[@]} > 0 )); then
  echo ""
  for block in "${details[@]}"; do
    echo "${block}"
  done
fi

exit "${needs_build}"
