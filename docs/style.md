# Drawing style

Flat shapes in the manner of Japanese stencil dyeing: one dark outline around the whole silhouette, and thin light
gaps where shapes overlap instead of inner lines.

| Kind | Canvas | Outline | Gap | Colours at most |
| --- | --- | --- | --- | --- |
| Item | 96 × 96 | 3 | 2 | 5 |
| Portrait | 192 × 192 | 3.5 | 2.5 | 7 |
| Creature | 256 × 256 | 4 | 3 | 7 |
| Location | 360 × 200 | 2.5 | 1.5 | 9 |

- Shade is one darker flat tone. Light comes from the upper left. No gradients, no texture.
- Creatures face left. Items lie at 45 degrees where that suits them.
- A shape names a colour slot, never a colour. Palettes in `assets-src/palettes` fill the slots.
- Outlines and gaps are added by the program, so they are always equally wide.

## Add a drawing

1. Draw `assets-src/art/kind.name.svg`. The comment at the top of `tools/art.py` lists what is allowed.
2. Add `assets-src/palettes/kind.name.json` with at least one palette.
3. Run `python3 tools/art.py sheet sheet.png` and look at it on light and dark, next to the others.
4. Run `python3 tools/art.py export`.
