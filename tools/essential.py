#!/usr/bin/env python3
"""Writes the first chapters of essential grammar to core/learn/src/main/resources/learn/essential.json:
polite form, questions, and sentences that hold on to each other.

Works like tools/grammar.py and goes on where that one stops. The order of the topics follows Tae Kim's guide.
All texts, examples and exercises are written for this game. Run it again after a change: tools/essential.py
"""
import json
import pathlib

import grammar as g
from grammar import I, U, VERBS, LIKE, MEANING, FORMS, card, chapter, cap, did, ex, formed, forms, kanji, lesson, no, row, sentences

OUT = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn/essential.json"
g.build()
g.CARDS.clear()
g.UNKNOWN.clear()
g.ALL_SIGNS += "町家花茶店名前会時朝昼夜雨雪空星買売読飲帰聞歩走"

VERBS |= {
    "わかる": ("understand", "understands", "understood", 0), "ちがう": ("be wrong", "is wrong", "was wrong", 0), "きく": ("listen", "listens", "listened", 0), "あう": ("meet", "meets", "met", 0),
    "うる": ("sell", "sells", "sold", 0), "つかれる": ("get tired", "gets tired", "got tired", 1), "もつ": ("hold", "holds", "held", 0),
}
LIKE |= {"やすい": "cheap", "さむい": "cold", "あつい": "hot", "ねむい": "sleepy", "おもしろい": "interesting"}
MEANING |= {v: "to " + VERBS[v][0] for v in ("わかる", "あう", "うる", "つかれる", "もつ")} | {
    "ちがう": "to be wrong, to be different", "きく": "to listen, to ask", "おちゃ": "tea", "ごはん": "a meal, cooked rice", "みなさん": "everyone", "まえ": "the front, before", "あと": "after",
    "やすい": "cheap", "さむい": "cold, of the weather", "あつい": "hot", "ねむい": "sleepy", "おもしろい": "interesting", "この": "this one here", "その": "that one by you", "あの": "that one over there", "どの": "which",
    "それ": "that, by you", "あれ": "that, over there", "ここ": "here", "そこ": "there, by you", "あそこ": "over there", "はい": "yes", "いいえ": "no", "そう": "so", "いつ": "when", "どう": "how", "いくら": "how much",
    "どんな": "what kind of", "どうして": "why", "だれか": "somebody", "なにか": "something", "どこか": "somewhere", "なにも": "nothing, with a no", "だれも": "nobody, with a no", "とき": "time, a moment", "あさ": "morning",
    "ひる": "midday", "ゆき": "snow", "そら": "the sky"}


def stem(v):
    if v == "する": return "し"
    if v == "くる": return "き"
    return v[:-1] if VERBS[v][3] == 1 else v[:-1] + I[U.index(v[-1])]


def masu(v): return formed(stem(v) + "ます", v)
def masen(v): return formed(stem(v) + "ません", v)
def mashita(v): return formed(stem(v) + "ました", v)
def masendeshita(v): return formed(stem(v) + "ませんでした", v)
def te(v): return formed(did(v)[:-1] + {"た": "て", "だ": "で"}[did(v)[-1]], v)
def tari(v): return formed(did(v) + "り", v)
def nagara(v): return formed(stem(v) + "ながら", v)
def kute(a): return formed(("よ" if a == "いい" else a[:-1]) + "くて", a)


for v in list(VERBS):
    for f in (masu, masen, mashita, masendeshita, te, tari, nagara, no, did, g.didnt, g.is_): f(v)
for a in LIKE:
    for f in (kute, g.is_adj, g.not_i, g.was_i, g.wasnt_i): f(a)


def plain(jp):
    """The same chain without its joints."""
    return " ".join(FORMS[t] if t in FORMS and t == te(FORMS[t]) else t for t in jp.split(" "))


def politely(tasks):
    """English does not show manners, so whoever has to answer in Japanese is told."""
    for t in tasks:
        if t["ask"] in ("WORD", "BUILD"): t["show"] = "Politely: " + t["show"]
    return tasks


def of(i): return lambda v: [VERBS[v][1], "does not " + VERBS[v][0], VERBS[v][2], "did not " + VERBS[v][0]][i]


ALL = ("MEANING", "WORD", "BUILD")
NAMES = ["はる", "げん", "あや"]


