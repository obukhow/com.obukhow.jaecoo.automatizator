#!/usr/bin/env bash
# Build HU-style launcher icon (see docs/ICON.md).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RES="$ROOT/app/src/main/res"
DOCS="$ROOT/docs"
SIZE=1024
G=580

mkdir -p \
  "$RES/mipmap-mdpi" "$RES/mipmap-hdpi" "$RES/mipmap-xhdpi" \
  "$RES/mipmap-xxhdpi" "$RES/mipmap-xxxhdpi" "$RES/mipmap-anydpi-v26" \
  "$DOCS"

# Crisp silhouette glyph (thermometer + auto ring) as black on transparent → alpha mask
magick -size ${SIZE}x${SIZE} xc:none -fill black \
  \( -size ${SIZE}x${SIZE} xc:none -fill black \
     -draw "translate $((SIZE/2)),$((SIZE*214/1024)) circle 0,0 $((SIZE*246/1024)),0" \
  \) -compose dst_out -composite /tmp/auto_tmp.png 2>/dev/null || true

# Draw glyph via SVG convert for reliable paths
GLYPH_SVG="$DOCS/glyph-climate-auto.svg"
magick -background none "$GLYPH_SVG" -resize ${G}x${G} \
  -gravity center -background none -extent ${SIZE}x${SIZE} \
  /tmp/glyph_rgba.png

# Mask = alpha of glyph
magick /tmp/glyph_rgba.png -alpha extract -threshold 8% \
  -type Grayscale /tmp/mask.png

# Background gradient TL light -> BR dark
magick -size ${SIZE}x${SIZE} \
  -define gradient:angle=135 \
  gradient:'#8B93A0-#2B323C' \
  /tmp/bg.png

# Soft downward shadow
magick /tmp/mask.png \
  -background black -alpha shape \
  -channel A -blur 0x20 -evaluate multiply 0.45 +channel \
  -geometry +0+22 -background none -extent ${SIZE}x${SIZE} \
  /tmp/shadow.png

# Volume: depth plate + white body + soft shade + specular
magick /tmp/mask.png -background '#8E97A5' -alpha shape \
  -geometry +6+8 -background none -extent ${SIZE}x${SIZE} /tmp/depth.png
magick /tmp/mask.png -background white -alpha shape /tmp/body.png
magick /tmp/mask.png -blur 0x8 -shade 200x40 -auto-level -evaluate multiply 0.22 \
  -background black -alpha shape /tmp/under.png
magick /tmp/mask.png \( +clone -roll -5-5 \) -compose minus -composite \
  -blur 0x1 -evaluate multiply 1.15 -background white -alpha shape /tmp/highlight.png

magick -size ${SIZE}x${SIZE} xc:none \
  /tmp/depth.png -compose over -composite \
  /tmp/body.png -compose over -composite \
  /tmp/under.png -compose multiply -composite \
  /tmp/highlight.png -compose screen -composite \
  /tmp/glyph.png

# Full icon
magick /tmp/bg.png \
  /tmp/shadow.png -compose over -composite \
  /tmp/glyph.png -compose over -composite \
  "$DOCS/icon-1024.png"

magick "$DOCS/icon-1024.png" -resize 256x256 "$DOCS/icon-preview.png"

# Densities
magick "$DOCS/icon-1024.png" -resize 48x48  "$RES/mipmap-mdpi/ic_launcher.png"
magick "$DOCS/icon-1024.png" -resize 72x72  "$RES/mipmap-hdpi/ic_launcher.png"
magick "$DOCS/icon-1024.png" -resize 96x96  "$RES/mipmap-xhdpi/ic_launcher.png"
magick "$DOCS/icon-1024.png" -resize 144x144 "$RES/mipmap-xxhdpi/ic_launcher.png"
magick "$DOCS/icon-1024.png" -resize 192x192 "$RES/mipmap-xxxhdpi/ic_launcher.png"
for d in mdpi hdpi xhdpi xxhdpi xxxhdpi; do
  cp "$RES/mipmap-$d/ic_launcher.png" "$RES/mipmap-$d/ic_launcher_round.png"
done

# Adaptive layers (drawable/, same pattern as JePlay Wi‑Fi)
mkdir -p "$RES/drawable"
magick /tmp/bg.png -resize 432x432 "$RES/drawable/ic_launcher_background.png"
magick -size ${SIZE}x${SIZE} xc:none \
  /tmp/shadow.png -compose over -composite \
  /tmp/glyph.png -compose over -composite \
  -resize 432x432 "$RES/drawable/ic_launcher_foreground.png"

cat > "$RES/mipmap-anydpi-v26/ic_launcher.xml" <<'XML'
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background"/>
    <foreground android:drawable="@drawable/ic_launcher_foreground"/>
</adaptive-icon>
XML
cp "$RES/mipmap-anydpi-v26/ic_launcher.xml" "$RES/mipmap-anydpi-v26/ic_launcher_round.xml"

echo "OK: $DOCS/icon-preview.png"
