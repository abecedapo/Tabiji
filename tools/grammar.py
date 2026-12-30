#!/usr/bin/env python3
"""Writes the five chapters after "It is, it is not" to core/learn/src/main/resources/learn/grammar.json.

The order of the topics follows Tae Kim's guide. All texts, examples and exercises are written for this game.
Endings are not typed by hand but built by the rules below, and nothing is asked that no lesson has taught.
Run it again after a change: tools/grammar.py
"""
import itertools
import json
import pathlib
import random

import being

OUT = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn/grammar.json"
dice = random.Random(414)

# ---- Words. Names of things carry their article, verbs their English forms, adjectives stand alone.
THINGS = {k: v for k, v in being.WORDS.items()} | {
    "これ": "this", "わたし": "I", "かぎ": "a key", "ひかり": "a light", "いえ": "a house", "なまえ": "a name",
    "つき": "the moon", "ほし": "a star", "はな": "a flower", "くも": "a cloud",
    "だれ": "who", "なに": "what", "どれ": "which one", "せんせい": "a teacher", "いしゃ": "a doctor",
    "つち": "earth", "かね": "metal", "め": "an eye", "て": "a hand", "くち": "a mouth", "うえ": "the top", "した": "the bottom", "なか": "the inside",
    "しごと": "work", "パン": "bread", "にく": "meat", "ほん": "a book", "まち": "a town", "もり": "a forest", "うみ": "the sea", "どこ": "where",
    "ナイフ": "a knife", "ふね": "a boat", "ドア": "a door", "ひだり": "left", "みぎ": "right", "そと": "the outside", "ひがし": "east", "にし": "west", "みなみ": "south", "きた": "north",
    "いろ": "a colour", "となり": "the place next to something", "たまご": "an egg", "やさい": "vegetables", "とし": "a year", "みち": "a road",
}
QUIET = {"しずか": "quiet", "きれい": "beautiful", "げんき": "lively", "だいじ": "important", "へん": "strange", "すき": "liked"}
LIKE = {"おおきい": "big", "ちいさい": "small", "たかい": "high", "ふるい": "old", "あたらしい": "new", "つめたい": "cold", "あかい": "red", "あおい": "blue", "しろい": "white", "くろい": "black", "おいしい": "tasty", "いい": "good", "はやい": "fast"}
# base, third person, past, and whether る simply falls off
VERBS = {
    "たべる": ("eat", "eats", "ate", 1), "みる": ("see", "sees", "saw", 1), "ねる": ("sleep", "sleeps", "slept", 1), "おきる": ("get up", "gets up", "got up", 1),
    "のむ": ("drink", "drinks", "drank", 0), "よむ": ("read", "reads", "read", 0), "かく": ("write", "writes", "wrote", 0), "まつ": ("wait", "waits", "waited", 0),
    "いく": ("go", "goes", "went", 0), "かえる": ("go home", "goes home", "went home", 0), "はしる": ("run", "runs", "ran", 0), "かう": ("buy", "buys", "bought", 0),
    "する": ("do", "does", "did", 2), "くる": ("come", "comes", "came", 2), "あそぶ": ("play", "plays", "played", 0), "およぐ": ("swim", "swims", "swam", 0), "はなす": ("talk", "talks", "talked", 0),
    "おわる": ("end", "ends", "ended", 0), "でる": ("go out", "goes out", "went out", 1), "たつ": ("stand up", "stands up", "stood up", 0), "やすむ": ("rest", "rests", "rested", 0),
    "いる": ("be somewhere", "is there", "was there", 1), "ある": ("be somewhere", "is there", "was there", 0), "つくる": ("make", "makes", "made", 0), "きる": ("cut", "cuts", "cut", 0),
    "あける": ("open", "opens", "opened", 1), "あく": ("open", "opens", "opened", 0), "つける": ("light", "lights", "lit", 1), "つく": ("catch fire", "catches fire", "caught fire", 0),
    "けす": ("put out", "puts out", "put out", 0), "きえる": ("go out", "goes out", "went out", 1), "おとす": ("drop", "drops", "dropped", 0), "おちる": ("fall", "falls", "fell", 1),
    "はいる": ("go in", "goes in", "went in", 0), "あるく": ("walk", "walks", "walked", 0),
}
OTHER = {"とても": "very", "ぜんぜん": "not at all", "たくさん": "a lot", "いつも": "always", "はやく": "quickly", "しずかに": "quietly"}
MEANING = THINGS | {**QUIET, **LIKE, **OTHER} | {
    v: "to " + e[0] for v, e in VERBS.items()} | {
    "いる": "to be somewhere, for the living", "ある": "to be somewhere, for things", "あける": "to open something", "あく": "to open by itself", "つける": "to light something", "つく": "to catch fire",
    "けす": "to put something out", "きえる": "to go out, like a fire", "すき": "liked, one's favourite", "する": "to do", "でる": "to go outside", "きる": "to cut", "かね": "metal, money", "げんき": "lively, well", "たかい": "high, tall"}

A, I, U, O = "かがさただなばまらわ", "きぎしちぢにびみりい", "くぐすつづぬぶむるう", "こごそとどのぼもろお"
FORMS = {}  # every form that was built, with the word it comes from


def formed(form, word):
    FORMS[form] = word
    return form


def no(v):
    """Dictionary form to ない."""
    if v == "ある": return formed("ない", v)
    if v == "する": return formed("しない", v)
    if v == "くる": return formed("こない", v)
    if VERBS[v][3] == 1: return formed(v[:-1] + "ない", v)
    return formed(v[:-1] + A[U.index(v[-1])] + "ない", v)


def did(v):
    if v == "する": return formed("した", v)
    if v == "くる": return formed("きた", v)
    if VERBS[v][3] == 1: return formed(v[:-1] + "た", v)
    if v == "いく": return formed("いった", v)
    return formed(v[:-1] + {"す": "した", "く": "いた", "ぐ": "いだ", "む": "んだ", "ぶ": "んだ", "ぬ": "んだ", "う": "った", "つ": "った", "る": "った"}[v[-1]], v)


def didnt(v): return formed(no(v)[:-1] + "かった", v)
def is_(v): return formed(v, v)


def why_no(v):
    if v in ("する", "くる", "ある"): return f"{v} goes its own way: {no(v)}."
    if VERBS[v][3] == 1: return f"{v} is one of those where る falls off: {no(v)}."
    if v[-1] == "う": return f"う at the end becomes わ, never あ: {no(v)}."
    return f"The last sound moves from {v[-1]} to {A[U.index(v[-1])]}, then comes ない: {no(v)}."


def why_did(v):
    if v in ("する", "くる", "いく"): return f"{v} goes its own way: {did(v)}."
    if VERBS[v][3] == 1: return f"る falls off, and た takes its place: {did(v)}."
    return f"{v[-1]} at the end turns into {did(v)[len(v) - 1:]}: {did(v)}."


# い words
def not_i(a): return formed(("よ" if a == "いい" else a[:-1]) + "くない", a)
def was_i(a): return formed(("よ" if a == "いい" else a[:-1]) + "かった", a)
def wasnt_i(a): return formed(("よ" if a == "いい" else a[:-1]) + "くなかった", a)


def the(w):
    e = MEANING[w]
    return "I" if w == "わたし" else e if e.startswith("the ") or w == "これ" else "the " + e.removeprefix("a ").removeprefix("an ")


def an(word): return ("an " if word[0] in "aeiou" else "a ") + word
def cap(s): return s[0].upper() + s[1:]


# ---- Exercises
READ = {"は": "わ", "を": "お", "へ": "え"}


def show(jp): return jp.replace("+", "")
def said(jp):
    """How it is read: the three little words that are not said as they are written."""
    return " ".join("+".join([p[0]] + [READ.get(x, x) for x in p[1:]]).replace("+", "") for p in (t.split("+") for t in jp.split(" ")))


def ex(ask, shown, right, wrong, kana, tell, meaning=None, tiles=None, also=None):
    wrong = [w for w in dict.fromkeys(wrong) if w != right][:3]
    assert len(wrong) >= 2, (shown, right, wrong)
    assert len(tell) <= 120, (len(tell), tell)
    e = {"ask": ask, "show": shown, "right": right, "wrong": wrong, "kana": kana, "tell": tell}
    if meaning: e["meaning"] = meaning
    if tiles: e["tiles"] = tiles
    if also: e["also"] = also
    return e


