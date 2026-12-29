"""Writes the lessons to core/learn/src/main/resources/learn/kana.json. See docs/learning.md."""
import json,pathlib,re
def rows(s): return [r.split() for r in s.strip().split('/')]
H={}; K={}
def hints(d,text):
    for l in text.strip().split('\n'):
        k,h=l.split(' ',1); d[k]=h
hints(H,'''あ A cross with a big loop below. Ah, an apple hanging on its stem.
い Two short strokes side by side, like two eels standing up.
う Somebody bends forward and says: ooh, my back.
え A dot above a bird that spreads its wings. An egg is already in the air.
お A cross, a loop and a splash on the right. Oh, it spilled.
か A curved cut, and a chip flies off to the right. Carving goes ka, ka, ka.
き Two crossbars and a bow at the bottom: an old key.
く An open beak. The cuckoo calls ku.
け A keg from the side, with its tap on the right.
こ Two short lines that face each other, like two koi in a pond.
さ A sack, tied once at the top. き is tied twice.
し One long fishing hook. She caught something.
す A noodle with a loop in it. Slurp: su.
せ An open mouth with one tooth. It wants to say something.
そ One zigzag without lifting the pen: a seam that was sewn.
た A small t on the left, two lines on the right. T and a: ta.
ち It looks like a 5 with a round cheek.
つ One wave rolling in, a tsunami.
て The edge of a table on one bent leg.
と A foot with a thorn in the toe.
な A cross, a drop and a knot at the bottom. Knot: na.
に A bent knee, and two short lines beside it.
ぬ Noodles that cross, and the last one ends in a loop.
ね A post, and behind it a cat with a curled tail. A cat is ねこ.
の One round stroke, like a no entry sign.
は A post, and beside it a chair where somebody laughs: ha.
ひ A wide grin from ear to ear. He laughs: hi.
ふ Mount Fuji with a cloud on each side.
へ A low hill. Hey, that is easy to climb.
ほ は with one more bar on top. It laughs twice: ho ho.
ま Mama carries two trays at once.
み It looks like 21, written in one swing. Me at 21.
む A cow with a curled tail, and a fly beside it: moo.
め An eye with a line through it. The word for eye is め.
も A fishing hook with two bars: more bait.
や The head of a yak, horns included.
ゆ A fish that makes a U-turn.
よ A yo-yo hanging from a finger.
ら A rabbit sits up and lifts one ear.
り Two reeds, and the right one is longer.
る A road with a loop at the end. In the loop lies a ruby.
れ A post, and somebody ready to run. The foot points away.
ろ The road of る, but the ruby is gone.
わ A post and a big round belly. Wah, too much cake.
を Somebody steps over a puddle. It is written wo, said o, and only used as a particle.
ん A handwritten n that reached the end of the line.''')
hints(K,'''ア An axe: a sharp edge and a handle.
イ An easel, seen from the side.
ウ う in straight lines. The bent back became a roof.
エ An elevator between two floors.
オ Somebody runs with both arms out: oh, late again.
カ か without the flying chip.
キ き without the bow at the bottom. The same key.
ク A cook's hat, seen from the side.
ケ A K that leans to one side.
コ Two corners. Corner: ko.
サ Two posts through one bar: a sawhorse.
シ Two drops above each other, and a stroke that rises. She looks up.
ス A coat hanger for a suit.
セ せ with one line less.
ソ One drop, and a stroke that falls from the top. So it drops.
タ ク with a dash inside. The target was hit.
チ A cheerful figure with both arms out.
ツ Two drops side by side, and a stroke that falls. The outline follows つ.
テ A telephone pole with two wires.
ト A totem pole with one arm.
ナ A knife that crosses a line. A knife is ナイフ.
ニ Two lines, and に also means two.
ヌ Chopsticks that cross and catch a noodle.
ネ A necktie with its knot on top. A necktie is ネクタイ.
ノ One single stroke. No second one.
ハ Two halves that fall apart. Half: ha.
ヒ A heel and a sole: a shoe from the side.
フ A flag, folded at the corner by the wind: fu.
ヘ The same hill as へ.
ホ A holy cross with a candle on each side.
マ Mama points down: that spot there.
ミ Three short lines. In old counting, mi means three.
ム The muzzle of a cow: moo.
メ Two strokes that cross. め without its round part.
モ も with corners.
ヤ や with one stroke less.
ユ A U-boat with a flat deck.
ヨ A comb with three teeth. Yo, nice hair.
ラ A bowl of ramen, with chopsticks lying on top.
リ The two reeds of り, a little straighter.
ル Two routes: one goes straight, one turns up.
レ A ray of light that bounces off the floor.
ロ A rope, laid out as a square.
ワ A glass of water. ウ without the dot on top.
ヲ フ with one more bar. Written wo, said o, and you will rarely meet it.
ン One drop, and a stroke that rises. ソ falls, ン rises.''')
def lesson(id,title,scene,rs,words): return dict(id=id,title=title,scene=scene,rows=rs,words=words.split())
def R(text,cards,each=True): return dict(text=text,cards=cards.split(),each=each)
hira=[
 lesson('h1','Vowels and K','Forget the alphabet for a moment. Each sign here is a whole sound, and it is always read the same way.',
  [R('Five vowels, and that is all of them. a as in father, i as in machine, u as in soup, e as in pet, o as in old.','あ い う え お'),R('Put a k in front of each vowel. Every row after this one works the same way.','か き く け こ')],'いえ あお うえ あき いけ えき かお こえ かい いく'),
 lesson('h2','S and T','Three signs in this lesson refuse to follow their row. Look out for them.',
  [R('The s row. One sound is different: し is shi, not si.','さ し す せ そ'),R('The t row. Two sounds are different: ち is chi and つ is tsu.','た ち つ て と')],'さけ すし いす あさ くち した そと つき たこ かさ うた くつ いし せかい'),
 lesson('h3','N and H','Halfway through the basic signs. Some of them now begin to look alike, so look at how they end.',
  [R('The n row. ぬ and ね both end in a small loop.','な に ぬ ね の'),R('The h row. ふ is said fu, softly, with both lips.','は ひ ふ へ ほ')],'はな ねこ いぬ ひと ふね さかな なつ にく ほし はし はこ おかね ほね にし'),
 lesson('h4','M and Y','A short one. The y row has only three signs.',
  [R('The m row. め looks like ぬ, but has no loop at the end.','ま み む め も'),R('The y row skips two vowels, so only ya, yu and yo exist.','や ゆ よ')],'やま うみ あめ ゆき みみ むし まち もち ゆめ やさい なまえ みち ゆみ くも'),
 lesson('h5','R, W and N','The last basic signs. After this you can write any clear sound in Japanese.',
  [R('The r row. The r is light: the tongue taps once, between r, l and d.','ら り る れ ろ'),R('Three single signs. を marks the object of a sentence, and ん is the only consonant that stands alone.','わ を ん')],'さくら とり くるま ほん さる そら もり りす わに かわ きりん よる ひかり いろ わたし みかん'),
 lesson('h6','Voiced sounds','No new signs today. Two small strokes change the ones you know.',
  [R('Two strokes turn k into g.','が ぎ ぐ げ ご',False),R('Two strokes turn s into z. Only じ is different: ji.','ざ じ ず ぜ ぞ',False),R('Two strokes turn t into d. ぢ and づ also exist, said ji and zu, but you will rarely see them.','だ で ど',False),R('With h, two strokes make b.','ば び ぶ べ ぼ',False),R('A small circle instead makes p. Only the h row has it.','ぱ ぴ ぷ ぺ ぽ',False)],'みず かぜ かぎ うさぎ たべもの まど ともだち でぐち いりぐち かばん えんぴつ ごはん ひざ てがみ ちず みぎ ひだり くじら かぞく たんぽぽ'),
 lesson('h7','Small ya, yu, yo','Two signs, one sound. The size makes the difference.',
  [R('A small ゃ, ゅ or ょ melts into the sign before it: き and a small ゃ become kya, one beat.','きゃ にゃ ひゃ みゃ りゃ',False),R('With し, ち and じ the y disappears: sha, cha, ja.','しゃ ちゃ じゃ',False),R('It also works with the voiced signs.','ぎゃ びゃ ぴゃ',False)],'おちゃ かしゅ じしょ しゃしん でんしゃ ひゃく きんぎょ しゅくだい いしゃ ちゃいろ かいしゃ じゃがいも'),
 lesson('h8','Small tsu and long vowels','The last lesson is about time: how long a sound lasts can change the word.',
  [R('A small っ is a short stop. The next consonant is held for one beat: きって is ki, stop, te.','っ',False),R('A vowel can last two beats. あ, い and う are simply written again. A long o is mostly written with う, a long e mostly with い.','おう',False)],'きって ざっし がっこう おかあさん おとうさん せんせい こおり きっぷ とけい ゆうき にっき ぎゅうにゅう きょう くうき りょこう'),
]
kata=[
 lesson('k1','Vowels and K','The same sounds again, in a sharper hand. Words from other countries wear these signs.',
  [R('The five vowels. Compare them with hiragana, some are close relatives.','ア イ ウ エ オ'),R('The k row. カ and キ are easy, you know them already.','カ キ ク ケ コ')],'ココア キウイ カカオ エコ コア イカ'),
 lesson('k2','S and T','Be careful with the small drops. Their direction decides everything.',
  [R('The s row. In シ the drops lie above each other, and the stroke rises.','サ シ ス セ ソ'),R('The t row. In ツ the drops lie side by side, and the stroke falls.','タ チ ツ テ ト')],'アイス テスト タコス テキスト スイカ サイト コスト タイツ タイ'),
 lesson('k3','N and H','These are quick. Three of them have only one or two strokes.',
  [R('The n row. ニ is two lines, ノ is one.','ナ ニ ヌ ネ ノ'),R('The h row. ヘ is the same in both scripts.','ハ ヒ フ ヘ ホ')],'ネクタイ ナイフ テニス ココナツ ナイト ホスト'),
 lesson('k4','M and Y','You will recognise most of them.',
  [R('The m row. ミ has three strokes, シ only two and a rising one.','マ ミ ム メ モ'),R('The y row: three signs again.','ヤ ユ ヨ')],'タイヤ トマト ハム メモ タイム マスク ミス マイク'),
 lesson('k5','R, W and N','The last basic signs, and with them half of every menu.',
  [R('The r row. English l and r both end up here.','ラ リ ル レ ロ'),R('ン rises, ソ falls. ヲ exists, but you will hardly ever see it.','ワ ヲ ン')],'カメラ ホテル メロン レモン ミルク トイレ ワイン ライオン アメリカ クリスマス ハンカチ フランス イルカ ランチ レストラン'),
 lesson('k6','Voiced sounds','The two strokes and the small circle work exactly as before.',
  [R('Two strokes turn k into g.','ガ ギ グ ゲ ゴ',False),R('Two strokes turn s into z, and シ into ji.','ザ ジ ズ ゼ ゾ',False),R('Two strokes turn t into d.','ダ デ ド',False),R('Two strokes turn h into b.','バ ビ ブ ベ ボ',False),R('The small circle makes p.','パ ピ プ ペ ポ',False)],'バナナ ピアノ テレビ ラジオ ゴリラ パン ペン ドア ガラス ズボン ダンス パンダ ビル プリン サラダ ボタン バス オレンジ ピザ'),
 lesson('k7','Small ya, yu, yo','You know the rule. Now it brings shirts, jam and chocolate.',
  [R('A small ャ, ュ or ョ melts into the sign before it.','キャ ニャ ヒャ ミャ リャ',False),R('With シ, チ and ジ the y disappears.','シャ チャ ジャ',False),R('And with the voiced signs.','ギャ ビャ ピャ',False)],'キャンプ シャツ ジャム チョコ キャベツ チャンス ジャンプ チャイム キャンセル シャベル ジャズ'),
 lesson('k8','Long lines and borrowed sounds','Katakana has two tricks that hiragana does not need.',
  [R('A long vowel is a simple line: ケーキ is ke, longer, ki.','ー',False),R('The small ッ is the same short stop as before.','ッ',False),R('Small vowels build sounds that Japanese did not have, such as fa, fi, ti or che.','ファ',False)],'ケーキ コーヒー ビール スープ ベッド サッカー チーズ カフェ パーティー ロボット フォーク ソファ クッキー コップ ギター ボール ゲーム バター スキー ヨット チケット'),
]
mean={}
def m(s):
    for p in s.strip().split(','):
        k,v=p.strip().split('=',1); assert k not in mean,k; mean[k]=v