def polite():
    card("g:です", "です", "desu", "です does the work of だ, with good manners. It also stands behind い words, where だ is not allowed.", politely(sentences([
        ("これ+は かぎ+です", "This is a key.", "This is not a key.", "This was a key."), ("わたし+は だいく+です", "I am a carpenter.", "I was a carpenter.", "I am not a carpenter."),
        ("むら+は しずか+です", "The village is quiet.", "The village was quiet.", "The village is not quiet."), ("はな+は きれい+です", "The flower is beautiful.", "The flower is not beautiful.", "The flower was beautiful."),
        ("やま+は たかい+です", "The mountain is high.", "The mountain was high.", "The mountain is not high."), ("みず+は つめたい+です", "The water is cold.", "The water is not cold.", "The water was cold."),
        ("これ+は いい ほん+です", "This is a good book.", "This book was good.", "This is not a good book."), ("きょう+は まつり+です", "Today is a festival.", "Yesterday was a festival.", "Today is no festival."),
    ], "です closes the sentence politely.", ["です", "は", "を"], lambda jp: [jp.replace("+です", "+だ+です"), jp.replace("+です", "+です+だ")], ("MEANING", "WORD", "GAP", "BUILD"))))
    card("g:じゃありません", "じゃありません", "ja arimasen", "The polite no is じゃありません. For the past です becomes でした, and the no becomes じゃありませんでした.", politely(sentences([
        ("これ+は かぎ+じゃありません", "This is not a key.", "This is a key.", "This was not a key."), ("わたし+は いしゃ+じゃありません", "I am not a doctor.", "I am a doctor.", "I was a doctor."),
        ("みせ+は しずか+じゃありません", "The shop is not quiet.", "The shop is quiet.", "The shop was not quiet."), ("きのう+は あめ+でした", "Yesterday it was rain.", "Today it is rain.", "Yesterday it was not rain."),
        ("まつり+は きれい+でした", "The festival was beautiful.", "The festival is beautiful.", "The festival was not beautiful."), ("これ+は ゆめ+じゃありませんでした", "This was not a dream.", "This was a dream.", "This is not a dream."),
        ("せんせい+は げんき+じゃありませんでした", "The teacher was not well.", "The teacher is not well.", "The teacher was well."),
    ], "です, じゃありません, でした, じゃありませんでした.", None, lambda jp: [jp.replace("+じゃありませんでした", "+じゃありました").replace("+じゃありません", "+です+ない").replace("+でした", "+だった+です+だ"), jp.replace("+じゃありませんでした", "+でした").replace("+じゃありません", "+でした") if "じゃ" in jp else jp.replace("+でした", "+じゃありません")], ALL)))
    card("g:いです", "おいしかったです", "oishikatta desu", "い words change by themselves, as always, and です only adds the manners: おいしいです, おいしくないです, おいしかったです.", politely(sentences([
        ("さかな+は おいしかった+です", "The fish was tasty.", "The fish is tasty.", "The fish was not tasty."), ("いえ+は おおきくない+です", "The house is not big.", "The house is big.", "The house was not big."),
        ("かぜ+は つめたくなかった+です", "The wind was not cold.", "The wind is not cold.", "The wind was cold."), ("みち+は よくない+です", "The road is not good.", "The road is good.", "The road was not good."),
        ("ほん+は よかった+です", "The book was good.", "The book is good.", "The book was not good."), ("くるま+は はやい+です", "The car is fast.", "The car was fast.", "The car is not fast."),
    ], "The い word changes, です stays as it is.", None, lambda jp: [jp.replace("かった+です", "い+でした").replace("くない+です", "い+じゃありません") if "かった" in jp or "くない" in jp else jp.replace("い+です", "い+だ+です"), jp.replace("+です", "+でした") if "かった" in jp else jp.replace("+です", "+です+だ")], ALL)))
    first = ["たべる", "みる", "のむ", "よむ", "かく", "いく", "かえる", "する", "くる", "まつ"]
    wrong = lambda v: [v + "ます", (v[:-1] + "ます") if VERBS[v][3] != 1 else v[:-1] + "ります"]
    card("g:ます", "たべます", "tabemasu", "る falls off, or the last sound moves to its i: のむ to のみ, かく to かき. Then comes ます. する and くる become します and きます.",
         politely(forms(first, masu, of(0), wrong, lambda v: f"{v} becomes {stem(v)}, then comes ます: {masu(v)}.")) + politely(sentences([
             ("わたし+は パン+を たべます", "I eat bread.", "I ate bread.", "I do not eat bread."), ("せんせい+は ほん+を よみます", "The teacher reads a book.", "The teacher writes a book.", "The teacher read a book."),
             ("まち+に いきます", "I go to the town.", "I went to the town.", "I come from the town."), ("ともだち+が きます", "My friend comes.", "My friend came.", "My friend goes."), ("しごと+を します", "I do my work.", "I did my work.", "I do not work.")],
             "ます is the polite end of a verb.", None, lambda jp: [jp + "+です", jp.replace("ます", "まする")], ("BUILD", "MEANING", "WORD"))))
    second = ["たべる", "ねる", "のむ", "まつ", "かう", "いく", "する", "くる", "わかる"]
    card("g:ません", "たべません", "tabemasen", "For a no, ます becomes ません. The rest stays as it is.",
         politely(forms(second, masen, of(1), lambda v: [masu(v) + "ない", no(v) + "ます"], lambda v: f"ます becomes ません: {masen(v)}.")) + politely(sentences([
             ("ねこ+は みず+を のみません", "The cat does not drink water.", "The cat drinks water.", "The cat did not drink water."), ("わたし+は わかりません", "I do not understand.", "I understand.", "I did not understand."),
             ("だれ+も きません", "Nobody comes.", "Somebody comes.", "Nobody came."), ("わたし+は いきません", "I do not go.", "I go.", "I did not go.")], "ません is the polite no.", None, lambda jp: [jp + "+です", jp.replace("ません", "ますない")], ("MEANING", "WORD"))))
    third = ["たべる", "みる", "のむ", "かう", "かく", "いく", "あう", "おわる", "くる", "する"]
    card("g:ました", "たべました", "tabemashita", "The past of ます is ました, and the past of ません is ませんでした. The verb in front does not care.",
         politely(forms(third, mashita, of(2), lambda v: [did(v) + "ます", masu(v) + "た"], lambda v: f"ます becomes ました: {mashita(v)}.")) + politely(sentences([
             ("きのう まち+に いきました", "Yesterday I went to the town.", "Today I go to the town.", "Yesterday I did not go to the town."), ("てがみ+を かきました", "I wrote a letter.", "I read a letter.", "I did not write a letter."),
             ("しごと+は おわりました", "The work is over.", "The work is not over.", "The work begins."), ("ともだち+に あいました", "I met a friend.", "I meet a friend.", "I did not meet a friend.")], "ました says that it is over.", None, lambda jp: [jp + "+です", jp.replace("ました", "ますた")], ("MEANING", "WORD", "BUILD"))))
    card("g:ませんでした", "たべませんでした", "tabemasen deshita", "ません and でした, one behind the other. It is long, and nobody says it faster than you.", politely(sentences([
        ("いぬ+は ねませんでした", "The dog did not sleep.", "The dog does not sleep.", "The dog slept."), ("だれ+も いませんでした", "Nobody was there.", "Nobody is there.", "Somebody was there."),
        ("わたし+は みませんでした", "I did not see it.", "I saw it.", "I do not see it."), ("きのう かいませんでした", "I did not buy it yesterday.", "I bought it yesterday.", "I do not buy it today."), ("ごはん+を たべませんでした", "I did not eat my meal.", "I ate my meal.", "I do not eat a meal."),
    ], "ません and でした together are the polite no of yesterday.", None, lambda jp: [jp.replace("ませんでした", "ましたない"), jp.replace("ませんでした", "ませんました")], ALL)))
    card("g:さん", "さん", "san", "さん follows the name of everybody else. Never your own, because nobody is polite to themselves.", politely(sentences([
        ("はる+さん+は せんせい+です", "Haru is a teacher.", "I am Haru, a teacher.", "Haru was a teacher."), ("あや+さん+が きました", "Aya came.", "I am Aya.", "Aya did not come."), ("げん+さん+の いえ+は おおきい+です", "Gen's house is big.", "Gen is big.", "Gen's house was big."),
        ("はる+さん+と はなしました", "I talked with Haru.", "Haru talked with Gen.", "I did not talk with Haru."), ("あや+さん+も いきます", "Aya goes too.", "Aya does not go.", "I go with Aya."),
    ], "さん belongs behind the names of others.", ["さん", "は", "の"], lambda jp: [jp.replace("+さん", ""), jp.replace("+さん+", "+", 1).replace(" ", "+さん ", 1)], ALL + ("GAP",))) + [
        ex("GAP", "わたしは はる＿＿。", "です", ["さんです", "さん"], "わたしわ はるです。", "Your own name stands alone. さん is only for others.", "I am Haru."),
        ex("WORD", "Politely: I am Aya.", "わたしは あやです。", ["わたしは あやさんです。", "わたしの あやです。", "あなたは あやです。"], "わたしわ あやです。", "Your own name stands alone. さん is only for others."),
    ])
    card("g:お", "おちゃ、ごはん", "ocha, gohan", "お or ご in front of a thing makes it polite. With some words it has grown on for good, like おちゃ and ごはん.", politely(sentences([
        ("おちゃ+を のみます", "I drink tea.", "I drink water.", "I drank tea."), ("ごはん+を たべました", "I ate a meal.", "I eat bread.", "I did not eat."), ("おかね+が ありません", "There is no money.", "There is money.", "There was no money."), ("おちゃ+は おいしい+です", "The tea is tasty.", "The tea was tasty.", "The tea is hot."),
        ("みなさん+が きました", "Everyone came.", "Nobody came.", "Everyone went."), ("おなまえ+は きれい+です", "Your name is beautiful.", "My name is beautiful.", "Your name was beautiful."),
    ], "お shows respect for the thing, and for you.", None, lambda jp: [jp.replace("お", "ご", 1) if jp[0] == "お" else jp.replace("ご", "お", 1) if jp[0] == "ご" else jp.replace("みなさん", "おみな"), jp.replace("+が ", "+を ") if "+が " in jp else jp.replace("+を ", "+が ", 1) if "+を " in jp else jp.replace("+は ", "+を ")], ALL)) + [
        ex("GAP", "＿＿なまえは はるです。", "わたしの", ["お", "わたしのお"], "わたしの なまえわ はるです。", "お is for the things of others. One's own name goes without it.", "My name is Haru."),
    ])
    k = kanji([("町", "町", "まち", "a town", "A rice field, and a street that leads to it."), ("家", "家", "いえ", "a house", "A roof, and somebody large sleeps under it."),
               ("花", "花", "はな", "a flower", "Grass on top, and below it something that changes."), ("茶", "お茶", "おちゃ", "tea", "Leaves, a roof, and a tree to pick them from."),
               ("店", "店", "みせ", "a shop", "Under a slanting roof somebody says a price."), ("名", "名前", "なまえ", "a name", "In the evening one has to say who one is."),
               ("前", "前", "まえ", "the front", "Something stands in front, with two small horns."), ("会", "会う", "あう", "to meet", "Under one roof two people talk.")])
    return chapter("polite", "With good manners", "です and ます, the polite no and the polite past, how to call people by their names, and eight signs from the streets of the valley.", [
        lesson("e1", "A bow in every sentence", "In Sakura Valley even the cats wait until it is their turn. Whoever comes from the forest and says だ gets tea, but no second cup.", [
            row("だ is for friends, for yourself and for boars. To everybody else one says です. これはかぎです. It also stands behind い words, where だ would be wrong: たかいです.", ["g:です"], ["ほん"]),
            row("The no is じゃありません. For yesterday です becomes でした, and the no takes でした behind it: じゃありませんでした.", ["g:じゃありません"], []),
            row("い words have a hinge of their own, and politeness does not touch it. おいしいです, おいしくないです, おいしかったです. おいしいでした hurts every ear in the valley.", ["g:いです"], [])], ["です", "でした", "じゃありません", "じゃありませんでした"]),
        lesson("e2", "What one does, politely", "Verbs bow as well. They bend at the hinge that you know already.", [
            row("Kinds one and two again. る falls off: たべます. Or the last sound moves to its i: のむ, のみます. Then you never have to change the verb again, because from now on only ます changes.", ["g:ます"], []),
            row("For a no it becomes ません. わかりません is the most honest sentence that a traveller can say.", ["g:ません"], ["わかる"])]),
        lesson("e3", "It is over, politely", "Whoever tells a story in the teahouse tells it in ました.", [
            row("ます, ました. ません, ませんでした. Four endings, and with them you can talk about everything that anybody ever did or did not do.", ["g:ました"], ["あう"]),
            row("ませんでした takes a while to say. In the valley people like that, because it sounds as if one had thought about it.", ["g:ませんでした"], ["ごはん"])]),
        lesson("e4", "Haru, and not just Haru", "A name alone is like a door without a knock.", [
            row("Behind the names of others stands さん: はるさん. One uses the name again and again instead of a word for you. あなた exists, but it sounds as if you had forgotten the name.", ["g:さん"], []),
            row("お and ご do the same for things. With おちゃ and ごはん they were polite for so long that they never left. And your own name stays without an お.", ["g:お"], ["おちゃ", "みなさん"])], ["さん", *NAMES, "お", "わたしの", "おなまえ", "おかね"]),
        lesson("e5", "Signs along the street", "The lanterns in the valley carry signs, one for each door.", [
            row("Four of them tell you where you are.", ["町", "家", "店", "茶"], []),
            row("And four tell you about people. 会う is what this street was built for.", ["花", "名", "前", "会"], ["まえ", "はな"])]),
    ])


