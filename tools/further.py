#!/usr/bin/env python3
"""Writes the second half of essential grammar to core/learn/src/main/resources/learn/further.json:
what is going on and what one can do, if and must, wishes and quotes, giving, asking and counting.

Works like tools/essential.py and goes on where that one stops. The order of the topics follows Tae Kim's guide.
All texts, examples and exercises are written for this game. Run it again after a change: tools/further.py
"""
import json
import pathlib

import essential as e
import grammar as g
from grammar import LIKE, MEANING, U, VERBS, card, chapter, cap, did, ex, formed, forms, kanji, lesson, row, sentences
from essential import ALL, politely, stem, te

OUT = pathlib.Path(__file__).parent.parent / "core/learn/src/main/resources/learn/further.json"
e.build()
g.CARDS.clear()
g.UNKNOWN.clear()
g.ALL_SIGNS += "海光船泳知持声風寺薬塩湯強弱寒熱言思夢犬鳥森力歌一二三四五六七八九十百千"

VERBS |= {
    "しる": ("get to know", "gets to know", "got to know", 0), "すわる": ("sit down", "sits down", "sat down", 0), "はたらく": ("work", "works", "worked", 0), "わすれる": ("forget", "forgets", "forgot", 1),
    "なる": ("become", "becomes", "became", 0), "できる": ("be able to do", "can do it", "was able to do it", 1), "つかう": ("use", "uses", "used", 0), "とぶ": ("fly", "flies", "flew", 0),
    "ふる": ("fall from the sky", "falls from the sky", "fell from the sky", 0), "いれる": ("put in", "puts in", "put it in", 1), "まぜる": ("stir", "stirs", "stirred", 1), "いう": ("say", "says", "said", 0), "おもう": ("think", "thinks", "thought", 0),
    "うたう": ("sing", "sings", "sang", 0), "あげる": ("give", "gives", "gave", 1), "くれる": ("give to me", "gives to me", "gave to me", 1), "もらう": ("receive", "receives", "received", 0), "てつだう": ("help", "helps", "helped", 0),
    "おしえる": ("tell", "tells", "told", 1), "みせる": ("show", "shows", "showed", 1),
}
LIKE |= {"つよい": "strong", "よわい": "weak", "ほしい": "wanted", "あたたかい": "warm"}
MEANING |= {v: "to " + VERBS[v][0] for v in ("すわる", "はたらく", "わすれる", "なる", "つかう", "とぶ", "まぜる", "いう", "おもう", "うたう", "てつだう", "おしえる", "みせる")} | {
    "しる": "to get to know, しっている is to know", "できる": "to be able to do", "ふる": "to fall, for rain and snow", "いれる": "to put something in", "あげる": "to give to somebody", "くれる": "to give to me", "もらう": "to receive",
    "まど": "a window", "もう": "already", "まだ": "still, not yet", "みえる": "to be in sight", "きこえる": "to be heard", "こえ": "a voice", "しお": "salt", "まず": "first of all", "くすり": "medicine", "てら": "a temple", "おゆ": "hot water",
    "つよい": "strong", "よわい": "weak", "あたたかい": "warm", "かんじ": "kanji, the signs from China", "うち": "home, one's own house", "みんな": "everybody", "ちょっと": "a moment, a little", "すこし": "a little", "かみ": "paper", "ぜんぶ": "all of it", "はる": "spring", "うた": "a song", "ちから": "strength", "ひとり": "one person, alone", "ふたり": "two people", "ひとつ": "one thing", "ふたつ": "two things", "みっつ": "three things", "いくつ": "how many things",
    "なんにん": "how many people", "どうぞ": "here you are, please", "ありがとう": "thank you", "ほしい": "wanted, what one would like", "いっしょに": "together", "あした": "tomorrow"}

ING = {"たべる": "eating", "のむ": "drinking", "よむ": "reading", "かく": "writing", "まつ": "waiting", "ねる": "sleeping", "はしる": "running", "およぐ": "swimming", "はなす": "talking", "する": "doing it", "あそぶ": "playing", "きく": "listening", "はたらく": "working", "みる": "watching", "つくる": "making it", "うたう": "singing"}
E_ROW, O_ROW = "けげせてでねべめれえ", "こごそとどのぼもろお"


def teiru(v): return formed(te(v) + "いる", v)
def teimasu(v): return formed(te(v) + "います", v)


def can(v):
    if v == "する": return formed("できる", v)
    if v == "くる": return formed("こられる", v)
    return formed(v[:-1] + "られる" if VERBS[v][3] == 1 else v[:-1] + E_ROW[U.index(v[-1])] + "る", v)


def why_can(v):
    if v in ("する", "くる"): return f"{v} goes its own way: {can(v)}."
    if VERBS[v][3] == 1: return f"る falls off, and られる takes its place: {can(v)}."
    return f"The last sound moves from {v[-1]} to {E_ROW[U.index(v[-1])]}, then comes る: {can(v)}."


def ba(v):
    if v in ("する", "くる"): return formed(v[:-1] + "れば", v)
    return formed(v[:-1] + E_ROW[U.index(v[-1])] + "ば", v)


def iba(a): return formed(("よ" if a == "いい" else a[:-1]) + "ければ", a)
def tara(v): return formed(did(v) + "ら", v)
def itara(a): return formed(("よ" if a == "いい" else a[:-1]) + "かったら", a)
def tai(v): return formed(stem(v) + "たい", v)


def shall(v):
    if v == "する": return formed("しよう", v)
    if v == "くる": return formed("こよう", v)
    return formed(v[:-1] + "よう" if VERBS[v][3] == 1 else v[:-1] + O_ROW[U.index(v[-1])] + "う", v)


# Every ending that the exercises below put behind a verb.
FURTHER = ["", "いる", "います", "いません", "いました", "いって", "いきます", "いきました", "きます", "きました", "あります", "おきます", "おきました", "みます", "みました", "みたい", "みたいです", "ください", "あげます", "あげました", "くれます", "くれました", "もらいます", "もらいました"]
for v in list(VERBS):
    for f in (e.masu, e.masen, e.mashita, e.masendeshita, e.te, e.tari, e.nagara, g.no, did, g.didnt, g.is_, ba, tara, tai, shall): f(v)
    if v not in ("ある", "なる", "できる", "しる", "ふる", "くれる"):
        for t in ("", "ます", "ません", "ました"): formed(can(v)[:-1] + (t or "る"), v)
    for t in FURTHER: formed(te(v) + t, v)
    for t in ("たくない", "たかった", "ましょう", "ましょうか", "たいです"): formed(stem(v) + t, v)
    for t in ("なければ", "ないと", "なくちゃ", "なくても", "ないでください"): formed(g.no(v)[:-2] + t, v)
for a in LIKE:
    for f in (e.kute, g.is_adj, g.not_i, g.was_i, g.wasnt_i, iba, itara): f(a)
    formed(("よ" if a == "いい" else a[:-1]) + "く", a)
    formed(("よ" if a == "いい" else a[:-1]) + "くても", a)


