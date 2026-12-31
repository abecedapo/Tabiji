#!/usr/bin/env python3
"""Checks, previews and exports the drawings in art/<category>/<id>.svg.

    python3 tools/draw.py check
    python3 tools/draw.py sheet OUT.png [ids or categories, comma separated] [scale] [width]
    python3 tools/draw.py scene NAME OUT.png [width] [height]
    python3 tools/draw.py export        writes the file that the phone and the computer read
    python3 tools/draw.py catalogue

THE RULES. They are the same for a mountain and for a ring.
  1. One line. Every shape has the same ink line, 1.5 dp at any size.
  2. Flat colour. One shape has one colour. There are no shadows, highlights or gradients on objects.
  3. A deep or pale tone is a different surface, never a shadow. It needs a reason in data-why:
     inside (you look into something), marking (fur, bark, pattern), edge (a ground blade), glass, far (limb behind the body).
  4. Distance is haze. A thing further away is mixed with the colour of the sky, line included.
  5. Everything stands on a contact mark, one flat ellipse that the scene draws.

One unit is one dp at the reference size.
Root attributes: data-name, data-region, data-rarity, data-use, data-rotate, data-map ("fur:ash,mane:slate"),
data-grip ("32 55": where a hand holds it, before the turn).
The parts in art/figure are layers of one person, all in the same 128 x 128 frame. Figures.kt puts them together.
Shapes: class = material or role, with -deep or -pale for the second tones.
  data-half="32"   the path is the right half, from axis to axis; the left half is mirrored
  data-pair="32"   draw a mirrored copy as well
  data-line="8"    a rounded stroke of this width: limbs, branches, handles
  data-mark="1"    detail without its own ink, clipped to the part before it (data-free="1": not clipped)
  data-join="1"    grows together with the part before it: no line between them
  class="ink"      a pure line of ink, for a mouth or a fold
"""
import json, math, pathlib, re, subprocess, sys, tempfile
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
ART = ROOT / "art"
PACK = ROOT / "app/src/main/assets/art.json"
NS = "{http://www.w3.org/2000/svg}"
LINE = 1.5
INK = "#2B2E3B"
WHY = {"inside", "marking", "edge", "glass", "far"}
LIMITS = {"creatures": 6, "people": 8, "buildings": 8, "environment": 5}
MATERIALS = json.loads((ART / "materials.json").read_text())


def num(v): return f"{v:.2f}".rstrip("0").rstrip(".") if "." in f"{v:.2f}" else f"{v:.2f}"


def parse(d):
    """Absolute M L H V C Q Z only. Returns a list of (command, points)."""
    t, out, i, cur, cmd = re.findall(r"[A-Za-z]|-?\d*\.?\d+(?:e-?\d+)?", d), [], 0, (0.0, 0.0), None
    need = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "Q": 4, "Z": 0}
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
    segs = [s for s in segs if s[0] != "Z"]; back, m = [], flip(segs, axis)
    for i in range(len(m) - 1, 0, -1): back.append((m[i][0], list(reversed(m[i][1][:-1])) + [m[i - 1][1][-1]]))
    return segs + back + [("Z", [])]


