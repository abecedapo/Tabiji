#!/usr/bin/env python3
"""Writes special expressions and advanced topics to core/learn/src/main/resources/learn/special.json:
made to and done to, best manners and accidents, how sure one is, amounts and ways, and how it is said in writing.

Works like tools/further.py and goes on where that one stops. The order of the topics follows Tae Kim's guide.
All texts, examples and exercises are written for this game. Run it again after a change: tools/special.py
"""
import json
import pathlib

import further as f
import grammar as g
from grammar import A, LIKE, MEANING, QUIET, U, VERBS, card, chapter, cap, did, ex, formed, forms, kanji, lesson, no, row, sentences
from essential import ALL, politely, stem, te

OUT = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn/special.json"
f.build()
g.CARDS.clear()
g.UNKNOWN.clear()
g.ALL_SIGNS += "作使待起寝教泣笑私先客物忘落飯心新安雲色春夏秋冬多少近遠長短重軽命紙橋旅路終門島"

VERBS |= {
    "わらう": ("laugh", "laughs", "laughed", 0), "なく": ("cry", "cries", "cried", 0), "しかる": ("scold", "scolds", "scolded", 0), "ほめる": ("praise", "praises", "praised", 1), "よぶ": ("call", "calls", "called", 0),
    "とる": ("take", "takes", "took", 0), "なくす": ("lose", "loses", "lost", 0), "いただく": ("take, humbly", "takes, humbly", "took, humbly", 0), "めしあがる": ("eat, honoured", "eats, honoured", "ate, honoured", 0),
    "おくれる": ("be late", "is late", "was late", 1), "かわる": ("change", "changes", "changed", 0),
}
LIKE |= {"おおい": "numerous", "すくない": "few", "ちかい": "near", "とおい": "far", "ながい": "long", "みじかい": "short", "おもい": "heavy", "かるい": "light"}
MEANING |= {v: "to " + VERBS[v][0] for v in ("わらう", "なく", "しかる", "ほめる", "よぶ", "とる", "なくす", "おくれる", "かわる")} | {
    "いただく": "to take or eat, said of oneself with good manners", "めしあがる": "to eat or drink, said of others with good manners", "いらっしゃる": "to be, come or go, said of others with good manners", "おっしゃる": "to say, said of others with good manners",
    "まいる": "to come or go, said of oneself with good manners", "もうす": "to be called, said of oneself with good manners", "おる": "to be somewhere, said of oneself with good manners",
    "おおい": "many, numerous", "すくない": "few", "ちかい": "near", "とおい": "far", "ながい": "long", "みじかい": "short", "おもい": "heavy", "かるい": "light, not heavy",
    "きゃく": "a guest", "さき": "the place ahead, the tip", "もの": "a thing", "こころ": "the heart, the mind", "あき": "autumn", "いのち": "life", "たび": "a journey", "たびじ": "the road of a journey", "もん": "a gate", "しま": "an island"}


def swap(*pairs):
    """Two wrong sentences for a right one: the first pair of each half that fits."""
    def spoil(jp):
        out = [jp.replace(a, b, 1) for a, b in pairs if a in jp]
        return [x for x in out if x != jp]
    return spoil


def seru(v):
    if v == "する": return formed("させる", v)
    if v == "くる": return formed("こさせる", v)
    return formed(v[:-1] + "させる" if VERBS[v][3] == 1 else no(v)[:-2] + "せる", v)


def reru(v):
    if v == "する": return formed("される", v)
    if v == "くる": return formed("こられる", v)
    return formed(v[:-1] + "られる" if VERBS[v][3] == 1 else no(v)[:-2] + "れる", v)


def sugi(w): return formed((stem(w) if w in VERBS else w[:-1] if w in LIKE else w) + "すぎる", w)


DONE = {"たべる": "eaten", "よむ": "read", "かく": "written", "のむ": "drunk", "つくる": "made", "みる": "seen", "つかう": "used", "わすれる": "forgotten", "きる": "cut", "する": "done"}
TAILS = ["", "ます", "ました", "ません", "ませんでした", "て", "た", "ない", "ている", "ています", "てください", "てくれました", "てあげました", "てもいいです", "ました"]
for v in [v for v in VERBS if v not in ("ある", "いらっしゃる")]:
    for t in TAILS:
        for h in (seru(v)[:-1], reru(v)[:-1], sugi(v)[:-1]): formed(h + t, v)
    if VERBS[v][3] == 0:
        for t in TAILS: formed(no(v)[:-2] + "され" + t, v)
    for t in TAILS: formed(seru(v)[:-1] + "られ" + t, v)
    s, plain = stem(v), v
    for t in ("やすい", "にくい", "やすいです", "にくいです", "そうです", "がち", "がちです", "すぎがちです", "つつあります", "たがっています", "たがりません"): formed(s + t, v)
    for t in ("ます", "ました", "ません", "たい"): formed(s + t, v)
    for h in ("お" + s, ):
        for t in ("になります", "になりました", "します", "しました"): formed(h + t, v)
    for t in ("しまいます", "しまいました"): formed(te(v) + t, v)
    formed(te(v)[:-1] + {"て": "ちゃった", "で": "じゃった"}[te(v)[-1]], v)
    formed(no(v) + "で", v); formed(did(v), v); formed(no(v), v); formed(te(v), v); formed(te(v) + "います", v); formed(te(v) + "いる", v)
    formed("せざる" if v == "する" else no(v)[:-2] + "ざる", v)
    formed(f.ba(v), v)
    if v != "する" and v != "くる":
        for t in ("ます", "ません"): formed(f.can(v)[:-1] + t, v)
for a in LIKE:
    h = "よさ" if a == "いい" else a[:-1]
    for t in ("すぎる", "すぎます", "すぎました", "そうです", "がっています"): formed(h + t, a)
    formed(("よ" if a == "いい" else a[:-1]) + "くない", a); formed(("よ" if a == "いい" else a[:-1]) + "く", a); formed(a, a)
for q in QUIET:
    for t in ("すぎます", "そうです"): formed(q + t, q)


def written(tasks):
    for t in tasks:
        if t["ask"] in ("WORD", "BUILD"): t["show"] = "In writing: " + t["show"]
    return tasks


def friendly(tasks):
    for t in tasks:
        if t["ask"] in ("WORD", "BUILD"): t["show"] = "Among friends: " + t["show"]
    return tasks


