"""Génère cinq nouveaux fonds de discussion en pixel art (72 × 108).

Trois paysages dans la veine des fonds existants (plage, forêt, lagon, sakura) :
désert, savane, aurore. Deux motifs façon fond de chat WhatsApp, clair et sombre.

Tout est dessiné à la main sur une grille de 72 × 108 pixels, sans dépendance :
seule la bibliothèque standard (zlib pour le PNG) est nécessaire.
Usage : python3 tools/design/generate_backgrounds.py  (depuis la racine du dépôt)
"""
import math
import random
import struct
import zlib
from pathlib import Path

W, H = 72, 108
DEST = Path("composeApp/src/commonMain/composeResources/drawable")
DESIGN = Path("design/design-system/fonds")

BAYER4 = (
    (0, 8, 2, 10),
    (12, 4, 14, 6),
    (3, 11, 1, 9),
    (15, 7, 13, 5),
)


def rgb(value):
    value = value.lstrip("#")
    return tuple(int(value[i : i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    """Mélange linéaire de deux couleurs, sans arrondi flottant inutile."""
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


class Canvas:
    def __init__(self, w=W, h=H, bg=(0, 0, 0)):
        self.w = w
        self.h = h
        self.p = [[bg] * w for _ in range(h)]

    def get(self, x, y):
        return self.p[y][x]

    def set(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.p[y][x] = c

    def fill(self, c):
        for y in range(self.h):
            for x in range(self.w):
                self.p[y][x] = c

    def rect(self, x0, y0, x1, y1, c):
        for y in range(max(0, y0), min(self.h, y1 + 1)):
            for x in range(max(0, x0), min(self.w, x1 + 1)):
                self.p[y][x] = c

    def hline(self, x0, x1, y, c):
        self.rect(x0, y, x1, y, c)

    def vline(self, x, y0, y1, c):
        self.rect(x, y0, x, y1, c)

    def disc(self, cx, cy, r, c):
        for y in range(max(0, int(cy - r) - 1), min(self.h, int(cy + r) + 2)):
            for x in range(max(0, int(cx - r) - 1), min(self.w, int(cx + r) + 2)):
                if (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r:
                    self.p[y][x] = c

    def ellipse(self, cx, cy, rx, ry, c):
        for y in range(max(0, int(cy - ry) - 1), min(self.h, int(cy + ry) + 2)):
            for x in range(max(0, int(cx - rx) - 1), min(self.w, int(cx + rx) + 2)):
                if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1:
                    self.p[y][x] = c

    def stamp(self, x, y, rows, c, mirror=False):
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch == "#":
                    dx = len(row) - 1 - i if mirror else i
                    self.set(x + dx, y + j, c)

    def blend(self, x, y, c, alpha):
        """Applique c sur le pixel avec un tramage ordonné : le fond reste en palette."""
        threshold = BAYER4[y % 4][x % 4] / 16
        if alpha > threshold:
            self.p[y][x] = c

    # --- ciels -----------------------------------------------------------
    def bands(self, colors, y0=0, y1=None):
        """Bandes horizontales avec la ligne de points des fonds existants."""
        y1 = self.h if y1 is None else y1
        n = len(colors)
        for i, color in enumerate(colors):
            ya = y0 + round(i * (y1 - y0) / n)
            yb = y0 + round((i + 1) * (y1 - y0) / n)
            for y in range(ya, yb):
                for x in range(self.w):
                    self.p[y][x] = color
            if i > 0:
                prev = colors[i - 1]
                for x in range(self.w):
                    if (x + i) % 2 == 0:
                        self.set(x, ya, prev)
            if i < n - 1:
                nxt = colors[i + 1]
                for x in range(self.w):
                    if (x + i) % 4 == 0:
                        self.set(x, yb - 1, nxt)


def save_png(canvas, path):
    raw = bytearray()
    for row in canvas.p:
        raw.append(0)
        for r, g, b in row:
            raw.extend((r, g, b))
    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    png = b"\x89PNG\r\n\x1a\n"
    png += chunk(b"IHDR", struct.pack(">IIBBBBB", canvas.w, canvas.h, 8, 2, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9))
    png += chunk(b"IEND", b"")
    path.write_bytes(png)


# ---------------------------------------------------------------------------
# 1. Désert au couchant
# ---------------------------------------------------------------------------
def desert():
    sky = [rgb(c) for c in ("#7466CF", "#8F6BD3", "#B273C9", "#DA7FB0", "#F58F97", "#FFA873", "#FFC380")]
    c = Canvas(bg=sky[-1])
    c.bands(sky, 0, 59)

    sun = rgb("#FFE9B0")
    c.disc(51, 39, 8.2, sun)

    # fines silhouettes d'oiseaux
    for bx, by in ((22, 20), (28, 16), (33, 22)):
        c.set(bx, by, rgb("#8A5A8E"))
        c.set(bx + 1, by - 1, rgb("#8A5A8E"))
        c.set(bx + 2, by, rgb("#8A5A8E"))

    # dunes lointaines
    far = rgb("#E3A263")
    for x in range(W):
        top = 57 + int(3.5 * math.sin(x / 10 + 1.2)) + int(2 * math.sin(x / 4))
        c.vline(x, top, 71, far)

    mid = rgb("#CE8549")
    for x in range(W):
        top = 70 + int(4 * math.sin(x / 13 + 3.1)) + int(2 * math.sin(x / 6))
        c.vline(x, top, 88, mid)

    front = rgb("#B76C37")
    for x in range(W):
        top = 86 + int(5 * math.sin(x / 16 + 0.4)) + int(1.5 * math.sin(x / 5))
        c.vline(x, top, H - 1, front)

    # crêtes de dune éclairées et grains de sable
    rnd = random.Random(7)
    for x in range(W):
        top = 57 + int(3.5 * math.sin(x / 10 + 1.2)) + int(2 * math.sin(x / 4))
        c.set(x, top, rgb("#F0B878"))
        top2 = 70 + int(4 * math.sin(x / 13 + 3.1)) + int(2 * math.sin(x / 6))
        c.set(x, top2, rgb("#DFA068"))
    for _ in range(90):
        x = rnd.randrange(W)
        y = rnd.randrange(86, H)
        c.set(x, y, rnd.choice((rgb("#A85E2D"), rgb("#C9804A"), rgb("#E2A870"))))
    for _ in range(40):
        x = rnd.randrange(W)
        y = rnd.randrange(71, 86)
        c.set(x, y, rnd.choice((rgb("#B96F38"), rgb("#D9955C"))))

    # grand saguaro à gauche
    cactus = rgb("#6E4A3A")
    light = rgb("#875C48")
    c.vline(15, 50, 89, cactus)
    c.vline(16, 51, 89, cactus)
    c.vline(17, 52, 89, light)
    # bras gauche
    c.vline(8, 59, 67, cactus)
    c.vline(9, 58, 67, light)
    c.hline(9, 15, 66, cactus)
    c.hline(10, 15, 67, cactus)
    # bras droit
    c.vline(23, 55, 65, cactus)
    c.vline(22, 56, 65, cactus)
    c.hline(18, 22, 64, light)
    c.hline(18, 22, 65, cactus)
    # base élargie
    c.rect(14, 87, 18, 89, cactus)

    # petit cactus à droite
    c.vline(57, 78, 87, cactus)
    c.vline(58, 78, 87, light)
    c.vline(54, 81, 84, cactus)
    c.hline(54, 57, 84, cactus)

    # touffes sèches
    for x, y in ((34, 96), (40, 92), (47, 100), (63, 94), (69, 101)):
        c.set(x, y, rgb("#8F4E24"))
        c.set(x + 1, y - 2, rgb("#8F4E24"))
        c.set(x + 2, y - 1, rgb("#A9612E"))
        c.set(x + 3, y, rgb("#8F4E24"))
    return c


# ---------------------------------------------------------------------------
# 2. Savane au soleil couchant
# ---------------------------------------------------------------------------
def acacia(c, x, base, height, span, color):
    # tronc : les grands arbres ont deux pixels de large
    trunk_top = base - height * 2 // 3
    width = 1 if span < 8 else 2
    c.rect(x, trunk_top, x + width - 1, base, color)
    # branches qui partent vers les bords du houppier
    for i in range(1, 5):
        bx = x - i * span // 5
        by = trunk_top - 1 - i // 2
        c.set(bx, by, color)
        c.set(2 * x - bx, by, color)
    # houppier en parasol : large dessus, base qui se resserre
    canopy_top = trunk_top - 6
    widths = (0.55, 0.85, 1.0, 1.0, 0.85, 0.55, 0.3)
    for i, w in enumerate(widths):
        c.hline(round(x - span * w), round(x + span * w), canopy_top + i, color)


def savanna():
    sky = [rgb(c) for c in ("#6D4E9E", "#95569F", "#C0648F", "#E2767A", "#F69462", "#FDB672", "#FDD48F", "#FFEBB8")]
    c = Canvas(bg=sky[-1])
    c.bands(sky, 0, 62)

    c.disc(22, 41, 10, rgb("#FFF0B8"))
    c.disc(22, 41, 8, rgb("#FFE39A"))

    # oiseaux
    for bx, by in ((40, 26), (46, 21), (52, 28), (58, 17)):
        c.set(bx, by, rgb("#6E4150"))
        c.set(bx + 1, by - 1, rgb("#6E4150"))
        c.set(bx + 2, by, rgb("#6E4150"))

    ground = [rgb("#D9A45C"), rgb("#C08A45"), rgb("#9F6C33"), rgb("#805626")]
    tops = [60, 68, 80, 92]
    for i, color in enumerate(ground):
        for x in range(W):
            top = tops[i] + int(2.5 * math.sin(x / 11 + i * 2))
            c.vline(x, top, H - 1, color)
    for i in range(1, len(ground)):
        for x in range(W):
            top = tops[i] + int(2.5 * math.sin(x / 11 + i * 2))
            if (x + i) % 3 == 0:
                c.set(x, top, ground[i - 1])
            if (x + i) % 5 == 0:
                c.set(x, top + 1, mix(ground[i], ground[i - 1], 0.4))

    # herbes et cailloux
    rnd = random.Random(11)
    grass = (rgb("#6B4720"), rgb("#B98A4C"), rgb("#8E6029"))
    for _ in range(120):
        x = rnd.randrange(W)
        y = rnd.randrange(64, H)
        c.set(x, y, rnd.choice(grass))
        if rnd.random() < 0.3:
            c.set(x, y - 1, rnd.choice(grass))

    silhouette = rgb("#43332A")
    acacia(c, 16, 62, 30, 12, silhouette)
    acacia(c, 55, 61, 18, 7, silhouette)
    acacia(c, 35, 61, 12, 5, mix(silhouette, rgb("#C08A45"), 0.25))
    return c


# ---------------------------------------------------------------------------
# 3. Aurore boréale
# ---------------------------------------------------------------------------
def aurora_band(c, base, amp, period, phase, thick, core, glow, deep):
    """Ruban d'aurore : un cœur net, une lueur tramée, des rayons qui tombent."""
    for x in range(W):
        y = base + amp * math.sin(x / period + phase) + amp * 0.35 * math.sin(x / 2.7 + phase * 1.7)
        y = int(y)
        for d in range(thick):
            c.set(x, y + d, core)
        c.set(x, y - 1, mix(c.get(x, y - 1), glow, 0.72))
        c.set(x, y - 2, mix(c.get(x, y - 2), glow, 0.34))
        c.set(x, y + thick, mix(c.get(x, y + thick), deep, 0.88))
        for d in range(1, 5):
            c.set(x, y + thick + d, mix(c.get(x, y + thick + d), deep, 0.5 * (1 - d / 5)))


def aurora():
    sky = [rgb(c) for c in ("#070E20", "#0A152C", "#0D1C39", "#102545", "#132E4F", "#163857")]
    c = Canvas(bg=sky[-1])
    c.bands(sky, 0, 66)

    rnd = random.Random(3)
    star_colors = (rgb("#FFFFFF"), rgb("#CEDBFF"), rgb("#FFE9B0"))
    for _ in range(58):
        x = rnd.randrange(W)
        y = rnd.randrange(0, 56)
        c.set(x, y, rnd.choice(star_colors))
    for x, y in ((10, 12), (34, 7), (61, 18), (47, 34), (20, 43)):
        c.set(x, y, rgb("#FFFFFF"))
        c.set(x - 1, y, rgb("#9FB6E8"))
        c.set(x + 1, y, rgb("#9FB6E8"))
        c.set(x, y - 1, rgb("#9FB6E8"))
        c.set(x, y + 1, rgb("#9FB6E8"))

    aurora_band(c, 21, 6, 19, 0.3, 3, rgb("#62E8AA"), rgb("#2FA080"), rgb("#155E5F"))
    aurora_band(c, 32, 5, 15, 2.0, 2, rgb("#A693FF"), rgb("#6757C4"), rgb("#2C2A6B"))
    aurora_band(c, 44, 5, 23, 4.1, 3, rgb("#6FDCEC"), rgb("#2C95AE"), rgb("#124A63"))

    # montagnes lointaines enneigées
    peaks = ((10, 43, 18), (30, 50, 20), (49, 45, 19), (67, 53, 16))
    far = rgb("#263C5F")
    snow = rgb("#B7D2EC")
    for x in range(W):
        top = min(py + abs(x - px) * 0.85 for px, py, _ in peaks)
        c.vline(x, int(top), 74, far)
    for px, py, half in peaks:
        for x in range(max(0, px - 5), min(W, px + 6)):
            top = py + abs(x - px) * 0.85
            cap = 4 - abs(x - px) * 0.55
            if cap > 0:
                c.vline(x, int(top), int(top + cap), snow)

    # montagnes proches, plus sombres
    near = rgb("#142A47")
    for x in range(W):
        top = 62 + int(4 * math.sin(x / 11 + 1.2)) + int(2 * math.sin(x / 4.5))
        c.vline(x, top, 84, near)

    # sol enneigé
    snow_bands = (rgb("#A9C4DE"), rgb("#C2D6EA"), rgb("#DCE8F5"))
    for i, color in enumerate(snow_bands):
        for x in range(W):
            top = 80 + i * 9 + int(2 * math.sin(x / 8 + i))
            c.vline(x, top, H - 1, color)
    for x in range(W):
        c.set(x, 80 + int(2 * math.sin(x / 8)), rgb("#DBE8F6"))
        c.set(x, 89 + int(2 * math.sin(x / 7 + 1)), rgb("#E8F2FC"))

    # sapins posés sur la neige
    pine = rgb("#0B2233")
    for x, base, height in ((8, 89, 10), (19, 93, 12), (36, 90, 8), (52, 94, 11), (66, 90, 9)):
        for i in range(height):
            half = 1 + i // 3
            c.hline(x - half, x + half, base - i, pine)
        for i in range(3, height, 3):
            half = 1 + i // 3
            c.set(x - half, base - i, rgb("#DCE8F5"))
            c.set(x + half, base - i, rgb("#DCE8F5"))

    rnd = random.Random(5)
    for _ in range(46):
        x = rnd.randrange(W)
        y = rnd.randrange(80, H)
        c.set(x, y, rnd.choice((rgb("#FFFFFF"), rgb("#E8F2FC"), rgb("#8FAECD"))))
    return c


# ---------------------------------------------------------------------------
# 4-5. Motifs de doodles, façon fond de chat
# ---------------------------------------------------------------------------
ICONS = {
    "bubble": (
        ".#######.",
        "#.......#",
        "#.......#",
        "#.......#",
        "#.......#",
        ".#######.",
        "...#.....",
        "..#......",
    ),
    "heart": (
        ".##...##.",
        "####.####",
        "#########",
        "#########",
        ".#######.",
        "..#####..",
        "...###...",
        "....#....",
    ),
    "star": (
        "....#....",
        "....#....",
        "...###...",
        "#########",
        ".#######.",
        "..#####..",
        ".##...##.",
        ".#.....#.",
    ),
    "leaf": (
        ".....###.",
        "...#####.",
        "..######.",
        ".#######.",
        ".######..",
        "###..#...",
        "#........",
    ),
    "cloud": (
        "...###...",
        "..#####..",
        ".#######.",
        "#########",
        "#########",
        ".#######.",
    ),
    "plane": (
        "....#....",
        "...###...",
        "..#####..",
        "#########",
        ".#######.",
        "..#####..",
        "...#.....",
    ),
    "note": (
        "...####.",
        "...#...#",
        "...#...#",
        "...#...#",
        "...#...#",
        ".##.#..#",
        "###...#.",
        ".##.....",
    ),
    "flower": (
        "..#...#..",
        ".#.#.#.#.",
        "..#...#..",
        "#########",
        "..#...#..",
        ".#.#.#.#.",
        "..#...#..",
    ),
    "pencil": (
        "....###",
        "....###",
        "...###.",
        "..###..",
        ".###...",
        "###....",
        "##.....",
        "#......",
    ),
    "camera": (
        "..###...",
        "########",
        "#..##..#",
        "#.####.#",
        "#..##..#",
        "########",
    ),
    "globe": (
        "..#####..",
        ".#..#..#.",
        "#...#...#",
        "#..###..#",
        "##.###.##",
        "#..###..#",
        "#...#...#",
        ".#..#..#.",
        "..#####..",
    ),
    "envelope": (
        "#......#",
        "##....##",
        "#.#..#.#",
        "#..##..#",
        "#......#",
        "########",
    ),
    "sparkle": (
        "....#....",
        "....#....",
        "....#....",
        "####.####",
        "....#....",
        "....#....",
        "....#....",
    ),
    "moon": (
        "...####..",
        "..###....",
        ".###.....",
        "###......",
        "###......",
        ".###.....",
        "..###....",
        "...####..",
    ),
    "smiley": (
        "..#####..",
        ".#.....#.",
        "#.#...#.#",
        "#.......#",
        "#.......#",
        "#.#...#.#",
        ".#.###.#.",
        "..#####..",
    ),
    "balloon": (
        "..###..",
        ".#####.",
        "#######",
        "#######",
        ".#####.",
        "..###..",
        "...#...",
        "..#....",
    ),
    "clock": (
        "..#####..",
        ".#..#..#.",
        "#...#...#",
        "#...#...#",
        "#...####.",
        "#.......#",
        ".#.....#.",
        "..#####..",
    ),
    "gift": (
        ".#...#.",
        "#######",
        "#######",
        "##.#.##",
        "##.#.##",
        "#######",
        "#######",
    ),
}

ICON_ORDER = tuple(ICONS)


def doodle_pattern(base, tones, accents):
    c = Canvas(bg=base)
    c.fill(base)
    rnd = random.Random(21)
    cols, rows = 4, 5
    cell_w = W / cols
    cell_h = H / rows
    icons = list(ICON_ORDER)
    rnd.shuffle(icons)
    for row in range(rows):
        for col in range(cols):
            name = icons[(row * cols + col) % len(icons)]
            rows_icon = ICONS[name]
            iw = len(rows_icon[0])
            ih = len(rows_icon)
            cx = col * cell_w + cell_w / 2 + rnd.uniform(-2.4, 2.4)
            cy = row * cell_h + cell_h / 2 + rnd.uniform(-2.4, 2.4)
            x = round(cx - iw / 2)
            y = round(cy - ih / 2)
            color = tones[(row + col) % len(tones)]
            c.stamp(x, y, rows_icon, color, mirror=rnd.random() < 0.45)
            # petits points complémentaires dans les interstices
            for _ in range(2):
                dx = round(cx + rnd.uniform(-cell_w / 2 + 1, cell_w / 2 - 1))
                dy = round(cy + rnd.uniform(-cell_h / 2 + 1, cell_h / 2 - 1))
                c.set(dx, dy, rnd.choice(accents))
    return c


def doodle_sand():
    return doodle_pattern(
        rgb("#F3E9D7"),
        (rgb("#E3D4BB"), rgb("#E9DCC6"), rgb("#DCCBAE")),
        (rgb("#E3D4BB"), rgb("#D5C2A3"), rgb("#FBF4E7")),
    )


def doodle_night():
    return doodle_pattern(
        rgb("#0E171C"),
        (rgb("#1B272E"), rgb("#22323A"), rgb("#162128")),
        (rgb("#2A4A4A"), rgb("#1B272E"), rgb("#37474C")),
    )


BACKGROUNDS = {
    "bg_desert": desert,
    "bg_savanna": savanna,
    "bg_aurora": aurora,
    "bg_doodle_sand": doodle_sand,
    "bg_doodle_night": doodle_night,
}


def main():
    DEST.mkdir(parents=True, exist_ok=True)
    DESIGN.mkdir(parents=True, exist_ok=True)
    for name, draw in BACKGROUNDS.items():
        canvas = draw()
        save_png(canvas, DEST / f"{name}.png")
        save_png(canvas, DESIGN / f"{name}.png")
        print(f"{name}: {canvas.w} × {canvas.h}")


if __name__ == "__main__":
    main()
