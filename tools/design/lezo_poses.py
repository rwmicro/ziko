#!/usr/bin/env python3
"""Les poses de Lézo : des SVG de tools/design/lezo vers ui/components/LezoPoses.kt et iosApp/Shared/LezoPoses.swift.

    python3 tools/design/lezo_poses.py

Chaque pose devient une liste de traits, un par ligne, du fond vers l'avant (lus par lezoVector dans
KikoMascotMood.kt et par MascotHead dans KikoShared.swift) :
    f couleur tracé              une forme pleine
    s couleur épaisseur tracé    un trait
    c couleur x y rayon          un disque
Les déplacements et rotations du SVG sont appliqués ici. Les groupes communs à plusieurs poses (jambes, ventre, queue)
ne sont écrits qu'une fois.

Quatre humeurs de l'app n'ont pas de SVG (inquiet, panique, triste, boude) : FACES pose un autre visage sur une pose
existante, dans les repères de la tête. Pour changer la couleur de Lézo, remplacer les SVG et relancer.
"""
import math
import re
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SVGS = ROOT / "tools/design/lezo"
TARGET = ROOT / "composeApp/src/commonMain/kotlin/app/kiko/ui/components/LezoPoses.kt"
SWIFT = ROOT / "iosApp/Shared/LezoPoses.swift"

# Les humeurs des widgets et des notifications iPhone (KikoMood) : nom Swift, fichier.
MOODS = [("hello", "coucou"), ("happy", "sourire"), ("worried", "inquiet"), ("panic", "panique"), ("party", "joie"),
         ("sad", "triste"), ("sulk", "boude"), ("sleep", "dodo")]

# Nom dans le code, fichier, ce que fait Lézo.
POSES = [
    ("Smile", "sourire", "Il sourit."),
    ("Yay", "joie", "Il rit, les bras ouverts."),
    ("Hello", "coucou", "Il salue de la main."),
    ("Worried", "inquiet", "Il s'inquiète : sourcils levés, bouche qui tremble, une goutte."),
    ("Panic", "panique", "Il panique : petites pupilles, bouche ouverte, bras en l'air."),
    ("Sad", "triste", "Il est triste : regard baissé, une larme."),
    ("Sulk", "boude", "Il boude : paupières mi-closes, joues gonflées."),
    ("Sleep", "dodo", "Il dort en boule."),
    ("Love", "coeur", "Il serre un cœur."),
    ("Read", "lit", "Il lit."),
    ("Talk", "micro", "Il parle au micro."),
    ("Climb", "mur", "Il grimpe au mur."),
    ("Teach", "prof", "Il explique, lunettes sur le nez."),
    ("Think", "reflechit", "Il réfléchit."),
    ("Jump", "saut", "Il saute de joie."),
]
INK = "#2A1F1A"
WHITE = "#FFFFFF"
CHEEK = "#FF8F7A"
SWEAT = "#6DBDEE"
TEAR = "#C4E6FA"
ARGS = {"M": 2, "L": 2, "C": 6, "Q": 4, "A": 7, "Z": 0}


def num(x):
    text = f"{x:.2f}".rstrip("0").rstrip(".")
    return "0" if text in ("-0", "") else text


class Move:
    """Une transformation qui garde les formes : déplacement, rotation, échelle uniforme."""

    def __init__(self, a=1.0, b=0.0, e=0.0, f=0.0):
        self.a, self.b, self.e, self.f = a, b, e, f

    def point(self, x, y):
        return self.a * x - self.b * y + self.e, self.b * x + self.a * y + self.f

    def then(self, inner):
        e, f = self.point(inner.e, inner.f)
        return Move(self.a * inner.a - self.b * inner.b, self.b * inner.a + self.a * inner.b, e, f)

    @property
    def scale(self):
        return math.hypot(self.a, self.b)

    @property
    def angle(self):
        return math.degrees(math.atan2(self.b, self.a))


def parse_transform(text):
    move = Move()
    for name, raw in re.findall(r"(\w+)\(([^)]*)\)", text or ""):
        v = [float(n) for n in re.split(r"[\s,]+", raw.strip())]
        if name == "translate":
            step = Move(e=v[0], f=v[1] if len(v) > 1 else 0)
        elif name == "rotate" and len(v) == 1:
            step = Move(math.cos(math.radians(v[0])), math.sin(math.radians(v[0])))
        elif name == "scale" and len(set(v)) == 1:
            step = Move(v[0])
        else:
            raise ValueError(f"transformation non gérée : {name}({raw})")
        move = move.then(step)
    return move


