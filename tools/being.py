#!/usr/bin/env python3
"""Writes the chapter "It is, it is not" to core/learn/src/main/resources/learn/being.json.

The order of the topics follows Tae Kim's guide. All texts, examples and exercises are written for this game.
Run it again after a change: tools/being.py
"""
import json
import pathlib
import random

OUT = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn/being.json"

# Names of things with their meaning, by the lesson that teaches them.
NOUNS = {
    "g1": [("さかな", "a fish"), ("ねこ", "a cat"), ("いぬ", "a dog"), ("こども", "a child"), ("みず", "water"), ("よる", "night"), ("ほんとう", "true")],
    "g2": [("うそ", "a lie"), ("かいぶつ", "a monster"), ("だいく", "a carpenter"), ("いし", "a stone"), ("むら", "a village")],
    "g3": [("あめ", "rain"), ("なつ", "summer"), ("ふゆ", "winter"), ("ともだち", "a friend"), ("はし", "a bridge")],
    "g4": [("ゆめ", "a dream"), ("おと", "a sound"), ("かぜ", "wind"), ("みせ", "a shop"), ("まつり", "a festival")],
    "g5": [("くるま", "a cart"), ("てがみ", "a letter"), ("とり", "a bird"), ("かさ", "an umbrella")],
}
WORDS = dict(sum(NOUNS.values(), [])) | {"きのう": "yesterday", "きょう": "today", "いま": "now", "ひと": "a person", "き": "a tree", "やま": "a mountain", "かわ": "a river", "ひ": "fire"}

FORMS = [("だ", "It is"), ("じゃない", "It is not"), ("だった", "It was"), ("じゃなかった", "It was not")]
ENGLISH = dict(FORMS)
SHORT = {"だ": "is so now", "じゃない": "is not so", "だった": "was so", "じゃなかった": "was not so"}
WHY = {
    "だ": "だ says that it is so, now.",
    "じゃない": "じゃない says that it is not so.",
    "だった": "だった says that it was so, and is over.",
    "じゃなかった": "じゃなかった says that it was not so.",
}


def exercise(ask, show, right, wrong, kana, tell, meaning=None):
    wrong = [w for w in dict.fromkeys(wrong) if w != right][:3]
    assert len(wrong) >= 2, (show, right, wrong)
    e = {"ask": ask, "show": show, "right": right, "wrong": wrong, "kana": kana, "tell": tell}
    return e | ({"meaning": meaning} if meaning else {})


def ending(form, taught, nouns, dice):
    """Exercises for one of the four endings. Wrong answers only use what was taught."""
    out = []
    others = [f for f, _ in FORMS[:taught] if f != form]
    for i, (noun, en) in enumerate(nouns):
        jp, us = f"{noun}{form}。", f"{ENGLISH[form]} {en}."
        spare = dice.sample([n for n in nouns if n[0] != noun], 3)
        tell = f"{noun}{form} means: {us} {WHY[form]}"
        near = dice.sample(others, min(2, len(others)))
        if i % 2 == 0:
            out.append(exercise("MEANING", jp, us, [f"{ENGLISH[f]} {en}." for f in near] + [f"{ENGLISH[form]} {e}." for _, e in spare], jp, tell))
        else:
            out.append(exercise("WORD", us, jp, [f"{noun}{f}。" for f in near] + [f"{n}{form}。" for n, _ in spare], jp, tell))
        if others and i % 3 == 0:
            out.append(exercise("GAP", f"{noun}＿＿。", form, others + ["だじゃない"] * (len(others) < 2), jp, tell, us))
        if i % 4 == 1:
            tiles = [noun, form] + (others or [spare[0][0]])[:3] + [spare[1][0]]
            out.append({"ask": "BUILD", "show": us, "right": f"{noun}{form}", "wrong": list(dict.fromkeys(t for t in tiles if t not in (noun, form))), "tiles": [noun, form], "kana": f"{noun}{form}", "tell": tell})
    return out


def upto(lesson):
    return sum((v for k, v in NOUNS.items() if k <= lesson), [])