def questions():
    card("g:この", "この、その、あの", "kono, sono, ano", "この is close to me, その is close to you, あの is far from both of us. どの asks which one. A thing always follows.", politely(sentences([
        ("この いえ+は ふるい+です", "This house here is old.", "That house by you is old.", "That house over there is old."), ("その ほん+は わたし+の+です", "That book in your hand is mine.", "This book in my hand is yours.", "That book over there is mine."),
        ("あの やま+は たかい+です", "That mountain over there is high.", "This mountain here is high.", "Which mountain is high?"), ("この おちゃ+は おいしい+です", "This tea of mine is tasty.", "That tea of yours is tasty.", "Which tea is tasty?"),
        ("あの ひと+は せんせい+です", "That person over there is a teacher.", "This person here is a teacher.", "That person was a teacher."), ("その かさ+は あたらしい+です", "That umbrella in your hand is new.", "This umbrella here is new.", "That umbrella over there is new."),
    ], "この is by me, その by you, あの far from both.", None, lambda jp: [jp.replace(jp[:2], {"この": "これ", "その": "それ", "あの": "あれ"}[jp[:2]], 1), jp.replace(jp[:2], {"この": "あの", "その": "この", "あの": "その"}[jp[:2]], 1)], ALL)))
    card("g:それ", "これ、それ、あれ", "kore, sore, are", "The same three distances without a thing behind them: これ, それ, あれ.", politely(sentences([
        ("それ+は かぎ+じゃありません", "That thing by you is not a key.", "This thing here is not a key.", "That thing by you is a key."), ("あれ+は わたし+の いえ+です", "That over there is my house.", "This here is my house.", "That by you is my house."),
        ("これ+と それ+を かいます", "I buy this one and that one by you.", "I buy this one, not that one.", "I sell this one and that one."), ("あれ+は なに？", "What is that over there?", "What is this here?", "Where is it?"), ("それ+を みました", "I saw that thing by you.", "I saw this thing here.", "I did not see it."),
    ], "これ is by me, それ by you, あれ far from both.", None, lambda jp: [jp.replace(jp[:2], {"これ": "この", "それ": "その", "あれ": "あの"}[jp[:2]], 1), jp.replace(jp[:2], {"これ": "あれ", "それ": "これ", "あれ": "それ"}[jp[:2]], 1)], ("MEANING", "WORD"))))
    card("g:ここ", "ここ、そこ、あそこ", "koko, soko, asoko", "And the same for places: ここ here, そこ there by you, あそこ over there. Only あそこ has one sound more.", politely(sentences([
        ("ここ+は しずか+です", "It is quiet here.", "It is quiet over there.", "It was quiet here."), ("そこ+に いぬ+が います", "There is a dog right by you.", "There is a dog here.", "There is a dog over there."), ("みせ+は あそこ+に あります", "The shop is over there.", "The shop is here.", "The shop is right by you."),
        ("ここ+で まちます", "I wait here.", "I wait over there.", "I waited here."), ("あそこ+に だれ+も いません", "Nobody is over there.", "Nobody is here.", "Somebody is over there."),
    ], "ここ is by me, そこ by you, あそこ far from both.", ["に", "で", "は"], lambda jp: [jp.replace("あそこ", "あこ").replace("ここ", "この").replace("そこ", "その") if "あそこ" not in jp else jp.replace("あそこ", "あこ"), jp.replace("あそこ", "ここ") if "あそこ" in jp else jp.replace("ここ", "あそこ") if "ここ" in jp else jp.replace("そこ", "ここ")], ALL)))
    card("g:か", "か", "ka", "か at the end turns every polite sentence into a question. Nothing else moves, and in writing it needs no question mark.", politely(sentences([
        ("これ+は かぎ+です+か", "Is this a key?", "This is a key.", "What is this?"), ("おちゃ+を のみます+か", "Do you drink tea?", "I drink tea.", "Did you drink tea?"), ("ともだち+は きました+か", "Did your friend come?", "Your friend came.", "Does your friend come?"),
        ("しごと+は おわりました+か", "Is the work over?", "The work is over.", "What is your work?"), ("あの ひと+は いしゃ+です+か", "Is that person over there a doctor?", "That person over there is a doctor.", "Who is the doctor?"), ("わかりました+か", "Did you understand?", "I understood.", "Do you not understand?"),
    ], "か makes a question out of it.", ["か", "ね", "よ"], lambda jp: ["か " + jp.replace("+か", ""), jp.replace("+か", "+か+です")], ALL + ("GAP",))))
    card("g:はい", "はい、いいえ", "hai, iie", "はい and そうです say yes. いいえ and ちがいます say no. ちがう is a verb: it is different from what you think.", politely(sentences([
        ("はい、 そう+です", "Yes, that is right.", "No, that is wrong.", "Yes, I do it."), ("いいえ、 ちがいます", "No, that is wrong.", "Yes, that is right.", "No, I do not do it."), ("はい、 わかりました", "Yes, I understood.", "No, I did not understand.", "Yes, I do."),
        ("いいえ、 たべませんでした", "No, I did not eat it.", "Yes, I ate it.", "No, I do not eat it."), ("いいえ、 わたし+は だいく+じゃありません", "No, I am not a carpenter.", "Yes, I am a carpenter.", "No, I am a carpenter."),
    ], "はい is yes, いいえ is no.", None, lambda jp: [jp.replace("はい、", "いいえ、") if jp[0] == "は" else jp.replace("いいえ、", "はい、"), jp.replace("そう+です", "そう+ます") if "そう" in jp else jp + "+です"], ("MEANING", "WORD"))))
    ask = [("まつり+は いつ+です+か", "When is the festival?", "Where is the festival?", "How is the festival?"), ("これ+は いくら+です+か", "How much is this?", "What is this?", "Which one is it?"), ("しごと+は どう+です+か", "How is work?", "When is work?", "What is your work?"),
           ("どんな ひと+です+か", "What kind of person is it?", "Who is it?", "Which person is it?"), ("なに+を たべます+か", "What do you eat?", "Where do you eat?", "When do you eat?"), ("どこ+に いきます+か", "Where do you go?", "When do you go?", "Who goes?"), ("だれ+が きました+か", "Who came?", "When did you come?", "Who comes?"), ("いつ かえります+か", "When do you go home?", "Why do you go home?", "When did you go home?")]
    card("g:いつ", "いつ、どう、いくら", "itsu, dou, ikura", "The word that asks stands where the answer will stand. いつ when, どう how, いくら how much, どんな what kind of.", politely(sentences(ask, "The word that asks stands where the answer will be.", None, lambda jp: [jp.replace("いつ", "どう") if "いつ" in jp else jp.replace("いくら", "いつ") if "いくら" in jp else jp.replace("どう", "どんな") if "どう" in jp else jp.replace("どんな", "どう") if "どんな" in jp else jp.replace("+か", "+か+です"), jp.replace("+か", "")], ALL)))
    card("g:なん", "なん", "nan", "In front of です, なに loses its last sound and becomes なん. In front of a little word such as を it stays なに.", politely(sentences([
        ("これ+は なん+です+か", "What is this?", "Whose is this?", "How is this?"), ("おなまえ+は なん+です+か", "What is your name?", "Who are you looking for?", "What is my name?"), ("あれ+は なん+です+か", "What is that over there?", "What is this here?", "Where is it?"), ("しごと+は なん+です+か", "What is your work?", "How is work?", "Where is work?"),
    ], "なに becomes なん in front of です.", None, lambda jp: [jp.replace("なん", "なに"), jp.replace("なん+です", "なん+ます")], ("MEANING", "WORD"))) + [
        ex("GAP", "＿＿を かいましたか。", "なに", ["なん", "いつ"], "なにお かいましたか。", "In front of を it stays なに.", "What did you buy?"), ex("GAP", "それは ＿＿ですか。", "なん", ["なに", "どんな"], "それわ なんですか。", "In front of です it becomes なん.", "What is that by you?")])
    card("g:どうして", "どうして", "doushite", "どうして asks for the reason. It likes to stand at the beginning, like a raised finger.", politely(sentences([
        ("どうして きました+か", "Why did you come?", "When did you come?", "How did you come?"), ("どうして ここ+に います+か", "Why are you here?", "Where are you?", "Who is here?"), ("どうして たべませんでした+か", "Why did you not eat?", "What did you not eat?", "When did you eat?"), ("どうして はしります+か", "Why do you run?", "Where do you run?", "Who runs?"),
    ], "どうして asks why.", None, lambda jp: [jp.replace("どうして", "どんな"), jp.replace("どうして ", "どうして+の ")], ALL)))
    card("g:だれか", "だれか、なにか", "dareka, nanika", "か behind a word that asks makes it unknown: だれか somebody, なにか something, どこか somewhere.", politely(sentences([
        ("だれか+が きました", "Somebody came.", "Nobody came.", "Who came?"), ("だれか います+か", "Is anybody there?", "Who is there?", "Nobody is there."), ("なにか たべます+か", "Do you eat something?", "What do you eat?", "I eat nothing."), ("どこか+に かぎ+が あります", "The key is somewhere.", "Where is the key?", "The key is nowhere."), ("なにか かいました+か", "Did you buy something?", "What did you buy?", "I bought nothing."),
    ], "か makes it unknown: somebody, something, somewhere.", None, lambda jp: [jp.replace("だれか", "だれも").replace("なにか", "なにも").replace("どこか", "どこも"), jp.replace("だれか", "だれが").replace("なにか", "なにが").replace("どこか+に", "どこ+を")], ALL)))
    card("g:なにも", "なにも、だれも", "nanimo, daremo", "も behind the same words, and a no at the end: なにも nothing, だれも nobody, どこにも nowhere.", politely(sentences([
        ("なにも たべませんでした", "I ate nothing.", "I ate something.", "What did you eat?"), ("だれも いません", "Nobody is there.", "Somebody is there.", "Who is there?"), ("なにも わかりません", "I understand nothing.", "I understand something.", "What do you not understand?"), ("かぎ+は どこ+にも ありません", "The key is nowhere.", "The key is somewhere.", "Where is the key?"), ("だれも きませんでした", "Nobody came.", "Somebody came.", "Who did not come?"),
    ], "も needs a no at the end.", None, lambda jp: [jp.replace("ませんでした", "ました").replace("ません", "ます"), jp.replace("なにも", "なにか").replace("だれも", "だれが").replace("どこ+にも", "どこか")], ALL)))
    kanji([("時", "時", "とき", "time, a moment", "The sun, and a temple that counts its days."), ("朝", "朝", "あさ", "morning", "The sun rises in the grass, and the moon is still there."), ("昼", "昼", "ひる", "midday", "The sun stands right under the roof."), ("夜", "夜", "よる", "night", "Under a roof somebody waits for the moon."),
           ("雨", "雨", "あめ", "rain", "A window with four drops on it."), ("雪", "雪", "ゆき", "snow", "Rain that one can sweep with a broom."), ("空", "空", "そら", "the sky", "A hole in the roof, and somebody at work up there."), ("星", "星", "ほし", "a star", "The place where a sun is born.")])
    return chapter("questions", "Asking the way", "This, that and that over there, か, when, how and how much, somebody and nobody, and eight signs from the sky.", [
        lesson("e6", "Here, there, over there", "Aya never points at things. She says that a good word points better.", [
            row("Japanese measures three distances. この is with me, その is with you, あの is far from both of us. They always need a thing behind them: このいえ.", ["g:この"], ["この", "その", "あの"]),
            row("Without a thing they end in れ: これ, それ, あれ. それ is what you hold in your hand and I would like to see.", ["g:それ"], ["それ", "あれ"]),
            row("Places do the same: ここ, そこ, あそこ. Now you can lose something and say where.", ["g:ここ"], ["ここ", "そこ", "あそこ"])], ["にも"]),
        lesson("e7", "One small か", "In other languages one turns the whole sentence around to ask. Here one only opens a small door at the end.", [
            row("か. That is all. これはかぎです becomes これはかぎですか. Among friends the voice alone is enough, but in the valley one says it.", ["g:か"], []),
            row("Whoever is asked says はい or いいえ. More polite than a bare いいえ is ちがいます: that is different.", ["g:はい"], ["はい", "いいえ", "そう", "ちがう"])], ["か"]),
        lesson("e8", "When, how, how much", "Jun sells everything, but only to people who can ask for the price.", [
            row("The word that asks simply stands where the answer will stand. いくらですか? ten coinsです. So you never have to move anything.", ["g:いつ"], ["いつ", "どう", "いくら", "どんな"]),
            row("なに has a small secret: in front of です it becomes なん, because なにです trips over its own feet.", ["g:なん"], []),
            row("And どうして is the question that children ask, and good detectives.", ["g:どうして"], ["どうして"])], ["なん"]),
        lesson("e9", "Somebody and nobody", "At night somebody rings the bell at the empty house. In the morning nobody was it.", [
            row("か makes a word uncertain. だれ who, だれか somebody. なに what, なにか something.", ["g:だれか"], ["だれか", "なにか", "どこか"]),
            row("も with a no at the end wipes it out: だれもいません, nobody is there. Without the no the sentence falls over.", ["g:なにも"], ["だれも", "なにも"])]),
        lesson("e10", "Signs from the sky", "The weather needs no words with friends. With everybody else one always begins with it.", [
            row("The day, cut into its parts. In three of them you find the sun.", ["朝", "昼", "夜", "時"], ["あさ", "ひる", "とき"]),
            row("And what comes from above, or stays there.", ["雨", "雪", "空", "星"], ["ゆき", "そら"])]),
    ])