def doing():
    a = ["たべる", "のむ", "よむ", "かく", "まつ", "ねる", "はしる", "およぐ", "はなす", "あそぶ"]
    card("g:ている", "たべている", "tabete iru", "て and いる: somebody is in the middle of it. When people talk, the い likes to slip away: たべてる.",
         forms(a, teiru, lambda v: "is " + ING[v], lambda v: [v + "いる", did(v) + "いる"], lambda v: f"{v} becomes {te(v)}, then comes いる: {teiru(v)}.") + politely(sentences([
             ("いぬ+が ねています", "The dog is sleeping.", "The dog slept.", "The dog does not sleep."), ("げん+さん+は てがみ+を かいています", "Gen is writing a letter.", "Gen wrote a letter.", "Gen is reading a letter."),
             ("こども+が うみ+で およいでいます", "A child is swimming in the sea.", "A child swam in the sea.", "A child runs to the sea."), ("ともだち+を まっています", "I am waiting for a friend.", "I waited for a friend.", "A friend is waiting for me.")],
             "て and いる say that it is going on right now.", None, lambda jp: [jp.replace("ています", "います").replace("でいます", "います"), jp.replace("ています", "たいます").replace("でいます", "だいます")], ("MEANING", "WORD", "BUILD"))))
    card("g:まだ", "まだ、もう", "mada, mou", "もう is already, まだ is still. まだ with ていません is not yet, and somebody may hope.", politely(sentences([
        ("もう たべました", "I have already eaten.", "I have not eaten yet.", "I am still eating."), ("まだ たべていません", "I have not eaten yet.", "I have already eaten.", "I do not eat."), ("まだ ねています", "He is still sleeping.", "He is already asleep and gone.", "He has not slept yet."),
        ("ふね+は もう いきました", "The boat has already gone.", "The boat has not gone yet.", "The boat is still here."), ("しごと+は まだ おわっていません", "The work is not over yet.", "The work is already over.", "The work never ends."), ("もう わかりました", "I have understood it now.", "I do not understand it yet.", "I still have to think."),
    ], "もう is already, まだ is still or not yet.", None, lambda jp: [jp.replace("もう", "まだ") if "もう" in jp else jp.replace("まだ", "もう"), jp.replace("ていません", "ませんでした").replace("っませ", "ませ") if "ていません" in jp else jp + "+です"], ALL)))
    card("g:あいている", "あいている、しっている", "aite iru, shitte iru", "With some verbs ている is not a deed but what is left of it. あく is to open, あいている is to be open.", politely(sentences([
        ("まど+が あいています", "The window is open.", "I open the window.", "The window was opened by nobody."), ("ひかり+が ついています", "The light is on.", "I light the light.", "The light went out."), ("せんせい+は すわっています", "The teacher is sitting.", "The teacher sat down and left.", "The teacher is standing."),
        ("わたし+は その ひと+を しっています", "I know that person.", "I got to know nobody.", "That person knows me."), ("ともだち+が きています", "A friend has come and is here.", "A friend is on the way.", "A friend went home."), ("かさ+を もっています", "I have an umbrella with me.", "I buy an umbrella.", "I have no umbrella."),
        ("いし+が みち+に おちています", "A stone is lying on the road.", "A stone is falling on the road.", "There is no stone on the road."),
    ], "It has happened, and it has stayed that way.", ["が", "を", "に"], lambda jp: [jp.replace("ています", "ます").replace("っ", "り", 1) if "っ" in jp else jp.replace("ています", "ます"), jp.replace("+が ", "+を ") if "+が " in jp else jp.replace("+を ", "+に ") if "+を " in jp else jp.replace("+は ", "+を ")], ALL)) + [
        ex("GAP", "わたしは ＿＿。", "しりません", ["しっていません", "しるない"], "わたしわ しりません。", "To know is しっています, but not to know is しりません. Nobody knows why.", "I do not know."),
        ex("WORD", "Politely: I do not know that person.", "その ひとを しりません。", ["その ひとを しっていません。", "その ひとが しりました。"], "その ひとお しりません。", "Not to know is しりません, without ている.")])
    card("g:てある", "かいてある", "kaite aru", "てある: somebody did it on purpose, and now it is ready. Nobody says who it was.", politely(sentences([
        ("なまえ+が かいてあります", "The name is written there.", "I am writing my name.", "The name has to be written."), ("ごはん+が つくってあります", "The meal is made and ready.", "Somebody is making the meal.", "The meal is not made yet."), ("まど+が あけてあります", "The window has been left open for a reason.", "The window opens by itself.", "Somebody is opening the window."),
        ("みず+が かってあります", "Water has been bought and is there.", "I will buy water.", "Nobody bought water."),
    ], "てある: done by somebody, and ready.", None, lambda jp: [jp.replace("+が ", "+は+を "), jp.replace("てあります", "あります").replace("って", "り")], ALL)))
    card("g:ておく", "かっておく", "katte oku", "ておく: to do it now, because it will be good to have it done. おく is to put down.", politely(sentences([
        ("みず+を かっておきます", "I buy water, so that it is there.", "I bought water, but it is gone.", "The water is bought already."), ("みち+を きいておきます", "I ask for the way beforehand.", "I ask for the way too late.", "I heard the way by chance."), ("いま ごはん+を たべておきます", "I eat now, because later I cannot.", "I am eating now, and nothing else.", "I eat later."),
        ("まど+を あけておきました", "I opened the window and left it open.", "The window opened by itself.", "I closed the window."), ("てがみ+を かいておきました", "I wrote the letter beforehand.", "I am still writing the letter.", "The letter was read."),
    ], "ておく: done now for later.", ["を", "が", "に"], lambda jp: [jp.replace("ておき", "おき").replace("っお", "いお"), jp.replace("ておきます", "ております").replace("ておきました", "ておりました")], ALL)))
    card("g:ていく", "もっていく、もってくる", "motte iku, motte kuru", "て with いく goes away from here, て with くる comes here. もっていく is to take along, もってくる to bring.", politely(sentences([
        ("かさ+を もっていきます", "I take an umbrella along.", "I bring an umbrella here.", "I leave the umbrella here."), ("みず+を もってきました", "I brought water.", "I took water away.", "I drank water."), ("いぬ+が かえってきました", "The dog has come back.", "The dog went away.", "The dog wants to go home."),
        ("こども+が はしっていきました", "The child ran away from here.", "The child came running to us.", "The child is still running here."), ("とり+が とんできました", "A bird came flying to us.", "A bird flew away.", "A bird cannot fly."),
    ], "いく leads away from here, くる leads here.", None, lambda jp: [jp.replace("ていき", "てき") if "ていき" in jp else jp.replace("てき", "ていき").replace("でき", "でいき"), jp.replace("ていき", "ますいき").replace("てき", "ますき").replace("でき", "だき")], ALL)))
    card("g:なる", "おおきくなる", "ookiku naru", "なる is to become. い words turn their い into く, everything else takes に.", politely(sentences([
        ("さむく なりました", "It has become cold.", "It is not cold any more.", "It makes me cold."), ("こども+は おおきく なりました", "The child has become big.", "The child was big once.", "The big one has a child."), ("うみ+が しずか+に なりました", "The sea has become quiet.", "The quiet sea woke up.", "The sea was never quiet."),
        ("せんせい+に なります", "I become a teacher.", "I go to the teacher.", "I am not a teacher."), ("よる+に なりました", "It has become night.", "It happened at night.", "The night is over."), ("つよく なります", "I become strong.", "I am strong already.", "I become weak."),
    ], "く for い words, に for everything else.", ["に", "を", "が"], lambda jp: [jp.replace("く なり", "いに なり") if "く なり" in jp else jp.replace("+に なり", "+く なり"), jp.replace("く なり", "い なり") if "く なり" in jp else jp.replace("+に なり", "+だ なり")], ALL)))
    b, c = ["たべる", "みる", "ねる", "あける", "おきる", "する", "くる"], ["よむ", "およぐ", "かく", "はなす", "のむ", "まつ", "あう", "はいる", "いく", "とぶ"]
    able = lambda v: "can " + VERBS[v][0]
    unable = lambda v, r: ["みできる", "みるられる"] if v == "みる" else [v[:-1] + "られる" if VERBS[v][3] == 0 else v[:-1] + "える", v + "できる"]
    card("g:られる", "たべられる", "taberareru", "る falls off, and られる comes on: たべられる. する becomes できる, and くる becomes こられる.", forms(b, can, able, lambda v: unable(v, 1), why_can))
    card("g:える", "よめる", "yomeru", "All others move their last sound to its e and add る: よむ, よめる. およぐ, およげる.", forms(c, can, able, lambda v: unable(v, 0), why_can))
    card("g:ができる", "ほんがよめる", "hon ga yomeru", "What one can do is not done yet, so it takes が rather than を. みえる and きこえる need no effort: things are in sight, or they can be heard.", politely(sentences([
        ("わたし+は かんじ+が よめます", "I can read kanji.", "I read kanji every day.", "I cannot read kanji."), ("さかな+は はなせません", "Fish cannot talk.", "Fish do not want to talk.", "Fish can talk."), ("この みず+は のめます+か", "Can one drink this water?", "Did you drink this water?", "Do you want this water?"),
        ("ここ+から うみ+が みえます", "From here one can see the sea.", "From here one goes to the sea.", "The sea sees us."), ("だれか+の こえ+が きこえます", "Somebody's voice can be heard.", "Somebody listens to a voice.", "Nobody can be heard."), ("この しごと+が できます", "I can do this work.", "I finished this work.", "I cannot do this work."),
    ], "が stands with what one can do, see or hear.", ["が", "を", "に"], lambda jp: [jp.replace("+が ", "+を+に ") if "+が " in jp else jp.replace("+は ", "+を ", 1), jp.replace("ます", "るます").replace("ません", "るません")], ALL)))
    kanji([("海", "海", "うみ", "the sea", "Water, and every drop is somebody's mother."), ("光", "光", "ひかり", "light", "A flame on two legs that walks ahead."), ("船", "船", "ふね", "a boat", "The left half floats, the right half is freight."), ("泳", "泳ぐ", "およぐ", "to swim", "Water, and somebody who stays in it for a long time."),
           ("知", "知る", "しる", "to get to know", "An arrow and a mouth: the answer flies straight."), ("持", "持つ", "もつ", "to hold", "A hand on the left will not let go."), ("声", "声", "こえ", "a voice", "Somebody important calls down from a gate."), ("風", "風", "かぜ", "wind", "Something small is caught in a sail.")])
    return chapter("doing", "Right now, and what one can", "What somebody is in the middle of, what is ready, what it turns into, and everything that you are able to do.", [
        lesson("e18", "In the middle of it", "In Whale Harbour nobody has ever finished anything. They are all in the middle of it, and quite happy there.", [
            row("Take て and put いる behind it: たべている, somebody is eating right now. The good old いる, to be there, helps out. Somebody is there, and eats.", ["g:ている"], ["はたらく"]),
            row("Two small words belong to it. もう is already, まだ is still. If something has not happened yet, it is still in a state of not having happened: まだたべていません.", ["g:まだ"], ["もう", "まだ"])], ["おわっていません", "すわって"]),
        lesson("e19", "It has stayed that way", "The lamp is on. Who lit it, and why? That is another question, and Japanese has another word for it.", [
            row("With some verbs ている is what remains. まどがあいています: the window opened, and it is open. しっています: once I got to know it, and since then I know.", ["g:あいている"], ["まど", "すわる", "しる"]),
            row("てある says that somebody had a reason. まどがあけてあります: it is open, because somebody wants it so.", ["g:てある"], []),
            row("ておく looks ahead. みずをかっておきます, I buy water, because one never knows. Whoever travels uses it every day.", ["g:ておく"], [])], ["しりません"]),
        lesson("e20", "Here, there and different", "A boat comes in, a boat goes out, and between them the evening becomes cold.", [
            row("て can also say which way it goes. もっていく: hold it and go. もってくる: hold it and come. English needs two verbs for that, and so does Japanese, but it lines them up.", ["g:ていく"], ["とぶ"]),
            row("なる is to become. さむくなる, it becomes cold. しずかになる, it becomes quiet. You already know the く and the に from words that say how one does something.", ["g:なる"], ["なる", "つよい", "よわい"])], ["く", "に"]),
        lesson("e21", "I can", "On the pier there is a sign: here one can swim. Below, in another hand: but one should not.", [
            row("For the verbs that drop their る: たべられる, I can eat it. That is long, but it is honest work. する goes its own way, as always, and becomes できる.", ["g:られる"], ["できる"]),
            row("All others only change one sound. よむ, よめる. The sound goes from u to e, and suddenly you can do it.", ["g:える"], []),
            row("Whatever one is able to do gets a が. And for eyes and ears there are two words of their own, because one cannot help it: うみがみえます, the sea is in sight.", ["g:ができる"], ["みえる", "きこえる", "こえ", "かんじ"])], ["みえます", "きこえます", "できます", "だれかの"]),
        lesson("e22", "Signs from the coast", "Salt has eaten half of every sign in the harbour. These eight are left.", [
            row("What one sees from the pier.", ["海", "光", "船", "泳"], []),
            row("And what one needs there: to know something, to hold on to it, and a voice that is louder than the wind.", ["知", "持", "声", "風"], [])]),
    ])


