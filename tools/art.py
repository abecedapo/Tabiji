#!/usr/bin/env python3
"""Checks the source drawings and turns them into game assets.

    python3 tools/art.py check            stop with an error if a drawing breaks the style guide
    python3 tools/art.py export           write app/src/main/assets/art.json
    python3 tools/art.py sheet OUT.png    draw everything on light and dark (needs rsvg-convert)

A drawing is an SVG in assets-src/art. Every shape names a colour slot in `class`, never a colour.
  default            a part: it gets the ink outline, and a gap where it covers earlier parts
  data-mark="1"      a flat detail, clipped to the part before it (data-free="1": not clipped)
  data-gap="1"       on a mark: also draw a gap around it
  data-outline="0"   a part without ink, for backgrounds
  data-line="2"      a stroked line of that width instead of a filled shape
"""
import json, pathlib, re, subprocess, sys, tempfile
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
ART, PALETTES = ROOT / "assets-src/art", ROOT / "assets-src/palettes"
OUT = ROOT / "app/src/main/assets/art.json"
NS = "{http://www.w3.org/2000/svg}"
MAX_COLOURS = {"item": 5, "creature": 7, "portrait": 7, "location": 9}
OUTLINE = {96: 3, 192: 3.5, 256: 4, 360: 2.5}
GAP = {96: 2, 192: 2.5, 256: 3, 360: 1.5}
FIXED = {"ink", "gap"}


def n(value):
    return f"{float(value):.2f}".rstrip("0").rstrip(".")


def as_path(el):
    tag, a = el.tag.replace(NS, ""), el.attrib
    if tag == "path":
        return re.sub(r"\s+", " ", a["d"]).strip()
    if tag in ("circle", "ellipse"):
        cx, cy = float(a["cx"]), float(a["cy"])
        rx, ry = float(a.get("rx", a.get("r", 0))), float(a.get("ry", a.get("r", 0)))
        return f"M{n(cx - rx)} {n(cy)}A{n(rx)} {n(ry)} 0 1 1 {n(cx + rx)} {n(cy)}A{n(rx)} {n(ry)} 0 1 1 {n(cx - rx)} {n(cy)}Z"
    if tag == "polygon":
        p = a["points"].replace(",", " ").split()
        return "M" + "L".join(f"{p[i]} {p[i + 1]}" for i in range(0, len(p), 2)) + "Z"
    if tag == "rect":
        x, y, w, h = (float(a[k]) for k in ("x", "y", "width", "height"))
        return f"M{n(x)} {n(y)}H{n(x + w)}V{n(y + h)}H{n(x)}Z"
    raise SystemExit(f"unsupported element <{tag}>")


def load(path):
    svg = ET.parse(path).getroot()
    w, h = (float(v) for v in svg.attrib["viewBox"].split()[2:])
    layers, part = [], -1
    for el in svg.iter():
        if el.tag == NS + "svg":
            continue
        if el.tag in (NS + "text", NS + "image", NS + "linearGradient"):
            raise SystemExit(f"{path.name}: text, images and gradients are not allowed")
        if el.tag == NS + "g":
            continue
        a = el.attrib
        if "fill" in a or "style" in a or "transform" in a:
            raise SystemExit(f"{path.name}: use class for colour slots, no fill, style or transform")
        mark = a.get("data-mark") == "1"
        layer = {"slot": a["class"], "d": as_path(el), "part": not mark}
        if "data-line" in a:
            layer["line"] = float(a["data-line"])
        if mark:
            if a.get("data-free") != "1":
                layer["clip"] = part
            if a.get("data-gap") == "1":
                layer["gap"] = True
        else:
            part = len(layers)
            if a.get("data-outline") == "0":
                layer["flat"] = True
        layers.append(layer)
    return {"id": path.stem, "w": w, "h": h, "outline": OUTLINE[int(w)], "gap": GAP[int(w)], "layers": layers}


def palettes(asset):
    data = json.loads((PALETTES / f"{asset['id']}.json").read_text())
    return {k: {"ink": "#16233A", "gap": "#F3F5F8", **v} for k, v in data.items()}


