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
| `mine.json` | Traps, enemies and names of the old mine |

A step with `deed` is finished by doing something: `catch`, `gather`, `make`, `forge`, `dig`, `cook`, `track`, `order`,
`say` (a right answer in a fight) or `delve`, alone or with what, such as `make:rod.oak` or `delve:deep.1`.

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
| `Hunting.kt` | Trails, what a hunt brings home |
| `Orders.kt` | Mina's list of the day |
| `core/rules/Digging.kt`, `Cooking.kt`, `Tracking.kt` | One shaft, one pot, one animal |
| `core/rules/Delve.kt` | The way through the old mine: chambers, doors, twists and loot |
| `core/rules/Trait.kt` | What gear can do beyond its numbers |
| `core/rules/Angling.kt` | The float and the fight with the line |
| `core/rules/Haul.kt` | One strong fish for one or two people |
| `core/rules/Fight.kt` | `Breed` is how one kind of enemy fights. Two devices need the same numbers, so they are not in the texts |

The quality of a thing is part of its id: `vest.scale_fine` is the scale vest in fine quality. `Content.find` resolves
it, so a new item needs one entry and not four.

A new enemy needs a `Breed`, a `foe` in a place and a step that sends somebody there. `FightTest` prints how often it is
beaten with plain things, with good gear and without its trick.

Things from the forge and the bench have a `trait` with `wakes`, which only shows in fine quality and better.

No activity may be worth much more than the others. `BalanceTest` plays each one for half an hour as a person would and
stops the build if the best one pays more than a quarter above the average. If you add a price, a drop or experience, look
at the table it prints.

## The old mine

A run is one long list of numbered moves, like a fight, and a fight inside it uses the same list. So one or two people can
play it with nothing new on the server. The id of a run names its way and its depth, such as `gallery` or `deep.3`.
A run is not saved: whoever closes the game loses it, but a shared one goes on and can be joined again.

`Locks` in `core/learn` makes the stone doors. The line above the door is as hard as the reader can manage. A new kind of
door needs a tier there, a new trap needs an entry in `Trap` and its texts in `mine.json`.

## Change the save

Raise `Hero.VERSION`, add a step to `Saves.upgrade`, and add a file to `core/world/src/test/resources/saves`. Never
change an old file there: `SavesTest` proves that every released version still opens.

A new field with a default value needs none of this.

## Time

One game day lasts an hour and comes from the clock alone, so friends share the same evening. Night is the last
quarter of every hour.
