# World and content

`core/world` holds everything that is not a fight. It has no network and no screens.

- `Hero` is one character as one value. Saving is one write, so a closed app never leaves half an action behind.
- `World` holds the rules: a hero goes in, a changed hero and a list of news come out.
- `Content` reads the files in `core/world/src/main/resources/world`.

## Add content

| File | Holds |
| --- | --- |
| `items.json` | Name, picture, value, effect and what the item is good for |
| `words.json` | Kana, sound and meaning |
| `places.json` | Picture, paths, finds, hidden places, enemies, reading puzzles, spots to fish from and patches where something grows |
| `beings.json` | People and things, with all conversations |
| `quests.json` | Steps, rewards and decisions |
| `styles.json` | The four ways to begin |
| `fish.json` | Where, when and for which bait a fish bites, how strong it is and its habit |
| `recipes.json` | What a thing needs, which material can be chosen, and the names of its three stages |
| `unlocks.json` | What opens an activity or a skill for fights, and the quest that introduces it |
| `beasts.json` | Animals: when they are about, how well they see, hear and smell, and the two signs of their trail |
| `dishes.json` | What a dish needs, the heat it wants, what happens to the pot and what each main ingredient turns it into |
| `orders.json` | What people may ask for on Mina's list |
| `mine.json` | The old mine and the sunken halls: traps, enemies, finds, scenes and everything that is said there |
| `rooms.json`, `crops.json` | What the rooms of the house cost and do, and what grows in the garden |
| `museum.json` | The rooms of the museum and the thanks for a full one |
| `pets.json` | Animals: where they are, what they eat, their signs for each mood and what they can learn |
| `festivals.json` | The days of the real calendar on which something happens |

A step with `deed` is finished by doing something: `catch`, `gather`, `make`, `forge`, `dig`, `cook`, `track`, `order`,
`brew`, `name`, `say` (a right answer in a fight), `room`, `plant`, `give`, `tame`, `feed`, `trade` or `delve`, alone or with what, such as `make:rod.oak` or `delve:deep.1`.

A quest with `after` begins by itself when that quest is finished. The others begin with a talk.

A path has a `need`, and side doors in `also`: any one of them opens it as well. A language exam should never be the only
way to a new region.

Somebody with `road` stands nowhere. They meet the hero on the way through these regions, once a game day at most.

A recipe with `need` stays shut until it holds, and `clue` says where to ask. The four weapons with a name use it.

A conversation is a list of talks. The first one whose `need` holds begins, so put special talks above general ones.
A reply can lead to another talk (`to`) and change something (`effects`). A step pays its own reward, so both friends
get it, whoever finishes the step. A reply pays only the one who said it.

**Everything must work for one player.** A step that needs a friend gets a second task text in `alone` and a talk with
`"friend": false` that finishes it. The test for one player plays every quest.

A step with `learned` is finished by a lesson or an exam, such as `lesson.h1` or `chapter.hiragana`. It is personal: a
friend cannot do it for somebody else, but steps after it can still be done together.

`ContentTest` stops the build for a broken link, an item without a use or a source, a missing picture, Japanese that
is used before it is taught, and texts that are too long for a phone. `WorldTest` lets hundreds of simulated players
finish every quest, alone and in pairs with a bad connection.

## Activities

`World.can(hero, "fishing")` says whether somebody may do something. An activity opens when its `need` holds, then its
quest begins, and it can be used after the step `open`. Only one side activity opens at a time.

| File | Rules |
| --- | --- |
| `Fishing.kt` | Which fish bites, the fish book, cleaning a fish, the master of the lake |
| `Outdoors.kt` | Walks with three stops, look-alikes, how patches grow back |
| `Workbench.kt` | Laying out material, three stages, qualities |
| `Underground.kt` | Veins, props, which ways through the mine are open and what they pay |
| `Kitchen.kt` | Filling the pot, one turn after another, the finished dish |
| `Brewery.kt` | The kettle: what goes in, one deed after another, what is filled into bottles |
| `Hunting.kt` | Trails, what a hunt brings home |
| `Orders.kt` | Mina's list of the day |
| `House.kt` | Rooms, garden, chest, alcove and museum |
| `Schooling.kt` | How learning raises attributes, and what training, daily quests, jobs and own cards pay |
| `Pets.kt` | Winning animals over, feeding, training and what they add |
| `core/rules/Taming.kt` | One meeting with a shy animal, and how animals grow |
| `core/rules/Digging.kt`, `Cooking.kt`, `Tracking.kt`, `Brewing.kt` | One shaft, one pot, one animal, one kettle |
| `core/rules/Delve.kt` | The ways below: chambers, doors, twists and loot |
| `core/rules/Trait.kt` | What gear can do beyond its numbers |
| `core/rules/Angling.kt` | The float and the fight with the line |
| `core/rules/Haul.kt` | One strong fish for one or two people |
| `core/rules/Fight.kt` | `Breed` is how one kind of enemy fights. Two devices need the same numbers, so they are not in the texts |