def made():
    a = ["たべる", "みる", "のむ", "よむ", "かく", "まつ", "はしる", "はなす", "する", "くる"]
    card("g:させる", "たべさせる", "tabesaseru", "Somebody has somebody do it. る falls off for させる, all others move to their a and add せる: のませる. する is させる, くる is こさせる.",
         forms(a, seru, lambda v: "makes somebody " + ("do it" if v == "する" else VERBS[v][0]), lambda v: [v + "せる", stem(v) + "せる"] if VERBS[v][3] else [stem(v) + "せる", v + "させる"],
               lambda v: f"{v} goes its own way: {seru(v)}." if v in ("する", "くる") else f"る falls off, させる comes on: {seru(v)}." if VERBS[v][3] == 1 else f"The last sound moves from {v[-1]} to {no(v)[-3]}, then comes せる: {seru(v)}."))
    card("g:にさせる", "こどもにたべさせる", "kodomo ni tabesaseru", "Whoever has to do it gets a に. If there is no other を in the sentence, an を will do as well: いぬをはしらせる.", politely(sentences([
        ("げん+さん+は こども+に やさい+を たべさせます", "Gen makes the child eat vegetables.", "The child makes Gen eat vegetables.", "Gen eats the vegetables of the child."), ("せんせい+は わたし+に ほん+を よませました", "The teacher made me read a book.", "I made the teacher read a book.", "The teacher read me a book."),
        ("わたし+は いぬ+を はしらせました", "I made the dog run.", "The dog made me run.", "I ran after the dog."), ("ともだち+を またせました", "I kept a friend waiting.", "I waited for a friend.", "A friend kept me waiting."), ("はる+さん+は こども+を なかせました", "Haru made the child cry.", "The child made Haru cry.", "Haru cried like a child."),
    ], "Whoever does it in the end has a に or an を.", None, swap(("べさせます", "べせます"), ("よませました", "よみせました"), ("らせました", "りせました"), ("またせました", "まつせました"), ("なかせました", "なきせました"), ("べさせます", "べるさせます"), ("よませました", "よむせました"), ("らせました", "るせました"), ("またせました", "まちせました"), ("なかせました", "なくせました")), ALL)))
    card("g:させてください", "やすませてください", "yasumasete kudasai", "The same form with て is to let: please let me. With あげる and くれる the permission is a present.", politely(sentences([
        ("ここ+で やすませてください", "Please let me rest here.", "Please rest here.", "Please do not rest here."), ("わたし+に いわせてください", "Please let me say it.", "Please say it to me.", "Please do not say it."), ("いま いかせてください", "Please let me go now.", "Please go now.", "Please do not go now."),
        ("はる+さん+は こども+を あそばせてあげました", "Haru let the children play.", "The children let Haru play.", "Haru played with the children."), ("せんせい+は わたし+を かえらせてくれました", "The teacher let me go home.", "The teacher went home for me.", "I let the teacher go home."),
    ], "させて and a present: to let somebody.", None, swap(("ませてく", "みせてく"), ("わせてく", "いせてく"), ("かせてく", "きせてく"), ("ばせてあ", "びせてあ"), ("らせてく", "りせてく"), ("せてくだ", "せるくだ"), ("せてあげ", "せるあげ"), ("せてくれ", "せるくれ")), ALL)))
    b = ["たべる", "よむ", "かく", "のむ", "つくる", "みる", "つかう", "わすれる", "きる", "する"]
    card("g:られる2", "よまれる", "yomareru", "Now the thing tells the story: it is read. る falls off for られる, all others move to their a and add れる. する becomes される.",
         forms(b, reru, lambda v: "is " + DONE[v], lambda v: [v + "られる", stem(v) + "れる"] if VERBS[v][3] else [f.can(v), v + "れる"],
               lambda v: f"する goes its own way: {reru(v)}." if v == "する" else f"る falls off, られる comes on: {reru(v)}." if VERBS[v][3] == 1 else f"The last sound moves from {v[-1]} to {no(v)[-3]}, then comes れる: {reru(v)}."))
    card("g:にられる", "ねこにたべられた", "neko ni taberareta", "Whoever did it stands in front of に. The one it was done to is what the sentence is about.", politely(sentences([
        ("さかな+は ねこ+に たべられました", "The fish was eaten by the cat.", "The cat was eaten by the fish.", "The fish ate the cat."), ("わたし+は せんせい+に ほめられました", "I was praised by the teacher.", "I praised the teacher.", "The teacher was praised by me."),
        ("こども+は げん+さん+に しかられました", "The child was scolded by Gen.", "Gen was scolded by the child.", "The child scolded Gen."), ("はる+さん+に よばれました", "I was called by Haru.", "I called Haru.", "Haru called nobody."), ("この ほん+は みんな+に よまれています", "This book is read by everybody.", "Everybody wrote this book.", "This book is for nobody."),
    ], "に shows who did it.", ["に", "を", "が"], swap(("+に ", "+を "), ("べられ", "べれ"), ("められ", "めれ"), ("かられ", "かれ"), ("ばれ", "びれ"), ("まれ", "みれ")), ("MEANING", "WORD", "GAP", "BUILD"))))
    card("g:ふられる", "あめにふられた", "ame ni furareta", "It happened to somebody else, but I am the one who suffers. Even rain can do something to a person in Japanese.", politely(sentences([
        ("あめ+に ふられました", "It rained on me, and I did not like it.", "It rained, and I was glad.", "I let it rain."), ("わたし+は ねこ+に さかな+を たべられました", "The cat ate my fish, to my sorrow.", "I ate the fish of the cat.", "I gave the cat a fish."),
        ("こども+に なかれました", "The child cried, and I had to bear it.", "I cried because of the child.", "I made the child cry."), ("だれか+に かさ+を とられました", "Somebody took my umbrella.", "I took somebody's umbrella.", "Somebody gave me an umbrella."),
    ], "It was done by others, and I have to live with it.", ["に", "が", "で"], swap(("ふられ", "ふれ"), ("べられ", "べさせ"), ("なかれ", "なかせ"), ("とられ", "とらせ"), ("+に ふられ", "+を ふられ"), ("ねこ+に さかな+を", "ねこ+を さかな+に"), ("こども+に なか", "こども+を なか"), ("だれか+に かさ+を", "だれか+を かさ+に")), ("MEANING", "WORD", "GAP", "BUILD"))))
    card("g:させられる", "たべさせられた", "tabesaserareta", "Both at once: somebody made me do it, and I had no say. Many verbs take the short way: またされる, よまされる.", politely(sentences([
        ("やさい+を たべさせられました", "I was made to eat vegetables.", "I made somebody eat vegetables.", "I was able to eat vegetables."), ("げん+さん+に またされました", "Gen kept me waiting.", "I kept Gen waiting.", "I waited with Gen."), ("せんせい+に ほん+を よまされました", "The teacher made me read a book.", "I made the teacher read a book.", "The teacher read me a book."),
        ("みんな+の まえ+で うたわされました", "I was made to sing in front of everybody.", "Everybody sang in front of me.", "I let everybody sing."),
    ], "Somebody wanted it, and it was not me.", None, swap(("べさせられ", "べられさせ"), ("またされ", "まちされ"), ("よまされ", "よみされ"), ("うたわされ", "うたいされ"), ("べさせられ", "べせられ"), ("またされ", "まつされ"), ("よまされ", "よむされ"), ("うたわされ", "うたうされ")), ALL)))
    kanji([("作", "作る", "つくる", "to make", "A person, and beside them the tool that is never where it should be."), ("使", "使う", "つかう", "to use", "A person who is sent to do something."), ("待", "待つ", "まつ", "to wait", "A road, and in front of the temple somebody waits."), ("教", "教える", "おしえる", "to teach, to tell", "An old one, a child, and a raised hand.")])
    kanji([("起", "起きる", "おきる", "to get up", "To run on the left, and oneself on the right."), ("寝", "寝る", "ねる", "to sleep", "A roof, a bed, and a hand on the blanket."), ("泣", "泣く", "なく", "to cry", "Water, and somebody who stands beside it."), ("笑", "笑う", "わらう", "to laugh", "Bamboo that bends in the wind.")])
    return chapter("made", "Made to, and done to", "To make somebody do it, to let them, and what it is like to be on the other side.", [
        lesson("x1", "Eat your vegetables", "In the kitchen behind the inn a pot stands on the fire. Beside it stands a child, and does not want to.", [
            row("Up to now everybody did their deeds themselves. With させる somebody makes somebody else do it: たべさせる, to make one eat.", ["g:させる"], []),
            row("The one who has to do it stands in front of に. The one who wants it stands in front of は and has clean hands.", ["g:にさせる"], ["なく"])], ["させる", "こさせる"]),
        lesson("x2", "Let me", "The night guard at the bridge has not slept for two days. He has practised one sentence.", [
            row("It depends on the wish. If one wants to do it, させる turns into letting: やすませてください, please let me rest. The verb stays the same, the face changes.", ["g:させてください"], [])]),
        lesson("x3", "Eaten by the cat", "The fish had a different plan for this morning.", [
            row("One can also tell it from the other end. よむ is to read, よまれる is to be read. For verbs in る it looks like can, and only the rest of the sentence tells you which it is.", ["g:られる2"], []),
            row("Who did it? に says it. さかなはねこにたべられました. The cat was asked, too, and has nothing to add.", ["g:にられる"], ["ほめる", "しかる", "よぶ"])], ["される"]),
        lesson("x4", "It always rains on me", "Otowa keeps a list of everything that the weather has done to her personally.", [
            row("あめにふられました. The rain did it, and it did it to me. English has no form for this kind of sorrow. Japanese has one for every verb.", ["g:ふられる"], ["とる"]),
            row("And the longest sorrow of all: made to do it, by somebody else. たべさせられました. Say it slowly, it helps.", ["g:させられる"], [])], ["まえで"]),
        lesson("x5", "Signs with people in them", "Look to the left side of a sign. There is often somebody standing there.", [
            row("Make, use, wait, teach.", ["作", "使", "待", "教"], []),
            row("Get up, sleep, cry, laugh. That is a whole day.", ["起", "寝", "泣", "笑"], ["わらう"])]),
    ])