def bake(d, move):
    out = []
    for cmd, raw in re.findall(r"([A-Za-z])([^A-Za-z]*)", d):
        n = ARGS[cmd]
        v = [float(x) for x in re.findall(r"-?(?:\d*\.\d+|\d+)", raw)]
        assert (not v) if n == 0 else (v and len(v) % n == 0), (cmd, raw)
        if cmd == "Z":
            out.append("Z")
            continue
        for i in range(0, len(v), n):
            part = v[i:i + n]
            if cmd == "A":
                x, y = move.point(part[5], part[6])
                args = [part[0] * move.scale, part[1] * move.scale, part[2] + move.angle, part[3], part[4], x, y]
            else:
                args = [c for k in range(0, n, 2) for c in move.point(part[k], part[k + 1])]
            out.append(cmd + " ".join(num(a) for a in args))
    return "".join(out)


def oval(cx, cy, rx, ry):
    return f"M{cx - rx} {cy}A{rx} {ry} 0 1 0 {cx + rx} {cy}A{rx} {ry} 0 1 0 {cx - rx} {cy}Z"


def box(x, y, w, h, r):
    return (f"M{x + r} {y}L{x + w - r} {y}A{r} {r} 0 0 1 {x + w} {y + r}L{x + w} {y + h - r}"
            f"A{r} {r} 0 0 1 {x + w - r} {y + h}L{x + r} {y + h}A{r} {r} 0 0 1 {x} {y + h - r}"
            f"L{x} {y + r}A{r} {r} 0 0 1 {x + r} {y}Z")


def layers(node, move):
    """Les traits d'un élément : (genre, couleur, épaisseur, tracé), dans l'ordre du dessin."""
    tag = node.tag.split("}")[1]
    move = move.then(parse_transform(node.get("transform")))
    if tag in ("g", "svg"):
        return [layer for child in node for layer in layers(child, move)]
    v = lambda name: float(node.get(name, 0))
    alpha = float(node.get("opacity", 1))
    shade = f"{round(alpha * 255):02X}" if alpha < 1 else ""
    stroke = node.get("stroke", "none")
    # Un trait sans `fill` sur une ligne droite n'a rien à remplir.
    straight = tag == "path" and not re.search(r"[CQAZ]", node.get("d"))
    fill = node.get("fill", "none" if straight else "#000000")
    if tag == "circle" and stroke == "none":
        x, y = move.point(v("cx"), v("cy"))
        return [("c", shade + fill[1:], None, f"{num(x)} {num(y)} {num(v('r') * move.scale)}")]
    d = {
        "path": lambda: node.get("d"),
        "circle": lambda: oval(v("cx"), v("cy"), v("r"), v("r")),
        "ellipse": lambda: oval(v("cx"), v("cy"), v("rx"), v("ry")),
        "rect": lambda: box(v("x"), v("y"), v("width"), v("height"), v("rx")),
    }[tag]()
    d = bake(d, move)
    out = []
    if fill != "none":
        out.append(("f", shade + fill[1:], None, d))
    if stroke != "none":
        out.append(("s", shade + stroke[1:], num(v("stroke-width") * move.scale), d))
    return out


def disc(x, y, r, color):
    return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{color}"/>'


def line(d):
    return (f'<path d="{d}" stroke="{INK}" stroke-width="3" fill="none" stroke-linecap="round" '
            'stroke-linejoin="round"/>')


def eyes(white, pupil, look, y0=-5):
    """Deux yeux ouverts ; `look` baisse (ou lève) le regard, `y0` place les yeux."""
    out = ""
    for side in (-1, 1):
        x, y = 24.9 * side, y0 + look
        out += (disc(26.5 * side, y0, white, WHITE) + disc(x, y, pupil, INK)
                + disc(x - pupil * .34, y - pupil * .375, pupil * .36, WHITE)
                + disc(x + pupil * .375, y + pupil * .4, pupil * .16, WHITE))
    return out


