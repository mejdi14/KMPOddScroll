# The Art of Painting

The gallery print uses the supplied photograph of Johannes Vermeer’s *The Art of Painting*. The paper shows through where the edges have rubbed away, following the wear on *Poppy Field*. Its reverse carries an imagined chalk study of the model and a few ruled floor lines. Both faces share a mirrored cut edge. The corner folded onto the reverse carries a little of the dark print from the front.

The studio uses the original photograph in `art/the-art-of-painting.jpg` for the figures, chandelier, curtain, map and visible furnishings. The floor’s vanishing points set the entry camera, and the intersections of the black and ivory tiles determine the pattern underfoot. The route moves just over a metre from the original viewpoint.

John Lavery’s *The Chess Players* (1929) hangs in a shallow black-and-gold frame between the windows. A girl in red leans against the wall between the Delft vase and the desk, looking toward the model. An unfinished chess study rests on the desk. The figures and chessboard are painted in while parts of the rug and background still show the ground. A silver ewer stands on folded linen on a side table. Across the room, a celestial globe rests on the chest. The elderly woman sits beside the open door with her folding fan, while a child peeks around the door. [Painting reproduction via Wikimedia Commons](https://commons.wikimedia.org/wiki/File%3AThe_Chess_Players%2C_John_Lavery_%281929%29.jpg).

`studio.py` places the ImageGen cutouts in room coordinates. The seated woman and her chair are scaled together to 95% around their floor contacts. The standing girl is scaled to 90% of the standing reference height in the reconstructed room. The door has a recessed opening and a projecting leaf. The desk has cabinet sides, a sloping board and a recessed rear stretcher. The chess study is painted directly onto the board texture so it follows the slope as the viewer turns.

To rebuild the bundled textures and geometry from the checked-in artwork, use Python with Pillow and NumPy.

```sh
python3 scripts/vermeer/build.py
```

The playable chessboard uses the supplied reproduction in `art/chess-players-original.jpg`.
The chess layer generator prepares the clean board plate and piece sprites in the
reproduction’s native coordinates for the demo’s mate-in-three puzzle. Black’s reply
uses a separate ImageGen cutout, `museum_chess_arm.webp`, painted for the close-up.
Its thumb and forefinger meet the piece at (645, 483) in the 768 × 512 sprite.

```sh
python3 scripts/vermeer/chess_layers.py scripts/vermeer/art/chess-players-original.jpg
```

The framed painting opens into a room built from the 5120 × 2048 panorama
`scripts/museum/studies/chess-room-a-panorama.webp`. The original reproduction’s
top-left corner sits at (1600, 724) in the panorama, which registers the playable
board and pieces to the painting. The right wall contains the frame that opens
Osman Hamdi Bey’s *Two Musician Girls*.

```sh
python3 scripts/museum/build_room_cubes.py --scene chess
```

Run `python3 scripts/museum/build_room_cubes.py` to rebuild both room cubemaps.
The musicians’ courtyard uses `musicians-front-wide.webp` for the seven bays
between its front corner columns. The original portrait sits 1314 pixels
farther right in this study, at its original scale. The front and side walls
share the same rail, slab and plinth heights. The balcony brackets follow the
seven front bays and the five bays on each side.

The top stair turns at (X, Z) = (−2311/1410, 1). The cabinet base at
row 2878 and the stair lip at row 2964 lie on one horizontal rug. Relative
to the horizon at row 2784, their projected depths put the cabinet at
Z = (2964 − 2784)/(2878 − 2784). Both walls are therefore about 0.915
units behind the stair. The bottom tread meets the paving at row 3197.

The balcony projects one landing depth (about three metres) from each
wall. Its front and left rails follow the stair lip. The builder projects
the limestone underside on a horizontal plane, with ribs running from
the column brackets to the walls. The front fascia ends at study row 500.
The cap is 1227 − 940 pixels above it, so `BalconyGroup` anchors the
listeners and their handfuls of petals at row 213 across all seven bays.

`Courtyard.carpet` projects a single repeat from the musicians’ rug onto
both runs. The five bays over the sultan run parallel to the Galata
painting. The rear post stays on the original sightline to the jamb.
At a yaw of −90° the rail, frieze and divan are level across the view.

The wall meets the rug at Galata row 890. The divan projects 46% of the
way across the rug. `divan_end` uses that depth to project its foot and
the cylindrical bolster from the fixed eye. The remaining carpet shows
through the transparent strip below row 890. `CourtyardSultan` uses the
strip height to keep the animated hose attached to the brass fitting.

The empty arcade study supplies the plaster behind the animated listeners.
Run `python3 scripts/musicians/balcony.py` to prepare the eight groups from
the painted cutouts in `scripts/musicians/balcony-study.webp`. Each group has
its own measured point of contact with the stone. The atlas aligns these at
row 416 and leaves room below for fingertips, cuffs and their shadows. As the
visitor looks around, the heads and reaching hands shift slightly against the
shoulders and the rail. The petals follow the fingertips through release.

[Preview the studio](studio-preview.jpg)

<details>
<summary>ImageGen prompts for the source artwork</summary>

#### Where the paintings meet their rooms

The built-in ImageGen tool supplied the following paint studies. Each WebP carries its full prompt in the XMP description.

- The chess-room repair follows the rug weave past the book and ivory pieces, the legs of the side table, and the red chair. A transparent center keeps the players and board registered to the reproduction. [Painted edges](../museum/studies/chess-room-join.webp)
- The [outer window](../museum/studies/chess-window.webp) spans the front and left cube faces. The enlarged sash keeps its original grid. Only the glass panes show the boy shading his eyes outside, with the chess players as the reference for his brushwork.
- After White wins, the boy raises both hands when the window comes into view. The [three victory poses](../../shared/src/commonMain/composeResources/drawable/museum_chess_boy_win.webp) are stacked vertically. Each frame covers 276 × 392 pixels starting at (632, 400) in the outer window study and includes the sash in front of the boy.
- The parquet study uses a plan view of the boards between the back runner and the green tablecloth as its reference. The cubemap projects its interlocking staves onto the floor and shades them from the left windows. [Parquet study](../museum/studies/chess-parquet.webp)
- The chess walls use a straight-on elevation of ten walnut panels and olive plaster, painted from the window pier and the wall beneath the framed duet. The dado rail, skirting and cornice meet at the corners. The panorama supplies the color of the light at each join. [Wall elevation](../museum/studies/chess-wall-panels.webp)
- The musicians’ repair continues the dark cabinet, carpeted stair, and carved marble plinth. The narrow blue vine up to the soffit comes from the original glazed tiles. The paving below the rug comes from the complete ochre motif between the slippers. [Painted edges and tile border](../museum/studies/musicians-front-join.webp)

The courtyard walls also carry the green hexagonal tiles painted above the tanbur. The vine beside the players marks the transition to the cobalt floral wall in the rear arcade. Seven individual painted bays supply its columns, corbels and lattice. [Original tilework](../../shared/src/commonMain/composeResources/drawable/musicians_portrait.webp)

#### The courtyard garden

The built-in ImageGen tool supplied the transparent [Ottoman tulips and
hyacinths](../museum/studies/musicians-tulips.webp) from the approved courtyard
study. They replace the earlier [rose trellis](../museum/studies/musicians-rose-trellis.webp).
The room builder packs the pots and their shadows into a separate transparent
layer to preserve the fine ceramic patterns across the cube seam.
`MusiciansPerformance` draws it on the portrait wall at 0.78 study pixels per
layer pixel. The centre of the pot baseline sits on the stone ledge at
(3440, 2970) in the wide elevation, or (2126, 2970) in the narrower camera study.

The [marble bench, tulips and orange tree](../museum/studies/musicians-garden-bench.webp)
and the [pierced window](../museum/studies/musicians-window.webp) use separate
high-resolution layers on the right wall. ImageGen used the front tulips as
the reference for the foliage, ceramics and marble inlay. The builder continues
the tiles behind the arch and backs its openings with warm daylight. The original
window study still supplies the light falling across the paving.

The green wall uses a separate [marble fountain with climbing jasmine](../museum/studies/musicians-wall-fountain.webp).
Built-in ImageGen edited the previous fountain study. The prompt asked for
white jasmine climbing higher on the left, an open shell arch, and the original
turquoise urns, tulips and hyacinths. The study preserves the previous 1232-pixel
footprint. The layer faces left at X = −1.58, centred at Z = −0.67, with 0.70
scene units per 1000 pixels. The floor anchor sits 36 pixels above the front
of the curved step. When changing the study, align `wallStream` in
`CourtyardFountain` with the tap and splash, and `wallPerch` in
`CourtyardBirds` with the right rim of the packed bowl.

The builder moves the original
door and carpeted steps together, sets the pierced window beside them, and
projects the same sunlight across the wall and paving.

Rebuild the cube and the transparent layers with
`python3 scripts/museum/build_room_cubes.py --scene courtyard`.

The original side garden used this prompt.

> Extract and faithfully repaint ONLY the garden furniture and plants on the RIGHT wall of this reference as one isolated transparent painted prop group. Straight-on front elevation, landscape aspect 3:2. LEFT a long low white Marmara marble garden bench with a thick pale ivory rectangular slab seat, two stout matching carved stone legs with delicate Ottoman relief, open fully transparent gap underneath. See a little of the seat top. Immediately to its RIGHT one small terracotta pot filled with vibrant red tulips and upright green leaves. Further RIGHT a beautiful tall living orange tree with slender branching trunk in a large weathered terracotta urn, airy broad crown of individually painted olive green leaves, many bright ripe oranges and delicate white blossoms. Exactly the same proportions as reference: tree including pot is five times bench height, bench length is 78% of tree height, canopy width 76% of tree height. Canopy extends slightly left above the bench end. All three bases aligned on same horizontal ground line, fully visible. Match the reference's finely brushed 19th century Ottoman academic oil painting and warm sun from upper left. No other objects. True transparent background including gaps between leaves, under bench and around all edges. No tiles, walls, floor, trellis, musicians, grass, backdrop, text or cast shadows. Complete uncropped silhouettes with a small clear margin.

#### Furnishings beneath the musicians’ balcony

ImageGen repainted the octagonal pool using the front tulips for the floral
panels. The cube holds its broad floor shadow. `CourtyardFountain` projects the
pool, streams and birds together on the open paving to the musicians’ left.
Register water paths and bird perches in the 900 × 600 drawing coordinates,
with the near step at row 580. The daybed is an unused study. [Fountain study](../museum/studies/musicians-fountain.webp) · [Daybed study](../museum/studies/musicians-daybed.webp)

> Paint a low Ottoman courtyard fountain in warm Marmara marble. Give its octagonal pool a single shallow step, cobalt and turquoise inlay, a fluted bowl on a slender pedestal, and a little clear jet spilling in fine threads. Show the ripples where the streams land. View the basin from slightly above its rim in three-quarter view.

> Paint an unoccupied sultan’s daybed from its front left. Set an ivory mattress, a madder coverlet, a bolster and lapis and amber cushions on a long walnut platform inlaid with mother-of-pearl. Four slender posts carry a shallow garnet canopy with a woven gold border. Tie the ivory muslin back so the tiled wall can show between the posts. Show the mattress from above and the canopy from below.

> For both objects, use the painting’s warm light from the upper left, matte surfaces and broken ivory highlights. Isolate the complete furnishing on transparency, including a short, soft contact shadow.

#### Listeners above the musicians

The pose studies used the previous cast for their faces and costumes, and
the bundled painting for the treatment of figures and textiles. [Painting reference](../../shared/src/commonMain/composeResources/drawable/musicians_portrait.webp)

> Repose the listeners from the courtyard floor looking up into the arcade. The musicians play one storey below them. Turn the faces and eyes in the left bays down and to the right, and those in the right bays down and to the left. Let each listener take their weight differently. Foreshorten the nearer sleeve, show the underside of the wrist and let the fingers curl over an imaginary stone cap. Keep the faces, period clothing and small gold marks from the painting. Isolate each group on transparency.

- The two petal throwers follow their handfuls down toward the players. The woman with the fan lowers it to see over the rail. The two people at the far right lean shoulder to shoulder toward the same performance.
- In the central bay the curly-haired listener rests on both forearms, ahead of the two taller women. The gentleman in saffron stripes braces an elbow and watches from the left.

#### The chess players after checkmate

The built-in ImageGen edit used `art/chess-players-original.jpg` as its reference.
The feathered head and neckline crops share one transparent layer, aligned at
(375, 205) in the original painting. [Painted expressions](../../shared/src/commonMain/composeResources/drawable/museum_chess_win_faces.webp)

> Edit the supplied reproduction of John Lavery’s The Chess Players as a registered second frame of the very same oil painting, after White wins. Lift and turn just the heads enough for BOTH girls to look straight out at the viewer. Give the girl on the left in dusty mauve a distinctly angry scowl with knitted brows and pressed lips. Give the girl on the right in white a warm, unmistakably happy smile with lifted cheeks. Keep the girls’ likenesses and ages, hair colours, period bobs, head sizes, necks and shoulder positions. Paint the new faces in the source’s loose, soft-edged strokes, muted flesh tones, and warm side light, with the same level of detail as their hands. Keep the original full-canvas framing, bodies, clothing, board and room in exact registration. No text or additions.

#### Hand for the chess close-up

```text
Take the left girl's dusty taupe-mauve sleeve and fair hand from the reference painting. Repose them as one isolated transparent game sprite for the zoomed chessboard. Show a single continuous long tapered forearm coming diagonally from the upper left, wrist nearly straight, back of the right hand visible, thumb and index finger pointing down in a gentle precision pinch around a narrow empty gap for a chess pawn. Other three fingers curl loosely into the palm. The fleshy pads of thumb and index end at almost the same height near the lower right; leave a clear gap of roughly a fingertip width between them. Include a generous length of sleeve (at least three hand lengths), the proximal sleeve runs off the top-left border. Keep all fingertips fully in frame. Match the original warm window light, muted cream and dusty rose-brown folds, broad soft-edged oil brushstrokes and understated anatomy. Only the hand and sleeve, true transparent background, no chess piece, no board, no furniture, no text or cast shadow.
```

#### Paper reverse

```text
Create the back of a loose paper reproduction of Vermeer's The Art of Painting as a single, high-resolution texture for a virtual museum. The attached Vermeer is a reference for the subject of a small drawing only. We have just turned over the sheet. The entire image is the material of this one leaf, straight-on, upright portrait about 9:11, cropped precisely flush to all four edges. Soft even conservation-scanner light. Quiet warm flax-grey handmade rag paper, fine erratic fibers, faint laid lines and widely spaced vertical chain lines that you almost miss, rubbed handled rim, one compressed dog-ear, a slightly darker thumb-sized handling mark. Real paper with variable tone, no noise overlay, hard crease down center, brown vignette, burn marks, heavy stains or elaborate damage.
On the verso someone once tried to work out the fall of light on the blue sleeve in this picture. One modest unfinished black-chalk drawing in the upper middle, loose life-size-to-the-sheet graphite-grey lines of the female model in profile from her laurel and downturned head to her elbow, the bent forearm cradling the large closed book from the reference. This is a seventeenth-century studio working sketch fragment, made by hand: an exploratory doubled line correcting the book angle, patches of reserved bare paper in her face, a few accurate, broad dark hatched planes in the sleeve and a whisper of rubbed blue chalk. Drawing tails off without a bottom contour. Do not draw the entire painting, an elaborate finished portrait or a trumpet floating loose. Keep most of the sheet bare, especially below the elbow. At the lower side a few very light, interrupted straight lines of a floor perspective tried by hand, barely there. No writing, labels, seals, dates, fake signatures or accessories. The visual interest is in specific anatomical observation, a handful of decisive marks, the different pressures of the chalk, and the patina of the paper itself. Restrained ochre-grey, charcoal and a hint of muted dusty blue. Flat full-bleed archival material scan, with no lighting or shadow outside the leaf, no frame, desk, stretcher or surrounding background.
```

#### Wear on the printed face

```text
Precise object edit. Image 1 is the edit target, Vermeer's The Art of Painting. Preserve his exact photograph, full composition, edges, light, colour, position of every subject and aspect ratio. Change only the outermost few millimetres into the frayed, worn face of an old art reproduction printed to the very edge on rag paper. Image 2 (landscape Poppy Field) is only the reference for how little of the edge is rubbed: a few little islands of warm old paper show through broken ink; plenty of straight intact painted edge between them. Image 3 is the actual reverse material of this specific leaf; as we turn this sheet over horizontally, its folded-over upper RIGHT corner clips the upper LEFT corner of the front painting, with a short diagonal just across the extreme tip, subtly abraded. Only other small soft corners. Make the narrow broken paint and print loss truly convincing where old fibers lift against the dark paint of Vermeer's tapestry: occasional irregular scuffed flecks exposing flax-buff stock and tiny hairline creases where the lower tip has flexed. Uneven wear from handling rather than a symmetry filter. An extremely narrow ragged rim, interrupted, a paper-thin sliver and slightly larger spalls only at corners. No added rectangular border, passepartout, white margin, frame, shadow, props, scattered stains, lettering or large areas of yellow paper. The entire portrait is flat level, straight-on, occupies the entire portrait canvas flush to the edges, never floating in a larger scene. Absolutely preserve the artwork itself even very close to the edge.
```

#### Wide studio

```text
Edit target: the attached portrait JPEG of Vermeer's The Art of Painting. OUTPAINT it into a substantially wider landscape composition, a museum-quality oil painting. Place the supplied original image centered and unscaled relative to itself in the middle 52% of a 3:2 landscape image, with its top and bottom reaching almost to the edges; keep the central original painting pixel-faithful in composition, light, detail, all people and objects. Extend only what is cut off. The heavy blue-ochre tapestry and leather chair at left need their complete outside silhouette, the table behind them ends naturally. The back wall extends left to the window jamb, and right to the edge of the antique map and a whole Spanish leather chair; the ceiling's dark parallel timber beams continue above and the black and cream checkerboard marble floor continues below. Warm chalk walls and soft lateral daylight. The entire enlarged picture is still one continuous authentic Vermeer oil painting with the same varnished pigments, precise soft edges and glints. No frame, no wall labels, no border, no other people, no new easels, no typography. Render large, landscape with fine brush detail.
```

#### Architectural reference

```text
Reference and style source: attached Vermeer, The Art of Painting. A single broad texture atlas for the unseen THREE walls of the very same Delft studio, painted as an authentic seventeenth-century Johannes Vermeer oil, use the reference's exact restrained palette, precise light falloff and soft brushwork. One wide 3:1 image consisting of THREE equal-width square panels touching edge-to-edge horizontally. Each single square is a DIFFERENT WALL seen straight-on, standing in the same room looking left, behind, then right. All three wall surfaces run from dark oak ceiling moulding very near the top edge to dark thin baseboard very near the bottom edge with only a tiny sliver of black and white marble floor. Exact straight verticals and horizontal baseboards; no receding walls. LEFT THIRD: tall intimate period leaded-glass casement window with dark wooden mullions and softly lit stone sill, cool silver daylight, creamy limewash. MIDDLE THIRD: quiet plain closed Dutch oak plank door with iron latch on the left half of the cream wall, light gently raking the plaster, a little blue-and-white Delft tile skirting. RIGHT THIRD: the most shaded warm ivory plaster wall with a small dark old wooden ledge with a few small pigment jars and earthenware, one modest empty canvas leaning against wall. Pale umber/ivory, lead white, subdued blue, deep brown, warm shadow. Paint subtle chromatic variation, optical softness, rubbed pigment, aged linen, as finely handled as the supplied original. This is a production wall texture, three images side by side, edge to edge. No painting frames around panels, no gutters, labels, writing, people, repeated map, chairs, central chandelier, dramatic tenebrism or photographic modern room.
```

#### Unobstructed portrait

```text
Precise background restoration for a layered version of the attached The Art of Painting by Vermeer. Edit the supplied image in its ORIGINAL PORTRAIT aspect ratio, camera and crop. Give me the empty room behind every foreground object: remove the blue-and-gold hanging tapestry at left, all chairs and stool, the desk with cloth and books, both people, trumpet, easel and canvas AND hanging brass chandelier. Paint through all their holes in the original Vermeer style. Retain the back wall map EXACTLY in its original size and position, including the cropped-off right edge and the left map edge at 38% canvas width. Preserve all unoccluded details and their positions. Match the ceiling timbers and warm ivory limewash, extend the unadorned plaster to left behind tapestry, faithfully continue the diamond black/ivory marble checkerboard floor in the same perspective and identical scale, back wall meets floor at about 81% image height. Camera faces front wall almost completely straight on. This is just the quiet empty studio from one exact viewpoint. Left light, luminous subdued oil paint as in the reference. Original portrait aspect. Fill frame with painting, no borders, no writing added, furniture or figures.
```

#### Marble and oak

```text
Style reference: Johannes Vermeer's attached The Art of Painting. Make an edge-to-edge 2:1 horizontal materials atlas consisting of TWO square oil paintings touching at the center, no gap, no labels or frame. Each is an orthographic face-on surface of the artist's room, with all four edges parallel, as an authentic painted reconstruction. Left square: a top-down seamless square of the Delft studio's fine seventeenth-century marble pavement, EIGHT EVEN CHECKERBOARD SQUARES ACROSS AND EIGHT DOWN of alternating warm vein-streaked ivory (soft pale buff with gray wisps) and near-black dark slate (subtle greenish umber). The checker pattern has straight vertical and horizontal edges parallel with the image borders, first tile upper left ivory; no diagonals, no perspective. Soft window illumination, almost uniform over the patch. Right square: camera aimed straight up at entire dark oak beamed ceiling. Four long evenly spaced heavy structural oak beams running horizontally left to right, narrow finer timber boards cross them vertically. True plan elevation straight up, flat picture plane. Use dark but legible walnut umbers with a few narrow worn highlights from side daylight; compare the exact reference at its top edge. On both halves: closely match Vermeer's delicate muted oil pigment, age, natural subtle irregular brushwork, realistic Dutch materials. No objects, figures, room edges or walls, no chandelier, photorealistic textures, lettering, text or glossy effects. Fill large landscape texture with exactly these two adjoining squares.
```

#### Unobstructed wide studio

```text
Edit target: supplied wide Vermeer studio painting. Create a precise SAME WIDE FRAME clean background plate by painting out all foreground subjects only: entire tied tapestry and its cord, chair, draped table and desk, blue woman, trumpet, seated painter and his stool, whole easel and canvas, right leather chair and brass chandelier. Remove their cast shadows. Restore the floor, wall, ceiling or map continuing behind each. Keep the original landscape crop and every visible architectural detail in precisely the same position: left wall's window and wall corner, map in its exact original bounds and colors, ceiling beams, and every visible checkerboard floor diamond. Absolutely no change of viewpoint or framing. Fill the large bare patch behind the tapestry with naturally lit pale wall. A single quiet luminous empty Delft studio, painted completely in the original oil painting style. No people, loose objects, added door or frames, other furniture or new decorations. Large wide 3:2 image exactly corresponding to reference.
```

#### Hidden skirt

```text
Edit target: the supplied Vermeer painting. Extract ONLY the complete standing female model in the blue dress, a production cutout on a genuine transparent background. Preserve Vermeer's exact original face, blue laurel wreath, lowered gaze, yellow book, trumpet pointing left, arms and hands, blue satin period dress, lit softly from the left, precise original pose in three-quarter view. Restore the LOWER body that was originally hidden by the foreground table: a full continuous naturally hanging bell-shaped skirt down to the FLOOR and a quiet soft hem subtly pooling, same weave, oil pigments and vertical pleated blue drapery as the original upper dress. Depict her entire figure from crown to hem and whole trumpet, plenty of transparent space around her. The ONLY subject is the woman with book and trumpet. No table, furniture, floor, architectural details, shadows on an invisible ground, outline, or background. Full length portrait.
```

#### Hidden end of the table

```text
Use the attached Vermeer The Art of Painting as exact reference. Isolate ONLY the horizontal writing table from the lower left/middle and its books, theatrical plaster mask and draped blue-grey and golden cloth, in the exact painted perspective of the original. Complete the left edge and wooden turned legs that were obscured by the heavy hanging tapestry and chair. Single 17th-century honey oak table spanning horizontally, front right turned leg clearly visible, loose dark blue-grey drapery draped vertically down its LEFT side; cream book open across the right side of the tabletop. Camera looks slightly down at it; front face nearly straight-on. Authentic Vermeer fine oil painting technique, gold-green shadow, subdued slate blue and cream, exact left daylight. True alpha cutout / transparent background. Whole table from top to feet, no chairs, tapestry, people, easel, room, floor, wall, writing or grounded shadow. This is a donor for the area formerly hidden behind the curtain. Landscape composition.
```

#### Workbench wall

```text
Reference 1 is the original Vermeer (style and lighting), reference 2 is a set of three existing studio wall studies (same room, construction materials and pigment). Render one NEW very wide 5:2 straight-on full wall elevation from inside this Delft studio, orthographic architecture, almost no floor or ceiling visible, wall fills image from the beam at top to the narrow skirting at bottom. All edges and joints should be level. Match Vermeer's cool daylight, precise color of creamy grey limewash, muted umber oak and delicate oil glazes, silvery soft light from the LEFT. No people, figurative silhouettes, central map, tapestry, easel, chandelier, signature, border or written text. This is an unframed work of painted art used as the actual wall of a navigable room, exquisite quiet visible brushwork and areas of lit/shaded plaster, no fake distress. Subject: extend the RIGHTMOST wall of the second image into a wide single composition, width 8 metres, height 3.6 metres. The LEFT half is a broad quiet patch of brighter limewash to join the map wall around the corner. Around the RIGHT OF CENTER hang a modest plain oak shelf with the same two earth pigment jars, blue-grey ceramic pot, ochre bowl. Below it, a narrow seventeenth-century oak painter's workbench with restrained still life: ochre and ultramarine pigments in shallow shells, muller and slab, linen rag. One modest empty linen-covered stretcher leaning against the far right wall. Entire visible table with its FOUR legs and air between, no cabinet. Furniture and materials should be painted at utterly believable life scale taking only around a third of the wall's width. Rectilinear composition; direct frontal wall view. Subtle contact shadows on floor. Low edge has just a hint of black-and-white diamond tiles; most of image is actual wall, no floor panorama.
```

#### Window wall

```text
Reference 1 is the original Vermeer (style and lighting), reference 2 is a set of three existing studio wall studies (same room, construction materials and pigment). Render one NEW very wide 5:2 straight-on full wall elevation from inside this Delft studio, orthographic architecture, almost no floor or ceiling visible, wall fills image from the beam at top to the narrow skirting at bottom. All edges and joints should be level. Match Vermeer's cool daylight, precise color of creamy grey limewash, muted umber oak and delicate oil glazes, silvery soft light from the LEFT. No people, figurative silhouettes, central map, tapestry, easel, chandelier, signature, border or written text. This is an unframed work of painted art used as the actual wall of a navigable room, exquisite quiet visible brushwork and areas of lit/shaded plaster, no fake distress. Subject: one broad window wall, painted very wide, twice as wide as tall at least. Along it are two substantial period oak-framed Delft leaded-glass cross-windows with pale thick deep plaster reveals and stone sills. One is close to the left third, the other is near the right third. They are related but not mirror images; one small casement is ajar, distant soft silvery daylight and a little suggestion of 17th c rooftops/green leaves through the wavy glass. Timber window frame and glazing bars are delicate. Shutters folded back, no curtains. Between the windows, calm varied pale grey-buff plaster, daylight gently falling onto a sill and draping shadow down the wall. Slightly darker at edges where the wall meets other walls. Eye is facing the wall squarely with horizontal baseboard and beam across whole bottom and top. No painting hung on wall, additional decorations, objects or furnishings. Entire front elevation of both windows with enough breathing space wall below and above. Reserve 1 percent at bottom for floor.
```

#### Door wall

```text
Reference 1 = original Vermeer The Art of Painting, painterly style and light. Reference 2 = plate of 3 existing wall studies, USE ONLY THE MIDDLE DOOR PANEL as architectural reference. Extend that door wall into one horizontal 2:1 rectangle showing its full width in the same oil painting style, frontal flat wall elevation for a 3D Delft studio. A modest oak plank door with wrought iron latch and surround in the middle. A strip of little blue-on-white period Delft baseboard tiles. To the LEFT of the door a low, dark seventeenth-century linen chest with a small folded blue-grey linen on one end. On the RIGHT side of the wall one modest, very small dark framed Dutch landscape. Well-observed quiet gray-buff plaster, raked gently by natural lateral silver daylight from the right. Deep umber timber across the very top, all edges horizontal/vertical. The entire wall is visible from the timber moulding at top to the skirting at bottom, no ceiling nor other wall, just a tiny bit of checkerboard floor at very bottom. Correct scale: the oak door is only one-sixth of image width and about two-thirds of total height, not a huge double door. Luminous optical focus and subtly varied paint like the original with gentle darks, cool reflections, no added people, hanging lights, canvases on easels, text, frames around image, theatrical lighting or exaggerated patina. No collage; one very wide horizontal image.
```

#### Woman beside the door

```text
Edit this elderly Dutch woman and her oak chair into a strictly frontal, straight-on sitting portrait, as seen by the painter directly in front of her.
Rotate and reconstruct BOTH the chair and her entire body, including her head.
The chair back is against a wall parallel to the image plane.
She sits squarely in the center of the seat against the backrest.
Both finials visible behind her, equally spaced on either side, at equal height.
The level front seat rail runs horizontally; the front legs are equally near.
Center the face, sternum, lap and chair on the same vertical line.
Her eyes look directly forward at the painter, both eyes equally visible, nose in the middle, shoulders square, knees and the toes of both slippers pointing forward.
Natural relaxed upright pose.
Retain her age, likeness, brown slippers and the gesture of the open fan beside her cheek. Her other hand rests on her lap.
Paint her gown in muted slate-blue wool with a few broad folds. Give her a plain linen cap, collar and cuffs, and a simple ochre fan.
Use the girl peeking through the door as the reference for window light, soft edges and the broad tones of the face and hands.
Deliver the complete woman AND occupied chair as one full-length cutout, with true transparent alpha around all edges and in all open spaces.
Include the soles and chair feet, viewed slightly from above the seat at adult eye level.
No floor, wall, cast shadow or other objects.
The exact frontal alignment is essential.
```

#### Foreground chair legs

```text
Edit target: The Art of Painting by Vermeer, original portrait reference. Isolate and COMPLETE the FRONTMOST leather Spanish chair whose SEAT IS CUT OFF at the BOTTOM LEFT edge of the original. Make a single chair cutout, genuine transparent background. CRITICAL: the leather seat (umber, brass nailheads, ochre-gold little fringe) is at normal chair-seat height above the floor. Four complete dark oak turned wooden legs DESCEND FROM THE SEAT, with horizontal stretchers and all feet visible. The frontmost broad seat edge is ALMOST HORIZONTAL, with right edge receding diagonally to the upper left, viewed from above, from the original eye. Its high back is on the LEFT, as in the original, not centered behind it. It is the same leather Spanish chair, painted in Vermeer's original precise soft daylight and dark pigment with softly glinting brass tacks and gilt fringe. Authentic still-life study of THIS single CHAIR in its complete form. The legs need particular detail as the region behind the bottom crop is the deliverable. No floor, wall, dark vignette, tapestry, other furniture, framing, people or text. Leave all four feet fully within the canvas.
```

</details>