def manners():
    card("g:いらっしゃる", "いらっしゃる", "irassharu", "For people one looks up to there are other verbs. いらっしゃる is いる, いく and くる at once, めしあがる is to eat, おっしゃる is to say.", politely(sentences([
        ("せんせい+は いらっしゃいます+か", "Is the teacher in?", "Did the teacher leave?", "Are you no teacher?"), ("どこ+から いらっしゃいました+か", "Where do you come from?", "Where am I going?", "Who comes from there?"), ("おちゃ+を めしあがります+か", "Will you have some tea?", "Do I get some tea?", "Who made this tea?"),
        ("せんせい+は なん+と おっしゃいました+か", "What did the teacher say?", "What did you tell the teacher?", "What is the teacher called?"), ("どうぞ めしあがってください", "Please help yourself to the food.", "Please do not eat it.", "I am going to eat it."),
    ], "High words are for others, never for oneself.", None, swap(("いらっしゃい", "いらっしゃる"), ("めしあがり", "めしあがる"), ("おっしゃい", "おっしゃる"), ("めしあがって", "めしあがりて"), ("いらっしゃいま", "まいりま"), ("めしあがり", "めしあがい"), ("おっしゃいま", "おっしゃりま"), ("めしあがって", "めしあがんで")), ALL)))
    card("g:おになる", "およみになる", "oyomi ni naru", "Any other verb can be lifted up: お in front, ます off, になる behind. It sounds as if the deed simply came about.", politely(sentences([
        ("せんせい+が ほん+を およみになりました", "The teacher read the book, sir.", "I read the book to the teacher.", "The teacher sold the book."), ("もう おかえりになりました+か", "Have you gone home already, madam?", "Did I go home already?", "Do they still want to go home?"), ("この ふね+を おつかいになります+か", "Will you use this boat, sir?", "Shall I use this boat?", "Was this boat sold?"),
        ("せんせい+は もう おやすみになりました", "The teacher has gone to rest, sir.", "The teacher never rests.", "The teacher woke me up."),
    ], "お and になる lift up what others do.", None, swap(("およみ", "よみ"), ("おかえり", "かえり"), ("おつかい", "つかい"), ("おやすみ", "やすみ"), ("になり", "をなり")), ALL)))
    card("g:いただく", "いただく", "itadaku", "For oneself one takes the low words: いただく for eating and getting, まいる for いく and くる, もうす for one's name, おる for いる.", politely(sentences([
        ("わたし+は げん+と もうします", "My name is Gen.", "I am talking to Gen.", "Gen does not say who I am."), ("わたし+は みなみ+から まいりました", "I come from the south.", "I am going to the south.", "The south is far from me."), ("おちゃ+を いただきます", "I gladly take some tea.", "I give you some tea.", "I do not drink tea."),
        ("あした まいります", "I will come tomorrow.", "Please come tomorrow.", "I came yesterday."), ("わたし+は ここ+に おります", "I am here.", "I was never here.", "You may stay here."),
    ], "Low words are for oneself.", None, swap(("もうします", "おっしゃいます"), ("まいりました", "いらっしゃいました"), ("いただきます", "めしあがります"), ("まいります", "いらっしゃいます"), ("おります", "いらっしゃいます"), ("もうします", "もうします+です"), ("まいりました", "まいるました"), ("いただきます", "いただくます"), ("まいります", "まいるます"), ("おります", "おるます")), ALL)))
    card("g:おする", "おもちします", "omochi shimasu", "お in front, ます off, and します behind: I do it, and I do it for you. So it never fits what somebody else does.", politely(sentences([
        ("かさ+を おもちします", "I will carry the umbrella for you.", "Carry my umbrella, please.", "You have an umbrella."), ("わたし+が おてつだいします", "I will help you.", "Please help me.", "You helped me."), ("ここ+で おまちします", "I will wait for you here.", "Please wait for me here.", "Nobody waits here."), ("わたし+が みなさん+を およびします", "I will call everybody for you.", "Everybody will call me.", "Please call everybody."),
    ], "お and します: I do it for you.", None, swap(("おもち", "おもつ"), ("おてつだい", "おてつだう"), ("おまち", "おまつ"), ("および", "およぶ"), ("おもちし", "おもちに"), ("おてつだいし", "おてつだいに"), ("おまちし", "おまちに"), ("およびし", "およびに")), ALL)))
    card("g:てしまう", "わすれてしまった", "wasurete shimatta", "て and しまう: done, and it cannot be undone. Most of the time somebody is sorry. With food it can also mean: to the last crumb.", politely(sentences([
        ("かぎ+を なくしてしまいました", "I have lost the key, alas.", "I found the key again.", "I am still looking for the key."), ("なまえ+を わすれてしまいました", "I have forgotten the name, I am sorry.", "I remember the name well.", "I will never forget the name."), ("ぜんぶ たべてしまいました", "I have eaten it all up.", "I have eaten nothing.", "I want to eat it all."),
        ("いし+が おちてしまいました", "The stone has fallen, what a pity.", "The stone will fall soon.", "I threw the stone."), ("ふね+は もう いってしまいました", "The boat is already gone, too bad.", "The boat has come back.", "The boat waits for us."),
    ], "てしまう: done, and no way back.", None, swap(("くしてしまい", "くすしまい"), ("れてしまい", "れるしまい"), ("べてしまい", "べるしまい"), ("ちてしまい", "ちるしまい"), ("ってしまい", "くしまい"), ("てしまい", "たしまい")), ALL)))
    card("g:ちゃう", "わすれちゃった", "wasurechatta", "Among friends てしまった is too long. てしまった becomes ちゃった, でしまった becomes じゃった.", friendly(sentences([
        ("さかな+を たべちゃった", "Oops, I ate the fish.", "I want to eat the fish.", "I did not eat the fish."), ("かさ+を わすれちゃった", "Oops, I forgot the umbrella.", "I must not forget the umbrella.", "I took the umbrella."), ("おちゃ+を のんじゃった", "Oops, I drank the tea.", "I am drinking the tea.", "I cannot drink the tea."), ("もう ねちゃった", "He is fast asleep already.", "He is not asleep yet.", "He has to sleep."), ("もう よんじゃった", "I have read it already, sorry.", "I have to read it now.", "I cannot read it yet."),
    ], "The short sister of てしまった.", None, swap(("べちゃった", "べじゃった"), ("れちゃった", "れじゃった"), ("ねちゃった", "ねじゃった"), ("んじゃった", "んちゃった"), ("べちゃった", "べてちゃった"), ("れちゃった", "れてちゃった"), ("ねちゃった", "ねてちゃった"), ("んじゃった", "んでじゃった")), ALL)))
    kanji([("私", "私", "わたし", "I", "Grain on the left, an arm on the right: this is mine."), ("先", "先", "さき", "the place ahead", "Somebody who runs in front. A せんせい starts with this sign, because a teacher was there before you."), ("客", "客", "きゃく", "a guest", "Under a roof, everyone with their own story."), ("物", "物", "もの", "a thing", "A cow on the left. Once that was the most important thing.")])
    kanji([("忘", "忘れる", "わすれる", "to forget", "Lost above, a heart below."), ("落", "落ちる", "おちる", "to fall", "Grass and water, and something comes down."), ("飯", "ご飯", "ごはん", "a meal", "Food on the left, and something to bend over it."), ("心", "心", "こころ", "the heart", "Four strokes, and none of them touches another.")])
    return chapter("manners", "Best manners, and accidents", "How one speaks up to others and down about oneself, and what one says when something went wrong.", [
        lesson("x6", "Up", "In front of the great gate at Kiyose even the ravens lower their voices.", [
            row("Japanese has stairs. For what a guest or a teacher does, one takes the upper verbs. いらっしゃいます: they are here, or they come, or they go.", ["g:いらっしゃる"], ["いらっしゃる", "めしあがる", "おっしゃる"]),
            row("And where there is no upper verb, one builds one: およみになります. The お does the bowing.", ["g:おになる"], [])], ["いらっしゃいます", "いらっしゃいました", "おっしゃいました", "めしあがります", "めしあがって", "めしあがってください"]),
        lesson("x7", "And down", "The innkeeper talks about the emperor and about herself in one breath. One of them gets smaller with every word.", [
            row("For oneself one goes down the stairs. いただきます: everybody says it before a meal, and it means no more than this: I take it, gratefully.", ["g:いただく"], ["いただく", "まいる", "もうす", "おる"]),
            row("What one does for others is built with します: おもちします. I carry it, and it is for you.", ["g:おする"], [])], ["もうします", "まいります", "まいりました", "いただきます", "おります"]),
        lesson("x8", "Oh no", "Something falls. Then it is quiet for a moment. Then somebody says a word that ends in しまいました.", [
            row("The deed is done, and the て holds a sigh: わすれてしまいました.", ["g:てしまう"], ["なくす"]),
            row("Between friends nobody has time for so much sigh: わすれちゃった. The speed says that it is only half as bad.", ["g:ちゃう"], [])], []),
        lesson("x9", "Signs for a visit", "Whoever can read these eight may come in.", [
            row("I, the way ahead, a guest, and a thing that the guest brings along.", ["私", "先", "客", "物"], ["さき", "きゃく", "もの"]),
            row("Forgotten, fallen, a meal, and a heart that forgives it all.", ["忘", "落", "飯", "心"], ["こころ"])]),
    ])