def conditions():
    card("g:になると", "はるになると", "haru ni naru to", "と behind a plain verb: whenever the first happens, the second follows, all by itself. No wishes and no orders come after it.", politely(sentences([
        ("はる+に なる+と あたたかく なります", "When it becomes spring, it gets warm.", "It becomes spring because it is warm.", "In spring it was not warm."), ("よる+に なる+と さむく なります", "When night comes, it gets cold.", "When it gets cold, night comes.", "At night it was cold once."), ("みぎ+に いく+と みせ+が あります", "If you go right, there is a shop.", "I go to the shop on the right.", "If there is a shop, go right."),
        ("ドア+を あける+と ねこ+が いました", "When I opened the door, there was a cat.", "The cat opened the door.", "I open the door for the cat."), ("これ+を のむ+と ねむく なります", "If one drinks this, one gets sleepy.", "I drink this because I am sleepy.", "If one is sleepy, one drinks this."),
    ], "と: the second always follows from the first.", ["と", "は", "の"], lambda jp: [jp.replace("なる+と", "なった+と").replace("いく+と", "いった+と").replace("あける+と", "あけた+と").replace("のむ+と", "のんだ+と"), jp.replace("る+と ", "ると+だ ").replace("く+と ", "くと+だ ").replace("む+と ", "むと+だ ")], ALL)))
    card("g:なら", "あめなら", "ame nara", "なら: if that is how it is, if we are talking about that. It stands behind names of things, and behind plain verbs too.", politely(sentences([
        ("あめ+なら いきません", "If it is rain, I do not go.", "Because of the rain I did not go.", "I go, even in the rain."), ("さかな+なら うみ+が いい+です", "If it is fish you want, the sea is good.", "The fish in the sea is good.", "Fish like the sea."), ("みんな+が いく+なら わたし+も いきます", "If everybody goes, I go too.", "Everybody goes when I go.", "Everybody goes, but I do not."),
        ("しずか+なら ねます", "If it is quiet, I sleep.", "I sleep quietly.", "It is quiet because I sleep."), ("やすい+なら かいます", "If it is cheap, I buy it.", "I buy it, so it is cheap.", "It is cheap, but I do not buy it."),
    ], "なら takes up what was just said.", None, lambda jp: [jp.replace("+なら", "+だ+なら"), jp.replace("+なら ", "+な ")], ALL)))
    a = ["たべる", "みる", "のむ", "いく", "まつ", "かう", "する", "くる"]
    card("g:ば", "いけば", "ikeba", "The last sound moves to its e, and ば follows: いく, いけば. い words take ければ, and a no becomes なければ.", forms(a, ba, lambda v: "if somebody " + VERBS[v][1], lambda v: [v + "ば", did(v) + "ば"], lambda v: f"The last sound moves from {v[-1]} to {ba(v)[-2]}, then comes ば: {ba(v)}.") + politely(sentences([
        ("やすければ かいます", "If it is cheap, I buy it.", "It is cheap, so I bought it.", "If I buy it, it is cheap."), ("たべれば わかります", "If you eat it, you will understand.", "You ate it and understood.", "If you understand, you eat it."), ("おかね+が なければ かえません", "If there is no money, one cannot buy it.", "If there is money, one can buy it.", "There was no money, so nobody bought it."), ("よければ いっしょに いきます", "If that is all right, I go along.", "It is good that I went along.", "If I go along, it is good."),
    ], "ば: only if the first is true, the second is.", None, lambda jp: [jp.replace("ければ", "いば").replace("れば ", "るば "), jp.replace("ければ", "かれば").replace("れば ", "らば ")], ALL)))
    card("g:たら", "ついたら", "tsuitara", "The past and ら: いったら, やすかったら, あめだったら. If it happens, or once it has happened. When in doubt, take this one.", politely(sentences([
        ("あめ+が ふったら かえります", "If it rains, I go home.", "It rained, so I went home.", "When I go home, it rains."), ("うち+に かえったら ねます", "Once I am home, I sleep.", "I slept and then went home.", "I go home because I am sleepy."), ("やすかったら かいます", "If it is cheap, I buy it.", "It was cheap, and I bought it.", "I buy it, although it is not cheap."),
        ("まど+を あけたら とり+が いました", "When I opened the window, there was a bird.", "I opened the window for a bird.", "The bird opened the window."), ("わかったら はなします", "Once I have understood it, I will talk.", "I talk until I understand it.", "I understood what he said."), ("しずか+だったら よみます", "If it is quiet, I read.", "It was quiet when I read.", "I read quietly."),
    ], "たら is the past and ら: once that is so.", None, lambda jp: [jp.replace("たら ", "たば ").replace("だら ", "だば "), jp.replace("ったら ", "るたら ").replace("けたら ", "けるたら ")], ALL)))
    card("g:てはいけない", "はいってはいけない", "haitte wa ikenai", "て, は and いけません: that will not do. It is the sentence on every sign that children climb over.", politely(sentences([
        ("ここ+で およいで+は いけません", "You must not swim here.", "You may swim here.", "You cannot swim yet."), ("これ+を のんで+は いけません", "You must not drink this.", "You have to drink this.", "Nobody drank this."), ("ドア+を あけて+は いけません", "You must not open the door.", "You must open the door.", "The door cannot be opened."), ("わすれて+は いけません", "You must not forget it.", "You may forget it.", "I did not forget it."),
        ("よる ひとり+で いって+は いけません", "You must not go alone at night.", "At night nobody goes alone.", "You may go alone at night."),
    ], "て, は and いけません: that will not do.", ["は", "を", "が"], lambda jp: [jp.replace("て+は ", "ない+は ").replace("で+は いけ", "ない+は いけ"), jp.replace("いけません", "いきません")], ALL)))
    card("g:なければならない", "いかなければならない", "ikanakereba naranai", "If I do not go, it will not do: so I have to go. ない becomes なければ, and なりません or いけません follows.", politely(sentences([
        ("わたし+は いかなければ なりません", "I have to go.", "I must not go.", "I do not go."), ("くすり+を のまなければ なりません", "I have to take medicine.", "I must not take medicine.", "I took no medicine."), ("しお+を いれなければ いけません", "One has to put salt in.", "One must not put salt in.", "There is no salt in it."), ("あした はたらかなければ なりません", "Tomorrow I have to work.", "Tomorrow I must not work.", "Yesterday I had to work."),
        ("この ほん+は よまなければ いけません", "One has to read this book.", "One must not read this book.", "Nobody reads this book."),
    ], "Two times no is a must.", None, lambda jp: [jp.replace("なければ", "ければ"), jp.replace("なければ なりません", "ない なりません").replace("なければ いけません", "ない いけません")], ALL)))
    card("g:ないと", "いかないと", "ikanai to", "Among friends nobody finishes the long one. いかないと, いかなくちゃ: if I do not go, well, you know.", sentences([
        ("もう いかないと", "I really have to go now.", "I will not go any more.", "I have already gone."), ("はやく たべなくちゃ", "I have to eat quickly.", "I must not eat quickly.", "I ate quickly."), ("てがみ+を かかないと", "I have to write a letter.", "I do not write letters.", "I wrote no letter."), ("ひ+を けさなくちゃ", "I have to put out the fire.", "The fire must not go out.", "I did not put out the fire."), ("ねないと", "I have to sleep.", "I do not sleep.", "I cannot sleep."),
    ], "The rest of the sentence is left out: it will not do.", None, lambda jp: [jp.replace("ないと", "ないの").replace("なくちゃ", "なくちゅ"), jp.replace("ないと", "ると").replace("なくちゃ", "ちゃない")], ALL))
    card("g:てもいい", "たべてもいい", "tabete mo ii", "て, も and いい: even if one does it, it is good. So one may. With か it is the most polite way to ask.", politely(sentences([
        ("はいって+も いい+です+か", "May I come in?", "Do you come in?", "Must I come in?"), ("これ+を たべて+も いい+です", "You may eat this.", "You have to eat this.", "This is good to eat."), ("ここ+に すわって+も いい+です+か", "May I sit here?", "Is somebody sitting here?", "Do you sit well here?"), ("ききたい とき+は きいて+も いい+です", "Whenever you want to ask, you may.", "You must not ask.", "It is good that you asked."),
        ("はやく かえって+も いい+です", "You may go home early.", "You have to go home early.", "You came home early."),
    ], "て, も and いい: one may.", ["も", "は", "を"], lambda jp: [jp.replace("て+も ", "+も ").replace("っ+も", "る+も"), jp.replace("て+も ", "た+も ")], ALL)))
    card("g:なくてもいい", "いかなくてもいい", "ikanakute mo ii", "Even if one does not do it, it is good. So nobody has to.", politely(sentences([
        ("いかなくても いい+です", "You do not have to go.", "You must not go.", "You have to go."), ("ぜんぶ たべなくても いい+です", "You do not have to eat all of it.", "You must not eat all of it.", "You may eat all of it."), ("まだ おきなくても いい+です", "You do not have to get up yet.", "You must not get up yet.", "You got up already."), ("わからなくても いい+です", "You do not have to understand it.", "It is good that you do not understand.", "You must not ask."),
    ], "Even without it all is well.", None, lambda jp: [jp.replace("なくても", "ないも"), jp.replace("なくても いい", "なければ いい")], ALL)))
    card("g:ても", "あめでも、たべても", "ame demo, tabete mo", "ても without the いい is even if. Names and な words take でも.", politely(sentences([
        ("あめ+でも いきます", "I go even if it rains.", "I go if it does not rain.", "It rains when I go."), ("さむくても およぎます", "I swim even if it is cold.", "I swim because it is not cold.", "If it is cold, I do not swim."), ("たべても おおきく なりません", "Even if I eat, I do not get big.", "If I do not eat, I do not get big.", "I eat and get big."), ("なん+でも いい+です", "Anything is fine.", "Nothing is fine.", "What is fine?"), ("だれ+でも できます", "Anybody can do it.", "Nobody can do it.", "Who can do it?"),
    ], "ても and でも: even if.", None, lambda jp: [jp.replace("+でも", "+ても").replace("くても", "いても").replace("べても", "べるも"), jp.replace("+でも", "+だも").replace("くても", "いでも").replace("べても", "べたも")], ALL)))
    kanji([("寺", "寺", "てら", "a temple", "Earth, and below it a hand that measures the time."), ("薬", "薬", "くすり", "medicine", "Grass on top, and below it something pleasant."), ("塩", "塩", "しお", "salt", "Earth, and a dish that waits for it."), ("湯", "お湯", "おゆ", "hot water", "Water on the left, and on the right the sun does its work."),
           ("強", "強い", "つよい", "strong", "A bow, and an insect that can lift more than you."), ("弱", "弱い", "よわい", "weak", "Two bows with feathers. Pretty, but nobody can draw them."), ("寒", "寒い", "さむい", "cold", "Under the roof somebody has stuffed straw, and there is still ice below."), ("熱", "熱い", "あつい", "hot", "Four small flames at the very bottom.")])
    return chapter("conditions", "If, and must", "Four ways to say if, what one has to do, what one may do, and what will not do at all.", [
        lesson("e23", "Always, and in that case", "On the thousand steps every step has an if. The monks say that this makes the way shorter.", [
            row("と is for things that follow by themselves. はるになると: when it becomes spring. Whatever comes after it happens every time, and nobody has to want it.", ["g:になると"], ["はる", "あたたかい", "みんな"]),
            row("なら takes up what somebody has said. You want fish? さかななら, if it is fish that you want. It is the if of shopkeepers and of good friends.", ["g:なら"], [])], ["と", "なら"]),
        lesson("e24", "Only if, and once", "The kettle in the temple is full of them. If it gets red, if it gets quiet, once it is white.", [
            row("ば asks for a condition. やすければ, only if it is cheap. All verbs do the same here, for once: the last sound goes to its e.", ["g:ば"], ["いっしょに"]),
            row("たら is the easiest and the most useful: the past and ら. It can be if, and it can be once, because in both cases the first thing has to be over.", ["g:たら"], ["ふる", "うち"])], ["おかねが", "だったら", "かえません"]),
        lesson("e25", "It will not do", "The monk Enku has nine rules. Seven of them end in the same two words.", [
            row("いけません is literally: that cannot go anywhere. だめ is the same among friends. はいってはいけません: as for going in, it will not do.", ["g:てはいけない"], ["わすれる"]),
            row("And now the longest word that you will ever love. いかなければなりません. If not going, it does not become anything. Two times no, and you have to go.", ["g:なければならない"], ["しお", "いれる", "くすり", "あした"]),
            row("Because life is short, friends stop halfway: いかないと. いかなくちゃ. Everybody knows how it goes on.", ["g:ないと"], [])], ["いけません", "なりません", "で", "ひとり", "いって"]),
        lesson("e26", "One may", "The novice asks for everything twice. The second time he uses でもいいですか.", [
            row("はいってもいいですか. Even if I come in, is it good? Whoever asks like that gets in almost everywhere.", ["g:てもいい"], ["つかう"]),
            row("The other way round nobody has to: いかなくてもいいです. It sounds like Sunday.", ["g:なくてもいい"], ["ぜんぶ"]),
            row("Alone, ても is even if. さむくても, even if it is cold. And なんでも, だれでも: whatever it is, whoever it is.", ["g:ても"], ["まぜる", "まず"])], ["も", "いい", "でも", "なん", "ききたい", "ときは"]),
        lesson("e27", "Signs from the temple", "They are cut into wood, and the monks paint them anew every spring.", [
            row("On the shelves beside the kettle.", ["寺", "薬", "塩", "湯"], ["てら", "おゆ"]),
            row("And on the scroll, where it says how the brew should be.", ["強", "弱", "寒", "熱"], [])]),
    ])


