#!/usr/bin/env python3
"""Second art direction. Source drawings are in art/<category>/<id>.svg.

    python3 tools/draw.py check
    python3 tools/draw.py sheet OUT.png [ids or categories, comma separated] [scale] [columns width]
    python3 tools/draw.py catalogue

One unit is one dp at the reference size, so every line has the same weight on screen.

Root attributes: data-name, data-region, data-rarity, data-use, data-rotate (degrees around the centre),
data-map ("fur:ash,mane:slate" gives roles their default material), data-base (start from another drawing).
Shapes: class = material or role, "-shade" for its darker plane, "-light" for its lighter one.
  data-half="32"    the path is the right half, from axis to axis; the left half is mirrored
  data-pair="32"    draw a mirrored copy as well
  data-split="32"   everything right of this line becomes the darker plane
  data-mark="1"     flat detail, clipped to the part before it (data-free="1": not clipped)
  data-holes="1"    inner outlines of the path are real holes
  data-line="1.5"   a stroked line of this width instead of a filled shape
"""
import json, math, pathlib, re, subprocess, sys, tempfile
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
ART = ROOT / "art"
NS = "{http://www.w3.org/2000/svg}"
OUTER, INNER = 1.5, 1.0
INK = "#1F2127"

# The whole world uses these materials: base, darker plane, lighter plane.
MATERIALS = json.loads((ART / "materials.json").read_text())


def num(v): return f"{v:.2f}".rstrip("0").rstrip(".")


def tokens(d): return re.findall(r"[A-Za-z]|-?\d*\.?\d+(?:e-?\d+)?", d)


def parse(d):
    """Absolute M L H V C Q Z only. Returns a list of (command, points)."""
    out, t, i, cur = [], tokens(d), 0, (0.0, 0.0)
    need = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "Q": 4, "Z": 0}
    cmd = None
    while i < len(t):
        if t[i].isalpha():
            cmd = t[i]; i += 1
            if cmd not in need: raise SystemExit(f"command {cmd} is not supported in: {d[:60]}")
            if cmd == "Z": out.append(("Z", [])); continue
        v = [float(x) for x in t[i:i + need[cmd]]]; i += need[cmd]
        if cmd == "H": pts, c = [(v[0], cur[1])], "L"
        elif cmd == "V": pts, c = [(cur[0], v[0])], "L"
        else: pts, c = [(v[k], v[k + 1]) for k in range(0, len(v), 2)], cmd
        cur = pts[-1]; out.append((c, pts))
        if cmd == "M": cmd = "L"
    return out


def text(segs): return "".join(c + " ".join(f"{num(x)} {num(y)}" for x, y in p) for c, p in segs)


def flip(segs, axis): return [(c, [(2 * axis - x, y) for x, y in p]) for c, p in segs]


def half(segs, axis):
    segs = [s for s in segs if s[0] != "Z"]
    back, m = [], flip(segs, axis)
    for i in range(len(m) - 1, 0, -1):
        c, p = m[i]
        back.append((c, list(reversed(p[:-1])) + [m[i - 1][1][-1]]))
    return segs + back + [("Z", [])]


def one_way(d):
    """The same outline, always drawn clockwise, so that overlapping outlines add up in every renderer."""
    segs = parse(d); runs, cur = [], []
    for c, p in segs:
        if c == "M" and cur: runs.append(cur); cur = []
        cur.append((c, p))
    runs.append(cur); out = []
    for run in runs:
        pts = [q for c, p in run for q in p]
        area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(pts, pts[1:] + pts[:1]))
        if area >= 0: out += run; continue
        run = [r for r in run if r[0] != "Z"]
        out.append(("M", [run[-1][1][-1]]))
        for i in range(len(run) - 1, 0, -1):
            c, p = run[i]; out.append((c, list(reversed(p[:-1])) + [run[i - 1][1][-1]]))
        out.append(("Z", []))
    return text(out)