def sure():
    card("g:かもしれない", "あめかもしれない", "ame kamoshirenai", "かもしれない: it may be so, and it may be otherwise. It simply follows. Not even a だ stands between a name and かも.", politely(sentences([
        ("あした+は あめ+かもしれません", "It may rain tomorrow.", "It will certainly rain tomorrow.", "It did not rain."), ("はる+さん+は くる+かもしれません", "Haru may come.", "Haru has to come.", "Haru never comes."), ("この くすり+は たかい+かもしれません", "This medicine may be expensive.", "This medicine is surely cheap.", "This medicine was expensive."), ("かぎ+は うち+に ある+かもしれません", "The key may be at home.", "The key is not at home.", "The key has to stay at home."),
    ], "かもしれません: perhaps.", None, swap(("+かもしれ", "+だ+かもしれ"), ("+かもしれません", "+かもしれます")), ALL)))
    card("g:でしょう", "さむいでしょう", "samui deshou", "でしょう: I expect so. Among friends it is だろう. It is what the weather report says, so that nobody can complain.", politely(sentences([
        ("あした+は さむい+でしょう", "It will probably be cold tomorrow.", "It was cold yesterday.", "It must not be cold tomorrow."), ("げん+さん+は ねている+でしょう", "Gen is probably asleep.", "Gen is surely still at work.", "Gen wants to sleep."), ("それ+は ゆき+でしょう", "That is probably snow.", "That is not snow.", "I hope for snow."), ("だれも いない+でしょう", "There is probably nobody there.", "Somebody is surely there.", "Nobody may go there."),
    ], "でしょう: I expect so.", None, swap(("+でしょう", "+だ+でしょう"), ("+でしょう", "+でしょう+です")), ALL)))
    card("g:はず", "くるはず", "kuru hazu", "はず: by all that I know, it has to be so. It is a thing, so です follows, and が ない makes it impossible.", politely(sentences([
        ("ふね+は きょう くる はず+です", "The boat should come today.", "The boat must not come today.", "The boat came yesterday."), ("かぎ+は ここ+に ある はず+です", "The key ought to be here.", "The key may not stay here.", "The key was never here."), ("あの みせ+は やすい はず+です", "That shop should be cheap.", "That shop is not cheap at all.", "That shop wants to be cheap."),
        ("はる+さん+は しっている はず+です", "Haru ought to know it.", "Haru wants to know it.", "Haru does not know it."), ("げん+さん+が くる はず+が ない+です", "There is no way that Gen comes.", "Gen ought to come.", "Gen does not have to come."),
    ], "はず: so it should be, as far as I know.", None, swap((" はず+です", "+の はず+です"), (" はず+です", " はずます"), (" はず+が", "+の はず+が"), (" はず+が", " はず+を")), ALL)))
    card("g:そうだ1", "おいしそう", "oishisou", "It looks so. い falls off for そう, and verbs lose their ます: ふりそう. いい becomes よさそう. One has not tried it yet.", politely(sentences([
        ("この パン+は おいしそうです", "This bread looks delicious.", "This bread is delicious, they say.", "This bread was delicious."), ("あめ+が ふりそうです", "It looks as if it will rain.", "It rains, they say.", "It has rained."), ("あの ひと+は げんきそうです", "That person looks well.", "That person is well, they say.", "That person is not well."), ("いし+が おちそうです", "The stone looks as if it will fall.", "The stone fell, they say.", "The stone cannot fall."), ("この みち+は よさそうです", "This road looks good.", "This road is good, they say.", "This road is not good."),
    ], "It looks so, nobody has tried it.", None, swap(("おいしそう", "おいしいそう"), ("ふりそう", "ふるそう"), ("げんきそう", "げんきだそう"), ("おちそう", "おちるそう"), ("よさそう", "いいそう"), ("おいしそう", "おいしくそう"), ("ふりそう", "ふってそう"), ("げんきそう", "げんきなそう"), ("おちそう", "おちてそう"), ("よさそう", "よくそう")), ALL)))
    card("g:そうだ2", "おいしいそうだ", "oishii sou da", "They say. Here the whole sentence stays as it is, and そうです follows. おいしそう I see, おいしいそう I heard.", politely(sentences([
        ("あした+は ゆき+だ+そうです", "They say that it will snow tomorrow.", "It looks like snow tomorrow.", "I hope that it snows tomorrow."), ("あの みせ+は おいしい+そうです", "They say that the food in that shop is good.", "The food in that shop looks good.", "The food in that shop is not good."), ("げん+さん+は もう かえった+そうです", "They say that Gen has gone home already.", "Gen looks as if he will go home.", "Gen wants to go home."), ("この てら+は とても ふるい+そうです", "They say that this temple is very old.", "This temple looks very old.", "This temple is not very old."),
    ], "They say so. The sentence before it stays whole.", None, swap(("ゆき+だ+そう", "ゆき+そう"), ("おいしい+そう", "おいし+そう"), ("かえった+そう", "かえり+そう"), ("ふるい+そう", "ふる+そう"), ("+そうです", "+の+そうです")), ALL)))
    card("g:らしい", "いしゃらしい", "isha rashii", "らしい: from all I hear, it is so. I was not there myself. It follows names directly, without a だ.", politely(sentences([
        ("あの ひと+は いしゃ+らしいです", "From what I hear, that person is a doctor.", "That person wants to be a doctor.", "That person is no doctor."), ("はる+さん+は こない+らしいです", "From what I hear, Haru is not coming.", "Haru does not want to come.", "Haru will surely come."), ("あそこ+は さむい+らしいです", "From what I hear, it is cold over there.", "It was never cold over there.", "I like the cold over there."), ("ふね+は もう でた+らしいです", "From what I hear, the boat has left already.", "The boat should leave now.", "The boat has not left yet."),
    ], "らしい: so I hear.", None, swap(("+らしいです", "+だ+らしいです"), ("+らしいです", "+の+らしいです")), ALL)))
    card("g:みたい", "ゆめみたい", "yume mitai", "みたい and のよう both say: like. みたい stands right behind the name, よう needs a の. In front of a verb both take に.", politely(sentences([
        ("これ+は ゆめ+みたいです", "This is like a dream.", "This was a dream.", "I want to dream this."), ("とり+みたい+に うたいます", "She sings like a bird.", "She sings to a bird.", "The bird does not sing."), ("ゆき+の よう+に しろい+です", "It is white like snow.", "The snow is not white.", "It is whiter than snow."), ("だれか いる よう+です", "There seems to be somebody.", "There should be somebody.", "There is nobody."), ("こども+みたい+な ひと+です", "It is a person who is like a child.", "It is the child of that person.", "It is a person with a child."),
    ], "Like that, or so it seems.", None, swap(("ゆめ+みたい", "ゆめ+の+みたい"), ("とり+みたい+に", "とり+の+みたい+に"), ("+の よう+に", " よう+に"), ("いる よう+です", "いる+の よう+です"), ("こども+みたい+な", "こども+みたい+の"), ("ゆめ+みたい", "ゆめ+だ+みたい"), ("とり+みたい+に", "とり+みたい+を"), ("+の よう+に", "+の よう+な"), ("いる よう+です", "います よう+です"), ("こども+みたい+な", "こども+の+みたい+な")), ALL)))
    kanji([("春", "春", "はる", "spring", "Three layers of green, and the sun gets under them."), ("夏", "夏", "なつ", "summer", "Somebody drags their feet, because it is hot."), ("秋", "秋", "あき", "autumn", "Grain, and fire beside it."), ("冬", "冬", "ふゆ", "winter", "Slow steps, and two drops of ice.")])
    kanji([("新", "新しい", "あたらしい", "new", "A tree, an axe, and the smell of fresh wood."), ("安", "安い", "やすい", "cheap", "A woman under a roof: all is calm, and calm costs little."), ("雲", "雲", "くも", "a cloud", "Rain above, and something that drifts below."), ("色", "色", "いろ", "a colour", "Somebody bends over something bright.")])
    return chapter("sure", "How sure, and what one hears", "Perhaps, probably, it should be, it looks like it, they say, and it is like a dream.", [
        lesson("x10", "Perhaps", "The old man at the jetty knows tomorrow's weather. He has two words for it.", [
            row("かもしれません: one cannot know. It is the most honest ending in the language.", ["g:かもしれない"], []),
            row("でしょう is more certain, and it still leaves the back door open.", ["g:でしょう"], [])], ["かもしれません", "でしょう", "いない"]),
        lesson("x11", "By all that I know", "The boat should have been here an hour ago. The timetable says so. The sea has not read it.", [
            row("はず is what follows from everything one knows. If it turns out differently, one was not wrong. The world was.", ["g:はず"], [])], ["はず", "ない"]),
        lesson("x12", "I see it, I hear it", "Two old women in front of a bakery. One looks through the window. The other one has heard something.", [
            row("The eyes say it with the short form: おいしそう. The い has gone, there was no time for it.", ["g:そうだ1"], []),
            row("The ears say it with the whole word: おいしいそうです. One small い decides whether you have seen the bread or only heard of it.", ["g:そうだ2"], [])], ["そう", "かえった"]),
        lesson("x13", "People say", "Nobody in Komori gossips. They only pass on what they have heard.", [
            row("らしい is the voice for it: I have it from others, and I believe it more or less.", ["g:らしい"], [])], ["らしい", "こない", "でた"]),
        lesson("x14", "Like a dream", "White as what? Quiet as what? Whoever tells a story needs this lesson.", [
            row("みたい is easy: put it behind the name. のように is its elder brother, and it likes to be in books.", ["g:みたい"], [])], ["みたい", "よう", "いる"]),
        lesson("x15", "Signs for the sky and the year", "Four for the year, and four for what one sees of it.", [
            row("Spring, summer, autumn, winter.", ["春", "夏", "秋", "冬"], ["あき"]),
            row("New, cheap, a cloud, a colour.", ["新", "安", "雲", "色"], [])]),
    ])


