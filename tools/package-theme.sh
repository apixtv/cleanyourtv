#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
THEME_DIR="${1:-}"
OUTPUT_DIR="${2:-$ROOT/dist/themes}"

if [[ -z "$THEME_DIR" ]]; then
  echo "Usage: $0 <theme-directory> [output-directory]" >&2
  exit 2
fi
[[ "$THEME_DIR" = /* ]] || THEME_DIR="$PWD/$THEME_DIR"
[[ "$OUTPUT_DIR" = /* ]] || OUTPUT_DIR="$PWD/$OUTPUT_DIR"
[[ -d "$THEME_DIR" ]] || { echo "Theme directory not found: $THEME_DIR" >&2; exit 1; }
[[ -s "$THEME_DIR/config.json" ]] || { echo "Theme has no config.json: $THEME_DIR" >&2; exit 1; }
command -v zip >/dev/null || { echo "The zip utility is required." >&2; exit 1; }
command -v python3 >/dev/null || { echo "Python 3 is required." >&2; exit 1; }

THEME_ID="$(basename "$THEME_DIR" | tr '[:upper:]' '[:lower:]')"
[[ "$THEME_ID" =~ ^[a-z0-9][a-z0-9._-]{0,63}$ ]] || {
  echo "Theme directory name is not a valid theme ID: $THEME_ID" >&2
  exit 1
}
mkdir -p "$OUTPUT_DIR"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

cp "$THEME_DIR/config.json" "$WORK/config.json"
if [[ -s "$THEME_DIR/preview.jpg" ]]; then
  cp "$THEME_DIR/preview.jpg" "$WORK/preview.jpg"
elif [[ -s "$THEME_DIR/screenshot.jpg" ]]; then
  cp "$THEME_DIR/screenshot.jpg" "$WORK/preview.jpg"
fi
[[ ! -s "$THEME_DIR/wallpaper.jpg" ]] || cp "$THEME_DIR/wallpaper.jpg" "$WORK/wallpaper.jpg"
[[ ! -s "$THEME_DIR/CREDITS.md" ]] || cp "$THEME_DIR/CREDITS.md" "$WORK/CREDITS.md"
if [[ -d "$THEME_DIR/wallpapers" ]]; then
  cp -R "$THEME_DIR/wallpapers" "$WORK/wallpapers"
fi

python3 - "$WORK/config.json" "$WORK/manifest.json" "$THEME_ID" "$WORK/preview.jpg" <<'PY'
import json
import pathlib
import sys

config_path = pathlib.Path(sys.argv[1])
manifest_path = pathlib.Path(sys.argv[2])
theme_id = sys.argv[3]
preview_path = pathlib.Path(sys.argv[4])
config = json.loads(config_path.read_text(encoding="utf-8"))
name = str(config.get("theme_name") or theme_id.replace("-", " ").replace("_", " ").title())
manifest = {
    "format": "apix-theme",
    "format_version": 1,
    "id": theme_id,
    "name": name,
    "version": "1.0.0",
    "min_app_version": "3.6",
    "description": str(config.get("theme_description") or ""),
}
if preview_path.is_file():
    manifest["preview"] = "preview.jpg"
manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + chr(10), encoding="utf-8")
PY

ARCHIVE="$OUTPUT_DIR/$THEME_ID.apix-theme.zip"
rm -f "$ARCHIVE"
(
  cd "$WORK"
  zip -X -q "$ARCHIVE" manifest.json config.json
  [[ ! -s preview.jpg ]] || zip -X -q "$ARCHIVE" preview.jpg
  [[ ! -s wallpaper.jpg ]] || zip -X -q "$ARCHIVE" wallpaper.jpg
  [[ ! -s CREDITS.md ]] || zip -X -q "$ARCHIVE" CREDITS.md
  [[ ! -d wallpapers ]] || zip -X -q -r "$ARCHIVE" wallpapers
)
[[ -s "$ARCHIVE" ]] || { echo "Could not create theme package." >&2; exit 1; }
echo "$ARCHIVE"