FREE = {"もう", "まだ", "きょう", "きのう", "あした", "いま"}
"""Words for a time may stand anywhere before the verb."""
AHEAD = {"この", "その", "あの", "どの", "とても", "はやく", "いっしょに"}
"""They belong to what follows them."""
BEHIND = ("はず", "よう", "べき", "ばかり", "まま", "ほう", "つもり")
"""They belong to what stands before them."""


def orders(jp):
    """Other orders that are just as right: whatever carries its own little word may change places in front of the verb."""
    blocks, open_ = [], False
    for t in jp.split(" "):
        head = t.split("+")[0]
        if blocks and (open_ or head in BEHIND): blocks[-1] += " " + t
        else: blocks.append(t)
        # A word that describes a thing, or ends in の, な or an い, waits for what comes next.
        open_ = t in AHEAD or t.endswith(("+の", "+な")) or ("+" not in t and t in LIKE) or (head in ("ほう", "はず") and t.endswith("+が")) or head == "まま" or t.endswith("ざる+を")
    if len(blocks) < 3: return []
    for b in blocks[:-1]:
        last = b.split(" ")[-1]
        name, *little = last.split("+")
        # Behind a verb から is a reason and と a condition, and those stay where they are.
        if last not in FREE and (not little or little[-1] not in LOOSE or little[-1] in ("から", "と") and (name in FORMS or len(little) > 1 and little[-1] == "と")): return []
    return [show(" ".join(p) + " " + blocks[-1]) for p in itertools.permutations(blocks[:-1]) if list(p) != blocks[:-1]]


LOOSE = {"は", "も", "が", "を", "に", "で", "へ", "から", "より", "と"}


def tenses(jp):
    """The same sentence with its verb in two other forms."""
    *front, last = jp.split(" ")
    v = FORMS[last]
    return [" ".join(front + [f]) for f in dice.sample([f for f in (v, no(v), did(v), didnt(v)) if f != last], 2)]


def sentences(rows, why, gap=None, spoil=None, kinds=("MEANING", "WORD", "GAP", "BUILD")):
    """Exercises from sentences. A row is (japanese, english, wrong english...). + ties a little word to the one before it.

    [gap] are the little words to choose from, [spoil] makes wrong Japanese sentences out of a right one.
    """
    out = []
    for i, r in enumerate(rows):
        us, near = r[1], list(r[2:])
        mark = "？" if r[0].endswith("？") else "" if r[0].startswith("-") else "。"
        jp = r[0].removeprefix("-").removesuffix("？")
        full, kana = show(jp) + mark, said(jp) + mark
        tell = f"{show(jp)} means: {us} {why(jp) if callable(why) else why}"
        if len(tell) > 120: tell = f"{show(jp)} means: {us}"
        others = [x[1] for x in rows if x[0] != r[0]]
        bad = [show(b) + mark for b in (spoil(jp) if spoil else [])] + [show(x[0].removeprefix("-").removesuffix("？")) + mark for x in dice.sample([x for x in rows if x is not r], min(3, len(rows) - 1))]
        todo = [kinds[i % len(kinds)], kinds[(i + 1) % len(kinds)]]
        for k in todo:
            if k == "MEANING": out.append(ex("MEANING", full, us, near + dice.sample(others, min(3, len(others))), kana, tell))
            elif k == "WORD": out.append(ex("WORD", us, full, bad, kana, tell))
            elif k == "GAP" and gap:
                at = next(((t, p) for t in jp.split(" ") for p in t.split("+")[1:] if p in gap), None)
                if at is None: continue
                t, p = at
                hole = full.replace(show(t), show(t.replace("+" + p, "＿＿", 1)), 1)
                out.append(ex("GAP", hole, p, [g for g in gap if g != p and (p, g) not in SAME], kana, tell, us))
            elif k == "BUILD":
                tiles = [show(t) for t in jp.split(" ")]
                if len(tiles) < 2: continue
                extra = []
                for t in jp.split(" "):
                    a, *p = t.split("+")
                    if p and p[-1] in (gap or []): extra += [show(a + "+" + g) for g in gap if g != p[-1] and (p[-1], g) not in SAME][:1]
                extra += [show(t) for x in dice.sample(rows, min(3, len(rows))) for t in x[0].removeprefix("-").removesuffix("？").split(" ")]
                extra = [e for e in dict.fromkeys(extra) if e not in tiles][:3]
                if len(extra) < 2: continue
                out.append(ex("BUILD", us, show(jp), extra, said(jp), tell, tiles=tiles, also=orders(jp)))
    return out


# Both would be right in some of the sentences, so they are never offered against each other.
SAME = {("に", "へ"), ("へ", "に")}


def forms(words, make, us, wrong, why):
    """Exercises for one ending: from the word to its meaning, and back."""
    out = []
    for i, w in enumerate(words):
        right, tell = make(w), why(w)
        others = [x for x in words if x != w]
        out.append(ex("WORD", cap(us(w)), right, wrong(w) + [make(o) for o in dice.sample(others, min(2, len(others)))], right, tell, w))
        if i % 2 == 0: out.append(ex("MEANING", right, cap(us(w)), [cap(x) for x in near(w, us(w))] + [cap(us(o)) for o in dice.sample(others, min(2, len(others)))], right, tell))
    return out


def near(w, right):
    if w in VERBS: b, s, p, _ = VERBS[w]; all_ = [s, f"does not {b}", p, f"did not {b}"]
    else: e = (LIKE | QUIET)[w]; all_ = [f"it is {e}", f"it is not {e}", f"it was {e}", f"it was not {e}"]
    return dice.sample([x for x in all_ if x != right], 2)


def kanji(rows):
    """(sign, whole word, reading, meaning, how to remember it)"""
    out = []
    for i, (k, word, kana, en, hint) in enumerate(rows):
        rest = rows[:i] + rows[i + 1:]
        a, b, c = dice.sample(rest, 3)
        tell = f"{word} is {kana}, {en}."
        out.append(card(k, k, kana, f"{word}: {en}. {hint}", [
            ex("SOUND", word, kana, [a[2], b[2], c[2]], kana, tell), ex("SIGN", kana, word, [a[1], b[1], c[1]], kana, tell, cap(en)),
            ex("MEANING", word, cap(en), [cap(x[3]) for x in (a, b, c)], kana, tell), ex("WORD", cap(en), word, [a[1], c[1], b[1]], kana, tell)]))
    return out


CARDS = []


def card(id, face, sound, hint, tasks):
    assert len(tasks) >= 4, (id, len(tasks))
    CARDS.append({"id": id, "face": face, "sound": sound, "hint": hint, "tasks": tasks})
    return id


def row(text, cards, words=()): return {"text": text, "cards": cards, "words": list(words)}


TAUGHT = [w for ws in being.NOUNS.values() for w, _ in ws] + ["きのう", "きょう", "いま", "うん", "ううん", "ひと", "き", "やま", "かわ", "ひ", "いし", "みず", "さかな"]
ENDINGS = ["だ", "じゃない", "だった", "じゃなかった"]
LITTLE = set()


def lesson(id, title, scene, rows, little=()):
    """Checks that every piece of every exercise was taught by now."""
    words = list(dict.fromkeys(w for r in rows for w in r["words"]))
    LITTLE.update(little)
    for r in rows:
        TAUGHT.extend(r["words"])
        known = set(TAUGHT)
        for c in [c for c in CARDS if c["id"] in r["cards"] and c["id"] not in ALL_SIGNS]:
            for t in c["tasks"]:
                for text in [t["right"], t["kana"], t["show"]] if t["ask"] != "MEANING" else [t["show"]]:
                    for piece in text.replace("。", "").replace("？", "").replace("＿＿", "").replace("、", " ").split(" "):
                        if piece and "\u3040" < piece[0] < "\u30ff" and not reads(piece, known): UNKNOWN.append((id, c["id"], piece, text))
    return {"id": id, "title": title, "scene": scene, "rows": rows, "words": words}


def reads(piece, known):
    if piece in known or piece in LITTLE or FORMS.get(piece) in known: return True
    for tail in sorted(LITTLE | set(ENDINGS) | set(READ.values()), key=len, reverse=True):
        if piece.endswith(tail) and len(piece) > len(tail) and reads(piece[:-len(tail)], known): return True
    return False


UNKNOWN = []
ALL_SIGNS = "土金目手口上下中大小高古赤青白黒見食行来出立休書左右入外東西南北友何今本話年音道"


def chapter(id, title, about, lessons): return {"id": id, "title": title, "about": about, "kind": "SENTENCES", "lessons": lessons}