m('いえ=House,あお=Blue,うえ=Above,あき=Autumn,いけ=Pond,えき=Station,かお=Face,こえ=Voice,かい=Shell,いく=To go')
m('さけ=Salmon,すし=Sushi,いす=Chair,あさ=Morning,くち=Mouth,した=Below,そと=Outside,つき=Moon,たこ=Octopus,かさ=Umbrella,うた=Song,くつ=Shoes,いし=Stone,せかい=World')
m('はな=Flower,ねこ=Cat,いぬ=Dog,ひと=Person,ふね=Boat,さかな=Fish,なつ=Summer,にく=Meat,ほし=Star,はし=Bridge,はこ=Box,おかね=Money,ほね=Bone,にし=West')
m('やま=Mountain,うみ=Sea,あめ=Rain,ゆき=Snow,みみ=Ear,むし=Insect,まち=Town,もち=Rice cake,ゆめ=Dream,やさい=Vegetables,なまえ=Name,みち=Road,ゆみ=Bow for arrows,くも=Cloud')
m('さくら=Cherry blossom,とり=Bird,くるま=Car,ほん=Book,さる=Monkey,そら=Sky,もり=Forest,りす=Squirrel,わに=Crocodile,かわ=River,きりん=Giraffe,よる=Night,ひかり=Light,いろ=Colour,わたし=I or me,みかん=Mandarin orange')
m('みず=Water,かぜ=Wind,かぎ=Key,うさぎ=Rabbit,たべもの=Food,まど=Window,ともだち=Friend,でぐち=Exit,いりぐち=Entrance,かばん=Bag,えんぴつ=Pencil,ごはん=Cooked rice,ひざ=Knee,てがみ=Letter,ちず=Map,みぎ=Right,ひだり=Left,くじら=Whale,かぞく=Family,たんぽぽ=Dandelion')
m('おちゃ=Tea,かしゅ=Singer,じしょ=Dictionary,しゃしん=Photo,でんしゃ=Train,ひゃく=Hundred,きんぎょ=Goldfish,しゅくだい=Homework,いしゃ=Doctor,ちゃいろ=Brown,かいしゃ=Company,じゃがいも=Potato')
m('きって=Stamp,ざっし=Magazine,がっこう=School,おかあさん=Mother,おとうさん=Father,せんせい=Teacher,こおり=Ice,きっぷ=Ticket,とけい=Clock,ゆうき=Courage,にっき=Diary,ぎゅうにゅう=Milk,きょう=Today,くうき=Air,りょこう=Trip')
m('ココア=Cocoa,キウイ=Kiwi,カカオ=Cacao,エコ=Eco-friendly,コア=Core,イカ=Squid')
m('アイス=Ice cream,テスト=Test,タコス=Tacos,テキスト=Textbook,スイカ=Watermelon,サイト=Website,コスト=Cost,タイツ=Tights,タイ=Thailand')
m('ネクタイ=Necktie,ナイフ=Knife,テニス=Tennis,ココナツ=Coconut,ナイト=Knight,ホスト=Host')
m('タイヤ=Tyre,トマト=Tomato,ハム=Ham,メモ=Memo,タイム=Time,マスク=Mask,ミス=Mistake,マイク=Microphone')
m('カメラ=Camera,ホテル=Hotel,メロン=Melon,レモン=Lemon,ミルク=Milk,トイレ=Toilet,ワイン=Wine,ライオン=Lion,アメリカ=America,クリスマス=Christmas,ハンカチ=Handkerchief,フランス=France,イルカ=Dolphin,ランチ=Lunch,レストラン=Restaurant')
m('バナナ=Banana,ピアノ=Piano,テレビ=Television,ラジオ=Radio,ゴリラ=Gorilla,パン=Bread,ペン=Pen,ドア=Door,ガラス=Glass,ズボン=Trousers,ダンス=Dance,パンダ=Panda,ビル=Building,プリン=Custard pudding,サラダ=Salad,ボタン=Button,バス=Bus,オレンジ=Orange,ピザ=Pizza')
m('キャンプ=Camping,シャツ=Shirt,ジャム=Jam,チョコ=Chocolate,キャベツ=Cabbage,チャンス=Chance,ジャンプ=Jump,チャイム=Doorbell,キャンセル=Cancel,シャベル=Shovel,ジャズ=Jazz')
m('ケーキ=Cake,コーヒー=Coffee,ビール=Beer,スープ=Soup,ベッド=Bed,サッカー=Football,チーズ=Cheese,カフェ=Café,パーティー=Party,ロボット=Robot,フォーク=Fork,ソファ=Sofa,クッキー=Cookie,コップ=Drinking glass,ギター=Guitar,ボール=Ball,ゲーム=Game,バター=Butter,スキー=Skiing,ヨット=Sailing boat,チケット=Ticket')
used=[w for l in hira+kata for w in l['words']]; assert sorted(used)==sorted(mean), set(used)^set(mean)
combo=lambda b:[b+x for x in ('ゃゅょ' if b<'ァ' else 'ャュョ')]
cards=[]
for l in hira+kata:
    for r in l['rows']:
        for c in r['cards']:
            e=dict(id=c)
            if c in H: e['hint']=H[c]
            elif c in K: e['hint']=K[c]
            elif len(c)==2 and c[1] in 'ゃャ': e['forms']=combo(c[0]); e['hint']=f'{c[0]} with a small {c[1]}, ュ or ョ.'.replace('ュ or ョ','ゅ or ょ' if c[1]=='ゃ' else 'ュ or ョ')+' Two signs, one beat.'
            elif c=='っ': e.update(hint='A small っ is silent. Hold the next consonant for one beat.',samples=[dict(kana='きって',wrong=['kite','kitsute']),dict(kana='ざっし',wrong=['zashi','zatsushi']),dict(kana='にっき',wrong=['niki','nitsuki']),dict(kana='きっぷ',wrong=['kipu','kitsupu']),dict(kana='もっと',wrong=['moto','motsuto'])])
            elif c=='おう': e.update(hint='The same vowel for two beats. A long o is mostly おう, a long e mostly えい.',samples=[dict(kana='おかあさん',wrong=['okasan','okaasa']),dict(kana='こおり',wrong=['kori','koorii']),dict(kana='くうき',wrong=['kuki','kuuku']),dict(kana='とけい',wrong=['toke','toki']),dict(kana='きょう',wrong=['kyo','kiyo'])])
            elif c=='ッ': e.update(hint='The small ッ is silent. Hold the next consonant for one beat.',samples=[dict(kana='ベッド',wrong=['bedo','betsudo']),dict(kana='コップ',wrong=['kopu','kotsupu']),dict(kana='ヨット',wrong=['yoto','yotsuto']),dict(kana='ロボット',wrong=['roboto','robotsuto'])])
            elif c=='ー': e.update(hint='A line makes the vowel before it twice as long.',samples=[dict(kana='ケーキ',wrong=['keki','kekii']),dict(kana='スープ',wrong=['supu','supuu']),dict(kana='ビール',wrong=['biru','biruu']),dict(kana='スキー',wrong=['suki','suukii']),dict(kana='ボール',wrong=['boru','boruu'])])
            elif c=='ファ': e.update(hint='A small vowel replaces the vowel of the sign before it: フ and a small ァ make fa.',forms='ファ フィ フェ フォ ティ ディ ウィ チェ シェ ジェ'.split())
            else:
                base={'が':'か','ぎ':'き','ぐ':'く','げ':'け','ご':'こ','ざ':'さ','じ':'し','ず':'す','ぜ':'せ','ぞ':'そ','だ':'た','で':'て','ど':'と','ば':'は','び':'ひ','ぶ':'ふ','べ':'へ','ぼ':'ほ','ぱ':'は','ぴ':'ひ','ぷ':'ふ','ぺ':'へ','ぽ':'ほ'}
                kb={chr(ord(a)+0x60):chr(ord(b)+0x60) for a,b in base.items()}; b={**base,**kb}[c]
                e['hint']=f'{b} with '+('a small circle.' if c in 'ぱぴぷぺぽパピプペポ' else 'two small strokes.')
            cards.append(e)
