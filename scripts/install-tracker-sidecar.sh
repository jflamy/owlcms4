#!/usr/bin/env bash
# Puts a tracker in owlcms/tracker, next to the database, as the owlcms packaging will do.
set -euo pipefail

usage() {
  cat >&2 <<'USAGE'
Usage: scripts/install-tracker-sidecar.sh [tracker-zip]

Without argument, unpacks a local package of the tracker that goes with this branch. The package is
made first if the tracker sources changed. Nothing is released. With argument, unpacks that zip, for example one from a tracker release.

The plugins, cache and logs folders of owlcms/tracker are kept, and so are its two git files.
Everything else is replaced: it is the tracker that owlcms delivers. Commit it to adopt it, or go back to
the previous one with: git restore owlcms/tracker && git clean -fd owlcms/tracker
TRACKER_DIR gives the tracker repository when it is not ../tracker_70/tracker.
USAGE
}

if [[ $# -gt 1 || "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 1
fi

OWLCMS_REPO="$(cd "$(dirname "$0")/.." && pwd)"
SIDECAR="$OWLCMS_REPO/owlcms/tracker"

if [[ $# -eq 1 ]]; then
  ZIP="$1"
else
  TRACKER_DIR="${TRACKER_DIR:-$OWLCMS_REPO/../tracker_70/tracker}"
  if [[ ! -f "$TRACKER_DIR/scripts/build-zip.js" ]]; then
    echo "No tracker repository in $TRACKER_DIR; set TRACKER_DIR" >&2
    exit 1
  fi
  (cd "$TRACKER_DIR" && npm run zip -- --standard --local)
  VERSION="$(node -p "require('$TRACKER_DIR/package.json').version")"
  ZIP="$TRACKER_DIR/dist/owlcms-tracker_${VERSION}-local.zip"
fi

# Unpacked elsewhere first: if this fails, the tracker already there is still complete
UNPACKED="$(mktemp -d)"
trap 'rm -rf "$UNPACKED"' EXIT
unzip -q "$ZIP" -d "$UNPACKED"
if [[ ! -f "$UNPACKED/start-with-ws.js" ]]; then
  echo "$ZIP is not a tracker package" >&2
  exit 1
fi

mkdir -p "$SIDECAR/plugins"
find "$SIDECAR" -mindepth 1 -maxdepth 1 ! -name plugins ! -name cache ! -name logs \
  ! -name .gitignore ! -name .gitattributes -exec rm -rf {} +
# plugins, cache and logs belong to the installation, never to the package
rm -rf "$UNPACKED/plugins" "$UNPACKED/cache" "$UNPACKED/logs"
find "$UNPACKED" -mindepth 1 -maxdepth 1 -exec mv {} "$SIDECAR/" \;
echo "$(basename "$ZIP") is in $SIDECAR"