def particles():
    gap = ["は", "も", "が"]
    def swap(jp): return [jp.replace("+" + p, "+" + g, 1) for p in gap if "+" + p in jp for g in gap if g != p]
    card("g:は", "は", "wa", "は puts a thing on the table: now we talk about this. It is written は, but as a little word it is said wa.", sentences([
        ("これ+は かぎ+だ", "This is a key.", "This is not a key.", "I am a key."),
        ("これ+は さかな+じゃない", "This is not a fish.", "This is a fish.", "This was not a fish."),
        ("わたし+は だいく+だ", "I am a carpenter.", "This is a carpenter.", "I was a carpenter."),
        ("わたし+は こども+じゃない", "I am not a child.", "I am a child.", "I was not a child."),
        ("きょう+は まつり+だ", "Today is a festival.", "Yesterday was a festival.", "Today is not a festival."),
        ("これ+は ゆめ+じゃない", "This is not a dream.", "This is a dream.", "This was a dream."),
        ("きのう+は あめ+だった", "Yesterday it was rain.", "Today it is rain.", "Yesterday it was not rain."),
        ("なまえ+は ひかり+だ", "The name is Hikari, light.", "The light is a name.", "The name was light."),
    ], "は names what the sentence is about.", ["は", "だ", "じゃない"], lambda jp: [jp.replace("+は", "", 1).replace(" ", "+は ", 0) + "+は", jp.replace("+は", "+だ", 1)], ("MEANING", "GAP", "BUILD", "WORD")))
    card("g:も", "も", "mo", "も says: this one as well. It takes the place of は and never stands beside it.", sentences([
        ("これ+も かぎ+だ", "This is a key too.", "This is a key.", "This is not a key either."),
        ("わたし+も だいく+だ", "I am a carpenter too.", "I am a carpenter.", "I am not a carpenter either."),
        ("これ+も いし+じゃない", "This is not a stone either.", "This is a stone too.", "This is not a stone."),
        ("きょう+も あめ+だ", "Today it is rain again.", "Today it is rain.", "Yesterday it was rain too."),
        ("わたし+も こども+だった", "I was a child too.", "I was a child.", "I am a child too."),
        ("ほし+も ひかり+だ", "A star is a light too.", "A star is a light.", "A star is not a light either."),
        ("くも+も みず+だ", "A cloud is water too.", "A cloud is water.", "A cloud is not water either."),
    ], "も adds one more to what was said before.", ["も", "は", "だ"], lambda jp: [jp.replace("+も", "+は"), jp.replace("+も", "+は+も")]))
    card("g:が", "が", "ga", "が points at one out of many: this one, and no other. That is why questions with who, what and which use it, and their answers too.", sentences([
        ("だれ+が だいく？", "Who is the carpenter?", "Which one is the carpenter?", "Is the carpenter there?"),
        ("わたし+が だいく+だ", "I am the one who is a carpenter.", "I am a carpenter too.", "I am not a carpenter."),
        ("どれ+が かぎ？", "Which one is the key?", "Who has the key?", "Is this a key?"),
        ("これ+が かぎ+だ", "This one is the key.", "This is a key too.", "This is not the key."),
        ("だれ+が せんせい？", "Who is the teacher?", "What is a teacher?", "Is it a teacher?"),
        ("なに+が ほんとう？", "What is true?", "Who is true?", "Is it true?"),
        ("これ+が ほんとう+だ", "This is the thing that is true.", "This is true too.", "This is not true."),
        ("わたし+が いしゃ+だ", "I am the one who is a doctor.", "I am a doctor too.", "I was the doctor."),
    ], "が picks one out of many.", gap, swap))
    card("g:はが", "は、が", "wa, ga", "First ask yourself what is new. Behind は comes the news. In front of が stands the news.", [
        ex("GAP", "わたし＿＿ いしゃだ。", "が", ["は", "も"], "わたしが いしゃだ。", "The question asks who. The answer to who is new, so が stands behind it.", "Who is the doctor here? I am."),
        ex("GAP", "わたし＿＿ いしゃだ。", "は", ["が", "も"], "わたしわ いしゃだ。", "It is about you anyway. New is what you are, so は stands behind わたし.", "And you, what do you do? I am a doctor."),
        ex("GAP", "これ＿＿ かぎだ。", "が", ["は", "も"], "これが かぎだ。", "Which one? The one in front of が, and no other.", "Three stones. Which is the key? This one."),
        ex("GAP", "これ＿＿ かぎだ。", "は", ["が", "も"], "これわ かぎだ。", "Both of you look at it already. は takes it up, and かぎだ is the news.", "What is this? It is a key."),
        ex("GAP", "どれ＿＿ ほし？", "が", ["は", "も"], "どれが ほし？", "Words that ask, such as どれ and だれ, can never be known already. So は never follows them.", "Which one is the star?"),
        ex("GAP", "だれ＿＿ せんせい？", "が", ["は", "も"], "だれが せんせい？", "だれ asks for somebody unknown, and only が can follow it.", "Who is the teacher?"),
    ])
    k = kanji([("土", "土", "つち", "earth", "A plant that stands on the ground."), ("金", "金", "かね", "metal", "A roof, and under it two nuggets in the earth."),
               ("目", "目", "め", "an eye", "An eye, turned on its side."), ("手", "手", "て", "a hand", "A palm with fingers to both sides."),
               ("口", "口", "くち", "a mouth", "Wide open. In the mine it also marks an entrance."), ("上", "上", "うえ", "the top", "Something stands above the line."),
               ("下", "下", "した", "the bottom", "Something hangs below the line."), ("中", "中", "なか", "the inside", "A line goes through the middle of a box.")])
    return chapter("particles", "What it is about", "The three little words は, も and が, how to ask who and which, and eight signs from the walls of the old mine.", [
        lesson("p1", "Now we talk about this", "Iwa writes signs for everyone who visits his mine. He is a careful man, so he first says what a sign is about, and then what he has to say about it.", [
            row("The little word は stands behind a thing and says: this is our topic now. これはかぎだ. As for this: it is a key. One writes は and says わ. It is older than the rule, so it was allowed to stay.", ["g:は"], ["これ", "わたし", "かぎ", "ひかり", "なまえ"])], ["は"]),
        lesson("p2", "This one as well", "One key is luck, two keys are a system. For the second one you need も.", [
            row("も takes the place of は and adds: as well. わたしもだいくだ, I am a carpenter too. With じゃない it becomes: not either. は and も never stand together, one of them is always enough.", ["g:も"], ["つき", "ほし", "くも"])], ["も"]),
        lesson("p3", "This one, and no other", "At night the mine asks who is there. は will not help you with the answer, because nobody knows yet who you are.", [
            row("が looks like は to a tired eye, but it does something else. It picks one out of many. だれがだいく？ Who is the carpenter? わたしがだいくだ. I am, and nobody else here.", ["g:が"], ["だれ", "なに", "どれ", "せんせい", "いしゃ"]),
            row("So は and が are not two ways to say the same thing. は takes something that both of you know and tells news about it. が stands behind the news itself.", ["g:はが"], [])], ["が"]),
        lesson("p4", "Signs on the wall", "Whoever worked down here had chalk in one hand and a lamp in the other. So the signs on the walls are short.", [
            row("Two of them show what one digs for, and what one digs with.", ["土", "金", "手"], ["つち", "かね", "て"]),
            row("The face gave its parts away. 口 is a mouth, but on a wall it means: here is the way in.", ["目", "口"], ["め", "くち"]),
            row("These three show the direction. You will be glad about them when something falls.", ["上", "下", "中"], ["うえ", "した", "なか"])]),
    ])