def build():
    dice = random.Random(2026)
    cards = []

    def card(id, face, sound, hint, tasks):
        cards.append({"id": id, "face": face, "sound": sound, "hint": hint, "tasks": tasks})

    first = upto("g1")
    card("g:。", "さかな。", "sakana", "The name of a thing is already a sentence. Whoever hears it adds the “it is” in their head.", [
        exercise("MEANING" if i % 2 == 0 else "WORD", *((f"{n}。", f"It is {e}.") if i % 2 == 0 else (f"It is {e}.", f"{n}。")),
                 [(f"It is {e2}." if i % 2 == 0 else f"{n2}。") for n2, e2 in dice.sample([x for x in first if x[0] != n], 3)], f"{n}。", f"{n} alone can mean: It is {e}.")
        for i, (n, e) in enumerate(first)])
    card("g:だ", "だ", "da", "だ puts a full stop behind a name: that is how it is. It can be left out, and it never stands behind じゃない.", ending("だ", 1, first, dice))
    card("g:じゃない", "じゃない", "ja nai", "じゃない takes the place of だ. The word before it stays as it is.", ending("じゃない", 2, upto("g2"), dice))
    third = upto("g3")
    card("g:だった", "だった", "datta", "だった is だ with a past. Unlike だ it always has to be said.", ending("だった", 3, third, dice) + [
        exercise("MEANING", f"きのう、{n}だった。", f"Yesterday it was {e}.", [f"Yesterday it was not {e}.", f"Today it is {e}.", f"Yesterday it was {o}."], f"きのう、{n}だった。", f"きのう is yesterday, だった says that it was so: {e}.")
        for n, e, o in [("あめ", "rain", "a stone"), ("なつ", "summer", "winter")]])
    card("g:じゃなかった", "じゃなかった", "ja nakatta", "Take じゃない and turn its ない into なかった. Everything before it stays.", ending("じゃなかった", 4, upto("g4"), dice) + ending("だった", 4, NOUNS["g4"], dice)[:2] + ending("じゃない", 4, NOUNS["g4"], dice)[1:3])

    ask = upto("g5")
    card("g:？", "ともだち？", "tomodachi?", "A name with a rising voice asks: is it one? The だ is left out, because it sounds too sure for a question.",
         [exercise("MEANING", f"{n}？", f"Is it {e}?", [f"It is {e}.", f"It is not {e}.", f"Was it {e}?"], f"{n}？", f"The voice goes up at the end, so {n}？ asks: Is it {e}?") for n, e in dice.sample(ask, 4)]
         + [exercise("WORD", f"Is it {e}?", f"{n}？", [f"{n}だ。", f"{n}じゃない。", f"{o}？"], f"{n}？", f"{n} with a rising voice asks: Is it {e}?") for (n, e), (o, _) in [(ask[1], ask[2]), (ask[8], ask[15]), (ask[-3], ask[0])]]
         + [exercise("MEANING", f"{n}だった？", f"Was it {e}?", [f"Is it {e}?", f"It was {e}.", f"Was it not {e}?"], f"{n}だった？", f"だった speaks of the past, and the rising voice asks: Was it {e}?") for n, e in [ask[14], ask[16]]])

    def answers(word, yes):
        out = []
        for i, ((n, e), (o, f)) in enumerate([(ask[1], ask[2]), (ask[0], ask[11]), (ask[-2], ask[-3]), (ask[8], ask[14]), (ask[-1], ask[3])]):
            right = f"うん、{n}だ。" if yes else f"ううん、{o}だ。" if i % 2 == 0 else f"ううん、{n}じゃない。"
            fact = f"It is {e}" if yes else f"It is {f}" if i % 2 == 0 else f"It is not {e}"
            wrong = [f"ううん、{n}だ。", f"うん、{n}じゃない。"] if yes else [f"うん、{o}だ。" if i % 2 == 0 else f"うん、{n}じゃない。", f"ううん、{n}だ。"]
            out.append(exercise("WORD", f"{n}？ {fact}. What do you answer?", right, wrong, right, f"{fact}, so the answer is {right[:-1]}. {'うん agrees' if yes else 'ううん is no'}."))
        out.append(exercise("MEANING", f"{word}。", "Yes, among friends." if yes else "No, among friends.", ["No, among friends." if yes else "Yes, among friends.", "What?", "Maybe."], f"{word}。", f"{word} is a friendly {'yes' if yes else 'no'}."))
        return out
    card("g:うん", "うん", "un", "A short nod. うん is yes for friends, はい is yes for everyone else.", answers("うん", True))
    card("g:ううん", "ううん", "uun", "Longer than うん, as if the voice shook its head. ううん is no for friends, いいえ is no for everyone else.", answers("ううん", False))

    kanji = [
        ("人", "ひと", "a person", "Two legs in the middle of a step."),
        ("木", "き", "a tree", "A trunk, a branch across it, and two more that hang down."),
        ("山", "やま", "a mountain", "Three peaks. The one in the middle is the highest."),
        ("川", "かわ", "a river", "Two banks, and the current between them."),
        ("水", "みず", "water", "One jet in the middle, and it splashes to both sides."),
        ("火", "ひ", "fire", "A flame that stands like a person, with a spark on each side."),
        ("魚", "さかな", "a fish", "A head on top, scales like a small field, and four drops below."),
        ("石", "いし", "a stone", "A cliff, and the stone that fell from it lies underneath."),
    ]
    for i, (k, kana, en, hint) in enumerate(kanji):
        rest = kanji[:i] + kanji[i + 1:]
        a, b, c = dice.sample(rest, 3)
        tell = f"{k} is {kana}, {en}."
        form, us = FORMS[i % 4]
        card(k, k, kana, f"{en[0].upper() + en[1:]}. {hint}", [
            exercise("SOUND", k, kana, [a[1], b[1], c[1]], kana, tell),
            exercise("SIGN", kana, k, [a[0], b[0], c[0]], kana, tell, en[0].upper() + en[1:]),
            exercise("MEANING", f"{k}{form}。", f"{us} {en}.", [f"{us} {a[2]}.", f"{FORMS[(i + 1) % 4][1]} {en}.", f"{us} {b[2]}."], f"{kana}{form}。", f"{tell} {WHY[form]}"),
            exercise("WORD", f"{FORMS[(i + 2) % 4][1]} {en}.", f"{k}{FORMS[(i + 2) % 4][0]}。", [f"{a[0]}{FORMS[(i + 2) % 4][0]}。", f"{k}{FORMS[(i + 3) % 4][0]}。", f"{c[0]}{FORMS[(i + 2) % 4][0]}。"], f"{kana}{FORMS[(i + 2) % 4][0]}。", tell),
        ])

    lessons = [
        lesson("g1", "It is", "You can read every sign in this village now. But signs are short, and people are not. So today we make sentences. Do not worry, the first ones are shorter than most signs.", [
            row("One word can be a whole sentence. Look into the river and say さかな, and everybody understands: it is a fish. Nobody says “it”, and nobody counts whether it is a fish or the fish.", ["g:。"], [n for n, _ in NOUNS["g1"]][:4]),
            row("If you are sure, put だ behind it. さかなだ sounds like somebody who already has it in the net. It only goes behind names of things, and among friends you may drop it.", ["g:だ"], [n for n, _ in NOUNS["g1"]][4:]),
        ]),
        lesson("g2", "It is not", "Yesterday Sota shouted さかなだ, and it was a boot. You need a way to disagree.", [
            row("Take the だ away and say じゃない instead. さかなじゃない: it is not a fish. The two never stand side by side. If you say no, だ has already left.", ["g:じゃない"], [n for n, _ in NOUNS["g2"]]),
        ]),
        lesson("g3", "It was", "Old people talk about what was. I should know. For that you need one more ending.", [
            row("だった is だ for everything that is over. なつだった: it was summer. だ may be dropped, だった may not, or nobody notices that you mean the past.", ["g:だった"], [n for n, _ in NOUNS["g3"]] + ["きのう"]),
        ]),
        lesson("g4", "It was not", "Now the last corner. With it you can say what something is, what it is not, what it was, and what it never has been.", [
            row("じゃない ends in ない. In the past that ない becomes なかった: ゆめじゃなかった, it was not a dream. So look at the end of a sentence first. There it says whether something is true, and when.", ["g:じゃなかった"], [n for n, _ in NOUNS["g4"]]),
        ]),
        lesson("g5", "Asking and answering", "Statements are fine for signs. For people you need questions, and a way to nod.", [
            row("Let your voice rise at the end, and a statement asks. ともだち？ Is it a friend? The だ stays away from such a question, it would answer it at once.", ["g:？"], [n for n, _ in NOUNS["g5"]]),
            row("うん is yes and ううん is no, for friends. The difference is only the length, so take your time with the no. With Haru you still say はい and いいえ.", ["g:うん", "g:ううん"], ["いま", "きょう"]),
        ]),
        lesson("g6", "Signs with a meaning", "You have seen them on old stones: signs that are neither ひらがな nor カタカナ. Today you find out what they want.", [
            row("The signs you know write sounds. かんじ write meanings. 木 is a tree in any language. When you read it aloud in Riverside, you say き.", ["人", "木"], ["ひと", "き"]),
            row("They are drawn, and the hand has habits: from top to bottom, from left to right, and a line across before the line that cuts it.", ["山", "川", "石"], ["やま", "かわ", "いし"]),
            row("Many have a second sound for longer words. That comes later, and always together with the word. In front of だ and じゃない they stand like any other name.", ["水", "火", "魚"], ["みず", "ひ", "さかな"]),
        ]),
    ]
    used = [w for l in lessons for w in l["words"]]
    return {
        "chapters": [{"id": "being", "title": "It is, it is not", "about": "Your first sentences: saying what something is, is not, was and was not, asking and answering, and the first eight kanji.", "kind": "SENTENCES", "lessons": lessons}],
        "cards": cards,
        "words": [{"kana": w, "meaning": (m := WORDS[w].removeprefix("a ").removeprefix("an "))[0].upper() + m[1:]} for w in dict.fromkeys(used)],
    }


def row(text, cards, words):
    return {"text": text, "cards": cards, "words": words}


def lesson(id, title, scene, rows):
    return {"id": id, "title": title, "scene": scene, "rows": rows, "words": list(dict.fromkeys(w for r in rows for w in r["words"]))}


if __name__ == "__main__":
    book = build()
    OUT.write_text(json.dumps(book, ensure_ascii=False, indent=1) + "\n")
    tasks = [t for c in book["cards"] for t in c["tasks"]]
    print(f"{len(book['cards'])} cards, {len(tasks)} exercises, {len(book['words'])} words")