def amounts():
    card("g:だけ", "ひとつだけ", "hitotsu dake", "だけ: this much, and no more. It stands behind what it limits, and が and を often leave when it comes.", politely(sentences([
        ("ひとつ+だけ ください", "Only one, please.", "One more, please.", "Everything, please."), ("みず+だけ のみました", "I drank only water.", "I drank everything but water.", "I drank no water."), ("わたし+だけ+が しっています", "Only I know it.", "Everyone knows it but me.", "I only know myself."), ("みている+だけ+です", "I am only looking.", "I can see only one.", "I have to look."),
    ], "だけ: only this.", None, swap(("ひとつ+だけ", "だけ+ひとつ"), ("みず+だけ", "だけ+みず"), ("わたし+だけ+が", "だけ+わたし+が"), ("みている+だけ", "だけ+みている"), ("+だけ", "+しか")), ALL)))
    card("g:しか", "みずしかない", "mizu shika nai", "しか always wants a no at the end: nothing but this. だけ is happy with it, しか would have liked more.", politely(sentences([
        ("みず+しか ありません", "There is nothing but water.", "There is no water.", "There is water, and more."), ("ひとり+しか きませんでした", "Only one person came.", "Nobody came.", "More than one person came."), ("ねこ+しか いません", "There is nobody but a cat.", "There is no cat.", "There is a cat, and others."), ("ゆき+しか みえません", "One sees nothing but snow.", "One sees no snow.", "One sees snow, and more."),
    ], "しか and a no: nothing but.", None, swap(("ありません", "あります"), ("きませんでした", "きました"), ("いません", "います"), ("みえません", "みえます"), ("+しか", "+だけ+を")), ALL)))
    v = ["たべる", "のむ", "はなす", "はたらく", "ねる", "たかい", "あつい", "おおきい", "しずか"]
    card("g:すぎる", "たべすぎる", "tabesugiru", "すぎる goes past the mark. Verbs lose their ます, い words their い: たべすぎる, たかすぎる. The result is a verb.",
         forms(v, sugi, lambda w: (VERBS[w][1] + " too much") if w in VERBS else "is too " + (LIKE | QUIET)[w], lambda w: [w + "なすぎる", w + "にすぎる"] if w in QUIET else [w + "すぎる", (te(w) if w in VERBS else w[:-1] + "く") + "すぎる"], lambda w: (f"Take ます off and put すぎる on: {sugi(w)}." if w in VERBS else f"い falls off, すぎる comes on: {sugi(w)}." if w in LIKE else f"It follows directly: {sugi(w)}.")) + politely(sentences([
        ("この くるま+は たかすぎます", "This car is too expensive.", "This car is not expensive.", "This car was expensive once."), ("みず+が つめたすぎます", "The water is too cold.", "The water is not cold.", "The water was cold."), ("げん+さん+は はたらきすぎます", "Gen works too much.", "Gen works too little.", "Gen wants to work."),
    ], "すぎる: past the mark.", None, swap(("たかすぎ", "たかいすぎ"), ("つめたすぎ", "つめたいすぎ"), ("らきすぎ", "らくすぎ"), ("たかすぎ", "たかくすぎ"), ("つめたすぎ", "つめたくすぎ"), ("らきすぎ", "らいてすぎ")), ALL)))
    card("g:やすい", "よみやすい、よみにくい", "yomiyasui, yominikui", "Take ます off. やすい is easy to do, にくい is hard to do. Both behave like any い word.", politely(sentences([
        ("この ほん+は よみやすいです", "This book is easy to read.", "This book is hard to read.", "This book is cheap."), ("この みち+は あるきにくいです", "This road is hard to walk on.", "This road is easy to walk on.", "Nobody walks on this road."), ("かんじ+は わすれやすいです", "Kanji are easy to forget.", "Kanji are hard to forget.", "I have forgotten all kanji."), ("この くすり+は のみにくいです", "This medicine is hard to swallow.", "This medicine is easy to swallow.", "Nobody drinks this medicine."), ("はなしやすい ひと+です", "It is a person who is easy to talk to.", "It is a person who is hard to talk to.", "It is a person who talks a lot."),
    ], "やすい is easy to do, にくい is hard.", None, swap(("やすい", "にくい"), ("にくい", "やすい"), ("よみやすい", "よむやすい"), ("あるきにくい", "あるくにくい"), ("わすれやすい", "わすれるやすい"), ("のみにくい", "のむにくい"), ("はなしやすい", "はなすやすい")), ALL)))
    card("g:より", "ねこよりおおきい", "neko yori ookii", "より is the mark one measures from: than the cat. The side that wins may have a のほう: this side of the two.", politely(sentences([
        ("いぬ+は ねこ+より おおきい+です", "The dog is bigger than the cat.", "The cat is bigger than the dog.", "The dog is as big as the cat."), ("きのう+より さむい+です", "It is colder than yesterday.", "Yesterday it was colder.", "It is as cold as yesterday."), ("ふね+の ほう+が はやい+です", "The boat is the faster one.", "The boat is not fast.", "The boat is the slower one."), ("パン+より ごはん+の ほう+が すき+です", "I like rice better than bread.", "I like bread better than rice.", "I like neither rice nor bread."),
    ], "より is than. What stands before it has lost.", None, swap(("ねこ+より", "ねこ+に"), ("きのう+より", "きのう+が"), ("+の ほう+が はやい", " ほう+が はやい"), ("パン+より", "パン+が"), ("いぬ+は ねこ+より おおきい", "より+いぬ+は ねこ おおきい"), ("きのう+より", "より+きのう"), ("+の ほう+が はやい", "+の ほう+を はやい"), ("+の ほう+が すき", " ほう+が すき")), ALL)))
    card("g:ほど", "きのうほどさむくない", "kinou hodo samukunai", "ほど with a no: not as much as. It is the kinder way to compare, because nobody loses by name.", politely(sentences([
        ("きょう+は きのう+ほど さむくない+です", "Today is not as cold as yesterday.", "Today is colder than yesterday.", "Yesterday was not cold."), ("げん+さん+ほど つよい ひと+は いません", "Nobody is as strong as Gen.", "Gen is not strong.", "Many are stronger than Gen."), ("わたし+は はる+さん+ほど はやく はしれません", "I cannot run as fast as Haru.", "Haru cannot run as fast as I.", "I run faster than Haru."), ("みず+ほど だいじ+な もの+は ありません", "Nothing is as important as water.", "Water is not important.", "Many things are more important than water."),
    ], "ほど and a no: not as much as.", None, swap(("さむくない+です", "さむい+です"), ("いません", "います"), ("はしれません", "はしれます"), ("ありません", "あります"), ("+ほど", "+ほど+を")), ALL)))
    card("g:ほうがいい", "やすんだほうがいい", "yasunda hou ga ii", "The past and ほうがいい: this side of the two is better, so you had better do it. For a no the plain ない is enough.", politely(sentences([
        ("すこし やすんだ ほう+が いい+です", "You had better rest a little.", "You must not rest.", "It was good to rest."), ("いかない ほう+が いい+です", "You had better not go.", "You had better go.", "I do not want to go."), ("くすり+を のんだ ほう+が いい+です", "You had better take the medicine.", "The medicine tasted good.", "You had better not take the medicine."), ("はやく ねた ほう+が いい+です", "You had better go to bed early.", "You slept well.", "You do not have to sleep."),
    ], "ほうがいい: that would be better.", None, swap((" ほう+が", "+の ほう+が"), ("+が いい+です", "+を いい+です")), ALL)))
    card("g:ないで", "たべないで", "tabenai de", "ないで: without doing it. In books it is ずに: たべずに. The deed behind it was done all the same.", politely(sentences([
        ("たべないで ねました", "I went to bed without eating.", "I ate and went to bed.", "I did not sleep, I ate."), ("かさ+を もたないで でました", "I went out without an umbrella.", "I went out with an umbrella.", "I did not go out."), ("ねないで はたらきました", "I worked without sleeping.", "I slept and then worked.", "I did not work, I slept."), ("みないで かきました", "I wrote it without looking.", "I saw it and wrote it down.", "I did not write what I saw."),
    ], "ないで: without doing it.", None, swap(("ないで", "ないに"), ("ないで", "なくで")), ALL)))
    card("g:まま", "あけたまま", "aketa mama", "The past and まま: it was left like that, and life went on. The window is still open, and nobody has done anything about it.", politely(sentences([
        ("まど+を あけた まま ねました", "I slept with the window open.", "I opened the window after sleeping.", "I closed the window and slept."), ("ひかり+を つけた まま でました", "I went out and left the light on.", "I put out the light and went.", "I went out to get a light."), ("たった まま たべました", "I ate standing up.", "I stood up after eating.", "I sat down to eat."), ("かさ+を もった まま ねました", "I fell asleep with the umbrella in my hand.", "I slept without an umbrella.", "I put the umbrella away and slept."),
    ], "まま: it stayed as it was.", None, swap(("あけた まま", "あけて まま"), ("つけた まま", "つけて まま"), ("たった まま", "たって まま"), ("もった まま", "もって まま"), ("あけた まま", "あけます まま"), ("つけた まま", "つけます まま"), ("たった まま", "たちます まま"), ("もった まま", "もちます まま")), ALL)))
    card("g:ばかり", "たべたばかり", "tabeta bakari", "ばかり behind the past: only just. Behind a name or a て: nothing but that, and it is getting on somebody's nerves.", politely(sentences([
        ("いま たべた ばかり+です", "I have only just eaten.", "I have not eaten for long.", "I am about to eat."), ("ふね+は でた ばかり+です", "The boat has only just left.", "The boat will leave soon.", "The boat left long ago."), ("さかな+ばかり たべます", "He eats nothing but fish.", "He has just eaten fish.", "He eats everything but fish."), ("げん+さん+は あそんで+ばかり います", "Gen does nothing but play.", "Gen has just played.", "Gen never plays."),
    ], "Only just, or nothing but.", None, swap(("たべた ばかり", "たべて ばかり"), ("でた ばかり", "でて ばかり"), ("さかな+ばかり", "ばかり+さかな"), ("あそんで+ばかり", "あそんだ+ばかり"), ("たべた ばかり", "たべます ばかり"), ("でた ばかり", "でます ばかり"), ("さかな+ばかり", "さかな+に+ばかり"), ("あそんで+ばかり", "あそび+ばかり")), ALL)))
    kanji([("多", "多い", "おおい", "many", "One evening, and then another evening."), ("少", "少ない", "すくない", "few", "Small, and then something is taken away as well."), ("近", "近い", "ちかい", "near", "A road, and an axe that is within reach."), ("遠", "遠い", "とおい", "far", "A long robe on a long road.")])
    kanji([("長", "長い", "ながい", "long", "Hair that flies in the wind."), ("短", "短い", "みじかい", "short", "An arrow and a bean. Both are short."), ("重", "重い", "おもい", "heavy", "Boxes on boxes, and nobody can lift them."), ("軽", "軽い", "かるい", "light", "A car that hardly touches the ground.")])
    return chapter("amounts", "How much, and which way", "Only, nothing but, too much, easier, harder, better than, and how it was left behind.", [
        lesson("x16", "Only", "On the shelf there is one single egg. Two people look at it. One is pleased.", [
            row("だけ: only this, and it is enough.", ["g:だけ"], []),
            row("しか: nothing but this. It cannot do without a no: みずしかありません. You can hear the empty shelf.", ["g:しか"], [])], ["だけ", "しか", "きませんでした", "みえません"]),
        lesson("x17", "Too much", "The festival is over. Everybody lies on the grass and says words that end in すぎた.", [
            row("すぎる is to go past. Past the station, past midnight, past the third bowl.", ["g:すぎる"], [])]),
        lesson("x18", "Easy to say", "Kaji hands you a hammer. Mochiyasui, he says, easy to hold. Then he hands you the anvil.", [
            row("やすい you know as cheap. Behind a verb it means that the deed costs little effort. にくい is the opposite, and it has a grim sound for good reason.", ["g:やすい"], [])], []),
        lesson("x19", "This or that", "Two doors, two soups, two roads. Somebody always asks which is better.", [
            row("より is the mark on the measuring stick. ねこより: measured from the cat.", ["g:より"], []),
            row("ほど with a no is for polite people. Nobody is worse, one is only not as cold as the other.", ["g:ほど"], ["もの"]),
            row("And ほうがいい is advice. The past is not a mistake: one looks at the better day, when it was already done.", ["g:ほうがいい"], [])], ["より", "ほう", "ほど", "さむくない", "だいじな"]),
        lesson("x20", "Left like that", "The door stands open, the lamp is on, the tea is still warm. Nobody is at home.", [
            row("ないで is without. たべないでねました: a sad evening in one word.", ["g:ないで"], []),
            row("まま is as it was. あけたまま: opened, and left that way.", ["g:まま"], []),
            row("And ばかり: hardly over, or never anything else.", ["g:ばかり"], [])], ["まま", "ばかり"]),
        lesson("x21", "Signs to measure with", "Many, few, near, far. With these eight one can describe any road.", [
            row("Many, few, near, far.", ["多", "少", "近", "遠"], ["おおい", "すくない", "ちかい", "とおい"]),
            row("Long, short, heavy, light.", ["長", "短", "重", "軽"], ["ながい", "みじかい", "おもい", "かるい"])]),
    ])


