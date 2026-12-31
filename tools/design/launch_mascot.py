#!/usr/bin/env python3
"""Lézo de l'écran de lancement, tiré de MascotVectors.kt : le même dessin, à la même taille que dans l'app (96 dp).

    python3 tools/design/launch_mascot.py                # drawables Android
    python3 tools/design/launch_mascot.py lezo.svg       # et le SVG, à rendre en PNG 96/192/288 px
                                                         # pour iosApp/iosApp/Assets.xcassets/LaunchMascot.imageset
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "composeApp/src/commonMain/kotlin/app/kiko/ui/components/MascotVectors.kt"
DRAWABLES = ROOT / "androidApp/src/main/res/drawable"
VIEWPORT = 127
HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Généré par tools/design/launch_mascot.py. -->\n'


def paths():
    text = SOURCE.read_text(encoding="utf-8")
    body = text[text.index("fun ImageVector.Builder.axoBody"):text.index("val Smile")]
    smile = text[text.index("val Smile"):text.index("val Yay")]
    for line in (body + smile).splitlines():
        if ".addPath(" not in line:
            continue
        data = re.search(r'addPathNodes\("([^"]+)"\)', line).group(1)

        def color(name):
            m = re.search(rf"\b{name} = SolidColor\(Color\(0xFF(\w{{6}})\)\)", line)
            return "#" + m.group(1) if m else None

        def number(name):
            return float(re.search(rf"\b{name} = ([\d.]+)f", line).group(1))

        yield data, color("fill"), number("fillAlpha"), color("stroke"), number("strokeLineWidth")


def android_path(data, fill, alpha, stroke, width, indent):
    attrs = [f'android:pathData="{data}"']
    if fill:
        attrs.append(f'android:fillColor="{fill}"')
        if alpha < 1:
            attrs.append(f'android:fillAlpha="{alpha}"')
    if stroke:
        attrs += [f'android:strokeColor="{stroke}"', f'android:strokeWidth="{width}"',
                  'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
    pad = "\n" + " " * (indent + 4)
    return " " * indent + "<path" + pad + pad.join(attrs) + " />\n"


def vector(size, viewport, offset):
    group = f'    <group android:translateX="{offset}" android:translateY="{offset}">\n' if offset else ""
    body = "".join(android_path(*p, indent=8 if offset else 4) for p in paths())
    return (f'{HEADER}<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{size}dp"\n    android:height="{size}dp"\n'
            f'    android:viewportWidth="{viewport}"\n    android:viewportHeight="{viewport}">\n'
            f'{group}{body}{"    </group>" + chr(10) if offset else ""}</vector>\n')


def svg():
    out = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {VIEWPORT} {VIEWPORT}">'
    for data, fill, alpha, stroke, width in paths():
        out += (f'<path d="{data}" fill="{fill or "none"}" fill-opacity="{alpha}" stroke="{stroke or "none"}" '
                f'stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>')
    return out + "</svg>"


(DRAWABLES / "launch_mascot.xml").write_text(vector(96, VIEWPORT, 0), encoding="utf-8")
# Android 12+ dessine l'icône de lancement dans un carré de 288 dp : 3 fois 96.
(DRAWABLES / "launch_icon.xml").write_text(vector(288, 3 * VIEWPORT, VIEWPORT), encoding="utf-8")
if len(sys.argv) > 1:
    Path(sys.argv[1]).write_text(svg(), encoding="utf-8")
