#!/usr/bin/env bash
# Checks that the tracker in owlcms/tracker is committed, and made from sources that can be found again.
set -euo pipefail

usage() {
  cat >&2 <<'USAGE'
Usage: scripts/check-tracker-package.sh [--keepTracker]

--keepTracker   accept a tracker made from earlier sources than the current ones
TRACKER_DIR gives the tracker repository when it is not ../tracker_70/tracker.
USAGE
}

KEEP=false
case "${1:-}" in
  "") ;;
  --keepTracker) KEEP=true ;;
  *) usage; exit 1 ;;
esac

OWLCMS_REPO="$(cd "$(dirname "$0")/.." && pwd)"
TRACKER_DIR="${TRACKER_DIR:-$OWLCMS_REPO/../tracker_70/tracker}"
PACKAGE="owlcms/tracker/package.json"
cd "$OWLCMS_REPO"

fail() {
  echo "ERROR: $1" >&2
  exit 1
}
value() {
  node -p "(JSON.parse(process.argv[1]).madeFrom ?? JSON.parse(process.argv[1]))['$2'] ?? ''" "$1"
}

git ls-files --error-unmatch "$PACKAGE" >/dev/null 2>&1 \
  || fail "owlcms/tracker has no committed tracker. Run scripts/install-tracker-sidecar.sh, test, and commit owlcms/tracker."
[[ -z "$(git status --porcelain -- owlcms/tracker)" ]] \
  || fail "owlcms/tracker has changes that are not committed. Commit them to deliver this tracker, or restore the previous one."

INCLUDED="$(cat "$PACKAGE")"
for name in tracker tracker-core; do
  commit="$(value "$INCLUDED" "$name")"
  repo="$TRACKER_DIR"
  [[ "$name" == tracker-core ]] && repo="$TRACKER_DIR/../tracker-core"
  [[ -n "$commit" ]] || fail "$PACKAGE does not tell the commit of $name."
  [[ "$commit" != *+changes ]] \
    || fail "the tracker was made with changes of $name that were not committed. Commit them, then make and test it again."
  [[ -n "$(git -C "$repo" branch -r --contains "$commit" 2>/dev/null)" ]] \
    || fail "commit $commit of $name is not pushed."
  echo "$name $commit"
done

if [[ "$KEEP" == false ]]; then
  CURRENT="$(cd "$TRACKER_DIR" && npm run -s sources)"
  [[ "$(value "$CURRENT" fingerprint)" == "$(value "$INCLUDED" fingerprint)" ]] \
    || fail "the tracker sources changed since owlcms/tracker was made. Make, test and commit it again, or use --keepTracker."
fi
echo "The tracker in owlcms/tracker can be released."