def luminance(c):
    v = [int(c[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    v = [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in v]
    return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2]


def check(asset):
    slots = {l["slot"] for l in asset["layers"]}
    kind = asset["id"].split(".")[0]
    problems = []
    for name, colours in palettes(asset).items():
        missing, extra = slots - colours.keys(), colours.keys() - slots - FIXED
        if missing: problems.append(f"{name}: no colour for {sorted(missing)}")
        if extra: problems.append(f"{name}: unused colours {sorted(extra)}")
        base = {s for s in slots if not s.endswith("-shade")} - FIXED
        if len(base) > MAX_COLOURS[kind]:
            problems.append(f"{len(base)} colours, at most {MAX_COLOURS[kind]}")
        for s in base & colours.keys():
            if s + "-shade" in colours and luminance(colours[s + "-shade"]) >= luminance(colours[s]):
                problems.append(f"{name}: {s}-shade is not darker than {s}")
    return problems


def svg(asset, colours, prefix=""):
    """The same drawing order the app uses, see LayeredArt.kt."""
    out, defs, parts = [], [], []
    layers = asset["layers"]
    # Backgrounds first, then all ink at once, then the shapes on top of their own ink.
    first = next((i for i, l in enumerate(layers) if l["part"] and not l.get("flat")), len(layers))
    for i, l in enumerate(layers):
        if i == first:
            for p in layers:
                if p["part"] and not p.get("flat"):
                    width = 2 * asset["outline"] + p.get("line", 0)
                    fill = "none" if "line" in p else colours["ink"]
                    out.append(f'<path d="{p["d"]}" fill="{fill}" stroke="{colours["ink"]}" stroke-width="{width}" stroke-linejoin="round" stroke-linecap="round"/>')
        clip = ""
        if "clip" in l:
            defs.append(f'<clipPath id="{prefix}c{i}"><path d="{layers[l["clip"]]["d"]}"/></clipPath>')
            clip = f' clip-path="url(#{prefix}c{i})"'
        if l["part"] and parts and not l.get("flat"):
            defs.append(f'<clipPath id="{prefix}g{i}">' + "".join(f'<path d="{d}"/>' for d in parts) + "</clipPath>")
            out.append(f'<g clip-path="url(#{prefix}g{i})"><path d="{l["d"]}" fill="none" stroke="{colours["gap"]}" stroke-width="{2 * asset["gap"] + l.get("line", 0)}" stroke-linejoin="round" stroke-linecap="round"/></g>')
        if l.get("gap"):
            out.append(f'<g{clip}><path d="{l["d"]}" fill="none" stroke="{colours["gap"]}" stroke-width="{2 * asset["gap"]}" stroke-linejoin="round"/></g>')
        if "line" in l:
            paint = f'fill="none" stroke="{colours[l["slot"]]}" stroke-width="{l["line"]}" stroke-linecap="round" stroke-linejoin="round"'
        else:
            paint = f'fill="{colours[l["slot"]]}"'
        out.append(f'<g{clip}><path d="{l["d"]}" {paint}/></g>')
        if l["part"] and not l.get("flat") and "line" not in l:
            parts.append(l["d"])
    return "<defs>" + "".join(defs) + "</defs>" + "".join(out)


def everything():
    return [load(p) for p in sorted(ART.glob("*.svg"))]


def sheet(assets, target, scale=1.0, only=None, variants=False):
    cells = []
    for a in assets:
        if only and a["id"] not in only: continue
        names = list(palettes(a).items())
        for name, colours in (names if variants else names[:1]):
            cells.append((a, name, colours))
    pad, x, y, row, width = 24, 24, 24, 0, 1180
    place = []
    for a, name, c in cells:
        if x + a["w"] + pad > width: x, y, row = pad, y + row + pad, 0
        place.append((a, c, x, y)); x += a["w"] + pad; row = max(row, a["h"])
    height = y + row + pad
    body = []
    for t, bg in enumerate(("#F3F5F8", "#121A26")):
        body.append(f'<g transform="translate(0 {t * height})"><rect width="{width}" height="{height}" fill="{bg}"/>')
        body += [f'<svg x="{px}" y="{py}" width="{a["w"]}" height="{a["h"]}" viewBox="0 0 {a["w"]} {a["h"]}">{svg(a, c, f"t{t}i{i}")}</svg>' for i, (a, c, px, py) in enumerate(place)]
        body.append("</g>")
    text = f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{2 * height}">{"".join(body)}</svg>'
    with tempfile.NamedTemporaryFile("w", suffix=".svg") as f:
        f.write(text); f.flush()
        subprocess.run(["rsvg-convert", "-z", str(scale), "-o", target, f.name], check=True)


def main():
    command = sys.argv[1] if len(sys.argv) > 1 else "check"
    assets = everything()
    problems = [f"{a['id']}: {p}" for a in assets for p in check(a)]
    if problems: raise SystemExit("\n".join(problems))
    if command == "export":
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(json.dumps([{**a, "palettes": palettes(a)} for a in assets], separators=(",", ":")))
    if command == "sheet":
        sheet(assets, sys.argv[2], float(sys.argv[3]) if len(sys.argv) > 3 else 1.0, set(sys.argv[4].split(",")) if len(sys.argv) > 4 and sys.argv[4] else None, variants=len(sys.argv) > 5)
    print(f"{len(assets)} drawings are fine")


if __name__ == "__main__":
    main()