pairs=[l.split(' ',2) for l in '''ぬ め ぬ ends in a loop, め does not.
ね れ ね ends in a loop, れ kicks outwards.
ね わ ね ends in a loop, わ stays round and open.
れ わ れ kicks outwards, わ curves back in.
る ろ る closes with a loop, ろ stays open.
は ほ ほ has one bar more, and nothing sticks out on top.
は け は has a loop at the bottom, け has none.
き さ き has two bars, さ has one.
さ ち さ curves to the left at the bottom, ち bulges to the right.
い り In り the right stroke is long, in い both are short.
こ い こ lies down, い stands up.
に こ に has a post on the left, こ has none.
た に た has a cross on the left, に only a post.
た な た has two lines at the bottom right, な has a knot.
ま も ま ends in a loop, も ends in a hook.
う つ う has a stroke on top, つ is only the wave.
あ お お has a separate stroke at the top right.
お む お ends in one big loop, む in a tail that curls up.
し つ し hangs down, つ lies on its side.
く へ く opens to the right, へ opens downwards.
ひ ふ ひ is one smile, ふ is a mountain with clouds.
シ ツ In シ the drops lie above each other and the stroke rises. In ツ they lie side by side and it falls.
ソ ン ソ starts at the top and falls, ン starts at the bottom and rises.
シ ン シ has two drops, ン has one.
ツ ソ ツ has two drops, ソ has one.
ク ケ In ク the top stroke turns down at its end, in ケ it sticks out to the right.
ク タ タ has a dash inside.
ク ワ ク leans, ワ stands straight and has a short side on the left.
ウ ワ ウ has a dot on top.
ウ フ フ is only the corner, ウ has a dot and a side.
フ ワ ワ has a side on the left, フ is only a corner.
フ ラ ラ has a bar on top.
ヌ ス In ヌ the short stroke crosses, in ス it only touches.
ヌ メ ヌ has a flat top, メ is only a cross.
コ ユ In ユ the lower line is wider than the corner above it.
コ ロ ロ is closed, コ is open on the left.
チ テ The stem of チ goes through the bar, the stem of テ starts below it.
ナ メ ナ has a level bar, メ is all slanted.
マ ア ア has a longer stroke that falls to the left, マ a short one to the right.
マ ム マ is flat on top, ム is flat below.
ル レ ル has two strokes, レ has one.
エ ニ エ has a post between its lines.
サ セ サ has two posts, セ has one that bends.
ヒ セ セ has a bar that crosses, ヒ does not.
ハ ヘ ハ is two strokes, ヘ is one.
ミ シ ミ is three equal lines, シ has one that rises.
ト イ ト has its arm on the right, イ is a roof on a post.
ヤ カ ヤ has a slanted bar, カ closes on the right.
ア ヤ In ヤ the long stroke crosses the top, in ア it starts below it.'''.split('\n')]
out=dict(partial=70,completed=85,mastered=95,
 chapters=[dict(id='hiragana',title='Hiragana',about='46 signs and a few small rules. With them you can read anything out loud.',lessons=hira),dict(id='katakana',title='Katakana',about='The same sounds in another hand, for names and words from abroad.',lessons=kata)],
 cards=cards,pairs=[dict(a=a,b=b,tell=t) for a,b,t in pairs],words=[dict(kana=k,meaning=v) for k,v in mean.items()])
# one line per entry keeps the file readable
def dump(o,ind=0):
    if isinstance(o,list) and o and isinstance(o[0],dict): return '[\n'+',\n'.join(' '*(ind+1)+(dump(x,ind+1) if 'lessons' in x or 'rows' in x else json.dumps(x,ensure_ascii=False)) for x in o)+'\n'+' '*ind+']'
    if isinstance(o,dict): return '{\n'+',\n'.join(' '*(ind+1)+json.dumps(k)+': '+dump(v,ind+1) for k,v in o.items())+'\n'+' '*ind+'}'
    return json.dumps(o,ensure_ascii=False)
(pathlib.Path(__file__).parent.parent / 'core/learn/src/main/resources/learn/kana.json').open('w').write(dump(out)+'\n')
print(len(cards),'cards',len(mean),'words',len(pairs),'pairs')