def shape(el):
    tag, a = el.tag.replace(NS, ""), el.attrib
    if tag == "path": return parse(a["d"])
    if tag in ("circle", "ellipse"):
        x, y, k = float(a["cx"]), float(a["cy"]), 0.5523
        r, s = float(a.get("rx", a.get("r", 0))), float(a.get("ry", a.get("r", 0)))
        return [("M", [(x - r, y)]), ("C", [(x - r, y - k * s), (x - k * r, y - s), (x, y - s)]), ("C", [(x + k * r, y - s), (x + r, y - k * s), (x + r, y)]),
                ("C", [(x + r, y + k * s), (x + k * r, y + s), (x, y + s)]), ("C", [(x - k * r, y + s), (x - r, y + k * s), (x - r, y)]), ("Z", [])]
    if tag == "rect":
        x, y, w, h = (float(a[k]) for k in ("x", "y", "width", "height")); r = float(a.get("rx", 0)); c = r * 0.45
        if not r: return [("M", [(x, y)]), ("L", [(x + w, y)]), ("L", [(x + w, y + h)]), ("L", [(x, y + h)]), ("Z", [])]
        return [("M", [(x + r, y)]), ("L", [(x + w - r, y)]), ("C", [(x + w - c, y), (x + w, y + c), (x + w, y + r)]), ("L", [(x + w, y + h - r)]), ("C", [(x + w, y + h - c), (x + w - c, y + h), (x + w - r, y + h)]),
                ("L", [(x + r, y + h)]), ("C", [(x + c, y + h), (x, y + h - c), (x, y + h - r)]), ("L", [(x, y + r)]), ("C", [(x, y + c), (x + c, y), (x + r, y)]), ("Z", [])]
    raise SystemExit(f"<{tag}> is not supported")


def find(ident):
    hits = list(ART.glob(f"*/{ident}.svg"))
    if len(hits) != 1: raise SystemExit(f"{ident}: found {len(hits)} files")
    return hits[0]


CACHE = {}


def load(path):
    if path in CACHE: return CACHE[path]
    svg = ET.parse(path).getroot(); a = svg.attrib
    w, h = (float(v) for v in a["viewBox"].split()[2:])
    asset = {"id": path.stem, "category": path.parent.name, "w": w, "h": h, "rotate": float(a.get("data-rotate", 0)), "name": a.get("data-name", path.stem),
             "region": a.get("data-region", "any"), "rarity": a.get("data-rarity", "common"), "use": a.get("data-use", ""), "file": str(path.relative_to(ROOT)),
             "foot": float(a.get("data-foot", h - 4)), "grip": [float(v) for v in a["data-grip"].split()] if "data-grip" in a else None, "map": dict(p.split(":") for p in a.get("data-map", "").split(",") if p), "groups": [], "problems": []}
    groups = asset["groups"]
    for el in svg.iter():
        if el.tag in (NS + "svg", NS + "g"): continue
        e = el.attrib
        if {"fill", "style", "stroke", "transform"} & e.keys(): asset["problems"].append("colours and transforms do not belong in a drawing")
        slot = e["class"]; tone = slot.partition("-")[2]
        if tone and tone not in ("deep", "pale"): asset["problems"].append(f"{slot}: unknown tone")
        if tone and e.get("data-why") not in WHY: asset["problems"].append(f"{slot} has no data-why. A second tone is not a shadow.")
        segs = shape(el)
        if "data-half" in e: segs = half(segs, float(e["data-half"]))
        for s in [segs] + ([flip(segs, float(e["data-pair"]))] if "data-pair" in e else []):
            item = {"c": slot, "d": text(s)}
            if "data-line" in e: item["w"] = float(e["data-line"])
            if slot == "ink" and "data-line" not in e and e.get("data-fill") != "1": item["w"] = 0
            # Eyes and mouths lie on a face that is another drawing, so they stand alone and have no outline.
            if e.get("data-bare") == "1": item["bare"] = True; groups.append([item])
            elif e.get("data-mark") == "1" or slot == "ink":
                if e.get("data-free") == "1": item["free"] = True
                groups[-1][-1].setdefault("m", []).append(item)
            elif e.get("data-join") == "1": groups[-1].append(item)
            else: groups.append([item])
    CACHE[path] = asset
    return asset


def items(asset):
    for g in asset["groups"]:
        for p in g:
            yield p
            yield from p.get("m", [])


