#!/usr/bin/env python3
"""Writes the book of the road to core/learn/src/main/resources/learn/stories.json: twelve short pages to read.

Each page uses only what was taught up to a chapter, and has three questions. All texts are written for this game.
Run it again after a change: tools/stories.py. It names every word that its reader cannot know yet.
"""
import json
import pathlib

import grammar as g
import special as s
from grammar import FORMS, VERBS, formed, said, show
from essential import te

HERE = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn"
s.build()

for v in VERBS:
    for t in ("いた", "いました", "いて"): formed(te(v) + t, v)
    if v in ("ある", "いらっしゃる"): continue
    for t in ("ていました", "て", "たら"): formed(s.seru(v)[:-1] + t, v); formed(s.reru(v)[:-1] + t, v)
    if VERBS[v][3] == 0:
        for t in ("ていました", "て"): formed(g.no(v)[:-2] + "され" + t, v)
    formed(te(v) + "しまった", v)
for a in s.LIKE: g.was_i(a); formed(("よさ" if a == "いい" else a[:-1]) + "そうだった", a)


def page(id, after, title, place, lines, asks): return {"id": id, "after": after, "title": title, "place": place, "lines": lines, "asks": asks}


PAGES = [
    page("r1", "places", "The quiet village", "square", [
        ("むら+は しずか+だ", "The village is quiet."), ("みせ+が ある", "There is a shop."), ("みせ+で パン+を かった", "I bought bread in the shop."), ("いぬ+が いた", "There was a dog."), ("いぬ+は パン+を たべた", "The dog ate the bread."), ("わたし+は みず+を のんだ", "I drank water."), ("いぬ+は げんき+だった", "The dog was in good spirits.")],
        [("What did the traveller buy?", "Bread", ["Meat", "A knife", "Fish"]), ("Who ate it?", "The dog", ["The traveller", "A child", "Nobody"]), ("What was left for the traveller?", "Water", ["Tea", "Half of the bread", "A cat"])]),
    page("r2", "clauses", "A house with a red door", "riverbank", [
        ("うみ+の となり+に ふるい いえ+が あった", "Beside the sea there was an old house."), ("あかい ドア+の いえ+だった", "It was a house with a red door."), ("なか+に ねこ+と とり+が いた", "Inside there were a cat and a bird."), ("ねこ+は とり+が とても すき+だった", "The cat liked the bird very much."), ("とり+は ねこ+が ぜんぜん すき+じゃなかった", "The bird did not like the cat at all."), ("わたし+は ドア+を あけた", "I opened the door."), ("とり+は そと+へ でた", "The bird went outside."), ("ねこ+は いつも そと+を みる", "The cat always looks outside.")],
        [("What colour was the door?", "Red", ["Blue", "White", "Black"]), ("Who liked whom?", "The cat liked the bird", ["The bird liked the cat", "They liked each other", "Nobody liked anybody"]), ("Why does the cat look outside?", "The bird is out there", ["It is raining", "Somebody brings fish", "The door is closed"])]),
    page("r3", "polite", "Under the stone", "lake", [
        ("きのう てがみ+を よみました", "Yesterday I read a letter."), ("てがみ+は いし+の した+に ありました", "The letter was under a stone."), ("なまえ+は ありませんでした", "There was no name."), ("てがみ+の なか+に はな+が ありました", "Inside the letter there was a flower."), ("あかい はな+でした", "It was a red flower."), ("わたし+は てがみ+を かきました", "I wrote a letter."), ("わたし+の てがみ+も いし+の した+に あります", "My letter is under the stone, too.")],
        [("Where was the letter?", "Under a stone", ["In a shop", "In the water", "On a table"]), ("What was in it?", "A flower", ["A key", "Money", "A name"]), ("What did the traveller do in the end?", "Left an answer in the same place", ["Took the stone along", "Gave the flower away", "Looked for the writer"])]),
    page("r4", "questions", "The one on the bridge", "riverbank", [
        ("あさ はし+に ひと+が いました", "In the morning there was somebody on the bridge."), ("その ひと+は そら+を みました", "That person looked at the sky."), ("ひる+も よる+も みました", "At noon as well, and at night as well."), ("そこ+に なに+が あります+か", "What is there?"), ("なにも ありません", "There is nothing."), ("どうして みます+か", "Why do you look?"), ("きのう あそこ+に ほし+が ありました", "Yesterday there was a star over there."), ("あの ほし+は どこ+です+か", "Where is that star?")],
        [("How long did the person look up?", "All day", ["Only in the morning", "Only at night", "Not at all"]), ("What is up there now?", "Nothing", ["A star", "Snow", "A bird"]), ("What is the person looking for?", "A star from yesterday", ["The moon", "Rain", "A friend"])]),
    page("r5", "joining", "Cold feet", "trail", [
        ("ふゆ+の よる+は さむい+です", "Winter nights are cold."), ("ねむかった+けど あるきました", "I was sleepy, but I walked."), ("つかれた+から やすみました", "I was tired, so I rested."), ("ひ+を つけて おちゃ+を のみました", "I lit a fire and drank tea."), ("おちゃ+を のみながら おと+を ききました", "While I drank tea, I heard a sound."), ("それ+は ねこ+でした", "It was a cat."), ("ねこ+も さむかった+です", "The cat was cold, too."), ("ねこ+と パン+を たべて ねました", "I ate bread with the cat and went to sleep.")],
        [("Why did the traveller rest?", "Out of tiredness", ["Because of the rain", "The tea was ready", "The road was closed"]), ("What made the sound?", "A cat", ["The fire", "The river", "A cart"]), ("What did the two do before they slept?", "They ate bread", ["They lit a lamp", "They sang", "They drank water"])]),
    page("r6", "doing", "The open window", "harbour", [
        ("あの いえ+の まど+は いつも あいています", "The window of that house is always open."), ("まど+の まえ+に ひと+が すわっています", "Somebody is sitting in front of the window."), ("てがみ+を かいています", "They are writing a letter."), ("ともだち+を まっています", "They are waiting for a friend."), ("ともだち+の ふね+は まだ きていません", "The friend's boat has not come yet."), ("よる+に なりました", "It has become night."), ("ひかり+が ついています", "The light is on."), ("うみ+から こえ+が きこえます", "A voice can be heard from the sea.")],
        [("What is always open?", "The window", ["The door", "The shop", "The letter"]), ("Who is expected?", "A friend", ["A doctor", "A teacher", "A customer"]), ("What happens in the end?", "Somebody calls from the sea", ["The light goes out", "The window is closed", "The letter is burned"])]),
    page("r7", "conditions", "Soup for everybody", "inn", [
        ("あめ+が ふる+と みんな うち+に います", "When it rains, everybody is at home."), ("さかな+を かわなければ なりません", "I have to buy fish."), ("まず おゆ+に しお+を いれます", "First I put salt into the hot water."), ("さかな+と やさい+を いれて まぜます", "I put in fish and vegetables and stir."), ("しお+を わすれて+は いけません", "One must not forget the salt."), ("あつかったら まちます", "If it is hot, one waits."), ("みんな+で たべたら おいしい+です", "If everybody eats it together, it is good."), ("よる+に たべて+も いい+です", "One may eat it at night, too.")],
        [("What goes into the water first?", "Salt", ["Fish", "Vegetables", "Bread"]), ("What does one do if it is too hot?", "Wait", ["Add water", "Open the window", "Eat outside"]), ("When may one eat the soup?", "At night as well", ["Only in the morning", "Only in summer", "Not before the rain stops"])]),
    page("r8", "wishes", "What do you want?", "temple", [
        ("てら+で ひと+に あいました", "I met somebody at the temple."), ("なに+が ほしい+です+か+と ききました", "I asked what they would like to have."), ("なにも ほしくない+と いいました", "They said that they wanted nothing."), ("うたいたい+けど こえ+が でません", "I want to sing, but no voice comes out."), ("いっしょに うたいましょう+と いいました", "I said: let us sing together."), ("ちいさい こえ+で うたってみました", "They tried it in a small voice."), ("とり+が きいていました", "A bird was listening."), ("いい うた+だ+と おもいました", "I thought that it was a good song.")],
        [("What did the person want to have?", "Nothing", ["A bird", "A book of songs", "Tea"]), ("What did the person want to do?", "Sing", ["Go home", "Sleep", "Pray"]), ("Who was listening?", "A bird", ["A monk", "A dog", "Nobody"])]),
    page("r9", "giving", "Three eggs", "valley", [
        ("ふたり+の こども+が いました", "There were two children."), ("たまご+が みっつ ありました", "There were three eggs."), ("ひとり+が ひとつ たべました", "One of them ate one."), ("ともだち+も ひとつ たべました", "The friend ate one, too."), ("ひとつ+は だれ+に あげます+か", "Who gets the last one?"), ("ふたり+は わたし+に くれました", "The two gave it to me."), ("わたし+は うた+を おしえてあげました", "I taught them a song."), ("とても いい たまご+でした", "It was a very good egg.")],
        [("How many eggs were there?", "Three", ["Two", "One", "Four"]), ("Who got the last one?", "The traveller", ["The older child", "The dog", "Nobody"]), ("What did the children get for it?", "A song", ["Money", "Bread", "A letter"])]),
    page("r10", "made", "The song that was too loud", "steps", [
        ("こども+が はし+の まえ+で またされていました", "A child was kept waiting in front of the bridge."), ("あめ+に ふられて ないていました", "It had been rained on, and it was crying."), ("わたし+は こども+に かさ+を もたせました", "I let the child hold my umbrella."), ("パン+を たべさせたら わらいました", "When I gave it bread to eat, it laughed."), ("せんせい+に しかられた+と いいました", "It said that the teacher had scolded it."), ("おおきい こえ+で うたった+から+です", "Because it had sung in a loud voice."), ("わたし+は いちど うたわせました", "I let it sing once."), ("いい うた+だった+から ほめました", "It was a good song, so I praised it.")],
        [("Why was the child crying?", "It had to wait in the rain", ["It had lost its umbrella", "It was hungry", "It had fallen"]), ("Who had scolded it?", "The teacher", ["The traveller", "The guard", "Its mother"]), ("What had it done?", "Sung too loudly", ["Eaten the bread", "Come late", "Crossed the bridge"])]),
    page("r11", "sure", "The guest in the night", "ashgate", [
        ("よる+に きゃく+が きた よう+です", "It seems that a guest came in the night."), ("どこ+から いらっしゃいました+か+と ききました", "I asked where they came from."), ("みなみ+から まいりました+と いいました", "They said: I come from the south."), ("さむそうだった+から おちゃ+を あげました", "They looked cold, so I gave them tea."), ("きゃく+の て+は ゆき+の よう+に しろい+です", "The hands of the guest are white like snow."), ("あさ+に なったら だれも いませんでした", "When morning came, nobody was there."), ("おちゃ+は のんでしまった よう+です", "The tea seems to have been drunk to the last drop."), ("ゆめ+だった+かもしれません", "It may have been a dream.")],
        [("Where did the guest come from?", "The south", ["The north", "The sea", "The mountain"]), ("Why was there tea?", "The guest looked cold", ["The guest asked for it", "It was morning", "The traveller was thirsty"]), ("What speaks against a dream?", "The tea is gone", ["The door is open", "There is a letter", "The hands were warm"])]),
    page("r12", "letters", "The last page", "crater", [
        ("これ+は わたし+の たび+の ほん+である", "This is the book of my journey."), ("みち+は ながかった", "The road was long."), ("おもい もの+は みんな だれか+に あげた", "Everything heavy I gave to somebody."), ("ひとり+だ+と おもっていた", "I thought that I was alone."), ("ひとり+ではない+と わかった", "I understood that I was not."), ("ともだち+ほど だいじ+な もの+は ない", "Nothing is as important as friends."), ("この ほん+は ここ+で おわる", "This book ends here."), ("たび+は まだ おわらない", "The journey does not end yet."), ("しろい かみ+が すこし ある", "There is some white paper left."), ("だれか+が かく べき+である", "Somebody should write on it.")],
        [("What happened to the heavy things?", "They were given away", ["They were lost", "They were carried to the end", "They were sold"]), ("What was the traveller wrong about?", "Being alone", ["The length of the road", "The way home", "The end of the book"]), ("What is left at the end?", "White paper", ["A map", "A key", "A song"])]),
]

