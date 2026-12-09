"""Génère l'icône Ziko depuis la tête du gecko (symbole « axo » de prototype-lezo.html).

Usage : python3 tools/design/app_icon.py <dossier de sortie>
Produit icon-1024.svg, icon-512.svg (rendus en PNG avec un navigateur) et ic_launcher_foreground.xml
(à copier dans androidApp/src/main/res/drawable/)."""
import sys, math
out = sys.argv[1]
import os; os.makedirs(out, exist_ok=True)

# Tête du gecko (symbole « axo » de prototype-lezo.html), coordonnées 0..120.
SHAPES = [
    ("path", "#9EB84A", 1, "M18 48q2-26 42-28q40 2 42 28q-2 24-42 26q-40-2-42-26z"),
    ("circle", "#9EB84A", 1, (27, 44, 13)), ("circle", "#9EB84A", 1, (93, 44, 13)),
    ("circle", "#6F8A2C", 1, (60, 30, 3)), ("circle", "#6F8A2C", 1, (50, 34, 2)), ("circle", "#6F8A2C", 1, (70, 34, 2)),
    ("ellipse", "#FF8F7A", .6, (34, 62, 6, 3.6)), ("ellipse", "#FF8F7A", .6, (86, 62, 6, 3.6)),
    ("ellipse", "#FFFFFF", .45, (44, 27, 7, 2.6)),
    ("circle", "#FFFFFF", 1, (27, 44, 9.5)), ("circle", "#FFFFFF", 1, (93, 44, 9.5)),
    ("circle", "#2A1F1A", 1, (29, 45, 6.5)), ("circle", "#2A1F1A", 1, (91, 45, 6.5)),
    ("circle", "#FFFFFF", 1, (31, 42.5, 2.2)), ("circle", "#FFFFFF", 1, (93, 42.5, 2.2)),
    ("stroke", "#2A1F1A", 1, "M44 58q16 10 32 0"),
    ("circle", "#6F8A2C", 1, (55, 49, 1.3)), ("circle", "#6F8A2C", 1, (65, 49, 1.3)),
]
CX, CY = 60, 47

def svg_shapes():
    o = []
    for kind, fill, op, d in SHAPES:
        a = f' opacity="{op}"' if op != 1 else ""
        if kind == "path": o.append(f'<path d="{d}" fill="{fill}"{a}/>')
        elif kind == "circle": o.append(f'<circle cx="{d[0]}" cy="{d[1]}" r="{d[2]}" fill="{fill}"{a}/>')
        elif kind == "ellipse":
            t = ' transform="rotate(-14 44 27)"' if d[:2] == (44, 27) else ""
            o.append(f'<ellipse cx="{d[0]}" cy="{d[1]}" rx="{d[2]}" ry="{d[3]}" fill="{fill}"{a}{t}/>')
        else: o.append(f'<path d="{d}" stroke="{fill}" stroke-width="3" fill="none" stroke-linecap="round"/>')
    return "\n".join(o)

HEAD = svg_shapes()
open(f"{out}/head.svg", "w").write(HEAD)
BG = '<defs><radialGradient id="bg" cx="50%" cy="35%" r="75%"><stop offset="0" stop-color="#E0532E"/><stop offset="1" stop-color="#C8381A"/></radialGradient></defs>'
def icon(size, scale, rounded=False):
    r = f' rx="{size*0.2}"' if rounded else ""
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}" width="{size}" height="{size}">{BG}'
            f'<rect width="{size}" height="{size}" fill="url(#bg)"{r}/>'
            f'<g transform="translate({size/2} {size/2}) scale({scale}) translate({-CX} {-CY})">{HEAD}</g></svg>')
open(f"{out}/icon-1024.svg", "w").write(icon(1024, 8.0))
open(f"{out}/icon-512.svg", "w").write(icon(512, 4.0))

# Vecteur Android : 108 x 108 dp, zone sûre = cercle de 66 dp. Tête : 92 x 56 unités -> échelle 0.68.
S, T = 0.68, 54
def P(x, y): return f"{(x-CX)*S+T:.2f},{(y-CY)*S+T:.2f}"
def circle_d(cx, cy, r, ry=None, rot=0):
    ry = ry if ry is not None else r
    # ellipse en deux arcs, avec rotation éventuelle
    c, s = math.cos(math.radians(rot)), math.sin(math.radians(rot))
    def pt(dx, dy): return P(cx + dx*c - dy*s, cy + dx*s + dy*c)
    return (f"M{pt(-r,0)} A{r*S:.2f},{ry*S:.2f} {rot} 1,1 {pt(r,0)} "
            f"A{r*S:.2f},{ry*S:.2f} {rot} 1,1 {pt(-r,0)} Z")
def scale_path(d):
    import re
    toks = re.findall(r"[MqQzZ]|-?\d*\.?\d+", d)
    o, i, cmd, cur = [], 0, None, (0, 0)
    nums = []
    res = []
    x, y = 0.0, 0.0
    j = 0
    while j < len(toks):
        t = toks[j]
        if t in "Mz": 
            if t == "M":
                x, y = float(toks[j+1]), float(toks[j+2]); res.append("M" + P(x, y)); j += 3; continue
            res.append("Z"); j += 1; continue
        if t == "q":
            j += 1
            while j < len(toks) and toks[j] not in "MqQzZ":
                dx1, dy1, dx, dy = map(float, toks[j:j+4]); j += 4
                res.append("Q" + P(x+dx1, y+dy1) + " " + P(x+dx, y+dy)); x, y = x+dx, y+dy
            continue
        j += 1
    return " ".join(res)
items = []
for kind, fill, op, d in SHAPES:
    alpha = f' android:fillAlpha="{op}"' if op != 1 else ""
    if kind == "path": items.append(f'    <path android:fillColor="{fill}"{alpha} android:pathData="{scale_path(d)}" />')
    elif kind == "circle": items.append(f'    <path android:fillColor="{fill}"{alpha} android:pathData="{circle_d(*d)}" />')
    elif kind == "ellipse":
        rot = -14 if d[:2] == (44, 27) else 0
        items.append(f'    <path android:fillColor="{fill}"{alpha} android:pathData="{circle_d(d[0], d[1], d[2], d[3], rot)}" />')
    else:
        items.append(f'    <path android:strokeColor="{fill}" android:strokeWidth="{3*S:.2f}" android:strokeLineCap="round" android:pathData="{scale_path(d)}" />')
xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
       '<!-- Icône : tête du gecko Ziko (symbole « axo » des maquettes). Généré par tools/design/app_icon.py. -->\n'
       '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
       '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
       + "\n".join(items) + "\n</vector>\n")
open(f"{out}/ic_launcher_foreground.xml", "w").write(xml)
