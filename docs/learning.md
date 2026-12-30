# Learning

`core/learn` decides every question in the game. It knows nothing about the world, the network or the screens.

- `Lessons` reads the files in `core/learn/src/main/resources/learn`: chapters, lessons, topics, look-alikes and words.
  `kana.json` teaches the two scripts, `being.json` the first sentences and kanji, `grammar.json` the rest of basic grammar,
  `essential.json` and `further.json` the two halves of essential grammar.
- `Study` is everything one player has learned, as one value. It belongs to the player and survives a new character.
- `Teacher` holds the rules: a study goes in, a changed study comes out.
- `Fsrs` calculates when something returns.
- `Crossing` is the reading puzzle, for one or two. In a chapter of sentences whole sentences stand on the signs.
- `Locks` makes the stone doors below, and `Scrolls` writes the scroll beside the kettle.

A chapter teaches a script or sentences. Questions about signs are made from the signs. Questions about sentences are
written one by one, each with its own explanation, and stand with their topic in `tasks`.

## Rules

| Rule | Value |
| --- | --- |
| Exam | 20 questions from every lesson of the chapter, half of them whole words |
| Below 70 % | Not completed |
| 70 to 84 % | Partly passed. Only the open lessons are asked again |
| 85 to 94 % | Completed |
| 95 % and more | Mastered |
| One review | At most 20 questions, what went wrong first |
| Mix-ups | A pair that was mixed up 3 times in its last 20 answers gets its own training |
| A full week | 5 study days. Two are free |
| A sign that sits | Expected to last 21 days or longer |

The percentages are in `kana.json`, the rest at the end of `Teacher.kt`.

Nobody is forced to repeat anything. An exam can be taken without a single lesson, and passing it finishes them all.
Its signs then enter the schedule spread over two weeks, so they do not all come back on one day.

A question only uses what was taught in this lesson or before. `LearnTest` checks every word and every wrong answer.

## Questions outside the lessons

`Teacher.occasion` picks one question for the middle of something else: first what is overdue, then what is shaky, then
anything that was taught. Its answer goes to `Teacher.answered` and counts for the schedule. A mistake never costs
anything in the world.

`Teacher.skill` finds the question behind a Japanese skill in a fight: a word for Word strike, a missing little word for
Particle shield, a sentence to understand for Reading counter, and one to put together for Spoken spell. `Teacher.seal`
asks for the sign that the guardian writes. Without anything learned there is no question, and the skill is a plain move.

A sentence can have more than one right order. The others stand in `also`, and spaces never count.

A duel uses `Stances`: ten kinds of sentences about three verbs, from きる to きる つもりだ. Each side reads the other one at its
own level. A contest of words takes twelve questions from what the player has learned, a third of them overdue ones. Mistakes
in it bring a topic back the next day, like everywhere outside the lessons.

## The schedule

The game uses FSRS-6 with its 21 default values and a target of 90 % remembered. `LearnTest` compares it with
sequences calculated by py-fsrs 6.3.5. A wrong answer counts as Again, a right one after more than twelve seconds as
Hard, everything else as Good. Days are the player's own calendar days.

A simulated learner who forgets along the same curve and learned everything answers fewer than sixteen questions a day
on average after eight months.

## Add a lesson

`tools/kana.py` writes `kana.json`, `tools/being.py` writes `being.json`, `tools/grammar.py` writes `grammar.json`,
`tools/essential.py` writes `essential.json` and `tools/further.py` writes `further.json`. Change it there, run it and run `./gradlew :core:learn:test`. The tool also names every word that is used before it is taught.
All explanations and examples are our own. The order follows common courses such as Tae Kim's guide, no text is taken from them.