LITTLE = {"あった", "きこえます", "は", "が", "を", "に", "へ", "で", "の", "も", "と", "や", "か", "な", "から", "けど", "ので", "だ", "だった", "じゃなかった", "です", "でした", "である", "ではない", "かもしれません", "よう", "べき", "ほど", "いちど", "いけません", "なりません", "ない", "いらっしゃいました", "まいりました", "ありません", "ありませんでした", "なにも", "だれも"}


def check():
    known, order, out = set(being_words()), [], []
    chapters = [c for b in ("being", "grammar", "essential", "further", "special") for c in json.loads((HERE / f"{b}.json").read_text())["chapters"]]
    upto = {}
    for c in chapters:
        known |= {w for l in c["lessons"] for w in l["words"]}
        upto[c["id"]] = set(known); order.append(c["id"])
    for p in PAGES:
        for jp, _ in p["lines"]:
            for token in jp.split(" "):
                for piece in token.split("+"):
                    if piece in LITTLE or piece in upto[p["after"]] or FORMS.get(piece) in upto[p["after"]]: continue
                    out.append((p["id"], piece, FORMS.get(piece)))
    return out


def being_words(): return ["うん", "ううん"]


if __name__ == "__main__":
    for x in check(): print("not taught:", *x)
    pages = [{**p, "lines": [{"jp": show(jp)+ "。", "kana": said(jp) + "。", "en": en} for jp, en in p["lines"]], "asks": [{"ask": q, "right": r, "wrong": w} for q, r, w in p["asks"]]} for p in PAGES]
    (HERE / "stories.json").write_text(json.dumps(pages, ensure_ascii=False, indent=1) + "\n")
    print(len(pages), "pages,", sum(len(p["lines"]) for p in pages), "sentences")