def adjectives():
    PAIR = {"しずか": ["むら", "よる", "みせ"], "きれい": ["はな", "ひかり", "みず"], "げんき": ["いぬ", "こども", "ねこ"], "だいじ": ["てがみ", "かぎ", "ともだち"], "へん": ["おと", "ゆめ", "なまえ"],
            "おおきい": ["さかな", "いえ", "いし"], "ちいさい": ["とり", "かぎ", "ねこ"], "たかい": ["やま", "き", "いえ"], "ふるい": ["はし", "てがみ", "いえ"], "あたらしい": ["みせ", "くるま", "かさ"], "つめたい": ["みず", "かぜ", "いし"],
            "あかい": ["はな", "かさ", "とり"], "あおい": ["とり", "ほし", "かさ"], "しろい": ["ねこ", "くも", "はな"], "くろい": ["いし", "いぬ", "くも"]}
    EN = LIKE | QUIET

    def about(words, end, us, why, spoil, attributive=False):
        rows = []
        for i, a in enumerate(words):
            for n in PAIR[a][:2] if i % 2 == 0 else PAIR[a][1:]:
                e = "tall" if (a, n) == ("たかい", "き") else EN[a]
                noun = MEANING[n].removeprefix("a ").removeprefix("an ")
                if attributive: rows.append(("-" + end(a) + " " + n, f"{an(e) if n != 'みず' and n != 'かぜ' else e} {noun}", f"the {noun} is {e}", f"{an(EN[dice.choice([x for x in words if x != a])])} {noun}"))
                else: rows.append((f"{n}+は {end(a)}", f"{cap(the(n))} {us} {e}.", f"{cap(the(n))} {'is' if us != 'is' else 'is not'} {e}.", f"{cap(the(n))} {'was' if us != 'was' else 'was not'} {e}."))
        return sentences(rows, why, None, spoil, ("MEANING", "WORD", "BUILD"))

    na, big, col = list(QUIET)[:5], list(LIKE)[:6], list(LIKE)[6:10]
    card("g:な1", "しずかだ", "shizuka da", "These words behave like names of things: だ, じゃない, だった and じゃなかった all fit behind them.",
         about(na, lambda a: a + "+だ", "is", "It takes だ like any name.", lambda jp: [jp.replace("+だ", "+な"), jp.replace("+だ", "+じゃない")])
         + about(na[:3], lambda a: a + "+じゃない", "is not", "It takes じゃない like any name.", lambda jp: [jp.replace("+じゃない", "+だ"), jp.replace("+じゃない", "+だった")])[:5])
    card("g:な2", "しずかなむら", "shizuka na mura", "In front of a thing they need a な as glue: しずかなむら, a quiet village.",
         about(na, lambda a: a + "+な", "", "な ties the two together.", lambda jp: [jp.replace("+な", ""), jp.replace("+な", "+だ")], True))
    card("g:い1", "おおきいさかな", "ookii sakana", "Words that end in い stand in front of a thing without any glue.",
         about(big, is_adj, "", "い needs no glue.", lambda jp: [jp.replace("い ", "いな "), jp.replace("い ", "いだ ")], True))
    card("g:い2", "さかなはおおきい", "sakana wa ookii", "At the end of a sentence い is the end. No だ follows it, because い does the same work.",
         about(big, is_adj, "is", "い closes the sentence without だ.", lambda jp: [jp + "+だ", jp + "+な"]))
    card("g:くない", "おおきくない", "ookikunai", "For a no, the last い turns into く, and ない follows.",
         forms(big + col, not_i, lambda a: f"it is not {EN[a]}", lambda a: [a + "じゃない", a + "くない"], lambda a: f"い becomes く, then comes ない: {not_i(a)}.")
         + about(col, not_i, "is not", "い turned into くない.", lambda jp: [jp.replace("くない", "いじゃない"), jp.replace("くない", "い")]))
    more = big[:4] + col[:2] + ["つめたい", "おいしい"]
    card("g:かった", "おおきかった", "ookikatta", "For the past, the last い turns into かった. だった has nothing to do here.",
         forms(more, was_i, lambda a: f"it was {EN[a]}", lambda a: [a + "だった", a + "かった"], lambda a: f"い becomes かった: {was_i(a)}. だった only follows names and な words."))
    card("g:くなかった", "おおきくなかった", "ookikunakatta", "Two steps you know already: first くない, and then its own い becomes かった.",
         forms(more, wasnt_i, lambda a: f"it was not {EN[a]}", lambda a: [a[:-1] + "くないだった", was_i(a) + "じゃない"], lambda a: f"First {not_i(a)}, then its い becomes かった: {wasnt_i(a)}."))
    good = [("みせ+は いい", "The shop is good.", "The shop is not good.", "The shop was good."), ("かぜ+は よくない", "The wind is not good.", "The wind is good.", "The wind was not good."),
            ("なまえ+は よかった", "The name was good.", "The name is good.", "The name was not good."), ("きのう+は よくなかった", "Yesterday was not good.", "Yesterday was good.", "Today is not good."),
            ("いい ゆめ+だった", "It was a good dream.", "The dream is not good.", "It is a good dream."), ("これ+は いい さかな+だ", "This is a good fish.", "This fish was good.", "This is not a good fish.")]
    [f("いい") for f in (is_adj, not_i, was_i, wasnt_i)]
    card("g:いい", "いい", "ii", "いい used to be よい, and all its other forms remember that: よくない, よかった, よくなかった.",
         sentences(good, "いい borrows its other forms from よい.", None, lambda jp: [jp.replace("よく", "いく").replace("よか", "いか") if "よ" in jp else jp.replace("いい", "いいだ"), jp.replace("よくない", "いいじゃない") if "よ" in jp else jp.replace("いい", "いいな")], ("MEANING", "WORD", "BUILD")))
    card("g:すき", "すき", "suki", "すき is a な word and means that something is liked. What one likes stands in front of が.", sentences([
        ("わたし+は ねこ+が すき+だ", "I like cats.", "Cats like me.", "I do not like cats."), ("わたし+は あめ+が すき+じゃない", "I do not like rain.", "I like rain.", "I did not like rain."),
        ("こども+は まつり+が すき+だ", "Children like festivals.", "The festival likes children.", "Children do not like festivals."), ("いぬ+は みず+が すき+だった", "The dog liked water.", "The dog likes water.", "The dog did not like water."),
        ("だれ+が すき？", "Who do you like?", "What do you like?", "Is it liked?"), ("なつ+が すき+だ", "I like summer.", "Summer was good.", "I do not like summer."),
    ], "What one likes stands in front of が.", ["が", "な", "だ"], lambda jp: [jp.replace("+が すき", "+な すき"), jp.replace("すき+だ", "すき").replace("すき", "すき+な")]))
    k = kanji([("大", "大きい", "おおきい", "big", "Somebody stretches out both arms."), ("小", "小さい", "ちいさい", "small", "Arms close to the body."),
               ("高", "高い", "たかい", "high", "A tower with a roof and a window."), ("古", "古い", "ふるい", "old", "A stone with a cross on it."),
               ("赤", "赤い", "あかい", "red", "Earth above, and a fire below."), ("青", "青い", "あおい", "blue", "Fresh plants above the moon."),
               ("白", "白い", "しろい", "white", "The sun with its first ray."), ("黒", "黒い", "くろい", "black", "A window full of soot, and the fire under it.")])
    return chapter("adjectives", "What it is like", "Words that describe: quiet and big, not big, was big, and what you like. With eight signs for size, age and colour.", [
        lesson("a1", "Quiet, beautiful, strange", "Fumi tastes everything twice and has a word for each time. You will need more than だ to talk with her.", [
            row("Some describing words are almost names. Behind them だ and its family work as always: むらはしずかだ, the village is quiet. むらはしずかじゃない, it is not.", ["g:な1"], na),
            row("But in front of a thing they do not hold by themselves. な ties them: しずかなむら, a quiet village. Without な both words fall apart.", ["g:な2"], [])], ["な"]),
        lesson("a2", "Big, small, old, new", "The other describing words are more independent. You know them by their last sign.", [
            row("They end in い, and they stand in front of a thing just like that: おおきいさかな, a big fish. No な, no だ, nothing.", ["g:い1"], big + ["いえ"]),
            row("At the end of a sentence they also stand alone. さかなはおおきい. If somebody says おおきいだ, you know that they learned it from Sota. きれい ends in い as well, but it is a な word. It only looks like the others.", ["g:い2"], [])]),
        lesson("a3", "Not red", "Fumi does not cook with red mushrooms. Better learn to say that something is not red.", [
            row("The い at the end is a hinge. For a no it turns into く, and ない is attached: あかい, あかくない. The じゃない that you know stays with names and な words.", ["g:くない"], ["あかい", "あおい", "しろい", "くろい"])]),
        lesson("a4", "It was tasty", "After a meal one speaks in the past. If one can still speak.", [
            row("The same hinge once more: い turns into かった. おいしい, おいしかった. The word itself says that it is over, so だった is not needed.", ["g:かった"], ["おいしい"]),
            row("And both together: くない ends in い, so it has a hinge of its own. おいしくない, おいしくなかった. Never say it in Fumi's kitchen.", ["g:くなかった"], [])]),
        lesson("a5", "Good, and what one likes", "The word that people say most often is of course the one that does not follow the rule.", [
            row("いい is good. In every other form it is よ: よくない, よかった. After a hard day よかった alone is a whole sentence. It means: that went well.", ["g:いい"], ["いい"]),
            row("Liking is no action here. すき says that something is a favourite, and が points at it: ねこがすきだ, cats are what I like.", ["g:すき"], ["すき"])]),
        lesson("a6", "Signs for size and colour", "On the shelves in Fumi's kitchen nothing is written out. She says that whoever is hungry reads fast.", [
            row("The sign carries the meaning, and the kana behind it carry the hinge. 大きい, 大きくない: the sign stays, the end moves.", ["大", "小", "高", "古"], ["おおきい", "ちいさい", "たかい", "ふるい"]),
            row("Four colours are enough for the whole valley.", ["赤", "青", "白", "黒"], ["あかい", "あおい", "しろい", "くろい"])]),
    ])


