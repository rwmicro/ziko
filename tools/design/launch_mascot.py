#!/usr/bin/env python3
"""Lézo de l'écran de lancement : la pose « sourire » de l'app, à la même taille (96 dp).

    python3 tools/design/launch_mascot.py    # après lezo_poses.py

Écrit les drawables Android et les PNG de iosApp/iosApp/Assets.xcassets/LaunchMascot.imageset (avec ImageMagick).
"""
import subprocess

from lezo_poses import ROOT, SVGS, groups

DRAWABLES = ROOT / "androidApp/src/main/res/drawable"
IMAGESET = ROOT / "iosApp/iosApp/Assets.xcassets/LaunchMascot.imageset"
POSE = "sourire"
SIZE = 96
VIEWPORT = 120
HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Généré par tools/design/launch_mascot.py. -->\n'


def android_path(kind, color, width, data, indent):
    if kind == "c":
        x, y, r = (float(n) for n in data.split())
        data = f"M{x - r:g} {y:g}A{r:g} {r:g} 0 1 0 {x + r:g} {y:g}A{r:g} {r:g} 0 1 0 {x - r:g} {y:g}Z"
    attrs = [f'android:pathData="{data}"']
    if kind == "s":
        attrs += [f'android:strokeColor="#{color}"', f'android:strokeWidth="{width}"',
                  'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
    else:
        attrs.append(f'android:fillColor="#{color}"')
    pad = "\n" + " " * (indent + 4)
    return " " * indent + "<path" + pad + pad.join(attrs) + " />\n"


def vector(size, viewport, offset):
    group = f'    <group android:translateX="{offset}" android:translateY="{offset}">\n' if offset else ""
    body = "".join(android_path(*layer, indent=8 if offset else 4) for part in groups(POSE) for layer in part)
    return (f'{HEADER}<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{size}dp"\n    android:height="{size}dp"\n'
            f'    android:viewportWidth="{viewport}"\n    android:viewportHeight="{viewport}">\n'
            f'{group}{body}{"    </group>" + chr(10) if offset else ""}</vector>\n')


(DRAWABLES / "launch_mascot.xml").write_text(vector(SIZE, VIEWPORT, 0), encoding="utf-8")
# Android 12+ dessine l'icône de lancement dans un carré de 288 dp : 3 fois 96.
(DRAWABLES / "launch_icon.xml").write_text(vector(3 * SIZE, 3 * VIEWPORT, VIEWPORT), encoding="utf-8")
for scale in (1, 2, 3):
    target = IMAGESET / f"launch{'' if scale == 1 else f'@{scale}x'}.png"
    size = SIZE * scale
    subprocess.run(["magick", "-background", "none", "-density", str(72 * 8), str(SVGS / f"lezo-{POSE}.svg"),
                    "-resize", f"{size}x{size}", "-depth", "8", "-strip", str(target)], check=True)
