"""
Pixel-art launcher icon: "mana wheel lens" -- five mana orbs around a camera lens.

Draws on a 48x48 pixel grid (2.25 vector units per pixel over the 108-unit adaptive-icon
viewport), flat colours only, no gradients or alpha. Writes
  <res>/drawable/ic_launcher_{foreground,background,monochrome}.xml
and an SVG preview.

usage: python3 tools/gen_icon.py app/src/main/res preview.svg
"""
import math
import os
import sys

N = 48                     # grid size
U = 108 / N                # vector units per pixel
C = N / 2                  # centre (a pixel corner)
ORBIT = 10.5               # orb distance from centre, px
ORB_R = 3.0                # orb radius, px (6 px disc)
LENS_R = 4.6               # lens outer radius, px

PAL = {
    "bg": "#241653", "bg_dot": "#33236F", "star": "#4B3A8F", "star_hi": "#C9A44A",
    "link": "#A8741C",
    "gold": "#E0A526", "gold_dk": "#9C6A10", "glass": "#141A3A", "iris": "#4F6FD0", "pupil": "#05060C", "glint": "#D8E4FF",
    "outline": "#120B2B",
    "W": "#F3DFA2", "W_hi": "#FFFBEA", "W_dk": "#C9AE68",
    "U": "#1E7FD0", "U_hi": "#8CC8FF", "U_dk": "#145A99",
    "B": "#4A3F48", "B_hi": "#9A8C98", "B_dk": "#2A2329",
    "R": "#D9362B", "R_hi": "#FF9C7A", "R_dk": "#9A221A",
    "G": "#1A8F4E", "G_hi": "#7FE0A2", "G_dk": "#0F5F33",
}


def disc(cx, cy, r):
    """Pixels whose centres lie within r of (cx, cy)."""
    out = set()
    for y in range(int(cy - r) - 1, int(cy + r) + 2):
        for x in range(int(cx - r) - 1, int(cx + r) + 2):
            if (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r:
                out.add((x, y))
    return out


def line(x0, y0, x1, y1):
    """Bresenham line between pixel coordinates."""
    out, dx, dy = set(), abs(x1 - x0), -abs(y1 - y0)
    sx, sy, err = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1), abs(x1 - x0) - abs(y1 - y0)
    while True:
        out.add((x0, y0))
        if x0 == x1 and y0 == y1:
            return out
        e2 = 2 * err
        if e2 >= dy:
            err += dy; x0 += sx
        if e2 <= dx:
            err += dx; y0 += sy


def orb_centres():
    pts = []
    for i in range(5):
        a = math.radians(-90 + 72 * i)
        pts.append((round(C + ORBIT * math.cos(a)), round(C + ORBIT * math.sin(a))))
    return pts


def foreground():
    """Ordered layers: later colours paint over earlier ones."""
    canvas = {}

    def paint(pixels, colour):
        for p in pixels:
            canvas[p] = colour

    centres = orb_centres()
    # pentagon links (pixel centres of orbs -> nearest pixel)
    for i in range(5):
        (x0, y0), (x1, y1) = centres[i], centres[(i + 1) % 5]
        paint(line(x0, y0, x1, y1), "link")

    # lens: outline, two-tone gold ring, glass, iris, pupil, glint
    paint(disc(C, C, LENS_R + 1), "outline")
    ring = disc(C, C, LENS_R) - disc(C, C, LENS_R - 1.5)
    paint({p for p in ring if (p[0] + 0.5 - C) + (p[1] + 0.5 - C) <= 1.5}, "gold")
    paint({p for p in ring if (p[0] + 0.5 - C) + (p[1] + 0.5 - C) > 1.5}, "gold_dk")
    paint(disc(C, C, LENS_R - 1.5), "glass")
    paint(disc(C, C, 2.2) - disc(C, C, 1.0), "iris")   # 4x4 ring around a 2x2 pupil
    paint(disc(C, C, 1.0), "pupil")
    paint({(int(C) - 3, int(C) - 2), (int(C) - 2, int(C) - 3)}, "glint")

    # orbs in colour-pie order clockwise from the top: W U B R G
    for name, (cx, cy) in zip("WUBRG", centres):
        body = disc(cx, cy, ORB_R)
        paint(disc(cx, cy, ORB_R + 1), "outline")
        paint(body, name)
        # flat pixel shading: lower-right crescent darker, 2x2-ish shine top-left
        paint({p for p in body if (p[0] + 0.5 - cx) + (p[1] + 0.5 - cy) >= 3.0}, name + "_dk")
        paint({(cx - 2, cy - 2), (cx - 1, cy - 2), (cx - 2, cy - 1)}, name + "_hi")
    return canvas


