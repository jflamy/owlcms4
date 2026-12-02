#!/usr/bin/env bash

set -euo pipefail

usage() {
    cat <<'EOF'
Usage:
  download-big-title-font.sh [options] <family>

Download a variable Google Font and install it as the BigTitle font in a
competition local/fonts directory, generating local/fonts/bigtitle.css.

Arguments:
  family           Google Fonts variable family name (for example "Roboto Slab" or "Noto Sans")

Options:
  --local-dir DIR  Destination local directory (default: current directory)
  --weight RANGE   Variable weight range MIN..MAX (default: 400..700)
  --all            Include all subsets/slices returned by Google Fonts
                   (default: latin and latin-ext only)
  -h, --help       Show this help

Examples:
  scripts/download-big-title-font.sh --local-dir /path/to/competition/local "Roboto Slab"
  scripts/download-big-title-font.sh --all --weight 300..800 --local-dir /path/to/competition/local "Noto Sans"
EOF
}

die() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

local_dir=$PWD
weight='400..700'
include_all=0
family=''

while [[ $# -gt 0 ]]; do
    case "$1" in
        --local-dir)
            [[ $# -ge 2 ]] || die '--local-dir requires a value'
            local_dir=$2
            shift 2
            ;;
        --weight)
            [[ $# -ge 2 ]] || die '--weight requires a value'
            weight=$2
            shift 2
            ;;
        --all)
            include_all=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        --)
            shift
            break
            ;;
        -*)
            die "unknown option: $1"
            ;;
        *)
            [[ -z "$family" ]] || die 'only one font family can be specified'
            family=$1
            shift
            ;;
    esac
done