def bounds(asset):
    a = math.radians(asset["rotate"]); cx, cy = asset["w"] / 2, asset["h"] / 2; xs, ys = [], []
    for g in asset["groups"]:
        for p in g:
            r, cur = LINE + p.get("w", 0) / 2, None
            for c, q in parse(p["d"]):
                if not q: continue
                pts = [cur] + q if c in "CQ" else q; n = len(pts) - 1
                for t in ([k / 12 for k in range(13)] if c in "CQ" else [0]):
                    x, y = [sum(math.comb(n, i) * (1 - t) ** (n - i) * t ** i * z[k] for i, z in enumerate(pts)) for k in (0, 1)] if c in "CQ" else q[0]
                    X, Y = cx + (x - cx) * math.cos(a) - (y - cy) * math.sin(a), cy + (x - cx) * math.sin(a) + (y - cy) * math.cos(a)
                    xs += [X - r, X + r]; ys += [Y - r, Y + r]
                cur = q[-1]
    return min(xs), min(ys), max(xs), max(ys)


def fit(asset):
    """Move and scale that keep a drawing inside its frame."""
    if "fit" not in asset:
        l, t, r, b = bounds(asset); w, h = asset["w"], asset["h"]
        k = min(1.0, w / (r - l), h / (b - t)); l, t, r, b = (v * k for v in (l, t, r, b))
        asset["fit"] = (max(0, -l) + min(0, w - max(r, r - l if l < 0 else r)), max(0, -t) + min(0, h - max(b, b - t if t < 0 else b)), k)
    return asset["fit"]


def rgb(c): return [int(c[i:i + 2], 16) for i in (1, 3, 5)]
def mix(c, other, f): return c if not f else "#" + "".join(f"{round(a + (b - a) * f):02X}" for a, b in zip(rgb(c), rgb(other)))


def colour(slot, mapping):
    if slot == "ink": return INK
    name, _, tone = slot.partition("-"); name = mapping.get(name, name)
    if name not in MATERIALS: raise SystemExit(f"no material called {name}")
    return MATERIALS[name][{"": 0, "deep": 1, "pale": 2}[tone]]


def variants(): return json.loads((ART / "variants.json").read_text())


def svg(asset, mapping=None, prefix="", size=1.0, haze=None, fog=0.0, flat=None):
    """[size] is how many dp one unit takes on the screen. The line does not change with it."""
    m = {**asset["map"], **(mapping or {})}; dx, dy, k = fit(asset); line = LINE / (size * k)
    paint = (lambda s: flat) if flat else (lambda s: mix(colour(s, m), haze or "#FFFFFF", fog)); ink = flat or mix(INK, haze or "#FFFFFF", fog)
    out, defs, n = [], [], 0
    stroke = lambda c, w: f'stroke="{c}" stroke-width="{num(w)}" stroke-linejoin="round" stroke-linecap="round"'
    for g in asset["groups"]:
        for p in g:
            if not p.get("bare"): out.append(f'<path d="{p["d"]}" fill="{"none" if "w" in p else ink}" {stroke(ink, 2 * line + p.get("w", 0))}/>')
        for p in g: out.append(f'<path d="{p["d"]}" fill="none" {stroke(paint(p["c"]), p["w"] or line)}/>' if "w" in p else f'<path d="{p["d"]}" fill="{paint(p["c"])}"/>')
        for p in g:
            if "m" not in p or flat: continue
            clip = ""
            if "w" not in p: n += 1; defs.append(f'<clipPath id="{prefix}k{n}"><path d="{p["d"]}"/></clipPath>'); clip = f' clip-path="url(#{prefix}k{n})"'
            for q in p["m"]:
                body = f'<path d="{q["d"]}" fill="none" {stroke(paint(q["c"]), q["w"] or line)}/>' if "w" in q else f'<path d="{q["d"]}" fill="{paint(q["c"])}"/>'
                out.append(body if q.get("free") or not clip else f"<g{clip}>{body}</g>")
    turn = f' transform="translate({num(dx)} {num(dy)}) scale({k:.4f}) rotate({num(asset["rotate"])} {num(asset["w"] / 2)} {num(asset["h"] / 2)})"'
    return "<defs>" + "".join(defs) + f"</defs><g{turn}>" + "".join(out) + "</g>"