def wishes():
    a = ["たべる", "みる", "いく", "のむ", "かえる", "あう", "する", "くる", "うたう"]
    card("g:たい", "たべたい", "tabetai", "Take ます off and put たい on: I want to. Then it is a い word: たべたくない, たべたかった.", forms(a, tai, lambda v: "wants to " + VERBS[v][0], lambda v: [v + "たい", did(v) + "い"], lambda v: f"Take ます off {e.masu(v)} and put たい on: {tai(v)}.") + politely(sentences([
        ("みず+が のみたいです", "I want to drink water.", "I drink water.", "I do not want to drink water."), ("もう かえりたいです", "I want to go home now.", "I have gone home already.", "I do not want to go home yet."), ("うみ+に いきたくないです", "I do not want to go to the sea.", "I want to go to the sea.", "I cannot go to the sea."), ("あの うた+を うたいたかったです", "I wanted to sing that song.", "I want to sing that song.", "I sang that song."),
    ], "たい behaves like any い word.", None, lambda jp: [jp.replace("たくない", "たいない").replace("たかった", "たいでした").replace("たいです", "たいます"), jp.replace("たくない", "たいじゃない").replace("たかった", "たいった").replace("みたいです", "むたいです").replace("りたいです", "るたいです")], ALL)))
    card("g:ほしい", "ほしい", "hoshii", "For a thing, not a deed: みずがほしい, I would like water. What one wants gets a が.", politely(sentences([
        ("あたらしい ふね+が ほしい+です", "I would like a new boat.", "I have a new boat.", "I would like to go by boat."), ("なに+が ほしい+です+か", "What would you like?", "What do you have?", "Who would like it?"), ("おかね+は ほしくない+です", "I do not want money.", "I want money.", "I have no money."), ("いぬ+が ほしかった+です", "I wanted a dog.", "I want a dog.", "I had a dog."), ("ちから+が ほしい+です", "I would like strength.", "I am strong.", "I do not want strength."),
    ], "ほしい is for things, たい is for deeds.", ["が", "を", "に"], lambda jp: [jp.replace("ほしい+です", "ほしたい+です").replace("ほしくない", "ほしたくない").replace("ほしかった", "ほしたかった"), jp.replace("ほしい+です", "ほします").replace("ほしくない+です", "ほしません").replace("ほしかった+です", "ほしました")], ALL)))
    b = ["たべる", "みる", "いく", "のむ", "かえる", "まつ", "およぐ", "する", "くる"]
    card("g:よう", "いこう", "ikou", "Let us. る falls off for よう: たべよう. The others move to their o and add う: いこう. する is しよう, くる is こよう.",
         forms(b, shall, lambda v: "let us " + VERBS[v][0], lambda v: [stem(v) + "よう" if VERBS[v][3] != 1 else v[:-1] + "ろう", v + "よう"], lambda v: f"{v} goes its own way: {shall(v)}." if v in ("する", "くる") else f"る falls off, よう comes on: {shall(v)}." if VERBS[v][3] == 1 else f"The last sound moves from {v[-1]} to {O_ROW[U.index(v[-1])]}, then comes う: {shall(v)}."))
    card("g:ましょう", "いきましょう", "ikimashou", "The same with manners: ます becomes ましょう. With か behind it, it is an offer: shall we?", politely(sentences([
        ("いっしょに いきましょう", "Let us go together.", "We went together.", "Do you go alone?"), ("おちゃ+を のみましょうか", "Shall we drink tea?", "Did we drink tea?", "I want to drink tea."), ("すこし やすみましょう", "Let us rest a little.", "We rested a little.", "One must not rest."), ("あした はなしましょう", "Let us talk tomorrow.", "We talked yesterday.", "Tomorrow nobody talks."), ("わたし+が もちましょうか", "Shall I hold it for you?", "Did I hold it?", "Do you hold it for me?"),
    ], "ましょう: let us. With か it is an offer.", None, lambda jp: [jp.replace("ましょう", "ますよう"), jp.replace("ましょう", "ましたう")], ALL)))
    card("g:といった", "さむいといった", "samui to itta", "と closes what somebody said, like the marks around a quote. Then comes いう, to say.", politely(sentences([
        ("げん+さん+は さむい+と いいました", "Gen said that it is cold.", "Gen was cold and said nothing.", "It was cold when Gen talked."), ("はる+さん+は くる+と いいました", "Haru said that she comes.", "Haru came and said it.", "I told Haru to come."), ("だれ+も ありがとう+と いいませんでした", "Nobody said thank you.", "Everybody said thank you.", "I said thank you to nobody."), ("せんせい+は なん+と いいました+か", "What did the teacher say?", "Who is the teacher?", "What do I say to the teacher?"), ("これ+は かぎ+だ+と いいました", "He said that this is a key.", "This key was his.", "He asked for a key."),
    ], "と stands right behind what was said.", ["と", "を", "が"], lambda jp: [jp.replace("+と いい", "+を いい") if "だれ" in jp else jp.replace("+と いい", "+に いい"), jp.replace("+と いい", "+と+を いい")], ALL)))
    card("g:とおもう", "いいとおもう", "ii to omou", "The same と for thoughts. おもいます at the end makes everything softer: that is how I see it. Names need a だ before と.", politely(sentences([
        ("いい+と おもいます", "I think that it is good.", "I know that it is good.", "I think of something good."), ("あめ+だ+と おもいます", "I think that it is rain.", "I think in the rain.", "It rains, so I think."), ("だれも こない+と おもいます", "I think that nobody comes.", "Nobody thinks of coming.", "I think of nobody."), ("ほんとう+だ+と おもいました", "I thought that it was true.", "I think that it was a lie.", "It is true that I thought."), ("あや+さん+は わかった+と おもいます", "I think that Aya understood.", "Aya thinks that I understood.", "Aya understood my thoughts."),
    ], "と holds the thought, おもう has it.", ["と", "が", "を"], lambda jp: [jp.replace("+だ+と", "+と") if "+だ+と" in jp else jp.replace("+と おも", "+だ+と おも"), jp.replace("+と おも", "+を おも")], ALL)))
    card("g:てみる", "たべてみる", "tabete miru", "て and みる: do it and see what happens. That is to try.", politely(sentences([
        ("これ+を たべてみます", "I try this and see how it tastes.", "I see somebody who eats this.", "I do not eat this."), ("この みち+を いってみました", "I tried this road.", "I saw this road.", "I did not take this road."), ("わたし+が きいてみます", "I will try asking.", "I listen and look.", "I was asked."), ("ふね+に のってみたいです", "I would like to try going by boat.", "I would like to see a boat.", "I went by boat."), ("つかってみました", "I tried using it.", "I saw it being used.", "I could not use it."),
    ], "て and みる: do it, and see.", None, lambda jp: [jp.replace("てみ", "みて"), jp.replace("べてみ", "べみ").replace("ってみ", "りみ").replace("いてみ", "きみ")], ALL)))
    card("g:という", "はるというひと", "haru to iu hito", "という stands between a name and what it belongs to: a person called Haru.", politely(sentences([
        ("はる+と いう ひと+に あいました", "I met a person called Haru.", "Haru met a person.", "A person said Haru."), ("これ+は なん+と いう さかな+です+か", "What is this fish called?", "What does this fish say?", "Which fish do you like?"), ("これ+は なん+と いう はな+です+か", "What is this flower called?", "Whose flower is this?", "Where is this flower?"), ("うみ+と いう うた+を きいた", "I heard a song called The Sea.", "I heard the sea sing.", "The sea heard a song."), ("げん+と いう ひと+を しっています+か", "Do you know a person called Gen?", "Does Gen know somebody?", "Do you say Gen's name?"),
    ], "という ties a name to a thing.", ["と", "は", "の"], lambda jp: [jp.replace("+と いう ", "+を いう "), jp.replace("+と いう ", " ")], ALL)))
    card("g:つもり", "いくつもり", "iku tsumori", "つもり behind a plain verb is a plan: I intend to. A plan is a thing, so です follows.", politely(sentences([
        ("あした かえる つもり+です", "I intend to go home tomorrow.", "I went home yesterday.", "I have to go home tomorrow."), ("ここ+で まつ つもり+です", "I intend to wait here.", "I am waiting here already.", "Nobody waits here."), ("なに+を する つもり+です+か", "What do you intend to do?", "What did you do?", "What can you do?"), ("あの やま+に いかない つもり+です", "I do not intend to go to that mountain.", "I cannot go to that mountain.", "I went to that mountain."),
    ], "つもり is what somebody has in mind.", None, lambda jp: [jp.replace("つもり+です", "つもります"), jp.replace("る つもり", "ます つもり").replace("つ つもり", "ちます つもり").replace("ない つもり", "ません つもり")], ALL)))
    kanji([("言", "言う", "いう", "to say", "A mouth, and four lines come out of it."), ("思", "思う", "おもう", "to think", "A field to work in, and a heart below it."), ("夢", "夢", "ゆめ", "a dream", "Grass, an eye that is closed, and the evening."), ("歌", "歌", "うた", "a song", "Two mouths practise, and somebody yawns."),
           ("犬", "犬", "いぬ", "a dog", "Something big, and a drop of spit flies past its ear."), ("鳥", "鳥", "とり", "a bird", "Four claws below, and a long tail."), ("森", "森", "もり", "a forest", "Three trees are enough."), ("力", "力", "ちから", "strength", "An arm that shows off.")])
    return chapter("wishes", "Wishes, and what people say", "What you want, what we could do together, what somebody said, what you think, and what you have in mind.", [
        lesson("e28", "I want", "In the temple one may wish for everything, as long as one says it out loud and in a whole sentence.", [
            row("Take a verb in ます and swap the ます for たい: たべたい, I want to eat. From then on it is a い word, and you know how those behave.", ["g:たい"], ["うたう", "うた"]),
            row("たい is for deeds. For things there is ほしい. みずがほしい, and みずがのみたい: both end with you and a cup.", ["g:ほしい"], ["ほしい", "ちから"])]),
        lesson("e29", "Let us", "Two pilgrims sit on a step. Nobody knows which of them said it first: いこう.", [
            row("The short form is for friends, and for yourself in the morning: おきよう. It is a push, and it pushes the one who says it too.", ["g:よう"], []),
            row("With manners it is ましょう. And with か it turns into an offer: もちましょうか, shall I carry that?", ["g:ましょう"], ["すこし"])], ["もちましょうか"]),
        lesson("e30", "He said, I think", "The bell says something different to everyone. The monks write it down.", [
            row("Whatever somebody said comes first, then と, then いう. The sentence in front stays plain, even if it was said with the finest manners.", ["g:といった"], ["いう", "ありがとう"]),
            row("Thoughts work in the same way. いいとおもいます. Whoever leaves the おもいます away is either very sure or very young.", ["g:とおもう"], ["おもう"])], ["だと", "いいませんでした", "こない", "わかった"]),
        lesson("e31", "Try it", "What is this brew called? Nobody knows. Has anybody tried it? That is how it got its name.", [
            row("たべてみる: eat it, and see. The みる is the seeing that comes after the deed.", ["g:てみる"], []),
            row("という is a と and an いう that have grown together with a name. はるというひと: a person of whom one says Haru.", ["g:という"], []),
            row("And つもり is what one has in mind. It is not a promise. The monks are strict about that.", ["g:つもり"], [])], ["つもり", "いう", "のって", "のってみたいです", "きいた"]),
        lesson("e32", "Signs that dream", "Four for what goes on inside, and four for what goes on outside.", [
            row("Say, think, dream, sing.", ["言", "思", "夢", "歌"], []),
            row("A dog, a bird, a forest, and an arm that is proud of itself.", ["犬", "鳥", "森", "力"], [])]),
    ])


