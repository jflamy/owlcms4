#!/usr/bin/env bash
# Puts a tracker next to the database: in owlcms/tracker to deliver it, or in owlcms/tracker-dev to try it.
set -euo pipefail

usage() {
  cat >&2 <<'USAGE'
Usage: scripts/install-tracker-sidecar.sh version | tracker-zip
       scripts/install-tracker-sidecar.sh --dev [version | tracker-zip]

With a version, such as 4.0.0-alpha01, downloads that tracker release from GitHub and unpacks it.
With a zip, unpacks that zip.
With neither (--dev only), unpacks a local package of the tracker that goes with this branch. The package is made first if the
tracker sources changed. Nothing is released.

With --dev, the tracker goes in owlcms/tracker-dev, which git ignores. The "tracker sidecar" launch uses it.
Without --dev, it goes in owlcms/tracker, which is committed: it is the tracker that owlcms delivers. release.sh does
this. To go back to the committed one: git restore owlcms/tracker && git clean -fd owlcms/tracker

The plugins, instances, cache and logs folders are kept, and so are the two git files. Everything else is replaced.
A README.md is written in plugins, so that owlcms is delivered with that folder.
TRACKER_DIR gives the tracker repository when it is not ../tracker_70/tracker.
USAGE
}

FOLDER=tracker
if [[ "${1:-}" == "--dev" ]]; then
  FOLDER=tracker-dev
  shift
fi

if [[ $# -gt 1 || "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 1
fi

if [[ $# -eq 0 && "$FOLDER" == "tracker" ]]; then
  echo "Give the version of the tracker release to deliver, or use --dev to try the current sources" >&2
  usage
  exit 1
fi

OWLCMS_REPO="$(cd "$(dirname "$0")/.." && pwd)"
SIDECAR="$OWLCMS_REPO/owlcms/$FOLDER"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

if [[ "${1:-}" == *.zip ]]; then
  ZIP="$1"
elif [[ $# -eq 1 ]]; then
  VERSION="$1"
  NAME="owlcms-tracker_${VERSION}.zip"
  ZIP="$WORK/$NAME"
  echo "Downloading tracker $VERSION..."
  if ! gh release download "$VERSION" -R owlcms/tracker -p "$NAME" -D "$WORK"; then
    echo "Tracker $VERSION could not be downloaded; nothing was changed. To see the releases: gh release list -R owlcms/tracker" >&2
    exit 1
  fi
  EXPECTED="$(gh release view "$VERSION" -R owlcms/tracker --json assets -q ".assets[] | select(.name == \"$NAME\") | .digest")"
  if [[ "$EXPECTED" != "sha256:$(shasum -a 256 "$ZIP" | cut -d ' ' -f 1)" ]]; then
    echo "The download of $NAME is not complete; nothing was changed" >&2
    exit 1
  fi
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
UNPACKED="$WORK/unpacked"
unzip -q "$ZIP" -d "$UNPACKED"
MAJOR="$(node -p "parseInt(require('$UNPACKED/package.json').version)" 2>/dev/null || true)"
if [[ ! -f "$UNPACKED/start-with-ws.js" || ! "$MAJOR" =~ ^[0-9]+$ || "$MAJOR" -lt 4 ]]; then
  echo "$(basename "$ZIP") is not a package of tracker 4.0 or later; nothing was changed" >&2
  exit 1
fi

mkdir -p "$SIDECAR/plugins"
find "$SIDECAR" -mindepth 1 -maxdepth 1 ! -name plugins ! -name instances ! -name cache ! -name logs \
  ! -name .gitignore ! -name .gitattributes -exec rm -rf {} +
# plugins, instances, cache and logs belong to the installation, never to the package
rm -rf "$UNPACKED/plugins" "$UNPACKED/instances" "$UNPACKED/cache" "$UNPACKED/logs"
find "$UNPACKED" -mindepth 1 -maxdepth 1 -exec mv {} "$SIDECAR/" \;
# owlcms is delivered with a plugins folder that has only this file: git and the zip do not keep an empty folder
cat > "$SIDECAR/plugins/README.md" <<'README'
# Tracker plugins

This folder is for your own tracker plugins. Put each plugin in a folder of its own, for example `plugins/my-scoreboard/config.js`.

The control panel copies this folder when it updates OWLCMS to a new version. What you save and upload for the plugins is in the `instances` folder, next to this one, and is copied too.
README
echo "$(basename "$ZIP") is in $SIDECAR"