def everything(): return [load(p) for p in sorted(ART.glob("*/*.svg"))]


def place(asset, x, y, k=1.0, mapping=None, prefix="", mirror=False, dp=1.0, **kw):
    """[dp] is how many dp one unit of the surrounding picture takes on the screen."""
    t = f"translate({num(x + (asset['w'] * k if mirror else 0))} {num(y)}) scale({num(-k if mirror else k)} {num(k)})"
    return f'<g transform="{t}">{svg(asset, mapping, prefix, size=k * dp, **kw)}</g>'


# ---- Places

def scenes(): return json.loads((ART / "scenes.json").read_text())


def scene(name, w, h, cast=(), top=0, night=0.0):
    """A place, cropped to w x h dp around its centre, without the upper [top] units. Must stay in step with Art.kt."""
    s = scenes()[name]; k = h / (s["h"] - top); sky = s["sky"]; V = variants(); n = 0
    x0 = s.get("centre", s["w"] / 2) - w / k / 2; x0 = max(0, min(x0, s["w"] - w / k)); line = LINE / k
    body = [f'<rect x="0" y="0" width="{s["w"]}" height="{s["h"]}" fill="{sky}"/>']
    for it in s["layers"] + [dict(c, actor=True) for c in cast]:
        fog = it.get("fog", 0)
        if "d" in it:
            fill, ink = mix(MATERIALS[it["c"]][it.get("tone", 0)], sky, fog), mix(INK, sky, max(fog, it.get("soft", 0)))
            edge = f' stroke="{ink}" stroke-width="{num(line)}" stroke-linejoin="round"' if it.get("line", True) else ""
            body.append(f'<path d="{it["d"]}" fill="{fill}"{edge}/>')
        else:
            a = load(find(it["id"])); n += 1; q = it.get("k", 1.0); foot = it["y"]
            if it.get("contact"): body.append(contact(s["stage" if "actor" in it else "ground"], sky, it["x"] + it.get("lean", 0), foot, a["w"] * q * it["contact"], fog))
            body.append(place(a, it["x"] - a["w"] * q / 2, foot - a["foot"] * q, q, V.get(a["id"], {}).get(it.get("v"), {}), f"{name}{n}", it.get("flip", False), dp=k, haze=sky, fog=fog))
    over = f'<rect width="{s["w"]}" height="{s["h"]}" fill="#1B1E29" opacity="{night}"/>' if night else ""
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{num(x0)} {top} {num(w / k)} {s["h"] - top}" preserveAspectRatio="none">{"".join(body)}{over}</svg>'


def contact(surface, sky, x, y, w, fog=0.0):
    return f'<ellipse cx="{num(x)}" cy="{num(y)}" rx="{num(w / 2)}" ry="{num(w / 16 + 2)}" fill="{mix(MATERIALS[surface][1], sky, fog)}"/>'


# The same places as in FightScreen.kt, for previews.
FIGHT = [dict(id="hero.ranger", x=330, y=392, k=1.5, contact=.5, lean=-16), dict(id="hero.swordbearer", x=462, y=410, k=1.5, contact=.5, lean=-16), dict(id="boar.stone", x=850, y=408, k=1.65, contact=.86)]

# ---- Commands

def render(source, target, zoom=1.0):
    with tempfile.NamedTemporaryFile("w", suffix=".svg") as f: f.write(source); f.flush(); subprocess.run(["rsvg-convert", "-z", str(zoom), "-o", target, f.name], check=True)