def joining():
    a, b = ["たべる", "みる", "おきる", "する", "くる", "かく", "きく", "およぐ", "はなす"], ["のむ", "よむ", "あそぶ", "まつ", "かう", "かえる", "はいる", "いく", "もつ"]
    us = lambda v: VERBS[v][1] + ", and then"
    why = lambda v: f"Take the past {did(v)} and let its a become e: {te(v)}."
    card("g:て1", "たべて", "tabete", "You know this form already: it is た with an e. たべた, たべて. かいた, かいて. した, して.", forms(a, te, us, lambda v: [v + "て", stem(v) + "まて"], why))
    card("g:て2", "のんで", "nonde", "The same for all others: のんだ, のんで. まった, まって. いった, いって.", forms(b, te, us, lambda v: [v + "て", v[:-1] + ("って" if te(v).endswith("んで") else "んで")], why))
    card("g:ててて", "おきて、たべて", "okite, tabete", "て holds the door open for the next thing. Only the last verb says when it all happened.", politely(sentences([
        ("おきて たべました", "I got up and ate.", "I ate and got up.", "I get up and eat."), ("まち+に いって パン+を かいました", "I went to the town and bought bread.", "I bought bread and went to the town.", "I go to the town and buy bread."),
        ("いえ+に かえって ねます", "I go home and sleep.", "I slept and went home.", "I went home and slept."), ("ドア+を あけて はいります", "I open the door and go in.", "I opened the door and went in.", "I go in and open the door."),
        ("ほん+を よんで ねました", "I read a book and slept.", "I slept and read a book.", "I read a book and sleep."), ("みせ+で おちゃ+を かって のみました", "I bought tea at the shop and drank it.", "I drank tea and bought it at the shop.", "I buy tea and drink it."),
    ], "て leads on, and the last verb sets the time.", None, lambda jp: [jp.replace("て ", "た ").replace("んで ", "んだ "), " ".join([*jp.split(" ")[:-1][::-1], jp.split(" ")[-1]]) if len(jp.split(" ")) > 3 else plain(jp)], ALL)))
    adj = ["やすい", "ふるい", "おおきい", "さむい", "いい", "あつい"]
    card("g:くて", "やすくて、しずかで", "yasukute, shizukade", "い words join with くて, names and な words with で. いい becomes よくて.", forms(adj, kute, lambda a: LIKE[a] + ", and also", lambda a: [a + "て", a + "で"], lambda a: f"い becomes くて: {kute(a)}.") + politely(sentences([
        ("この みせ+は やすくて おいしい+です", "This shop is cheap and tasty.", "This shop is cheap but not tasty.", "This shop was cheap and tasty."), ("むら+は しずか+で きれい+です", "The village is quiet and beautiful.", "The village is quiet, but not beautiful.", "The quiet village was beautiful."),
        ("いえ+は ふるくて おおきい+です", "The house is old and big.", "The big house was old.", "The house is old but small."), ("はる+さん+は せんせい+で わたし+は だいく+です", "Haru is a teacher, and I am a carpenter.", "Haru and I are teachers.", "Haru was a teacher and a carpenter."),
        ("みず+は つめたくて おいしかった+です", "The water was cold and tasty.", "The water is cold and tasty.", "The water was cold, but not tasty."),
    ], "くて for い words, で for all others.", None, lambda jp: [jp.replace("くて ", "い ").replace("+で ", "+な "), jp.replace("くて ", "いで ").replace("+で ", "くて ")], ALL)))
    card("g:から", "から", "kara", "から stands behind the reason, and what comes of it follows. Names and な words need a だ before it.", politely(sentences([
        ("さむい+から かえります", "It is cold, so I go home.", "I go home, so it is cold.", "It is cold, but I stay."), ("あめ+だ+から いきません", "It is raining, so I do not go.", "I do not go, so it rains.", "It is raining, but I go."), ("つかれた+から ねます", "I got tired, so I sleep.", "I sleep, so I get tired.", "I got tired, but I do not sleep."),
        ("やすい+から かいます", "It is cheap, so I buy it.", "I buy it, so it is cheap.", "It is cheap, but I do not buy it."), ("しずか+だ+から すき+です", "It is quiet, so I like it.", "It is quiet, but I like it.", "I like it, so it is quiet."), ("ねむい+から おちゃ+を のみます", "I am sleepy, so I drink tea.", "I drink tea, so I am sleepy.", "I am sleepy after the tea."),
    ], "The reason stands in front of から.", ["から", "けど", "が"], lambda jp: ["から ".join(jp.replace("+から ", "|").split("|")[::-1]).replace("+だから", "+から"), jp.replace("+だ+から", "+から") if "+だ+から" in jp else jp.replace("+から", "+だ+から")], ALL)))
    card("g:ので", "ので", "node", "ので gives a reason more softly, as an explanation. In front of it, だ turns into な.", politely(sentences([
        ("さむい+ので かえります", "Since it is cold, I go home.", "Although it is cold, I stay.", "Since I go home, it is cold."), ("あめ+な+ので いきません", "Since it is raining, I do not go.", "Although it is raining, I go.", "Since it was raining, I did not go."), ("しごと+が ある+ので いきません", "Since I have work, I do not go.", "Although I have work, I go.", "Since I had no work, I went."),
        ("ともだち+が くる+ので ごはん+を つくります", "Since a friend comes, I make a meal.", "Since I make a meal, a friend comes.", "Although a friend comes, I make nothing."), ("しずか+な+ので すき+です", "Since it is quiet, I like it.", "Although it is quiet, I like it.", "Since it was quiet, I liked it."),
    ], "ので explains, and だ becomes な in front of it.", None, lambda jp: [jp.replace("+な+ので", "+だ+ので") if "+な+ので" in jp else jp.replace("+ので", "+な+ので"), jp.replace("+な+ので", "+ので") if "+な+ので" in jp else jp.replace("+ので", "+だ+ので")], ALL)))
    card("g:けど", "けど、が", "kedo, ga", "けど is but. Names and な words need a だ before it. Behind です and ます a が does the same, a little more politely.", politely(sentences([
        ("たかい+けど かいます", "It is expensive, but I buy it.", "It is expensive, so I do not buy it.", "It is cheap, so I buy it."), ("ふるい+けど きれい+です", "It is old, but beautiful.", "It is old, so it is beautiful.", "It is old and not beautiful."), ("あめ+だ+けど いきます", "It is raining, but I go.", "It is raining, so I do not go.", "It rains when I go."),
        ("まちました+けど だれも きませんでした", "I waited, but nobody came.", "I waited, so nobody came.", "Nobody waited for me."), ("おいしい+です+が たかい+です", "It is tasty, but expensive.", "It is tasty, so it is expensive.", "It is not tasty, but expensive."), ("ちいさい+けど いい みせ+です", "It is small, but it is a good shop.", "It is a small and bad shop.", "It is good, so it is small."),
    ], "What follows is a surprise after what came before.", ["けど", "から", "ので"], lambda jp: [jp.replace("+だ+けど", "+けど") if "+だ+けど" in jp else jp.replace("+けど", "+だ+けど").replace("+です+が", "+です+から"), jp.replace("+けど", "+な+けど").replace("+です+が", "+です+な+が")], ALL)))
    card("g:のに", "のに", "noni", "のに is although, and somebody is disappointed or amazed. In front of it, だ turns into な.", politely(sentences([
        ("さむい+のに およぎます", "Although it is cold, he swims.", "Because it is cold, he does not swim.", "He swims until he is cold."), ("たくさん ねた+のに ねむい+です", "Although I slept a lot, I am sleepy.", "I slept a lot because I was sleepy.", "I am sleepy because I did not sleep."), ("なつ+な+のに さむい+です", "Although it is summer, it is cold.", "Because it is summer, it is hot.", "The summer was cold."), ("まった+のに だれも きませんでした", "Although I waited, nobody came.", "Because I waited, somebody came.", "Nobody waited."),
    ], "のに says that one expected something else.", None, lambda jp: [jp.replace("+な+のに", "+だ+のに") if "+な+のに" in jp else jp.replace("+のに", "+な+のに"), jp.replace("+な+のに", "+のに") if "+な+のに" in jp else jp.replace("+のに", "+だ+のに")], ALL)))
    card("g:たり", "たべたり、のんだり", "tabetari, nondari", "Take the past and add り for each thing, and します closes the list. It is や for verbs: these, and things like them.", politely(sentences([
        ("ほん+を よんだり おちゃ+を のんだり します", "I read books, drink tea and so on.", "I read a book, and then I drink tea.", "I read books but drink no tea."), ("はしったり およいだり しました", "I ran, swam and so on.", "I run, swim and so on.", "I ran and then swam home."), ("たべたり ねたり します", "I eat, sleep and so on.", "I eat before I sleep.", "I ate and slept."), ("みたり きいたり しました", "I looked, listened and so on.", "I look and listen.", "I looked but heard nothing."),
    ], "Each thing ends in り, and する closes the list.", None, lambda jp: [jp.replace("り ", " "), jp.replace("たり", "てり").replace("だり", "でり").replace("ったり", "ってり")], ALL)))
    card("g:し", "し", "shi", "し piles up reasons or good points: and what is more. Names and な words need a だ before it.", politely(sentences([
        ("やすい+し おいしい+です", "It is cheap, and what is more, tasty.", "It is cheap, but not tasty.", "It is tasty, so it is cheap."), ("さむい+し ねむい+です", "It is cold, and what is more, I am sleepy.", "It is cold, but I am not sleepy.", "I am cold because I am sleepy."), ("しずか+だ+し きれい+です", "It is quiet, and what is more, beautiful.", "It is quiet, but not beautiful.", "It was quiet and beautiful."), ("あめ+だ+し しごと+も あります", "It is raining, and what is more, I have work.", "It is raining, so I have no work.", "I have work when it rains."),
    ], "し adds one more on top.", None, lambda jp: [jp.replace("+だ+し", "+し") if "+だ+し" in jp else jp.replace("+し ", "+だ+し ", 1), jp.replace("+だ+し", "+な+し") if "+だ+し" in jp else jp.replace("+し ", "+な+し ", 1)], ALL)))
    card("g:ながら", "のみながら", "nominagara", "Take ます off and put ながら on. Both things happen at once, and the last one is the main thing.", politely(sentences([
        ("おちゃ+を のみながら はなします", "We talk while we drink tea.", "We talk, and then we drink tea.", "We drink tea after we talked."), ("あるきながら たべます", "I eat while I walk.", "I walk after I ate.", "I eat and then walk."), ("ほん+を よみながら まちました", "I waited while I read a book.", "I waited, and then I read a book.", "I read while I wait."), ("ききながら かきます", "I write while I listen.", "I listen, and then I write.", "I wrote what I heard."),
    ], "Both happen at the same time.", None, lambda jp: [jp.replace("みながら", "むながら").replace("きながら", "くながら"), jp.replace("ながら", "ますながら")], ALL)))
    card("g:まえに", "ねるまえに、たべたあとで", "neru mae ni, tabeta ato de", "Before something: the plain verb and まえに. After something: the past and あとで. The verb in front is always plain.", politely(sentences([
        ("ねる まえ+に ほん+を よみます", "Before I sleep I read a book.", "After I slept I read a book.", "I read a book and do not sleep."), ("たべた あと+で ねました", "After I ate, I slept.", "Before I ate, I slept.", "I slept while I ate."), ("いく まえ+に おちゃ+を のみます", "Before I go I drink tea.", "After I went I drank tea.", "I go because I drink tea."), ("しごと+が おわった あと+で かえります", "After work is over I go home.", "Before work is over I go home.", "The work is over, but I stay."), ("くる まえ+に てがみ+を かきました", "Before I came I wrote a letter.", "After I came I wrote a letter.", "I came because of a letter."),
    ], "まえに takes the plain verb, あとで the past.", ["に", "で", "を"], lambda jp: [jp.replace("た あと", "る あと", 1).replace("ねる まえ", "ねた まえ").replace("いく まえ", "いった まえ").replace("くる まえ", "きた まえ"), jp.replace("まえ+に", "あと+に").replace("あと+で", "まえ+で")], ALL)))
    kanji([("買", "買う", "かう", "to buy", "A net, and below it the shell that was money once."), ("売", "売る", "うる", "to sell", "Somebody stands on a crate and shows what there is."), ("読", "読む", "よむ", "to read", "Words, and somebody who sells them aloud."), ("飲", "飲む", "のむ", "to drink", "Food on the left, and an open mouth on the right."),
           ("帰", "帰る", "かえる", "to go home", "A broom stands ready at the door."), ("聞", "聞く", "きく", "to listen", "An ear behind a gate."), ("歩", "歩く", "あるく", "to walk", "Stop a little, and then again."), ("走", "走る", "はしる", "to run", "Earth flies up behind a foot.")])
    return chapter("joining", "One thing and then another", "The て form, because, but and although, while, before and after, and eight signs for what people do all day.", [
        lesson("e11", "た with an e", "Setsu tells every story in one breath. When she takes a new one, it is evening.", [
            row("You have learned this form without knowing it. Take the past, たべた, and let the last sound become e: たべて. It says: and then.", ["g:て1"], ["きく"]),
            row("It works for every verb. のんだ, のんで. いった, いって. There is no new rule here, only a new ending for the old one.", ["g:て2"], ["もつ"])]),
        lesson("e12", "And then, and then", "Now the pieces can hold hands.", [
            row("おきてたべました. I got up and ate. て keeps everything open until the last verb closes the sentence and says when it was.", ["g:ててて"], []),
            row("Things can be described in a chain as well: やすくておいしい, cheap and tasty. い words take くて. Names and な words take で.", ["g:くて"], ["やすい", "さむい", "あつい"])]),
        lesson("e13", "Because", "Why is the house empty? In the valley everybody knows a reason, and every reason is a different one.", [
            row("から stands behind the reason. さむいから, because it is cold. In English the word stands in front, here it stands behind. That is the whole difficulty.", ["g:から"], ["ねむい", "つかれる"]),
            row("ので says the same more quietly. It does not push, it explains. あめなので: with な, and not with だ.", ["g:ので"], [])], ["から", "ので"]),
        lesson("e14", "But, although", "Setsu has kept the key for eleven years, although nobody asked her to.", [
            row("けど is but: たかいけど, expensive, but. Between polite sentences one often hears a が in the same place.", ["g:けど"], []),
            row("のに is stronger. なつなのにさむいです. It is summer, and still it is cold, and somebody should complain.", ["g:のに"], [])], ["けど", "のに"]),
        lesson("e15", "This and that", "What does somebody do in a house for a whole day?", [
            row("たべたり、ねたりします. I eat, I sleep, things like that. With たり nobody has to be complete, and nobody finds out.", ["g:たり"], []),
            row("し piles things up: やすいし、おいしいし. It is cheap, it is tasty, and I have not even begun.", ["g:し"], [])], ["し"]),
        lesson("e16", "While, before, after", "Three little hinges for the time of day.", [
            row("Two things at once: take ます off and put ながら on. のみながらはなします, we talk while we drink. The more important thing comes last.", ["g:ながら"], []),
            row("まえに is before, あとで is after. In front of まえに the verb is always plain, even if all of it is long past. In front of あとで it stands in the past.", ["g:まえに"], ["あと"])]),
        lesson("e17", "Signs for busy hands", "Jun paints his own signs. That is why they lean a little.", [
            row("Two for the shop and two for the evening.", ["買", "売", "読", "飲"], ["うる"]),
            row("And four for the road.", ["帰", "聞", "歩", "走"], [])]),
    ])


def build():
    chapters = [polite(), questions(), joining()]
    before = {w["kana"] for f in ("grammar", "being") for w in json.loads((OUT.parent / f"{f}.json").read_text())["words"]}
    used = [w for w in dict.fromkeys(w for c in chapters for l in c["lessons"] for w in l["words"]) if w not in before]
    return {"chapters": chapters, "cards": list(g.CARDS), "words": [{"kana": w, "meaning": cap(MEANING[w].removeprefix("a ").removeprefix("an "))} for w in used]}


if __name__ == "__main__":
    book = build()
    OUT.write_text(json.dumps(book, ensure_ascii=False, indent=1) + "\n")
    tasks = [t for c in book["cards"] for t in c["tasks"]]
    for u in dict.fromkeys(g.UNKNOWN): print("not taught:", *u)
    print(f"{sum(len(c['lessons']) for c in book['chapters'])} lessons, {len(book['cards'])} topics, {len(tasks)} exercises, {len(book['words'])} words")