NUMBERS = ["", "いち", "に", "さん", "よん", "ご", "ろく", "なな", "はち", "きゅう"]


def number(n):
    out = ""
    if n >= 1000: out += {1: "せん", 3: "さんぜん", 8: "はっせん"}.get(n // 1000, NUMBERS[n // 1000] + "せん"); n %= 1000
    if n >= 100: out += {1: "ひゃく", 3: "さんびゃく", 6: "ろっぴゃく", 8: "はっぴゃく"}.get(n // 100, NUMBERS[n // 100] + "ひゃく"); n %= 100
    if n >= 10: out += (NUMBERS[n // 10] if n >= 20 else "") + "じゅう"; n %= 10
    return out + NUMBERS[n]


def counted(rows, why):
    """From a number to its word and back. A row is (word, meaning, wrong words)."""
    out = []
    for i, (jp, en, *bad) in enumerate(rows):
        rest = [r for r in rows if r[0] != jp]
        tell = f"{jp} is {en}. {why}"
        near = g.dice.sample(rest, 3)
        if i % 3 != 1: out.append(ex("MEANING", jp, en, [r[1] for r in near], jp, tell))
        out.append(ex("WORD", en, jp, bad + [r[0] for r in near], jp, tell))
    return out


def giving():
    card("g:あげる", "あげる", "ageru", "I give, or somebody gives to somebody else: あげる. The one who gets it has a に.", politely(sentences([
        ("ともだち+に ほん+を あげました", "I gave a book to my friend.", "My friend gave me a book.", "I got a book from my friend."), ("わたし+は ねこ+に みず+を あげます", "I give the cat water.", "The cat gives me water.", "I take the water from the cat."), ("はる+さん+は げん+さん+に かさ+を あげました", "Haru gave Gen an umbrella.", "Gen gave Haru an umbrella.", "Haru got an umbrella from Gen."), ("こども+に パン+を あげましょう", "Let us give the child bread.", "The child gives us bread.", "We ate the child's bread."), ("だれ+に はな+を あげました+か", "Who did you give flowers to?", "Who gave you flowers?", "Who likes flowers?"),
    ], "あげる goes away from me.", ["に", "を", "が"], lambda jp: [jp.replace("あげ", "くれ"), jp.replace("+に ", "+を ", 1).replace("+を あ", "+に あ")], ALL + ("GAP",))))
    card("g:くれる", "くれる", "kureru", "Somebody gives to me: くれる. It always points at the one who is talking, so わたしに can stay away.", politely(sentences([
        ("ともだち+が ほん+を くれました", "My friend gave me a book.", "I gave my friend a book.", "My friend took my book."), ("あや+さん+が おちゃ+を くれました", "Aya gave me tea.", "I gave Aya tea.", "Aya drank tea."), ("だれも なにも くれませんでした", "Nobody gave me anything.", "I gave nobody anything.", "Nobody got anything from me."), ("せんせい+が くすり+を くれました", "The teacher gave me medicine.", "I gave the teacher medicine.", "The teacher took medicine."), ("これ+を くれます+か", "Will you give me this?", "Shall I give you this?", "Did somebody give you this?"),
    ], "くれる comes to me.", ["が", "に", "を"], lambda jp: [jp.replace("くれ", "あげ"), jp.replace("+が ", "+に+を ", 1) if "+が " in jp else jp.replace("くれ", "くられ")], ALL)))
    card("g:もらう", "もらう", "morau", "The same story, told by the one who gets it: もらう, to receive. The giver has a に, and sometimes a から.", politely(sentences([
        ("ともだち+に ほん+を もらいました", "I got a book from my friend.", "I gave my friend a book.", "My friend got a book from me."), ("はる+さん+から てがみ+を もらいました", "I got a letter from Haru.", "I wrote Haru a letter.", "Haru got a letter from me."), ("だれ+に もらいました+か", "Who did you get it from?", "Who did you give it to?", "Who got it?"), ("こども+は パン+を もらいました", "The child got bread.", "The child gave bread away.", "The child gave me bread."), ("おかね+を もらいたいです", "I want to get money.", "I want to give money.", "I got money."),
    ], "もらう is told by the one who receives.", ["に", "を", "が"], lambda jp: [jp.replace("もらい", "くれ"), jp.replace("もらい", "もらえり")], ALL)))
    card("g:てくれる", "てつだってくれた", "tetsudatte kureta", "A deed can be a present as well. て and くれる: somebody did it for me. て and もらう: I had it done. て and あげる: I did it for somebody.", politely(sentences([
        ("げん+さん+が てつだってくれました", "Gen helped me, and that was kind.", "I helped Gen.", "Gen did not want to help."), ("みち+を おしえてくれました", "Somebody told me the way.", "I told somebody the way.", "I know the way."), ("はる+さん+に よんでもらいました", "I had Haru read it for me.", "I read it to Haru.", "Haru got something to read."), ("こども+に ほん+を よんであげました", "I read a book to the child.", "The child read a book to me.", "I gave the child a book."), ("だれも まってくれませんでした", "Nobody waited for me.", "I waited for nobody.", "Nobody had to wait."), ("ちょっと まってくれます+か", "Will you wait for me a moment?", "Shall I wait for you a moment?", "Did you wait long?"),
    ], "The verb behind て says who has to say thank you.", None, lambda jp: [jp.replace("てくれ", "てあげ").replace("でもらい", "でくれ").replace("であげ", "でくれ"), jp.replace("てくれ", "くれ").replace("でもらい", "もらい").replace("であげ", "あげ")], ALL)))
    card("g:ください", "みずをください", "mizu o kudasai", "Behind a thing, ください asks for it. Behind て it asks for a deed: まってください, please wait.", politely(sentences([
        ("みず+を ください", "Water, please.", "Here is water.", "Is there water?"), ("ちょっと まってください", "Please wait a moment.", "I waited a moment.", "Wait no longer."), ("なまえ+を かいてください", "Please write your name.", "I wrote my name.", "What is your name?"), ("もう いちど いってください", "Please say it once more.", "He said it once more.", "Do not say it again."), ("これ+を ひとつ ください", "One of these, please.", "This is one.", "I have one of these."), ("わたし+に みせてください", "Please show it to me.", "I show it to you.", "I saw it."),
    ], "ください asks politely, for things and for deeds.", None, lambda jp: [jp.replace("てください", "たください") if "てください" in jp else jp.replace("+を ください", "+が ください").replace("ひとつ ください", "ひとつ+が ください"), jp.replace("ください", "くれさい")], ALL)))
    card("g:ないでください", "いかないでください", "ikanaide kudasai", "Please do not: take the ない form and put で on it.", politely(sentences([
        ("いかないでください", "Please do not go.", "Please go.", "You must go."), ("わすれないでください", "Please do not forget it.", "Please forget it.", "I did not forget."), ("まど+を あけないでください", "Please do not open the window.", "Please open the window.", "The window does not open."), ("ここ+で およがないでください", "Please do not swim here.", "Please swim here.", "I do not swim here."), ("ひとり+で いかないでください", "Please do not go alone.", "I do not go alone.", "Please go alone."),
    ], "ないでください: please do not.", None, lambda jp: [jp.replace("ないで", "なくて"), jp.replace("ないでください", "ないください")], ALL)))
    ones = [(number(i), str(i)) for i in range(1, 11)]
    card("g:1から10", "いち、に、さん", "ichi, ni, san", "Ten words, and they carry you up to ninety-nine. Four is よん and seven is なな, but in some places people say し and しち.", counted(ones, "One to ten one simply has to say aloud, often."))
    card("g:さんじゅう", "さんじゅうに", "sanjuuni", "Three ten two: 32. Nothing new has to be learned. A number is said in the order in which it is written.",
         counted([(number(n), str(n), number(int(str(n)[::-1])) if str(n) != str(n)[::-1] and n % 10 else number(n) + "じゅう", number(n).replace("じゅう", "じゅうじゅう")) for n in (11, 14, 20, 32, 47, 58, 63, 79, 86, 95)], "First how many tens, then the rest."))
    card("g:ひゃく", "ひゃく、せん", "hyaku, sen", "A hundred and a thousand. Some of them stumble over their own tongue: さんびゃく, ろっぴゃく, はっぴゃく, さんぜん, はっせん.",
         counted([(number(n), str(n), w) for n, w in ((100, "いちひゃく"), (300, "さんひゃく"), (500, "ごびゃく"), (600, "ろくひゃく"), (800, "はちひゃく"), (1000, "いちひゃくじゅう"), (3000, "さんせん"), (8000, "はちせん"), (250, "にごじゅうひゃく"), (1200, "せんじゅうに"))], "Three, six and eight change the sound that follows."))
    card("g:ひとつ", "ひとつ、ふたつ", "hitotsu, futatsu", "For things of any shape there is an older row of numbers: ひとつ, ふたつ, みっつ, up to とお for ten.", counted([("ひとつ", "one thing", "いちつ"), ("ふたつ", "two things", "につ"), ("みっつ", "three things", "さんつ"), ("よっつ", "four things", "しつ"), ("いつつ", "five things", "ごつ"), ("むっつ", "six things", "ろくつ"), ("ななつ", "seven things", "なのつ"), ("やっつ", "eight things", "はちつ"), ("ここのつ", "nine things", "きゅうつ"), ("とお", "ten things", "じゅうつ")], "The old numbers count things of any shape.") + politely(sentences([
        ("たまご+を みっつ ください", "Three eggs, please.", "Two eggs, please.", "I have three eggs."), ("いくつ ほしい+です+か", "How many would you like?", "Which one would you like?", "What does it cost?"), ("いし+が ふたつ あります", "There are two stones.", "There are three stones.", "There is a stone."), ("ひとつ+も ありません", "There is not a single one.", "There is only one.", "There are many."),
    ], "The number stands right in front of the verb.", None, lambda jp: [jp.replace("みっつ", "さん").replace("ふたつ", "に").replace("いくつ", "いくら").replace("ひとつ+も", "ひとつ+が"), jp.replace("+が ふたつ", "+の ふたつ+を").replace("+を みっつ", "+が みっつ+を").replace("+も ありません", "+も あります").replace("いくつ", "なん")], ("MEANING", "WORD"))))
    card("g:にん", "ひとり、ふたり、さんにん", "hitori, futari, sannin", "People: ひとり, ふたり, and from three on the number and にん.", counted([("ひとり", "one person", "いちにん"), ("ふたり", "two people", "ににん"), ("さんにん", "three people", "みっつにん"), ("よにん", "four people", "よんつ"), ("ごにん", "five people", "いつにん"), ("じゅうにん", "ten people", "とおにん")], "Two exceptions, and then only にん.") + politely(sentences([
        ("こども+が さんにん います", "There are three children.", "There are three things.", "The child is three."), ("ひとり+で いきます", "I go alone.", "One person comes.", "We go together."), ("なんにん いました+か", "How many people were there?", "Who was there?", "How many things were there?"), ("ふたり+で たべましょう", "Let us eat, the two of us.", "Two people ate.", "Let us eat two of them."),
    ], "People are counted with にん, apart from the first two.", None, lambda jp: [jp.replace("さんにん", "みっつ").replace("ひとり", "ひとつ").replace("なんにん", "いくつ").replace("ふたり", "ふたつ"), jp.replace("さんにん", "さん").replace("ひとり+で", "いちにん+で").replace("なんにん", "なんひと").replace("ふたり+で", "ににん+で")], ("MEANING", "WORD"))))
    card("g:ほん", "いっぽん、にひき、さんまい", "ippon, nihiki, sanmai", "Long things are ほん, small animals ひき, flat things まい. One, three, six and eight pull the sound along: いっぽん, さんぼん, いっぴき.", counted([
        ("いっぽん", "one long thing", "いちほん"), ("にほん", "two long things", "にぼん"), ("さんぼん", "three long things", "さんほん"), ("いっぴき", "one small animal", "いちひき"), ("にひき", "two small animals", "にぴき"), ("さんびき", "three small animals", "さんひき"), ("いちまい", "one flat thing", "いっまい"), ("にまい", "two flat things", "にっまい"), ("さんまい", "three flat things", "さんばい"),
    ], "ほん is long, ひき is alive, まい is flat.") + politely(sentences([
        ("ねこ+が にひき います", "There are two cats.", "There are two long cats.", "There is one cat."), ("かさ+を いっぽん かいました", "I bought one umbrella.", "I bought one flat thing.", "I sold two umbrellas."), ("かみ+を さんまい ください", "Three sheets of paper, please.", "Three long papers, please.", "Two sheets of paper, please."), ("さかな+が さんびき いました", "There were three fish.", "There were two fish.", "The fish were three years old."),
    ], "The shape decides which word counts.", None, lambda jp: [jp.replace("にひき", "にほん").replace("いっぽん", "いちまい").replace("さんまい", "さんびき").replace("さんびき い", "さんにん い"), jp.replace("にひき", "にぴき").replace("いっぽん", "いちほん").replace("さんまい", "さんぼん").replace("さんびき い", "さんひき い")], ("MEANING", "WORD"))))
    kanji([("一", "一", "いち", "1", "One line."), ("二", "二", "に", "2", "Two lines."), ("三", "三", "さん", "3", "Three lines. Here the easy part ends."), ("四", "四", "よん", "4", "A window with two curtains."), ("五", "五", "ご", "5", "Five strokes, if you count one corner twice."), ("六", "六", "ろく", "6", "A hat on two legs.")])
    kanji([("七", "七", "なな", "7", "A seven that lies on its back."), ("八", "八", "はち", "8", "Two that cannot agree on a direction."), ("九", "九", "きゅう", "9", "Almost ten, with a hook to pull itself up."), ("十", "十", "じゅう", "10", "A crossroads."), ("百", "百", "ひゃく", "100", "A white thing with one line on top."), ("千", "千", "せん", "1000", "A ten that wears a feather.")])
    return chapter("giving", "Giving, asking and counting", "Who gives what to whom, how one asks for something, and numbers for people, fish and everything else.", [
        lesson("e33", "To you, to me", "Homura gives nothing away, she says. Then she gives you something and says that it was yours all along.", [
            row("English has one give. Japanese looks at the direction. Away from me it is あげる.", ["g:あげる"], ["あげる"]),
            row("Towards me it is くれる. Whoever says くれる has already said thank you, in a way.", ["g:くれる"], ["くれる"]),
            row("And the one who holds the present in the end can tell the same story with もらう.", ["g:もらう"], ["もらう"])], ["だれも", "なにも"]),
        lesson("e34", "A deed as a present", "The road over the ash is swept every morning. Somebody does it for everybody, and nobody has ever seen who.", [
            row("Put the same three behind て, and a deed becomes a present. てつだってくれました: he helped, and he helped me. Without くれる it would only be a fact.", ["g:てくれる"], ["てつだう", "おしえる", "ちょっと"])], ["まってくれませんでした"]),
        lesson("e35", "Please", "At the gate to the wilds hangs a list. It asks for everything, very politely.", [
            row("みずをください. That is all. With て in front it asks for a deed: まってください.", ["g:ください"], ["みせる", "どうぞ"]),
            row("And please not: いかないでください. It hangs in the air for a moment, that sentence.", ["g:ないでください"], [])], ["いちど", "ください", "ひとつ"]),
        lesson("e36", "Counting", "The old fire under the mountain cannot sleep. It has tried everything apart from counting.", [
            row("Ten words. Say them aloud, on every staircase, until your feet know them.", ["g:1から10"], []),
            row("Then it only goes on building. さんじゅうに, three ten two. Whoever invented this wanted to help children.", ["g:さんじゅう"], []),
            row("ひゃく is a hundred, せん is a thousand. Now and then the tongue takes a shortcut, and the shortcut became the rule.", ["g:ひゃく"], [])], NUMBERS[1:] + ["じゅう", "ひゃく", "せん", "びゃく", "ぴゃく", "ぜん", "ろっ", "はっ"]),
        lesson("e37", "One long, two flat, three alive", "Nobody in Japan says two umbrellas. They say: umbrellas, two long ones.", [
            row("When in doubt take the old row: ひとつ, ふたつ, みっつ. It fits almost everything, apart from people. People take it badly.", ["g:ひとつ"], ["ひとつ", "ふたつ", "みっつ", "いくつ"]),
            row("People are ひとり, ふたり, さんにん.", ["g:にん"], ["ひとり", "ふたり", "なんにん"]),
            row("Long things, small animals, flat things. There are more of these words, for boats, for books, for cups. These three get you through a harbour.", ["g:ほん"], ["かみ"])],
            ["いっぽん", "にほん", "さんぼん", "いっぴき", "にひき", "さんびき", "いちまい", "にまい", "さんまい", "よっつ", "いつつ", "むっつ", "ななつ", "やっつ", "ここのつ", "とお", "さんにん", "よにん", "ごにん", "じゅうにん"]),
        lesson("e38", "Signs to count with", "They are the oldest signs of all. Somebody wanted to remember how many sheep there were.", [
            row("One to six. The first three are a present.", ["一", "二", "三", "四", "五", "六"], []),
            row("Seven to ten, a hundred and a thousand.", ["七", "八", "九", "十", "百", "千"], [])]),
    ])


def build():
    chapters = [doing(), conditions(), wishes(), giving()]
    before = {w["kana"] for f in ("grammar", "being", "essential") for w in json.loads((OUT.parent / f"{f}.json").read_text())["words"]}
    used = [w for w in dict.fromkeys(w for c in chapters for l in c["lessons"] for w in l["words"]) if w not in before]
    return {"chapters": chapters, "cards": list(g.CARDS), "words": [{"kana": w, "meaning": cap(MEANING[w].removeprefix("a ").removeprefix("an "))} for w in used]}


if __name__ == "__main__":
    book = build()
    OUT.write_text(json.dumps(book, ensure_ascii=False, indent=1) + "\n")
    tasks = [t for c in book["cards"] for t in c["tasks"]]
    for u in dict.fromkeys(g.UNKNOWN): print("not taught:", *u)
    print(f"{sum(len(c['lessons']) for c in book['chapters'])} lessons, {len(book['cards'])} topics, {len(tasks)} exercises, {len(book['words'])} words")