def shape(el):
    tag, a = el.tag.replace(NS, ""), el.attrib
    if tag == "path": return parse(a["d"])
    if tag in ("circle", "ellipse"):
        cx, cy = float(a["cx"]), float(a["cy"]); rx, ry = float(a.get("rx", a.get("r", 0))), float(a.get("ry", a.get("r", 0)))
        k = 0.5523
        return [("M", [(cx - rx, cy)]), ("C", [(cx - rx, cy - k * ry), (cx - k * rx, cy - ry), (cx, cy - ry)]),
                ("C", [(cx + k * rx, cy - ry), (cx + rx, cy - k * ry), (cx + rx, cy)]),
                ("C", [(cx + rx, cy + k * ry), (cx + k * rx, cy + ry), (cx, cy + ry)]),
                ("C", [(cx - k * rx, cy + ry), (cx - rx, cy + k * ry), (cx - rx, cy)]), ("Z", [])]
    if tag == "rect":
        x, y, w, h = (float(a[k]) for k in ("x", "y", "width", "height"))
        return [("M", [(x, y)]), ("L", [(x + w, y)]), ("L", [(x + w, y + h)]), ("L", [(x, y + h)]), ("Z", [])]
    raise SystemExit(f"<{tag}> is not supported")


def find(ident):
    hits = list(ART.glob(f"*/{ident}.svg"))
    if len(hits) != 1: raise SystemExit(f"{ident}: found {len(hits)} files")
    return hits[0]


def load(path):
    svg = ET.parse(path).getroot(); a = svg.attrib
    w, h = (float(v) for v in a["viewBox"].split()[2:])
    asset = {"id": path.stem, "category": path.parent.name, "w": w, "h": h, "rotate": float(a.get("data-rotate", 0)),
             "name": a.get("data-name", path.stem), "region": a.get("data-region", "any"), "rarity": a.get("data-rarity", "common"),
             "use": a.get("data-use", ""), "base": a.get("data-base", ""), "file": str(path.relative_to(ROOT)),
             "map": dict(p.split(":") for p in a.get("data-map", "").split(",") if p), "layers": []}
    layers = asset["layers"]
    if asset["base"]:
        base = load(find(asset["base"])); layers += base["layers"]
        asset["map"] = {**base["map"], **asset["map"]}
        w, h = asset["w"], asset["h"] = base["w"], base["h"]
    part = max((i for i, l in enumerate(layers) if l["part"]), default=-1)
    under = []
    for el in svg.iter():
        if el.tag in (NS + "svg", NS + "g"): continue
        e = el.attrib
        if {"fill", "style", "stroke", "transform"} & e.keys(): raise SystemExit(f"{path.name}: colours and transforms do not belong in a drawing")
        segs = shape(el)
        if "data-half" in e: segs = half(segs, float(e["data-half"]))
        copies = [segs] + ([flip(segs, float(e["data-pair"]))] if "data-pair" in e else [])
        for s in copies:
            layer = {"slot": e["class"], "d": text(s), "part": e.get("data-mark") != "1"}
            if "data-line" in e: layer["line"] = float(e["data-line"])
            if e.get("data-quiet") == "1": layer["quiet"] = True
            if e.get("data-holes") == "1": layer["holes"] = True
            if layer["part"]:
                if e.get("data-behind") == "1": layer["behind"] = True
                part = len(layers); layers.append(layer)
                if "data-split" in e:
                    x = float(e["data-split"])
                    layers.append({"slot": e["class"] + "-shade", "d": f"M{num(x)} -200H400V400H{num(x)}Z", "part": False, "clip": part})
            else:
                if e.get("data-free") != "1": layer["clip"] = part
                layers.append(layer)
    if asset["base"]: # parts marked behind go under the base drawing
        n = [l for l in layers if l.get("behind")]
        if n: raise SystemExit("data-behind is not available yet")
    return asset