def is_adj(a): return formed(a, a)


def verbs():
    [is_(v) for v in VERBS]
    en = lambda i: (lambda v: [VERBS[v][1], f"does not {VERBS[v][0]}", VERBS[v][2], f"did not {VERBS[v][0]}"][i])
    ru, u = ["たべる", "みる", "ねる", "おきる"], ["のむ", "よむ", "かく", "まつ"]
    two = [("ねこ+は ねる", "The cat sleeps.", "The cat slept.", "The cat is not there."), ("だれ+が みる？", "Who sees it?", "What do you see?", "Who sleeps?"), ("こども+も おきる", "The child gets up too.", "The child gets up.", "The child sleeps too."), ("いぬ+が たべる", "It is the dog that eats.", "It is the cat that eats.", "The dog is eaten."),
           ("わたし+は まつ", "I wait.", "I waited.", "I do not wait."), ("だれ+が よむ？", "Who reads?", "What do you read?", "Who does not read?"), ("わたし+が かく", "I am the one who writes.", "I read.", "I do not write."), ("とり+は のむ", "The bird drinks.", "The bird eats.", "I drink the bird.")]
    card("g:る", "たべる", "taberu", "Verbs like たべる end in る, with an e or an i before it. For every change the る falls off.",
         forms(ru, is_, en(0), lambda v: [v + "だ", v[:-1]], lambda v: f"{v} ends in る and closes the sentence by itself, without だ.") + sentences(two[:4], "The verb closes the sentence.", None, lambda jp: [jp + "+だ"], ("MEANING", "WORD", "BUILD")))
    card("g:う", "のむ", "nomu", "All other verbs end in a u sound: く, む, つ, う and so on. For every change this last sound moves.",
         forms(u, is_, en(0), lambda v: [v + "る", v + "だ"], lambda v: f"{v} ends in {v[-1]}. That last sound is the hinge.") + sentences(two[4:], "The verb closes the sentence.", None, lambda jp: [jp + "+だ"], ("BUILD", "MEANING", "WORD")))
    wrongno = lambda v: [v + "ない", (v[:-1] + I[U.index(v[-1])] + "ない") if VERBS[v][3] == 0 else v[:-1] + "らない"]
    card("g:ない1", "たべない", "tabenai", "る falls off, ない comes on. Nothing else moves.", forms(ru, no, en(1), wrongno, why_no)
         + sentences([("ねこ+は たべない", "The cat does not eat.", "The cat eats.", "The cat did not eat."), ("こども+は ねない", "The child does not sleep.", "The child sleeps.", "The child is not here."), ("わたし+は みない", "I do not look.", "I look.", "I did not look.")], "ない took the place of る.", None, lambda jp: [jp.replace("ない", "るない"), jp.replace("ない", "じゃない")], ("MEANING", "WORD")))
    second = u + ["いく", "かえる", "はしる", "かう"]
    card("g:ない2", "のまない", "nomanai", "The last sound moves to its a: む to ま, く to か, つ to た. Then comes ない. Only う becomes わ.", forms(second, no, en(1), wrongno, why_no))
    wild = [("きょう+は こない", "Today she does not come.", "Today she comes.", "Yesterday she did not come."), ("だれ+が する？", "Who does it?", "Who comes?", "Who does not do it?"), ("ともだち+も くる", "The friend comes too.", "The friend comes.", "The friend does not come either."),
            ("わたし+は しない", "I do not do it.", "I do it.", "I do not come."), ("いぬ+が くる", "It is the dog that comes.", "It is the cat that comes.", "The dog does it."), ("わたし+も する", "I do it too.", "I come too.", "I do not do it.")]
    for v in ("する", "くる"): no(v), did(v), didnt(v)
    card("g:する", "する、くる", "suru, kuru", "Only two verbs follow nobody: する, しない and くる, こない. They are used so often that nobody dared to tidy them up.",
         sentences(wild, lambda jp: "する becomes しない, くる becomes こない.", None, lambda jp: [jp.replace("こない", "くない").replace("しない", "すない").replace("くる", "くるだ").replace("する", "するだ"), jp.replace("こない", "くらない").replace("しない", "すらない").replace("くる", "きる").replace("する", "しる")], ("MEANING", "WORD", "BUILD")))
    third = ["あそぶ", "およぐ", "はなす"]
    [no(v) for v in third]
    wrongdid = lambda v: [v + "た", v + "だった"]
    ta1 = ["たべる", "みる", "ねる", "する", "くる", "かく", "およぐ", "はなす"]
    card("g:た1", "たべた", "tabeta", "た is the past. る falls off for it, す becomes した, く becomes いた and ぐ becomes いだ. する and くる: した, きた.", forms(ta1, did, en(2), wrongdid, why_did)
         + sentences([("ねこ+は ねた", "The cat slept.", "The cat sleeps.", "The cat did not sleep."), ("だれ+が きた？", "Who came?", "Who comes?", "Who did it?"), ("きのう+は およいだ", "Yesterday I swam.", "Yesterday I ran.", "Today I swim."), ("わたし+が かいた", "I am the one who wrote it.", "I did not write it.", "I write it.")], "た says that it is over.", None, tenses, ("MEANING", "WORD")))
    ta2 = ["のむ", "よむ", "あそぶ", "まつ", "かう", "かえる", "はしる", "おわる", "いく"]
    card("g:た2", "のんだ", "nonda", "む and ぶ become んだ, and う, つ and る become った. いく is the one that cheats: いった.", forms(ta2, did, en(2), lambda v: [v + "た", v[:-1] + ("った" if did(v).endswith("んだ") else "んだ")], why_did)
         + sentences([("しごと+は おわった", "The work is over.", "The work begins.", "The work is not over."), ("ともだち+は いった", "The friend went.", "The friend came.", "The friend does not go."), ("だれ+が のんだ？", "Who drank it?", "Who ate it?", "Who drinks it?"), ("こども+は あそんだ", "The child played.", "The child plays.", "The child waited.")], "The last sound turned into った or んだ.", None, tenses, ("MEANING", "WORD")))
    card("g:なかった", "たべなかった", "tabenakatta", "ない ends in い, so it has the hinge that you know: ない, なかった.", forms(["たべる", "のむ", "いく", "まつ", "かう", "する", "くる", "おわる", "ねる", "はなす"], didnt, en(3), lambda v: [no(v) + "だった", did(v) + "ない"], lambda v: f"First {no(v)}, then its い becomes かった: {didnt(v)}.")
         + sentences([("だれ+も こなかった", "Nobody came.", "Somebody came.", "Nobody comes."), ("わたし+は ねなかった", "I did not sleep.", "I slept.", "I do not sleep."), ("しごと+は おわらなかった", "The work did not end.", "The work is over.", "The work does not end."), ("いぬ+は またなかった", "The dog did not wait.", "The dog waited.", "The dog does not wait.")], "なかった is the past of ない.", None, tenses, ("MEANING", "WORD")))
    k = kanji([("見", "見る", "みる", "to see", "An eye on two legs."), ("食", "食べる", "たべる", "to eat", "A roof over something good."),
               ("行", "行く", "いく", "to go", "A crossing, seen from above."), ("来", "来る", "くる", "to come", "A plant that came through the ground."),
               ("出", "出る", "でる", "to go outside", "One mountain grows out of another."), ("立", "立つ", "たつ", "to stand up", "Somebody stands with both feet on the ground."),
               ("休", "休む", "やすむ", "to rest", "A person who leans against a tree."), ("書", "書く", "かく", "to write", "A brush above, a page below.")])
    return chapter("verbs", "What one does", "Verbs: eating and drinking, not eating, having eaten and not having eaten. With eight signs for what people do all day.", [
        lesson("v1", "Two kinds of verbs", "Ren follows animals all day, and she only talks about what they do. The animals themselves she leaves out.", [
            row("A verb closes a Japanese sentence, and it needs neither だ nor anybody who does it. ねる: he sleeps, I will sleep, they sleep. One kind ends in る, and it is a loose one, as you will see.", ["g:る"], ru),
            row("The other kind ends in some other sound with u, such as む, く or つ. Its last sound is a hinge, like the い of おおきい.", ["g:う"], u)]),
        lesson("v2", "It does not", "Most of what one sees in the forest is something that is not there. A deer that does not drink. A hare that does not run.", [
            row("The first kind simply loses its る: たべる, たべない. ねる, ねない.", ["g:ない1"], []),
            row("The second kind moves its hinge from u to a: のむ, のまない. かく, かかない. かう has nothing in front of its u, so it takes a わ: かわない. And かえる and はしる only look like the first kind.", ["g:ない2"], ["いく", "かえる", "はしる", "かう"])]),
        lesson("v3", "The two wild ones", "Ren says that every herd has two animals that never go where the others go.", [
            row("する is to do, くる is to come. しない, こない. There are only these two. With する you can turn almost any name into an action, but that is for another day.", ["g:する"], ["する", "くる"] + third)]),
        lesson("v4", "It was here", "A track is a verb in the past. Somebody walked, somebody drank, somebody waited here for a long time.", [
            row("たべる, たべた. The loose る goes, and た comes. The second kind has more to do: はなす, はなした. かく, かいた. およぐ, およいだ.", ["g:た1"], [])]),
        lesson("v5", "It is over", "There is a sentence that one says in the evening, to everybody who is still working.", [
            row("The rest follows its sound. む and ぶ hum: のんだ, あそんだ. う, つ and る stop short: かった, まった, かえった. いく should be いいた and is いった. So the evening sentence is: しごとはおわった. The work is over.", ["g:た2"], ["おわる", "しごと"])]),
        lesson("v6", "It never came", "The last form is for everything that one waited for.", [
            row("ない is a word with い at the end, and you know what happens to those: なかった. たべなかった, のまなかった. だれもこなかった: nobody came. With も and a no, だれ turns into nobody.", ["g:なかった"], [])]),
        lesson("v7", "Signs for what one does", "On the door of the lower gallery stand signs that somebody cut into the stone with great care. All of them are verbs.", [
            row("As with 大きい, the sign keeps still and the kana move: 見る, 見ない, 見た.", ["見", "食", "行", "来"], ["みる", "たべる", "いく", "くる"]),
            row("One goes out, one stands, one leans against a tree, and somebody writes it down.", ["出", "立", "休", "書"], ["でる", "たつ", "やすむ", "かく"])]),
    ])


