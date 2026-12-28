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
| `places.json` | Picture, paths, finds, hidden places and fights |
| `beings.json` | People and things, with all conversations |
| `quests.json` | Steps, rewards and decisions |
| `styles.json` | The four ways to begin |

A conversation is a list of talks. The first one whose `need` holds begins, so put special talks above general ones.
A reply can lead to another talk (`to`) and change something (`effects`). A step pays its own reward, so both friends
get it, whoever finishes the step. A reply pays only the one who said it.

`ContentTest` stops the build for a broken link, an item without a use or a source, a missing picture, Japanese that
is used before it is taught, and texts that are too long for a phone. `WorldTest` lets hundreds of simulated players
finish every quest, alone and in pairs with a bad connection.

## Change the save

Raise `Hero.VERSION`, add a step to `Saves.upgrade`, and add a file to `core/world/src/test/resources/saves`. Never
change an old file there: `SavesTest` proves that every released version still opens.

A new field with a default value needs none of this.

## Time

One game day lasts an hour and comes from the clock alone, so friends share the same evening. Night is the last
quarter of every hour.
