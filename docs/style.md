# Drawing style

Everything in the game, from a mountain to a ring, follows the same five rules. `tools/draw.py check` enforces them.

1. **One line.** Every shape has the same ink line: `#2B2E3B`, 1.5 dp, at any size on the screen.
2. **Flat colour.** One shape has one colour. Objects have no shadows, highlights, gradients or textures.
3. **A second tone is another surface.** `-deep` and `-pale` need a reason in `data-why`: the inside of something, a
   marking, a ground edge, glass, or a limb behind the body.
4. **Distance is haze.** Things further away are mixed with the colour of the sky, line included.
5. **Everything stands on something.** A person, animal or building gets one flat contact mark, a deeper tone of the
   ground. The place draws it, not the object.

| Subject | Construction |
| --- | --- |
| People | Seen from the side, turned a little towards us, facing right. Three and a half heads tall. Limbs are round strokes 8 to 13 wide, hands are circles, eyes are two upright ovals. |
| Creatures | Same view, facing left. Near legs grow out of the body, far legs have the `-deep` tone. |
| Trees | A crown is one outline of joined curves. Inner lines only continue the notches of that outline. Every species has its own trunk and crown. |
| Buildings | Seen from the front. Stones, beams and roof rows are ink lines, never tones. |
| Equipment | 64 x 64. Weapons are drawn upright and turned by 45 degrees. |
| Fish | 64 x 64, seen from the side, facing left. The silhouette alone has to tell the kind. |
| Places | Sky, distant land, a row in haze, a near row, the ground, a trail where people stand, plants in front. |

Colours come from `art/materials.json`. A drawing names materials, or roles such as `fur`, that `data-map` fills.

## Player characters

A player character is a stack of layers from `art/figure`, all in the same 128 x 128 frame. `Figures.kt` puts them in
order and fills the roles `skin`, `hair`, `outfit`, `scarf` and `hand`. A role holds a material, or a colour of the player such as `#2FA8C8`. A weapon keeps its own drawing: `data-grip`
says where a hand holds it. A rod in the hand is its own drawing, `rod.held`, because it is longer than its picture in the bag. New armour that should be visible needs one layer and one line in `Figures.kt`.

The hour changes only the light of a place, never the drawing.

## Add a drawing

1. Draw `art/<category>/<id>.svg`. The text at the top of `tools/draw.py` lists what is allowed.
2. Look at it next to the others, on light and dark: `python3 tools/draw.py sheet sheet.png creatures`.
3. Run `python3 tools/draw.py check`, `export` and `catalogue`.

A variant is one line in `art/variants.json` that swaps materials. The shape cannot change by accident.
A new species always gets its own drawing. A place is a list of layers in `art/scenes.json`.

# Interface

`Theme.kt` names every colour, size and letter, `Parts.kt` holds the components, `Icons.kt` the icons.
Screens use only those.

- One family, M PLUS Rounded 1c, in two weights. Nothing is smaller than 14 sp.
- Text has the colour of the ink line.
- One group of filled buttons on a screen. Everything else that can be pressed has an outline or an arrow.
- One thing at a time. A page that has more than one subject gets tabs, and what is needed rarely is one click away.
- The corners of the world have fixed jobs: place on the left, map and task on the right, ways to go at the bottom.
- Every bar has its name and its numbers.
- Explanations are behind the question mark, not on every screen.

# Sounds

`tools/sound.py` calculates every sound from tones and noise. Nothing is recorded, and nothing comes from elsewhere. All
notes belong to one scale of five, so two sounds at once never clash. `python3 tools/sound.py` writes the files and
tests their length, their loudness and their ends. With `check` it only tests.

`heard` in `Sound.kt` compares the game before and after a change and says what is heard. A new sound needs a recipe in
`sound.py`, an entry in `Sound` and a place in `heard`. The rest of the game knows nothing about sounds.