def places():
    gap = ["を", "に", "で", "へ", "が"]
    def swap(jp): return [jp.replace("+" + p, "+" + g, 1) for p in ["を", "に", "で", "へ"] if "+" + p in jp for g in ["を", "に", "で"] if g != p and (p, g) not in SAME]
    for v in VERBS: no(v), did(v), didnt(v), is_(v)
    card("g:を", "を", "o", "を stands behind the thing that something is done to. It is written を and said o, and it has no other job.", sentences([
        ("ねこ+が さかな+を たべる", "The cat eats the fish.", "The fish eats the cat.", "The cat ate the fish."), ("わたし+は ほん+を よむ", "I read a book.", "I write a book.", "I read a letter."),
        ("みず+を のんだ", "I drank water.", "I drink water.", "I did not drink water."), ("てがみ+を かいた", "I wrote a letter.", "I read a letter.", "I write a letter."),
        ("なに+を する？", "What do you do?", "Who does it?", "What did you do?"), ("パン+を かわなかった", "I did not buy bread.", "I bought bread.", "I do not eat bread."),
        ("とり+を みた", "I saw a bird.", "The bird saw me.", "I see a bird."), ("にく+を たべない", "I do not eat meat.", "I eat meat.", "I did not eat meat."),
    ], "を marks what it is done to.", ["を", "が", "に"], lambda jp: [jp.replace("+を", "+が").replace("ねこ+が", "ねこ+を", 1) if jp.count("+が") else jp.replace("+を", "+が"), jp.replace("+を", "+も+を")]))
    card("g:に", "に", "ni", "に is a pin on a map: the point where something is, where it goes to, or who gets it.", sentences([
        ("もり+に いく", "I go to the forest.", "I come from the forest.", "I am in the forest."), ("いえ+に かえった", "I went back to the house.", "I left the house.", "I go back to the house."),
        ("ともだち+に てがみ+を かく", "I write a letter to a friend.", "A friend writes me a letter.", "I read a letter to a friend."), ("まち+に いかない", "I do not go to the town.", "I go to the town.", "I did not go to the town."),
        ("うみ+に いった", "I went to the sea.", "I go to the sea.", "I saw the sea."), ("だれ+が むら+に くる？", "Who comes to the village?", "Who is in the village?", "Who came to the village?"),
    ], "に is the point where it goes.", ["に", "を", "で"], swap))
    card("g:いる", "いる、ある", "iru, aru", "いる is for what can walk away by itself, ある for everything else. The no of ある is only ない.", sentences([
        ("とり+は き+に いる", "The bird is in the tree.", "The tree is a bird.", "The bird was in the tree."), ("かぎ+は いえ+に ある", "The key is in the house.", "The key was in the house.", "The house has no key."),
        ("ねこ+は どこ+に いる？", "Where is the cat?", "Who is the cat?", "Where was the cat?"), ("むら+に いしゃ+は いない", "There is no doctor in the village.", "There is a doctor in the village.", "The doctor went to the village."),
        ("みせ+に パン+は ない", "There is no bread in the shop.", "There is bread in the shop.", "There was no bread in the shop."), ("かぎ+は どこ+に ある？", "Where is the key?", "What is the key?", "Where was the key?"),
    ], "Things ある, living beings いる.", None, lambda jp: [jp.replace("いる", "ある") if "いる" in jp else jp.replace("いない", "ない") if "いない" in jp else jp.replace("ある", "いる") if "ある" in jp else jp.replace("ない", "いない"), jp.replace("+に", "+を")], ("MEANING", "WORD", "BUILD")) + [
        ex("GAP", "いぬは そこに ＿＿。".replace("そこ", "いえ"), "いる", ["ある", "する"], "いぬわ いえに いる。", "A dog can walk away, so it is いる.", "The dog is in the house."),
        ex("GAP", "いしは かわに ＿＿。", "ある", ["いる", "くる"], "いしわ かわに ある。", "A stone stays where it is, so it is ある.", "The stone is in the river."),
        ex("GAP", "ともだちは もりに ＿＿。", "いる", ["ある", "する"], "ともだちわ もりに いる。", "Friends walk around by themselves: いる.", "My friend is in the forest."),
        ex("GAP", "はしは むらに ＿＿。", "ある", ["いる", "くる"], "はしわ むらに ある。", "A bridge does not go anywhere: ある.", "There is a bridge in the village.")])
    card("g:へ", "へ", "e", "へ is an arrow: in this direction. It is written へ and said e. Where one arrives matters less than with に.", sentences([
        ("うみ+へ いく", "I go towards the sea.", "I come from the sea.", "I am in the sea."), ("もり+へ はしった", "I ran towards the forest.", "I run in the forest.", "I ran out of the forest."),
        ("やま+へ いかない", "I do not go towards the mountain.", "I go towards the mountain.", "The mountain does not move."), ("どこ+へ いった？", "Where did they go?", "Where are they?", "Where do they go?"),
        ("むら+へ かえる", "I go back towards the village.", "I left the village.", "I am in the village."),
    ], "へ shows the direction.", ["へ", "を", "で"], swap))
    card("g:で", "で", "de", "で is the stage on which something happens, or the tool with which it happens.", sentences([
        ("もり+で とり+を みた", "I saw a bird in the forest.", "The bird went to the forest.", "I see the forest."), ("みせ+で パン+を かう", "I buy bread in the shop.", "I go to the shop.", "The shop has no bread."),
        ("うみ+で およいだ", "I swam in the sea.", "I went to the sea.", "I swim in the sea."), ("ふね+で いく", "I go by boat.", "I go to the boat.", "The boat goes."),
        ("ナイフ+で パン+を きる", "I cut bread with a knife.", "I buy a knife.", "The bread cuts the knife."), ("なに+で つくる？", "What do you make it with?", "What do you make?", "Who makes it?"),
        ("いし+で はし+を つくった", "I built a bridge out of stone.", "I saw a stone on the bridge.", "The bridge fell on a stone."),
    ], "で is the stage or the tool.", ["で", "を", "に"], swap))
    pairs = [("ドア+を あける", "I open the door.", "The door opens."), ("ドア+が あく", "The door opens.", "I open the door."), ("ひ+を つけた", "I lit the fire.", "The fire caught."), ("ひ+が ついた", "The fire caught.", "I lit the fire."),
             ("ひ+を けす", "I put out the fire.", "The fire goes out."), ("ひ+が きえた", "The fire went out.", "I put out the fire."), ("いし+を おとした", "I dropped the stone.", "The stone fell."), ("いし+が おちる", "The stone falls.", "I drop the stone.")]
    def own(a): return card(*a)
    own(("g:対1", "あける", "akeru", "If somebody does it, the thing stands in front of を: ドアをあける, I open the door.",
         sentences([p + ("I did not do it.",) for p in pairs[::2]], "Somebody does it, so を.", ["を", "が", "に"], lambda jp: [jp.replace("+を", "+が"), jp.replace("+を", "+に")], ("GAP", "WORD", "MEANING"))))
    own(("g:対2", "あく", "aku", "If it happens by itself, the thing stands in front of が: ドアがあく, the door opens.",
         sentences([p + ("Nothing happened.",) for p in pairs[1::2]], "It happens by itself, so が.", ["が", "を", "で"], lambda jp: [jp.replace("+が", "+を"), jp.replace("+が", "+で")], ("GAP", "WORD", "MEANING"))))
    k = kanji([("左", "左", "ひだり", "left", "A hand that holds a tool."), ("右", "右", "みぎ", "right", "A hand that brings food to the mouth."),
               ("入", "入る", "はいる", "to go in", "Two banks, and something slips in between."), ("外", "外", "そと", "the outside", "The evening moon, and somebody who looks at it."),
               ("東", "東", "ひがし", "east", "The sun behind a tree."), ("西", "西", "にし", "west", "A bird that sits down on its nest."),
               ("南", "南", "みなみ", "south", "A warm tent with something growing in it."), ("北", "北", "きた", "north", "Two people, back to back in the cold.")])
    return chapter("places", "Where and with what", "The little words を, に, へ and で, being somewhere, and the difference between opening a door and a door that opens.", [
        lesson("o1", "What it is done to", "Mina collects orders, and an order has two parts: what, and what to do with it.", [
            row("を stands behind the thing that is eaten, read, bought or seen: さかなをたべる. If you know who does it, that one gets は or が. Then nobody can confuse the cat with the fish.", ["g:を"], ["パン", "にく", "ほん"])], ["を"]),
        lesson("o2", "The point on the map", "An order without an address stays in the shop.", [
            row("に marks a point: where one goes, where one comes home to, who gets a letter. もりにいく, I go to the forest.", ["g:に"], ["まち", "もり", "うみ"]),
            row("It is also the point where something is. But there are two words for being somewhere. Whoever can walk away is いる. Whatever stays is ある. If a thing is not there, one says only ない.", ["g:いる"], ["いる", "ある", "どこ"])], ["に"]),
        lesson("o3", "The arrow and the stage", "Two more, and you can write addresses, routes and complaints.", [
            row("へ is written like the へ you know and said え. It shows a direction: うみへいく, off to the sea. Very often に would fit as well.", ["g:へ"], []),
            row("で is where something happens: もりでとりをみた. Going needs a point, doing needs a stage. で also stands behind tools: ふねで, by boat.", ["g:で"], ["ナイフ", "ふね", "つくる", "きる"])], ["へ", "で"]),
        lesson("o4", "By itself, or by hand", "Mina asked who opened the crate. Leo said that the crate had opened. In Japanese that is a real difference.", [
            row("Many verbs come in pairs. One is for somebody who does it, with を: ドアをあける. ", ["g:対1"], ["ドア", "あける", "つける", "けす", "おとす"]),
            row("The other one is for things that just happen, with が: ドアがあく. The door opens, and nobody was it.", ["g:対2"], ["あく", "つく", "きえる", "おちる"])]),
        lesson("o5", "Signs for the way", "Every carter knows these eight, even those who cannot read anything else.", [
            row("Left and right share the hand. One of them holds a tool, the other one eats.", ["左", "右", "入", "外"], ["ひだり", "みぎ", "はいる", "そと"]),
            row("And the four winds.", ["東", "西", "南", "北"], ["ひがし", "にし", "みなみ", "きた"])]),
    ])