def bounds(asset):
    """How far the drawing reaches, outline included, after its rotation."""
    a = math.radians(asset["rotate"]); cx, cy = asset["w"] / 2, asset["h"] / 2
    xs, ys = [], []
    for l in asset["layers"]:
        if not l["part"]: continue
        r, cur = OUTER + l.get("line", 0) / 2, None
        for c, p in parse(l["d"]):
            pts = [cur] + p if c in "CQ" else p
            n = len(pts) - 1
            some = [t / 12 for t in range(13)] if c in "CQ" else [0]
            for t in some:
                if c in "CQ": x, y = (sum(math.comb(n, i) * (1 - t) ** (n - i) * t ** i * q[k] for i, q in enumerate(pts)) for k in (0, 1))
                elif p: x, y = p[0]
                else: continue
                xs += [cx + (x - cx) * math.cos(a) - (y - cy) * math.sin(a) + d for d in (-r, r)]
                ys += [cy + (x - cx) * math.sin(a) + (y - cy) * math.cos(a) + d for d in (-r, r)]
            if p: cur = p[-1]
    return min(xs), min(ys), max(xs), max(ys)


def fit(asset):
    """Move and scale that keep a drawing inside its frame. Most drawings need neither."""
    if "fit" not in asset:
        l, t, r, b = bounds(asset); w, h = asset["w"], asset["h"]
        k = min(1.0, w / (r - l), h / (b - t))
        l, t, r, b = l * k, t * k, r * k, b * k
        asset["fit"] = (max(0, -l) + min(0, w - max(r, r - l if l < 0 else r)), max(0, -t) + min(0, h - max(b, b - t if t < 0 else b)), k)
    return asset["fit"]


def colour(slot, mapping):
    if slot == "ink": return INK
    name, _, tone = slot.partition("-")
    name = mapping.get(name, name)
    if name not in MATERIALS: raise SystemExit(f"no material called {name}")
    return MATERIALS[name][{"": 0, "shade": 1, "light": 2}[tone]]


def variants():
    f = ART / "variants.json"
    return json.loads(f.read_text()) if f.exists() else {}


def svg(asset, mapping=None, prefix="", outer=OUTER, inner=INNER, silhouette=None):
    m = {**asset["map"], **(mapping or {})}
    dx, dy, k = fit(asset); outer, inner = outer / k, inner / k # the line keeps its weight
    out, defs, seen = [], [], []
    paint = (lambda s: silhouette) if silhouette else (lambda s: colour(s, m))
    ink = silhouette or INK
    rule = lambda l: ' fill-rule="evenodd"' if l.get("holes") else ""
    cut = lambda l: ' clip-rule="evenodd"' if l.get("holes") else ""
    for l in asset["layers"]:
        if l["part"]:
            out.append(f'<path d="{l["d"]}"{rule(l)} fill="{"none" if "line" in l else ink}" stroke="{ink}" stroke-width="{num(2 * outer + l.get("line", 0))}" stroke-linejoin="round" stroke-linecap="round"/>')
    for i, l in enumerate(asset["layers"]):
        clip = ""
        if "clip" in l and l["clip"] >= 0:
            c = asset["layers"][l["clip"]]
            if "line" not in c:
                defs.append(f'<clipPath id="{prefix}c{i}"><path d="{c["d"]}"{cut(c)}/></clipPath>'); clip = f' clip-path="url(#{prefix}c{i})"'
        if l["part"] and seen and not l.get("quiet"):
            defs.append(f'<clipPath id="{prefix}g{i}">' + "".join(f'<path d="{d}"/>' for d in seen) + "</clipPath>")
            out.append(f'<g clip-path="url(#{prefix}g{i})"><path d="{l["d"]}" fill="none" stroke="{ink}" stroke-width="{num(2 * inner + l.get("line", 0))}" stroke-linejoin="round" stroke-linecap="round"/></g>')
        c = paint(l["slot"])
        body = f'fill="none" stroke="{c}" stroke-width="{num(l["line"])}" stroke-linecap="round" stroke-linejoin="round"' if "line" in l else f'fill="{c}"{rule(l)}'
        out.append(f'<g{clip}><path d="{l["d"]}" {body}/></g>')
        if l["part"] and "line" not in l: seen.append(one_way(l["d"]))
    turn = f' transform="rotate({num(asset["rotate"])} {num(asset["w"] / 2)} {num(asset["h"] / 2)})"' if asset["rotate"] else ""
    body = f"<g{turn}>" + "".join(out) + "</g>"
    if (dx, dy, k) != (0, 0, 1): body = f'<g transform="translate({num(dx)} {num(dy)}) scale({k:.4f})">{body}</g>'
    return "<defs>" + "".join(defs) + "</defs>" + body


