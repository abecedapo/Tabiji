# Learning

`core/learn` decides every question in the game. It knows nothing about the world, the network or the screens.

- `Lessons` reads the files in `core/learn/src/main/resources/learn`: chapters, lessons, topics, look-alikes and words.
  `kana.json` teaches the two scripts, `being.json` the first sentences and kanji, `grammar.json` the rest of basic grammar,
  `essential.json` and `further.json` the two halves of essential grammar, `special.json` special expressions and
  advanced topics. `stories.json` holds the pages of the book of the road.
- `Study` is everything one player has learned, as one value. It belongs to the player and survives a new character.
- `Teacher` holds the rules: a study goes in, a changed study comes out.
- `Fsrs` calculates when something returns.
- `Tutor` picks three tasks a day and the small jobs in the world, and `Mastery` says how well things sit.
- `Crossing` is the reading puzzle, for one or two. In a chapter of sentences whole sentences stand on the signs.
- `Locks` makes the stone doors below, and `Scrolls` writes the scroll beside the kettle.

A chapter teaches a script or sentences. Questions about signs are made from the signs. Questions about sentences are
written one by one, each with its own explanation, and stand with their topic in `tasks`.

## Rules

| Rule | Value |
| --- | --- |
| Final exam | A fight of up to 26 turns. See below |
| One review | At most 20 questions, what went wrong first |
| Mix-ups | A pair that was mixed up 3 times in its last 20 answers gets its own training. Six right ones in a row settle it |
| A full week | 5 study days. Two are free |
| A sign that sits | Expected to last 21 days or longer |

The percentages are in `kana.json`, the rest at the end of `Teacher.kt`.

Nobody is forced to repeat anything. An exam can be taken from the notebook without a single lesson, and passing it finishes
them all. Its signs then enter the schedule spread over two weeks, so they do not all come back on one day.

A question only uses what was taught in this lesson or before. `LearnTest` checks every word and every wrong answer.

## Fights teach

`Battle` decides what a fight asks. A lesson is a list of rows, and fights go through it in the same order as the lesson
itself would.

| Question | When | Clock |
| --- | --- | --- |
| Something new, shown first and asked at once | A few times in each fight, on the turn of the player | No |
| `strike`: a meaning, a word, a gap or a sentence to build | On the turn of the player | No |
| `ward`: a word to type, or a kanji to understand | On the turn of the enemy | Yes, by the length of the word |
| `call`: from where a heavy blow comes | On a heavy blow. In a pair only one sees the word | Yes |

What is due comes first, then what is shaky, then anything that was taught. A lesson is finished once everything in it was
shown. When all lessons of a chapter are finished, the chapter settles, and its final exam opens.

`Battle.exam` makes the final exam: questions from all lessons in turns, each with a clock, most of them typed or put
together. Winning completes the chapter, and winning with few mistakes masters it. Losing changes nothing, and says which lessons went wrong.

The check before the game asks `Teacher.probe` questions about one chapter and halves what is left, so it needs 10 to 30 of
them. `Teacher.place` then marks the chapters below as completed, and spreads their first repetition over some weeks.

`Dares` makes the five daily quests. What kind comes in which place follows from the day, so everybody has the same ones.

## Questions outside the lessons

`Teacher.occasion` picks one question for the middle of something else: first what is overdue, then what is shaky, then
anything that was taught. Its answer goes to `Teacher.answered` and counts for the schedule. A mistake never costs
anything in the world.

A sentence can have more than one right order. The others stand in `also`, and spaces never count.

A duel uses `Stances`: ten kinds of sentences about three verbs, from きる to きる つもりだ. Each side reads the other one at its
own level. A contest of words takes twelve questions from what the player has learned, a third of them overdue ones. Mistakes
in it bring a topic back the next day, like everywhere outside the lessons.

## Training, reading and listening

| Rule | Value |
| --- | --- |
| Tasks a day | 3, chosen once a day. First what is due, then what is mixed up or weak, then the branch that needs it most |
| A full week | 12 tasks |
| Known, strong, mastered | Expected to last 7, 21 and 90 days, and mastered also needs 6 right answers |
| A topic and the hero | A right answer counts once a day for each topic, up to 30 a day for each attribute |
| Points from learning | At 40, 120, 240, 400 right answers and so on, and never more than two thirds of the levels gained |

A page of the book uses only what was taught up to the chapter in `after`. `tools/stories.py` names every word that comes
too early. Listening has a schedule of its own in `Study.ears`, because eyes and ears forget at different speeds. The voice
comes from the device: `PhoneVoice` uses the text to speech of Android, and only voices that work offline. `ComputerVoice`
starts `voice.ps1`, which speaks with the voices of Windows.

## Anki

`AnkiSource` is all that the game knows about Anki: which decks there are, which cards are due, which notes were reviewed
today, and how to hand back an answer. AnkiDroid is reached through its content provider, Anki on a computer through the
AnkiConnect add-on on the same machine. The only thing ever written is the answer to a card.

- Cards are web pages. `AnkiText` keeps their words and drops everything else, so nothing in a deck can run or load here.
- A reward hangs on a note and a day. `Study.carded` holds the notes that counted today, and two devices join their lists.
- An answer in less than a second goes to Anki, but does not count, neither here nor later as a review from outside.
- Up to 60 cards a day bring experience, and the limit for attributes is the same as everywhere.
- What is on a card is never stored. The names of the chosen decks and the numbers of the notes that counted today are part
  of `Study`, and so they reach the server with it.
- The limits of the deck always apply. On top of them the game shows at most as many new cards as the player chose.

## The schedule

The game uses FSRS-6 with its 21 default values and a target of 90 % remembered. `LearnTest` compares it with
sequences calculated by py-fsrs 6.3.5. A wrong answer counts as Again, a right one after more than twelve seconds as
Hard, everything else as Good. Days are the player's own calendar days.

A simulated learner who forgets along the same curve and learned everything answers fewer than sixteen questions a day
on average after ten months.

## Add a lesson

`tools/kana.py` writes `kana.json`, `tools/being.py` writes `being.json`, `tools/grammar.py` writes `grammar.json`,
`tools/essential.py` writes `essential.json`, `tools/further.py` writes `further.json` and `tools/special.py` writes
`special.json`. Change it there, run it and run `./gradlew :core:learn:test`. The tool also names every word that is used before it is taught.
All explanations and examples are our own. The order follows common courses such as Tae Kim's guide, no text is taken from them.