def sheet(target, only, scale, width, dark=True):
    x = y = pad = 14; row = 0; cells = []; V = variants()
    for a in everything():
        for v, m in [("", {})] + (list(V.get(a["id"], {}).items()) if "+" in only else []):
            if only - {"+"} and a["id"] not in only and a["category"] not in only: continue
            if x + a["w"] + pad > width: x, y, row = pad, y + row + pad, 0
            cells.append((a, m, x, y)); x += a["w"] + pad; row = max(row, a["h"])
    h = y + row + pad; fields = ("#D5DBD3", "#3A4048") if dark else ("#D5DBD3",)
    body = "".join(f'<rect y="{t * h}" width="{width}" height="{h}" fill="{bg}"/>' + "".join(place(a, x, y + t * h, 1, m, f"t{t}n{i}") for i, (a, m, x, y) in enumerate(cells)) for t, bg in enumerate(fields))
    render(f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{h * len(fields)}">{body}</svg>', target, scale)


def check():
    out, seen = [], set()
    for a in everything():
        out += [f"{a['id']}: {p}" for p in a["problems"]]
        if a["id"] in seen: out.append(f"{a['id']} exists twice")
        seen.add(a["id"])
        for v, m in {"": {}, **variants().get(a["id"], {})}.items(): [colour(l["c"], {**a["map"], **m}) for l in items(a)]
        mats = {a["map"].get(l["c"].split("-")[0], l["c"].split("-")[0]) for l in items(a)} - {"ink"}; limit = LIMITS.get(a["category"], 5)
        if len(mats) > limit: out.append(f"{a['id']}: {len(mats)} materials, at most {limit}")
        if any(0 < l.get("w", 9) < 1.5 for l in items(a)): out.append(f"{a['id']}: a line thinner than 1.5")
    for i in variants():
        if i not in seen: out.append(f"variants.json names {i}, which does not exist")
    for n, s in scenes().items() if (ART / "scenes.json").exists() else []:
        for it in s["layers"]:
            if "id" in it and it["id"] not in seen: out.append(f"{n}: no drawing called {it['id']}")
    return out


def export():
    names = list(MATERIALS)
    pack = {"line": LINE, "ink": INK, "materials": MATERIALS, "variants": variants(), "scenes": scenes(), "drawings": [
        {"id": a["id"], "name": a["name"], "kind": a["category"], "w": a["w"], "h": a["h"], "foot": a["foot"], "turn": a["rotate"], "fit": [round(v, 4) for v in fit(a)], "map": a["map"], **({"grip": a["grip"]} if a["grip"] else {}), "groups": a["groups"]} for a in everything()]}
    PACK.write_text(json.dumps(pack, separators=(",", ":"), ensure_ascii=False) + "\n"); print(f"{len(pack['drawings'])} drawings, {PACK.stat().st_size // 1024} KB")


def main():
    a = sys.argv; cmd = a[1] if len(a) > 1 else "check"
    if cmd == "sheet": sheet(a[2], set(filter(None, a[3].split(","))) if len(a) > 3 else set(), float(a[4]) if len(a) > 4 else 2, int(a[5]) if len(a) > 5 else 560, len(a) <= 6)
    if cmd == "scene": render(scene(a[2], int(a[4]) if len(a) > 4 else 390, int(a[5]) if len(a) > 5 else 236, FIGHT if len(a) > 6 else (), 60 if len(a) > 6 else 0), a[3], 2)
    if cmd == "export": export()
    if cmd == "catalogue":
        rows = ["id,name,category,rarity,region,variant,base,file,use"]
        for d in everything():
            if d["category"] == "figure": continue
            rows.append(",".join([d["id"], d["name"], d["category"], d["rarity"], d["region"], "", "", d["file"], d["use"]]))
            rows += [",".join([f"{d['id']}@{v}", f"{d['name']} ({v})", d["category"], d["rarity"], d["region"], v, d["id"], d["file"], d["use"]]) for v in variants().get(d["id"], {})]
        (ART / "catalogue.csv").write_text("\n".join(rows) + "\n"); print(len(rows) - 1, "entries")
    problems = check()
    if problems: print("\n".join(problems[:40]))
    if cmd == "check": print(f"{len(everything())} drawings checked, {len(problems)} problems"); sys.exit(1 if problems else 0)


if __name__ == "__main__": main()