The quality of a thing is part of its id: `vest.scale_fine` is the scale vest in fine quality. `Content.find` resolves
it, so a new item needs one entry and not four.

A new enemy needs a `Breed`, a `foe` in a place and a step that sends somebody there. `FightTest` prints how often it is
beaten with plain things and with good gear, by somebody who knows so many percent of the answers.

Things from the forge and the bench have a `trait` with `wakes`, which only shows in fine quality and better.

No activity may be worth much more than the others. `BalanceTest` plays each one for half an hour as a person would and
stops the build if the best one pays more than a quarter above the average. If you add a price, a drop or experience, look
at the table it prints.

## Fights

A fight goes in turns, and a turn is one `Deed` for each player: `HIT` or `MISS` on their own turn, `DRINK`, and `BLOCK`,
`GRAZE` or `OPEN` on the turn of the enemy. `Fight` knows nothing about Japanese. The screen asks a question and turns the
answer into a deed, so two players can answer different questions in the same fight.

`Learner` in `core/rules` is a simulated player who knows a share of the answers. The numbers are set so that somebody
who knows 80 % wins about nine of ten fights alone with fitting gear, somebody with 60 % about four, and guessing wins none.
The final exam is `Breed.EXAM`: 95 % wins it nine times of ten, 80 % one time of four.

The straw boar of the training fight and the paper wolf of the exam are in no file. They are written in `Content.kt`,
because they stand everywhere.

## The ways below

A run is one long list of numbered moves, like a fight, and a fight inside it uses the same list. So one or two people can
play it with nothing new on the server. The id of a run names its way and its depth, such as `gallery` or `deep.3` in the
old mine, and `flood` or `throne.3` in the sunken halls.
A run is not saved: whoever closes the game loses it, but a shared one goes on and can be joined again.

`Locks` in `core/learn` makes the stone doors. The line above the door is as hard as the reader can manage. A new kind of
door needs a tier there, a new trap needs an entry in `Trap` and its texts in `mine.json`. A third way
needs a `Warren` with two routes in `Delve.kt` and an entry in `mine.json`, and nothing on the screens.

## What two friends share at home

Rooms, plants and gifts to the museum are marks: `room.ID`, `plant.BED.HOUR.CROP` and `gave.ITEM`. They travel over the
numbered list of steps that the server already has, so the server knows nothing about houses, and an older version leaves
them alone. A new kind of mark needs a case in `mark` in `House.kt`. Its text must fit `[a-z0-9._-]{1,60}`.

Two plants in one bed at the same time: the later one wins, then the later letter, so both devices see the same garden.

## Contests, duels and milestones

- `villagers.json` lists who takes part in contests. `skills` says in percent how often somebody does the right thing. They
  play the same fish and trails as the player, with the same rules, so their results are honest.
- What waits on a day follows from its number (`World.meeting`). Nothing has to be sent, and everybody gets the same.
- `rivals.json` lists who can be challenged, in their order. `habits` are how much somebody likes a cut, a heavy blow, a
  guard and a breath, `reads` how often they notice what the player leans towards. Somebody who reads wins about two of
  three duels against the first ones and one of three against the last one. Without reading it is one of two, then one of five.
- `feats.json` lists milestones. `measure` is one of the numbers in `World.measures`. They follow from the save, so a new
  one also counts what happened before it.

## Change the save

Raise `Hero.VERSION`, add a step to `Saves.upgrade`, and add a file to `core/world/src/test/resources/saves`. Never
change an old file there: `SavesTest` proves that every released version still opens.

A new field with a default value needs no step in `Saves.upgrade`, only the version and the file.

## Time

One game day lasts an hour and comes from the clock alone, so friends share the same evening. Night is the last
quarter of every hour.