def clauses():
    card("g:連体", "さかなをたべたねこ", "sakana o tabeta neko", "A whole sentence can stand in front of a thing and describe it, just like おおきい does. No little word ties them.", sentences([
        ("-さかな+を たべた ねこ", "the cat that ate the fish", "the fish that the cat ate", "the cat eats the fish"), ("-ねこ+が たべた さかな", "the fish that the cat ate", "the cat that ate the fish", "the cat ate the fish"),
        ("-ねない こども", "a child that does not sleep", "the child does not sleep", "a child that slept"), ("-わたし+が かいた てがみ", "the letter that I wrote", "I wrote the letter", "the letter that I read"),
        ("-もり+に いる とり", "the bird that is in the forest", "the bird goes to the forest", "a forest without birds"), ("これ+は わたし+が つくった はし+だ", "This is the bridge that I built.", "I did not build this bridge.", "The bridge was built here."),
        ("-きえた ひ", "the fire that went out", "the fire went out", "the fire that I lit"), ("だれ+も みない ほし+だ", "It is a star that nobody sees.", "Nobody is a star.", "Who sees the star?"),
    ], "The describing part always stands in front.", None, lambda jp: [" ".join(reversed(jp.split(" "))), jp.replace(" ねこ", "+の ねこ").replace(" こども", "+だ こども").replace(" さかな", "+だ さかな").replace(" とり", "+だ とり")], ("MEANING", "WORD", "BUILD")))
    card("g:の", "の", "no", "の ties two names together. The first one says whose or which, the second one is the thing itself.", sentences([
        ("-ねこ+の なまえ", "the name of the cat", "the cat called Name", "the cat has a name"), ("-わたし+の かぎ", "my key", "I am the key", "the key and I"), ("だれ+の かさ？", "Whose umbrella is it?", "Who is the umbrella?", "Where is the umbrella?"),
        ("-むら+の みせ", "the shop of the village", "the village of the shop", "a village without a shop"), ("-やま+の うえ", "the top of the mountain", "the mountain above", "under the mountain"), ("みせ+は いえ+の となり+に ある", "The shop is next to the house.", "The house is in the shop.", "The shop is not a house."),
    ], "What stands in front of の describes what follows.", ["の", "が", "に"], lambda jp: [jp.replace("+の", "+が"), jp.replace("+の", "")]))
    card("g:の2", "あかいの", "akai no", "If both of you know what it is, の can stand for the thing: あかいの, the red one.", sentences([
        ("あかい+の+を かう", "I buy the red one.", "I buy red.", "I bought the blue one."), ("おおきい+の+が いい", "The big one is good.", "It is big and good.", "The small one is good."), ("これ+は わたし+の+だ", "This is mine.", "This is me.", "This is not mine."),
        ("ちいさい+の+は どこ+に ある？", "Where is the small one?", "Where is it small?", "Which one is small?"), ("きのう かった+の+を たべた", "I ate the one that I bought yesterday.", "I bought it and ate it yesterday.", "Yesterday I did not eat."),
    ], "の stands for the thing itself.", None, lambda jp: [jp.replace("+の", ""), jp.replace("+の", "+な")], ("MEANING", "WORD")))
    card("g:と", "と", "to", "と is and between things, and with for company. The list is complete: these, and nothing else.", sentences([
        ("パン+と さかな+を かう", "I buy bread and fish.", "I buy bread, not fish.", "I eat bread with a fish."), ("ねこ+と いぬ+が いる", "There are a cat and a dog.", "The cat is a dog.", "The cat sees the dog."), ("ともだち+と いく", "I go with a friend.", "I go to a friend.", "My friend goes."),
        ("だれ+と はなした？", "Who did you talk with?", "Who talked?", "What did you say?"), ("たまご+と みず+で つくる", "I make it from eggs and water.", "I make eggs in water.", "I put the egg into water."),
    ], "と ties things of the same kind, or names the company.", ["と", "を", "が"], lambda jp: [jp.replace("+と", "+も", 1), jp.replace("+と", "+を", 1)]))
    card("g:や", "や", "ya", "や is and with an open end: things like these, and some others.", sentences([
        ("パン+や さかな+を かう", "I buy bread, fish and so on.", "I buy only bread and fish.", "I buy bread or fish."), ("もり+に とり+や ねこ+が いる", "In the forest are birds, cats and others.", "The forest has one bird and one cat.", "Birds and cats go to the forest."),
        ("やさい+や たまご+を たべる", "I eat vegetables, eggs and things like that.", "I only eat eggs with vegetables.", "I do not eat eggs."), ("つき+や ほし+を みた", "I saw the moon, stars and so on.", "I saw the moon but no star.", "I saw a star on the moon."),
    ], "や leaves the list open.", None, lambda jp: [jp.replace("+や", "+を", 1), jp.replace("+や", "+が", 1)], ("MEANING", "WORD", "BUILD")))
    FORMS["はやく"], FORMS["しずかに"], FORMS["おおきく"] = "はやい", "しずか", "おおきい"
    card("g:く", "はやく", "hayaku", "To describe how something is done, い becomes く, and a な word takes に.", sentences([
        ("はやく はしる", "to run fast", "a fast run", "it is fast"), ("しずかに あるく", "to walk quietly", "a quiet walk", "it is quiet"), ("おおきく かいた", "I wrote it big.", "I wrote something big.", "It was big."),
        ("はやく たべた", "I ate quickly.", "I ate something fast.", "It is fast food."), ("しずかに まつ", "to wait quietly", "a quiet wait", "to wait for quiet"),
    ], "It describes the verb: く for い words, に for な words.", None, lambda jp: [jp.replace("く ", "い ", 1) if "に " not in jp else jp.replace("に ", "な ", 1), jp.replace("く ", "いく ", 1) if "に " not in jp else jp.replace("に ", "く ", 1)], ("MEANING", "WORD")))
    card("g:とても", "とても", "totemo", "These words stand in front of what they measure. ぜんぜん always wants a no at the end.", sentences([
        ("やま+は とても たかい", "The mountain is very high.", "The mountain is not high.", "The mountain was high."), ("ぜんぜん ねなかった", "I did not sleep at all.", "I slept a lot.", "I did not sleep well."), ("たくさん たべた", "I ate a lot.", "I ate nothing.", "I always eat."),
        ("いつも ここ".replace(" ここ", " まつ"), "I always wait.", "I wait a lot.", "I never wait."), ("ぜんぜん おもく".replace("おもく", "おおきくない"), "It is not big at all.", "It is very big.", "It was not big."), ("いつも パン+を かう", "I always buy bread.", "I buy a lot of bread.", "I never buy bread."),
    ], "It stands in front of what it measures.", None, None, ("MEANING", "WORD", "BUILD")))
    card("g:ね", "ね、よ", "ne, yo", "ね asks for a nod: isn't it? よ tells somebody something new: you know.", sentences([
        ("いい かぜ+だ+ね", "Nice wind, isn't it?", "Is it a nice wind?", "It is a nice wind, you know."), ("うそ+じゃない+よ", "It is no lie, you know.", "Is it a lie?", "It is no lie, is it?"), ("おいしい+ね", "Tasty, isn't it?", "Is it tasty?", "It is tasty, you know."),
        ("しごと+は おわった+よ", "The work is over, you know.", "The work is over, isn't it?", "Is the work over?"), ("ねこ+が いる+よ", "There is a cat, you know.", "There is a cat, isn't there?", "Is there a cat?"),
    ], "ね asks for a nod, よ brings news.", ["ね", "よ", "が"], lambda jp: [jp.replace("+ね", "+よ") if "+ね" in jp else jp.replace("+よ", "+ね"), jp.replace("+ね", "+が").replace("+よ", "+が")], ("MEANING", "WORD", "GAP")))
    k = kanji([("友", "友だち", "ともだち", "a friend", "Two hands that reach for each other."), ("何", "何", "なに", "what", "Somebody who carries something, and nobody knows what."),
               ("今", "今", "いま", "now", "A roof, and under it only this moment."), ("本", "本", "ほん", "a book", "A tree with a line at its root, where everything begins."),
               ("話", "話す", "はなす", "to talk", "Words on the left, a tongue on the right."), ("年", "年", "とし", "a year", "Somebody carries the harvest home."),
               ("音", "音", "おと", "a sound", "Something stands on the sun and calls."), ("道", "道", "みち", "a road", "A head that travels.")])
    return chapter("clauses", "One thing says more", "Sentences inside sentences, の, と and や, how something is done, and the small words at the end that ask for a nod.", [
        lesson("c1", "The cat that ate the fish", "Shiro says that every long sentence is a short one with a guest in it.", [
            row("You know おおきいねこ, a big cat. In the same place a whole sentence can stand: さかなをたべたねこ, the cat that ate the fish. The guest always sits in front, and nothing ties it down.", ["g:連体"], [])]),
        lesson("c2", "Whose, and which one", "One little word holds half of all names together.", [
            row("の ties two names: ねこのなまえ, the name of the cat. Read it from behind: name, of the cat.", ["g:の"], ["となり", "いろ"]),
            row("It can also stand for a thing that you do not want to name again: あかいの, the red one. わたしの, mine.", ["g:の2"], [])], ["の"]),
        lesson("c3", "And, and so on", "There are two ways to write a shopping list. One of them is for people who keep secrets.", [
            row("と ties things into a complete list: パンとさかな. It also names company: ともだちといく, I go with a friend.", ["g:と"], ["たまご"]),
            row("や leaves the end open: パンやさかな, bread, fish and whatever else ends up in the basket.", ["g:や"], ["やさい"])], ["と", "や"]),
        lesson("c4", "How it is done", "Two people walk through the same forest. One of them comes home with a deer in his eyes.", [
            row("How something is done stands in front of the verb. い turns into く: はやくはしる. A な word takes に: しずかにあるく.", ["g:く"], ["はやい", "あるく"]),
            row("Some words only measure: とても very, たくさん a lot, いつも always. ぜんぜん means not at all, and it waits for the ない at the end.", ["g:とても"], ["とても", "ぜんぜん", "たくさん", "いつも"])]),
        lesson("c5", "Isn't it, you know", "The last piece is the smallest one. Without it everything that you say is right, and still sounds as if a sign were talking.", [
            row("ね looks at the other person and asks for a nod. よ tells them something that they did not know. Too much よ, and people move away on the bench.", ["g:ね"], []),
            row("And eight more signs, for friends, books and roads.", ["友", "何", "今", "本"], ["ともだち", "なに", "いま", "ほん"]),
            row("話す is made of words and a tongue. 道 is what this journey is made of.", ["話", "年", "音", "道"], ["はなす", "とし", "おと", "みち"])], ["ね", "よ"]),
    ])