def drop(x, y, k, color):
    w = 4 * k
    return (f'<path d="M{x} {y}C{x + .65 * w} {y + w} {x + w} {y + 1.5 * w} {x + w} {y + 2 * w}'
            f'C{x + w} {y + 3.3 * w} {x - w} {y + 3.3 * w} {x - w} {y + 2 * w}'
            f'C{x - w} {y + 1.5 * w} {x - .65 * w} {y + w} {x} {y}Z" fill="{color}"/>')


def eyelids(skin):
    return "".join(f'<path d="M{x - 12.6} -6A12.6 12.6 0 0 1 {x + 12.6} -6Z" fill="{skin}"/>'
                   + line(f"M{x - 11.6} -6L{x + 11.6} -6") for x in (-26.5, 26.5))


# Humeur : la pose de départ, puis son visage (fonction de la couleur de peau).
FACES = {
    "inquiet": ("sourire", lambda skin: eyes(10.2, 6.4, -1.4, -2) + line("M-35.5 -14.5L-23 -19M35.5 -14.5L23 -19")
                + line("M-10 15.5C-8.5 12.3 -6.5 12.3 -5 15.5C-3.5 18.7 -1.5 18.7 0 15.5"
                       "C1.5 12.3 3.5 12.3 5 15.5C6.5 18.7 8.5 18.7 10 15.5")
                + drop(46, -33, 1, SWEAT)),
    "panique": ("joie", lambda skin: eyes(11, 3.6, 0, -1.5) + line("M-34.5 -16.5L-21 -17.5M34.5 -16.5L21 -17.5")
                + disc(0, 17, 7.5, INK) + f'<ellipse cx="0" cy="21" rx="4.4" ry="2.6" fill="{CHEEK}"/>'
                + drop(46, -35, 1, SWEAT) + drop(-46, -33, .85, SWEAT)),
    "triste": ("sourire", lambda skin: eyes(10.2, 6.6, 2.2, -2) + line("M-36 -13.5L-21.5 -19.5M36 -13.5L21.5 -19.5")
               + line("M-10.5 18.5C-6 12.8 6 12.8 10.5 18.5") + drop(-30, 6, .8, TEAR)),
    "boude": ("sourire", lambda skin: eyes(11.8, 7.4, 2) + eyelids(skin) + line("M-6.5 15.5C-2 12.8 4 13.2 8.5 16.5")
              + disc(-24.5, 13.4, 5.6, CHEEK) + disc(24.5, 13.4, 5.6, CHEEK)),
}


def svg(name):
    base, face = FACES.get(name, (name, None))
    text = (SVGS / f"lezo-{base}.svg").read_text(encoding="utf-8")
    if face is None:
        return text
    skin = re.search(r'<g id="queue">.*?</g><path [^>]*fill="(#\w{6})"', text).group(1)
    old = re.compile(r'<g id="yeux">.*?</g><g id="bouche">.*?</g>')
    assert len(old.findall(text)) == 1
    return old.sub(f"<g>{face(skin)}</g>", text)


def groups(name):
    """Les traits de chaque grand morceau du dessin."""
    root = ET.fromstring(svg(name))
    assert root.get("viewBox") == "0 0 120 120"
    return [layers(child, Move()) for child in root]


def text_of(group):
    return "\n".join(" ".join(x for x in layer if x is not None) for layer in group)


