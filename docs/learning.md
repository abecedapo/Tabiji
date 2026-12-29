# Learning

`core/learn` decides every question in the game. It knows nothing about the world, the network or the screens.

- `Lessons` reads `core/learn/src/main/resources/learn/kana.json`: chapters, lessons, topics, look-alikes and words.
- `Study` is everything one player has learned, as one value. It belongs to the player and survives a new character.
- `Teacher` holds the rules: a study goes in, a changed study comes out.
- `Fsrs` calculates when something returns.
- `Crossing` is the reading puzzle, for one or two.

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

## The schedule

The game uses FSRS-6 with its 21 default values and a target of 90 % remembered. `LearnTest` compares it with
sequences calculated by py-fsrs 6.3.5. A wrong answer counts as Again, a right one after more than twelve seconds as
Hard, everything else as Good. Days are the player's own calendar days.

A simulated learner who forgets along the same curve and learned everything answers fewer than twelve questions a day
on average after half a year.

## Add a lesson

`tools/kana.py` writes `kana.json`. Change it there, run it and run `./gradlew :core:learn:test`. All explanations and
examples are our own. The order follows common courses such as Tae Kim's guide, no text is taken from them.