# Little words that people mix up, and how to tell them apart.
PAIRS = [
    ("は", "が", "は puts on the table what both of you know. が points at the one that is new."),
    ("を", "が", "を marks what something is done to. が marks who does it, and what one likes or can do."),
    ("に", "で", "に is a point: where something is, or where it goes. で is where something happens, or with what."),
    ("を", "に", "を marks the thing itself. に marks where it goes, or who gets it."),
    ("は", "も", "も says: this one as well. は leaves the others out of it."),
    ("へ", "で", "へ is a direction. で is the place where something happens."),
    ("で", "を", "で is the place or the tool. を is what it is done to."),
    ("の", "が", "の ties two names together. が stands in front of what somebody does or is like."),
]


def build():
    chapters = [particles(), adjectives(), verbs(), places(), clauses()]
    used = list(dict.fromkeys(w for c in chapters for l in c["lessons"] for w in l["words"]))
    return {"chapters": chapters, "cards": CARDS, "pairs": [{"a": "g:" + a, "b": "g:" + b, "tell": t} for a, b, t in PAIRS], "words": [{"kana": w, "meaning": cap(MEANING[w] if w == "たくさん" else MEANING[w].removeprefix("a ").removeprefix("an "))} for w in used]}


if __name__ == "__main__":
    book = build()
    OUT.write_text(json.dumps(book, ensure_ascii=False, indent=1) + "\n")
    tasks = [t for c in book["cards"] for t in c["tasks"]]
    for u in dict.fromkeys(UNKNOWN): print("not taught:", *u)
    print(f"{sum(len(c['lessons']) for c in book['chapters'])} lessons, {len(book['cards'])} topics, {len(tasks)} exercises, {len(book['words'])} words")