def background():
    canvas = {(x, y): "bg" for x in range(N) for y in range(N)}
    # dotted circle just outside the artwork
    for k in range(64):
        a = 2 * math.pi * k / 64
        if k % 2 == 0:
            canvas[(int(C + 18.5 * math.cos(a)), int(C + 18.5 * math.sin(a)))] = "bg_dot"
    # sparse stars (fixed positions, mostly in the corners so the mask may crop them)
    for (x, y) in [(5, 9), (40, 6), (43, 30), (8, 38), (31, 43), (15, 4), (2, 24), (45, 41), (37, 15), (11, 17), (36, 36), (12, 30)]:
        canvas[(x, y)] = "star"
    for (x, y) in [(40, 6), (8, 38)]:
        canvas[(x, y)] = "star_hi"
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            canvas[(x + dx, y + dy)] = "star"
    return canvas


def runs(pixels):
    """Group pixels into horizontal runs -> path data with integer-pixel rectangles."""
    rows = {}
    for x, y in pixels:
        rows.setdefault(y, []).append(x)
    parts = []
    for y in sorted(rows):
        xs = sorted(rows[y])
        start = prev = xs[0]
        for x in xs[1:] + [None]:
            if x is not None and x == prev + 1:
                prev = x
                continue
            w = prev - start + 1
            parts.append(f"M{start * U:g},{y * U:g}h{w * U:g}v{U:g}h{-w * U:g}z")
            if x is not None:
                start = prev = x
    return "".join(parts)


def by_colour(canvas):
    groups = {}
    for p, c in canvas.items():
        groups.setdefault(c, set()).add(p)
    order = list(PAL)  # deterministic output
    return [(c, groups[c]) for c in order if c in groups]


def vector(paths):
    body = "".join(f'    <path android:fillColor="{col}" android:pathData="{d}"/>\n' for col, d in paths)
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Generated by tools/gen_icon.py: pixel-art "mana wheel lens" (original artwork). Do not edit by hand. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp"\n'
            '    android:viewportWidth="108" android:viewportHeight="108">\n' + body + '</vector>\n')


def main(res_dir, svg_path):
    fg, bg = foreground(), background()
    fg_paths = [(PAL[c].upper().replace("#", "#FF"), runs(px)) for c, px in by_colour(fg)]
    bg_paths = [(PAL[c].upper().replace("#", "#FF"), runs(px)) for c, px in by_colour(bg)]
    mono_paths = [("#FFFFFFFF", runs({p for p, c in fg.items() if c != "outline"}))]

    out = os.path.join(res_dir, "drawable")
    os.makedirs(out, exist_ok=True)
    for name, paths in [("ic_launcher_foreground", fg_paths), ("ic_launcher_background", bg_paths),
                        ("ic_launcher_monochrome", mono_paths)]:
        with open(os.path.join(out, name + ".xml"), "w") as f:
            f.write(vector(paths))

    # SVG preview of the full icon in a circular mask (Android shows ~72 of 108 units).
    paths = "".join(f'<path fill="{PAL[c]}" d="{runs(px)}"/>' for c, px in by_colour(bg) + by_colour(fg))
    svg = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="512" height="512" shape-rendering="crispEdges">'
           '<defs><clipPath id="m"><circle cx="54" cy="54" r="36"/></clipPath></defs>'
           f'<g clip-path="url(#m)">{paths}</g></svg>')
    with open(svg_path, "w") as f:
        f.write(svg)
    print("ok")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