def arc_curves(x1, y1, rx, ry, turn, large, sweep, x2, y2):
    """Un arc SVG en courbes de Bézier (annexe B.2.4 de la norme) : SwiftUI n'a pas d'arc entre deux points."""
    c, s = math.cos(math.radians(turn)), math.sin(math.radians(turn))
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    px, py = c * dx + s * dy, c * dy - s * dx
    grow = math.sqrt(max(1.0, (px / rx) ** 2 + (py / ry) ** 2))
    rx, ry = rx * grow, ry * grow
    under = (rx * py) ** 2 + (ry * px) ** 2
    k = math.sqrt(max(0.0, (rx * ry) ** 2 / under - 1)) * (-1 if large == sweep else 1)
    qx, qy = k * rx * py / ry, -k * ry * px / rx
    cx, cy = c * qx - s * qy + (x1 + x2) / 2, s * qx + c * qy + (y1 + y2) / 2
    start = math.atan2((py - qy) / ry, (px - qx) / rx)
    delta = math.atan2((-py - qy) / ry, (-px - qx) / rx) - start
    if sweep and delta < 0:
        delta += 2 * math.pi
    elif not sweep and delta > 0:
        delta -= 2 * math.pi
    steps = max(1, math.ceil(abs(delta) / (math.pi / 2) - 1e-6))
    step = delta / steps
    pull = 4 / 3 * math.tan(step / 4)

    def at(u, v):
        return c * rx * u - s * ry * v + cx, s * rx * u + c * ry * v + cy

    out = []
    for n in range(steps):
        a, b = start + n * step, start + (n + 1) * step
        points = (at(math.cos(a) - pull * math.sin(a), math.sin(a) + pull * math.cos(a)),
                  at(math.cos(b) + pull * math.sin(b), math.sin(b) - pull * math.cos(b)),
                  at(math.cos(b), math.sin(b)))
        out.append("C" + " ".join(num(v) for point in points for v in point))
    return "".join(out)


def without_arcs(d):
    out, x, y = [], 0.0, 0.0
    for cmd, raw in re.findall(r"([A-Z])([^A-Z]*)", d):
        v = [float(n) for n in raw.split()]
        out.append(arc_curves(x, y, *v) if cmd == "A" else cmd + raw)
        if v:
            x, y = v[-2:]
    return "".join(out)


def swift_groups(name):
    return [[(k, color, w, d if k == "c" else without_arcs(d)) for k, color, w, d in g] for g in groups(name)]


def split_shared(drawings):
    """Les morceaux communs à plusieurs dessins, nommés, puis chaque dessin en suite de (est commun, texte)."""
    every = [part for parts in drawings for part in parts]
    shared = [p for p in dict.fromkeys(every) if every.count(p) > 1]
    names = {p: f"part{i + 1}" for i, p in enumerate(shared)}
    out = []
    for parts in drawings:
        # Ce qui n'appartient qu'à cette pose tient en un bloc entre les morceaux communs.
        pieces = []
        for part in parts:
            if part in names:
                pieces.append((True, names[part]))
            elif pieces and not pieces[-1][0]:
                pieces[-1] = (False, pieces[-1][1] + "\n" + part)
            else:
                pieces.append((False, part))
        out.append(pieces)
    return names, out


def raw_string(text):
    return '"""\n' + text + '\n"""'


def kotlin():
    names, drawings = split_shared([[text_of(g) for g in groups(file)] for _, file, _ in POSES])
    out = ["package app.kiko.ui.components\n",
           "/**\n * Les poses de Lézo, dans un carré de 120. Fichier généré par tools/design/lezo_poses.py : ne pas modifier.\n"
           " * Pas de `const` : le compilateur recopierait les morceaux communs dans chaque pose.\n */",
           '@Suppress("LargeClass", "MayBeConst")',
           "internal object LezoPoses {"]
    for part, name in names.items():
        out.append(f"    private val {name} = {raw_string(part)}\n")
    for (name, _, note), pieces in zip(POSES, drawings):
        value = " +\n        ".join(p if common else raw_string(p) for common, p in pieces)
        out.append(f"    /** {note} */\n    val {name}: String =\n        {value}\n")
    return "\n".join(out).rstrip() + "\n}\n"


def swift():
    names, drawings = split_shared([[text_of(g) for g in swift_groups(file)] for _, file in MOODS])
    out = ["/// Les humeurs de Lézo, dans un carré de 120. Fichier généré par tools/design/lezo_poses.py : ne pas modifier.",
           "enum LezoPoses {"]
    for part, name in names.items():
        out.append(f"    private static let {name} = {raw_string(part)}\n")
    for (name, _), pieces in zip(MOODS, drawings):
        value = ",\n        ".join(p if common else raw_string(p) for common, p in pieces)
        out.append(f"    static let {name}: [String] = [\n        {value},\n    ]\n")
    return "\n".join(out).rstrip() + "\n}\n"


if __name__ == "__main__":
    for target, text in ((TARGET, kotlin()), (SWIFT, swift())):
        target.write_text(text, encoding="utf-8")
        print(target.relative_to(ROOT), target.stat().st_size, "octets")