def everything(): return [load(p) for p in sorted(ART.glob("*/*.svg"))]


def place(asset, x, y, scale=1.0, mapping=None, prefix="", flipx=False, **kw):
    t = f"translate({num(x)} {num(y)}) scale({num(-scale if flipx else scale)} {num(scale)})"
    if flipx: t = f"translate({num(x + asset['w'] * scale)} {num(y)}) scale({num(-scale)} {num(scale)})"
    return f'<g transform="{t}">{svg(asset, mapping, prefix, **kw)}</g>'


def render(body, w, h, target, scale):
    with tempfile.NamedTemporaryFile("w", suffix=".svg") as f:
        f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{body}</svg>'); f.flush()
        subprocess.run(["rsvg-convert", "-z", str(scale), "-o", target, f.name], check=True)


def sheet(target, only, scale, width):
    x = y = pad = 20; row = 0; cells = []
    for a in everything():
        if only and a["id"] not in only and a["category"] not in only: continue
        if x + a["w"] + pad > width: x, y, row = pad, y + row + pad, 0
        cells.append((a, x, y)); x += a["w"] + pad; row = max(row, a["h"])
    h = y + row + pad
    body = ""
    for t, bg in enumerate(("#DDE1DC", "#2C3136")):
        body += f'<rect y="{t * h}" width="{width}" height="{h}" fill="{bg}"/>' + "".join(place(a, x, y + t * h, prefix=f"t{t}{a['id'].replace('.', '')}") for a, x, y in cells)
    render(body, width, 2 * h, target, scale)


def check():
    problems, ids = [], set()
    for a in everything():
        if a["id"] in ids: problems.append(f"{a['id']} exists twice")
        ids.add(a["id"])
        for v, m in {"": {}, **variants().get(a["id"], {})}.items():
            used = {colour(l["slot"], {**a["map"], **m}) for l in a["layers"] if l["slot"] != "ink"}
        mats = {a["map"].get(l["slot"].split("-")[0], l["slot"].split("-")[0]) for l in a["layers"]} - {"ink"}
        limit = {"creatures": 8, "npcs": 10, "buildings": 9, "environment": 8}.get(a["category"], 6)
        if len(mats) > limit: problems.append(f"{a['id']}: {len(mats)} materials, at most {limit}")
        thin = [l["line"] for l in a["layers"] if "line" in l and l["line"] < 1.25]
        if thin: problems.append(f"{a['id']}: lines thinner than 1.25 disappear on a phone")
    return problems


def main():
    cmd = sys.argv[1] if len(sys.argv) > 1 else "check"
    problems = check()
    if problems: print("\n".join(problems))
    if cmd == "sheet":
        only = set(filter(None, sys.argv[3].split(","))) if len(sys.argv) > 3 else set()
        sheet(sys.argv[2], only, float(sys.argv[4]) if len(sys.argv) > 4 else 2, int(sys.argv[5]) if len(sys.argv) > 5 else 560)
    if cmd == "catalogue":
        rows = ["id,name,category,rarity,region,variant,base,file,use"]
        for a in everything():
            base = [a["id"], a["name"], a["category"], a["rarity"], a["region"]]
            rows.append(",".join(base + ["", a["base"], a["file"], a["use"]]))
            for v in variants().get(a["id"], {}): rows.append(",".join([f"{a['id']}@{v}", f"{a['name']} ({v})", *base[2:], v, a["id"], a["file"], a["use"]]))
        (ART / "catalogue.csv").write_text("\n".join(rows) + "\n"); print(len(rows) - 1, "entries")
    if cmd == "check": print(f"{len(everything())} drawings checked"); sys.exit(1 if problems else 0)


if __name__ == "__main__": main()