if [[ $# -gt 0 ]]; then
    [[ -z "$family" && $# -eq 1 ]] || die 'only one font family can be specified'
    family=$1
fi

[[ -n "$family" ]] || {
    usage >&2
    exit 1
}

if [[ ! "$weight" =~ ^([0-9]+)\.\.([0-9]+)$ ]]; then
    die "--weight must be a variable range MIN..MAX (for example 400..700), got: $weight"
fi

min_weight=${BASH_REMATCH[1]}
max_weight=${BASH_REMATCH[2]}
(( min_weight >= 1 && max_weight <= 1000 && min_weight < max_weight )) \
    || die "--weight range must satisfy 1 <= MIN < MAX <= 1000, got: $weight"

command -v python3 >/dev/null 2>&1 || die 'python3 is required'

mkdir -p -- "$local_dir/fonts"

LOCAL_DIR=$local_dir FAMILY=$family WEIGHT=$weight INCLUDE_ALL=$include_all python3 <<'PY'
import concurrent.futures
import glob
import os
import re
import shutil
import sys
import tempfile
import urllib.parse
import urllib.request

family = os.environ["FAMILY"]
weight = os.environ["WEIGHT"]
local_dir = os.environ["LOCAL_DIR"]
include_all = os.environ["INCLUDE_ALL"] == "1"
output_dir = os.path.join(local_dir, "fonts")

LATIN_SUBSETS = {"latin", "latin-ext"}

slug = re.sub(r"[^A-Za-z0-9]+", "", family) or "Font"

USER_AGENT = (
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/125.0.0.0 Safari/537.36"
)

family_query = urllib.parse.quote_plus(family)
css_url = (
    "https://fonts.googleapis.com/css2?"
    f"family={family_query}:wght@{weight}&display=block"
)

request = urllib.request.Request(css_url, headers={"User-Agent": USER_AGENT})

try:
    with urllib.request.urlopen(request, timeout=30) as response:
        css = response.read().decode("utf-8")
except Exception as exc:
    print(f"ERROR: could not download Google Fonts stylesheet for '{family}' ({weight}): {exc}", file=sys.stderr)
    raise SystemExit(1)

# Match every @font-face block in document order, with optional preceding /* label */ comment.
block_re = re.compile(
    r"(?:/\*\s*([^*]+?)\s*\*/\s*)?@font-face\s*\{([^}]*)\}",
    re.DOTALL,
)
raw_blocks = block_re.findall(css)
if not raw_blocks:
    print("ERROR: Google Fonts returned no @font-face blocks", file=sys.stderr)
    raise SystemExit(1)

entries = []
skipped_subsets = []
unlabeled_count = 0
seen_keys = set()

for raw_label, body in raw_blocks:
    url_match = re.search(r"url\(([^)]+)\)", body)
    if not url_match:
        continue
    font_url = url_match.group(1).strip().strip("\"'")

    weight_match = re.search(r"font-weight:\s*([^;]+);", body)
    font_weight = weight_match.group(1).strip() if weight_match else weight.replace("..", " ")
    if not re.match(r"^\d+\s+\d+$", font_weight):
        print(
            f"ERROR: Google Fonts returned static font-weight '{font_weight}'. "
            f"'{family}' is not a variable font for range {weight}.",
            file=sys.stderr,
        )
        raise SystemExit(1)

    style_match = re.search(r"font-style:\s*([^;]+);", body)
    font_style = style_match.group(1).strip() if style_match else "normal"

    range_match = re.search(r"unicode-range:\s*([^;]+);", body)
    unicode_range = range_match.group(1).strip() if range_match else None

    if raw_label:
        label = re.sub(r"[^A-Za-z0-9_-]+", "-", raw_label.strip().lower()).strip("-")
    else:
        slice_match = re.search(r"\.(\d+)\.woff2$", font_url)
        label = f"slice-{slice_match.group(1)}" if slice_match else f"slice-{unlabeled_count}"
        unlabeled_count += 1

    if not include_all and label not in LATIN_SUBSETS:
        if raw_label:
            if label not in skipped_subsets:
                skipped_subsets.append(label)
        elif "unlabeled slices" not in skipped_subsets:
            skipped_subsets.append("unlabeled slices")
        continue

    dedup_key = (label, unicode_range)
    if dedup_key in seen_keys:
        print(
            f"ERROR: Google Fonts returned duplicate @font-face blocks for '{label}'. "
            f"'{family}' may not be a variable font for range {weight}.",
            file=sys.stderr,
        )
        raise SystemExit(1)
    seen_keys.add(dedup_key)

    filename = f"BigTitle-{slug}-{label}.woff2"
    entries.append({
        "label": label,
        "filename": filename,
        "url": font_url,
        "style": font_style,
        "weight": font_weight,
        "unicode_range": unicode_range,
    })

if not entries:
    print(
        f"ERROR: '{family}' returned no matching subsets (use --all if this font has no Latin subset)",
        file=sys.stderr,
    )
    raise SystemExit(1)

# CSS Fonts 4 checks later @font-face rules first when unicode-ranges overlap.
# Preserve Google Fonts' order for all non-Latin blocks, and keep latin-ext then latin last
# so Latin glyphs/punctuation take precedence over earlier scripts/CJK slices.
non_latin = [e for e in entries if e["label"] not in LATIN_SUBSETS]
latin_ext = [e for e in entries if e["label"] == "latin-ext"]
latin = [e for e in entries if e["label"] == "latin"]
ordered = non_latin + latin_ext + latin

staging_dir = tempfile.mkdtemp(prefix="bigtitle-fonts-")
try:
    def download_one(entry):
        staged_path = os.path.join(staging_dir, entry["filename"])
        font_request = urllib.request.Request(entry["url"], headers={"User-Agent": USER_AGENT})
        with urllib.request.urlopen(font_request, timeout=30) as response:
            data = response.read()
        with open(staged_path, "wb") as target:
            target.write(data)
        return entry["filename"], staged_path

    try:
        with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
            futures = [pool.submit(download_one, e) for e in ordered]
            for f in futures:
                f.result()
    except Exception as exc:
        print(f"ERROR: could not download font file: {exc}", file=sys.stderr)
        raise SystemExit(1)

    css_lines = [
        f"/* Generated by download-big-title-font.sh for '{family}' ({weight}, {'all' if include_all else 'latin'}) */",
        "",
    ]
    for e in ordered:
        css_lines.append(f"/* {e['label']} */")
        css_lines.append("@font-face {")
        css_lines.append("  font-family: 'BigTitle';")
        css_lines.append(f"  font-style: {e['style']};")
        css_lines.append(f"  font-weight: {e['weight']};")
        css_lines.append("  font-display: block;")
        css_lines.append(f"  src: url('{e['filename']}') format('woff2');")
        if e["unicode_range"]:
            css_lines.append(f"  unicode-range: {e['unicode_range']};")
        css_lines.append("}")
        css_lines.append("")

    staged_css = os.path.join(staging_dir, "bigtitle.css")
    with open(staged_css, "w", encoding="utf-8") as target:
        target.write("\n".join(css_lines))

    # Remove previous BigTitle font files and stylesheet before installing new ones.
    for old_path in glob.glob(os.path.join(output_dir, "BigTitle-*.woff2")):
        os.remove(old_path)
    old_css = os.path.join(output_dir, "bigtitle.css")
    if os.path.exists(old_css):
        os.remove(old_css)

    for e in ordered:
        shutil.move(os.path.join(staging_dir, e["filename"]), os.path.join(output_dir, e["filename"]))
    dest_css = os.path.join(output_dir, "bigtitle.css")
    shutil.move(staged_css, dest_css)
finally:
    shutil.rmtree(staging_dir, ignore_errors=True)

print(f"Installed BigTitle font family: {family} ({weight})")
print(f"  stylesheet: {dest_css}")
print(f"  font files: {len(ordered)} file(s) in {output_dir}")
if len(ordered) <= 10:
    for e in ordered:
        print(f"    {e['label']}: {e['filename']}")
else:
    print(f"    first: {ordered[0]['filename']} ... last: {ordered[-1]['filename']}")
if skipped_subsets:
    print(f"Skipped non-Latin subsets (use --all to include): {', '.join(skipped_subsets)}")
PY
