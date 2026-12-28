#!/usr/bin/env bash
set -euo pipefail

# Downloads the translations from Google Sheets, and commits the file if it has changed.
#   --no-commit   only download. Use it for a destination in another repository (tracker, control panel).
#   destination   an absolute path, or relative to the root of this repository; default: translation4.csv
COMMIT=true
if [[ "${1:-}" == "--no-commit" ]]; then
  COMMIT=false
  shift
fi

REPOSITORY_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${REPOSITORY_ROOT}/.vscode/.env"

if [[ -z "${GOOGLE_SHEETS_API_KEY:-}" && -f "${ENV_FILE}" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "${ENV_FILE}"
  set +a
fi

if [[ $# -gt 1 ]]; then
  echo "Usage: $0 [--no-commit] [destination.csv]" >&2
  exit 2
fi

if [[ -z "${GOOGLE_SHEETS_API_KEY:-}" ]]; then
  echo "ERROR: GOOGLE_SHEETS_API_KEY is not set and ${ENV_FILE} was not usable." >&2
  exit 4
fi

cd "${REPOSITORY_ROOT}"
DESTINATION="${1:-shared/src/main/resources/i18n/translation4.csv}"
MAVEN_ARGS=(
  -pl shared
  -DskipTests
  compile
  exec:java
  -Dexec.mainClass=app.owlcms.i18n.TranslationDownload
  "-Dexec.args=${DESTINATION}"
)
mvn "${MAVEN_ARGS[@]}"

if [[ "${COMMIT}" == false ]]; then
  exit 0
fi

git add -- "${DESTINATION}"
if ! git diff --cached --quiet -- "${DESTINATION}"; then
  git commit --only -m "sync translations" -- "${DESTINATION}"
fi