def letters():
    card("g:である", "てらである", "tera de aru", "On stones and in books だ becomes である, and じゃない becomes ではない. It sounds as if nobody in particular were talking.", written(sentences([
        ("ここ+は ふるい てら+である", "This is an old temple.", "This was an old temple.", "This is no old temple."), ("これ+は うそ+ではない", "This is not a lie.", "This is a lie.", "This was a lie once."), ("この むら+は しずか+であった", "This village was quiet.", "This village is quiet.", "This village was never quiet."), ("みず+は いのち+である", "Water is life.", "Water has no life.", "Life was water."),
    ], "である is だ in its Sunday best.", None, swap(("+である", "+だ+である"), ("+ではない", "+だ+ではない"), ("+であった", "+だ+であった"), ("+である", "+で+です"), ("+ではない", "+であない"), ("+であった", "+であるた")), ALL)))
    card("g:べき", "いくべき", "iku beki", "べき: it is right to do it, so one should. It follows the plain verb, and for the no it says ではありません, or in short ではない.", politely(sentences([
        ("はやく ねる べき+です", "You should go to bed early.", "You may go to bed early.", "You went to bed early."), ("うそ+を いう べき+ではありません", "One should not tell lies.", "One has to tell lies.", "Nobody tells lies."), ("せんせい+に きく べき+です", "You should ask the teacher.", "The teacher should ask you.", "You asked the teacher."), ("この ほん+を よむ べき+です", "You should read this book.", "This book was read.", "You need not read this book."),
    ], "べき: it would be right to do so.", None, swap(("ねる べき", "ねて べき"), ("いう べき", "いって べき"), ("きく べき", "きいて べき"), ("よむ べき", "よんで べき"), ("ねる べき", "ねた べき"), ("いう べき", "いった べき"), ("きく べき", "きいた べき"), ("よむ べき", "よんだ べき")), ALL)))
    card("g:さえ", "こどもさえ", "kodomo sae", "さえ: even this one, of all things. With ば at the end it turns around: if only this is there, it is enough.", politely(sentences([
        ("こども+さえ しっています", "Even a child knows it.", "Only the child knows it.", "The child does not know it."), ("みず+さえ ありません", "There is not even water.", "There is only water.", "There is water as well."), ("なまえ+さえ かけません", "He cannot even write his name.", "He writes only his name.", "He can write more than his name."), ("げん+さん+さえ わらいました", "Even Gen laughed.", "Only Gen laughed.", "Gen did not laugh at all."), ("これ+さえ あれば いい+です", "If only I have this, all is well.", "Even this is not good.", "This is good as well."),
    ], "さえ: even, or if only.", None, swap(("+さえ", "+が+さえ"), ("+さえ", "+さえ+を")), ALL)))
    card("g:がち", "わすれがち", "wasuregachi", "Take ます off and put がち on: it happens more often than one would like. Good habits never get a がち.", politely(sentences([
        ("げん+さん+は わすれがちです", "Gen tends to forget things.", "Gen never forgets anything.", "Gen wants to forget."), ("ふゆ+は ふね+が おくれがちです", "In winter the boats tend to be late.", "In winter there are no boats.", "In winter the boats are never late."), ("さむい ひ+は やすみがちです", "On cold days I tend to stay at rest.", "On cold days I never rest.", "On cold days I must rest."), ("よる+は たべすぎがちです", "At night I tend to eat too much.", "At night I never eat too much.", "At night I want to eat."),
    ], "がち: more often than one would like.", None, swap(("わすれがち", "わすれるがち"), ("おくれがち", "おくれるがち"), ("やすみがち", "やすむがち"), ("すぎがち", "すぎるがち"), ("わすれがち", "わすれてがち"), ("おくれがち", "おくれてがち"), ("やすみがち", "やすんでがち"), ("すぎがち", "すぎてがち")), ALL)))
    card("g:がる", "ほしがる", "hoshigaru", "Nobody can look into another heart. So さむい is only for me, and for others it is さむがる: they show signs of being cold.", politely(sentences([
        ("こども+が さむがっています", "The child shows that it is cold.", "The child makes it cold.", "The child is not cold."), ("いぬ+が みず+を ほしがっています", "The dog shows that it wants water.", "The dog has water.", "I want a dog."), ("いぬ+が そと+に でたがっています", "The dog shows that it wants to go out.", "The dog went out.", "I want the dog to go out."), ("はる+さん+は いきたがりません", "Haru shows no wish to go.", "Haru cannot go.", "Haru shows that she wants to go."),
    ], "がる: one can see it from outside.", None, swap(("さむがって", "さむいがって"), ("ほしがって", "ほしいがって"), ("でたがって", "でたいがって"), ("いきたがり", "いきたいがり"), ("さむがって", "さむくがって"), ("ほしがって", "ほしくがって"), ("でたがって", "でるがって"), ("いきたがり", "いくがり")), ALL)))
    card("g:だらけ", "いしだらけ", "ishi darake", "だらけ: far too many of them, everywhere. It follows a name directly. Nobody says it about flowers.", politely(sentences([
        ("この てがみ+は うそ+だらけ+です", "This letter is full of lies.", "This letter holds no lie.", "This letter is about a lie."), ("いぬ+は つち+だらけ+です", "The dog is covered in earth.", "The dog likes the earth.", "The dog is clean."), ("みち+は いし+だらけ+です", "The road is full of stones.", "The road has no stones.", "The stone is on the road."), ("やま+は ゆき+だらけ+です", "The mountain is full of snow.", "There is no snow on the mountain.", "The snow falls from the mountain."),
    ], "だらけ: far too many of them.", None, swap(("+だらけ", "+の+だらけ"), ("+だらけ+です", "+だらけます")), ALL)))
    card("g:つつある", "きえつつある", "kietsutsu aru", "Take ます off and put つつある on: it is on its way, slowly, and it will not stop. One reads it in chronicles.", politely(sentences([
        ("ゆき+が きえつつあります", "The snow is slowly disappearing.", "The snow has disappeared.", "The snow never disappears."), ("この むら+は かわりつつあります", "This village is slowly changing.", "This village has never changed.", "This village has to change."), ("よる+に なりつつあります", "It is slowly becoming night.", "It became night long ago.", "It never becomes night."), ("うみ+が しずか+に なりつつあります", "The sea is slowly growing quiet.", "The sea was always quiet.", "The sea is never quiet."),
    ], "つつある: on its way.", None, swap(("きえつつ", "きえるつつ"), ("かわりつつ", "かわるつつ"), ("なりつつ", "なるつつ"), ("つつあり", "つつなり")), ALL)))
    card("g:ざるをえない", "いかざるをえない", "ikazaru o enai", "There is no way around it. ない turns into ざる, then comes をえません. する becomes せざる. It is heavy, and it is meant to be.", politely(sentences([
        ("わたし+が いかざる+を えません", "I have no choice but to go.", "I cannot go.", "I do not have to go."), ("わらわざる+を えませんでした", "I could not help laughing.", "I could not laugh.", "I did not want to laugh."), ("ここ+で またざる+を えません", "I have no choice but to wait here.", "I do not wait here.", "I may wait here."), ("みんな はたらかざる+を えません", "Everybody has no choice but to work.", "Nobody works.", "Everybody may work."),
    ], "ざるをえない: no way around it.", None, swap(("かざる+を", "かない+を"), ("わざる+を", "わない+を"), ("たざる+を", "たない+を"), ("ざる+を", "ざる+が")), ALL)))
    kanji([("命", "命", "いのち", "life", "Under one roof somebody kneels and listens."), ("紙", "紙", "かみ", "paper", "A thread, and something flat beside it."), ("橋", "橋", "はし", "a bridge", "Wood, and beside it a tall gate with a crooked back."), ("島", "島", "しま", "an island", "A bird that sits on a mountain in the sea.")])
    kanji([("旅", "旅", "たび", "a journey", "A flag, and people who walk behind it."), ("路", "旅路", "たびじ", "the road of a journey", "A foot, and everyone goes their own way."), ("終", "終わる", "おわる", "to end", "A thread that has reached winter."), ("門", "門", "もん", "a gate", "Two doors. Go on, push.")])
    return chapter("letters", "As it is written", "What stones, chronicles and letters say, and nobody in the market. The last chapter, and the longest shadows.", [
        lesson("x22", "The stone speaks", "Nobody says である to a neighbour. A stone does. It has time, and it talks to everybody.", [
            row("である is the voice of books. The tale does not change, only the one who tells it steps back.", ["g:である"], ["いのち"])], ["である", "ではない", "であった"]),
        lesson("x23", "One should", "The monks have a rule for everything. They write べき with a very thin brush.", [
            row("なければなりません is a wall. べき is a raised finger: it would be right.", ["g:べき"], []),
            row("And さえ picks the last one of whom one would have thought it.", ["g:さえ"], [])], ["べき", "さえ", "ではありません", "あれば", "かけません"]),
        lesson("x24", "What one tends to", "In the log book of the ferry the word late appears so often that somebody made a stamp for it.", [
            row("がち is a tendency, and never a good one.", ["g:がち"], ["おくれる"]),
            row("がる is what one can see of the feelings of others. The dog in front of the door needs no words for it.", ["g:がる"], [])], []),
        lesson("x25", "It cannot be helped", "The last pages of the chronicle are full of these. Somebody was tired, and it was still not over.", [
            row("だらけ is for all that there is too much of.", ["g:だらけ"], []),
            row("つつある is for what is changing while one writes.", ["g:つつある"], ["かわる"]),
            row("And ざるをえない is for what has to be done, when there is no other way.", ["g:ざるをえない"], [])], ["だらけ", "えません", "えませんでした"]),
        lesson("x26", "Signs for the road", "旅路. You have seen these two on the first page of everything. Now they are yours.", [
            row("Life, paper, a bridge, an island.", ["命", "紙", "橋", "島"], ["しま"]),
            row("A journey, its road, its end, and a gate.", ["旅", "路", "終", "門"], ["たび", "たびじ", "もん"])]),
    ])


def build():
    chapters = [made(), manners(), sure(), amounts(), letters()]
    before = {w["kana"] for b in ("grammar", "being", "essential", "further") for w in json.loads((OUT.parent / f"{b}.json").read_text())["words"]}
    used = [w for w in dict.fromkeys(w for c in chapters for l in c["lessons"] for w in l["words"]) if w not in before]
    return {"chapters": chapters, "cards": list(g.CARDS), "words": [{"kana": w, "meaning": cap(MEANING[w].removeprefix("a ").removeprefix("an "))} for w in used]}


if __name__ == "__main__":
    book = build()
    OUT.write_text(json.dumps(book, ensure_ascii=False, indent=1) + "\n")
    tasks = [t for c in book["cards"] for t in c["tasks"]]
    for u in dict.fromkeys(g.UNKNOWN): print("not taught:", *u)
    print(f"{sum(len(c['lessons']) for c in book['chapters'])} lessons, {len(book['cards'])} topics, {len(tasks)} exercises, {len(book['words'])} words")
