#!/usr/bin/env python3
"""Builds places from background planes and the shared drawings: tools/scenes.py OUT_FOLDER
A place never has its own finished picture. It is a list of planes and pieces, so new places need no new art."""
import pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import draw

W, H = 1280, 560
V = draw.variants()


def plane(d, fill): return f'<path d="{d}" fill="{fill}"/>'


SCENES = {
    # sky, far planes, ground, then pieces: id, centre x, foot y, scale, variant, flip
    "greenwood": dict(sky="#C3D2C4", planes=[
        ("M0 250C120 190 220 210 330 180C470 140 560 200 700 170C860 130 980 200 1100 170C1180 150 1240 170 1280 160V560H0Z", "#A3B8A0"),
        ("M0 330C160 280 300 310 460 290C640 270 800 320 960 290C1100 270 1200 300 1280 290V560H0Z", "#7F9A7B"),
        ("M0 420C200 392 420 402 640 408C860 414 1080 392 1280 412V560H0Z", "#5F7A56"),
        ("M420 560C520 490 600 450 640 408H700C720 460 800 510 920 560Z", "#8A7F5E")],
        pieces=[("tree.oak", 70, 420, 1.9, None, 0), ("tree.pine", 210, 402, 1.5, None, 0), ("tree.oak", 330, 392, 1.25, None, 1), ("tree.pine", 455, 372, .9, None, 0),
                ("tree.pine", 830, 374, .95, None, 1), ("tree.oak", 950, 396, 1.35, None, 0), ("tree.pine", 1085, 408, 1.6, None, 0), ("tree.oak", 1215, 432, 2.0, None, 1), ("signpost", 905, 428, .75, None, 0)]),
    "ironhold": dict(sky="#C9CFD2", planes=[
        ("M0 300L120 180L210 250L360 90L500 240L600 170L720 270L880 60L1040 230L1130 160L1280 280V560H0Z", "#A6B0B6"),
        ("M360 90L400 132L372 128L350 146L322 132ZM880 60L930 112L896 106L868 126L836 110Z", "#E6EAE8"),
        ("M0 380L160 300L300 360L470 280L640 360L800 300L980 370L1140 300L1280 360V560H0Z", "#7F8A91"),
        ("M0 430C260 402 520 412 760 408C980 404 1140 412 1280 402V560H0Z", "#6B6F68")],
        pieces=[("keep.stone", 930, 416, 1.75, None, 0), ("tree.pine", 90, 420, 1.35, None, 0), ("tree.pine", 200, 412, 1.0, None, 0), ("inn.timber", 420, 422, 1.0, "mountain", 0), ("tree.pine", 1190, 420, 1.3, None, 1), ("barrel", 565, 430, .8, None, 0), ("campfire", 660, 440, .8, None, 0)]),
    "sakura": dict(sky="#D9D6DC", planes=[
        ("M0 320C120 250 240 270 340 230C480 170 600 100 660 80C720 100 840 180 960 230C1080 270 1200 260 1280 300V560H0Z", "#B3B9CB"),
        ("M660 80C696 92 730 116 762 136L728 134L700 154L664 132L630 156L596 134L562 140C598 116 630 90 660 80Z", "#F1F2F2"),
        ("M0 370C220 330 420 350 640 340C880 330 1060 360 1280 340V560H0Z", "#93A48D"),
        ("M0 430C260 406 480 414 640 412C860 410 1060 418 1280 408V560H0Z", "#7C9070"),
        ("M540 560L610 412H670L740 560Z", "#C9C3B4")],
        pieces=[("tree.cherry", 110, 430, 2.0, None, 0), ("tree.cherry", 330, 408, 1.3, None, 1), ("shrine.gate", 640, 424, 1.9, None, 0), ("lantern.stone", 470, 436, 1.05, None, 0), ("lantern.stone", 812, 436, 1.05, None, 0), ("tree.cherry", 960, 408, 1.35, None, 0), ("tree.cherry", 1170, 436, 2.05, None, 1)]),
    "riverside": dict(sky="#CFDCDD", planes=[
        ("M0 290C200 230 380 270 560 240C760 210 960 270 1280 230V560H0Z", "#B3C4B2"),
        ("M0 350C240 310 480 340 700 322C920 306 1100 336 1280 316V560H0Z", "#9AAF7C"),
        ("M0 430C300 404 560 418 760 412C980 406 1140 416 1280 408V560H0Z", "#84996A"),
        ("M0 500C260 470 520 486 760 474C980 464 1140 478 1280 466V560H0Z", "#8DB2C1")],
        pieces=[("windmill", 250, 400, 1.35, None, 0), ("inn.timber", 640, 432, 1.55, None, 0), ("tree.oak", 60, 424, 1.5, None, 0), ("well", 850, 440, 1.0, None, 0), ("inn.timber", 1050, 420, 1.1, "farm", 1), ("tree.oak", 1220, 430, 1.7, None, 1), ("barrel", 470, 440, .8, None, 0), ("barrel", 505, 444, .8, None, 0)]),
}


def scene(name):
    s = SCENES[name]
    body = f'<rect width="{W}" height="{H}" fill="{s["sky"]}"/>' + "".join(plane(d, c) for d, c in s["planes"])
    for i, (ident, cx, foot, k, var, flip) in enumerate(s["pieces"]):
        a = draw.load(draw.find(ident)); m = V.get(ident, {}).get(var, {}) if var else {}
        base = a["h"] - {"tree.oak": 6, "tree.pine": 6, "tree.cherry": 6}.get(ident, 6)
        # The line keeps one weight whatever the size of the piece.
        body += draw.place(a, cx - a["w"] * k / 2, foot - base * k, k, m, f"{name}{i}", bool(flip), outer=draw.OUTER / k * 1.1, inner=draw.INNER / k * 1.1)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">{body}</svg>'


if __name__ == "__main__":
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    for n in SCENES: (out / f"scene-{n}.svg").write_text(scene(n))
    for a in draw.everything():
        for v, m in {"": {}, **V.get(a["id"], {})}.items():
            pad = 3
            name = a["id"].replace(".", "-") + (f"--{v}" if v else "")
            (out / f"{name}.svg").write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{-pad} {-pad} {a["w"] + 2 * pad} {a["h"] + 2 * pad}" width="{a["w"] + 2 * pad}" height="{a["h"] + 2 * pad}">{draw.svg(a, m, "p")}</svg>')
    print(len(list(out.glob("*.svg"))), "files")
