<div align="center">

# KMP Odd Scroll

Odd scrolling styles for Compose Multiplatform.<br>
Carousels, 3D racks and liquid-glass lists — each one a single composable that takes a list and owns its layout, projection and gestures.

[![Stars](https://img.shields.io/github/stars/mejdi14/KMPOddScroll?style=flat-square&logo=github)](https://github.com/mejdi14/KMPOddScroll/stargazers)
[![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/docs/multiplatform.html)
[![Compose Multiplatform](https://img.shields.io/badge/Compose-Multiplatform-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)

**Android · iOS · Desktop · Wasm · JS**

[Explore all demos in your browser](https://mejdi14.github.io/KMPOddScroll/)

</div>

<br>

## Museum

Scroll through a gallery of framed paintings, lift a painting off the wall for
a closer look, and step inside Vermeer's *The Art of Painting* to explore the studio.

https://github.com/user-attachments/assets/08fc9408-3106-4a72-b8d9-e6f51ac9ae1a

<br>

## Flex Carousel

An infinite row of paintings that flows through liquid glass at its edges. Flick,
scroll or tap a card to move it. (Opening the centred card beside its text, as
in the video, is the demo's own, built on `onItemClick`.)

https://github.com/user-attachments/assets/d67ff742-685a-44b4-9f56-c003ecf8b3d9

```kotlin
FlexCarouselScroll(
    items = listOf(FlexCarouselItem(image, "Forest Path"), /* ... */),
    modifier = Modifier.fillMaxSize(),
)
```

| Parameter | Default | |
| --- | --- | --- |
| `background`, `contentColor` | near black, off white | page and caption colours |
| `lens` | `Liquid` | glass shape: `Liquid`, `Ribbon`, `Vortex`, `Arch`, or your own `FlexLens` |
| `cardHeight`, `maxCardWidth` | `0.5`, `0.62` | card size, as shares of the frame |
| `gap`, `radius` | `12.dp`, `0.dp` | space between cards, corner rounding |
| `fit` | `Natural` | card proportions, or `Portrait`, `Square`, `Landscape` |
| `squeeze` | `0.2` | how far cards narrow at full speed |
| `parallax` | `0.08` | how far each picture overscans its card |
| `captions` | `true` | title of the centred card |
| `autoplay`, `interval` | `false`, `4f` | step along on a timer, seconds apart |
| `stiffness`, `flingReach` | `55`, `0.32` | the spring the row follows, how far a flick carries it |

The glass is an AGSL shader and needs Android 13+; everywhere else the row runs
undistorted.

<br>

## CD Rack

A row of jewel cases running across the frame, the one in the slot standing
proud of the rest. Drag along or across the row, flick it, or scroll a case at
a time. (Taking a case out, opening it and leafing through its manual, as in
the video, is the demo's own, built on `onItemClick`.)

https://github.com/user-attachments/assets/0446d7bf-080d-4278-a885-98c3e965e1a2

```kotlin
CdRackScroll(
    items = listOf(CdRackItem(disc, "Tekken 3", "Namco", cover = front), /* ... */),
    modifier = Modifier.fillMaxSize(),
)
```

| Parameter | Default | |
| --- | --- | --- |
| `background` | white | the backdrop; the plastic is shaded for a pale one |
| `contentColor` | near black | caption text |
| `caseSize` | `0.4` | a case face's share of the frame width |
| `captions` | `true` | title and artist of the case in the slot |

Shaded plastic and the disc's rainbow run on desktop, iOS, the web, and Android
13+; on older Android the same case is drawn from a baked look.

The rack draws every case once before it can be used; `state.loaded` runs from
0 to 1 while it does, for a loader of your own over it (the demo has one).

<br>

## Darkroom

The **Midnight Darkroom** demo hangs twelve noir photographs from a suspended
steel rail. Drag or flick to turn it, scroll with a wheel or trackpad, or tap
a photograph to bring it to the front. Leave it there under the safelight
for 2.6 seconds to develop it from blank. Turning the rail pauses the exposure.

Pull or tap the ivory switch at the upper right for daylight. Prints below
80% development go dark. Pull again to hang fresh paper under the safelight.
The rail keeps its position through both changes.

```kotlin
val state = rememberDarkroomScrollState()
DarkroomArchive(
    items = prints,
    modifier = Modifier.fillMaxSize(),
    state = state,
)
```

The demo opens under the safelight in either app theme. The centre sheet
starts blank and the other shots are partly exposed. Set `initialDevelopment`
to supply starting exposures from 0 to 1. Call `state.toggleLight()` to pull
the cord from code.

### Photographic backdrop

To use the same development cycle against a room photograph, supply a backdrop.

```kotlin
DarkroomScroll(
    items = prints,
    backdrop = studioPhoto,
    initialDevelopment = listOf(1f, 0.12f),
    modifier = Modifier.fillMaxSize(),
)
```

Use a red-lit `ImageBitmap` with the lamp at the top centre for `backdrop`.
`initialDevelopment` sets the starting exposure of each print from 0 to 1.
Omitted entries start blank.

### Free camera

Photographs pegged round a wheel, over a round bath, under a red safelight.
Every sheet starts out blank: stop and the ones facing you come up, darkest
tones first; spin the wheel and they go by still white. Pull a print, flick it
or turn the mouse's wheel. The faster it goes, the further the sheets fly out,
and they drop back and drip when it stops. Drag clear of the prints to walk
round the wheel or look down on it, and tap a print to bring it to the front.

Pull the cord and the white light comes on. The finished prints show in full
colour and the rest go black; pull it again for a wheel of fresh sheets.

```kotlin
DarkroomScroll(
    items = listOf(DarkroomItem(photo, "Above the Clouds"), /* ... */),
    modifier = Modifier.fillMaxSize(),
)
```

| Parameter | Default | |
| --- | --- | --- |
| `printRatio` | `0.8` | a sheet's width over its height |
| `developSeconds` | `2.6` | how long a print at the front takes to come up; `0` hangs them all finished |
| `zoom` | `1` | how near the wheel is seen |
| `swing` | `1` | how far the sheets fly out and sway; `0` hangs them rigid |
| `settle` | `true` | stop a coasting wheel with a print dead at the front |
| `lightCord` | `true` | whether there is a cord to pull |
| `orbitEnabled` | `true` | dragging clear of the prints moves the eye; otherwise it pulls the wheel |

The wheel holds a dozen sheets: fewer items are hung again to fill it, more
make it wider. `state.toggleLight()` pulls the cord from code and
`state.developed(index)` says how far a print has come up; `state.orbitBy(yaw,
pitch)` and `state.resetView()` move the eye. It is all common code, with no
shader, so it looks the same on every target.

<br>

## Card Wallet

Browse sixteen illustrated business cards with a vertical drag, flick or scroll.

- Switch between **Deck**, **Stack**, **Helix**, **Scatter** and **List** without losing your place.
- Drag along the surname index in Deck, Stack or List to jump to a contact.
- In Scatter, tap a card to pick it up, then tap it again to open the contact.
  The contact actions preview sample details locally.

```kotlin
val wallet = rememberCardWalletScrollState()
CardWalletScroll(
    items = contacts,
    modifier = Modifier.fillMaxSize(),
    layout = CardWalletLayout.Helix,
    state = wallet,
    onItemClick = { index -> openContact(contacts[index]) },
) { contact ->
    BusinessCardFace(contact)
}
```

| Parameter | Default | |
| --- | --- | --- |
| `layout` | `Deck` | changing this animates the cards into their new positions |
| `aspect` | `1.75f` | card width divided by height |
| `card` | required | composable for one face, measured to the card's bounds |

The wallet keeps every card composed, so it works best with small collections.
Its position stops at either end of the list. The demo supplies the card artwork,
layout picker, index and contact view.

<br>

## Year Dial

- Drag down to bring the next month into view, or turn the wheel one month at a time.
  The dial snaps to the nearest month and wraps from December to January.
- The demo plays a ten-second loop. Dragging takes over immediately. After the dial
  settles, playback continues from the month you picked.

```kotlin
val dial = rememberYearDialScrollState(initialIndex = 0)
YearDialScroll(
    labels = listOf(
        "JANUARY", "FEBRUARY", "MARCH", "APRIL", "MAY", "JUNE",
        "JULY", "AUGUST", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER",
    ),
    modifier = Modifier.fillMaxSize().background(Color.Black),
    state = dial,
) { month ->
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.height * 0.47f
        drawCircle(Color.hsv(month * 30f, 0.8f, 1f), radius, Offset(radius, center.y))
    }
}
```

| Parameter | Default | Purpose |
| --- | --- | --- |
| `labels` | required | Twelve short labels in calendar order, starting with January |
| `modifier` | `Modifier` | Supply bounded width and height and your own background |
| `state` | `rememberYearDialScrollState()` | Read `currentIndex` or call `step`, `scrollTo` and `animateScrollTo` |
| `color` | `Color.White` | Label and tick color |
| `userScrollEnabled` | `true` | Enable drag and wheel input |
| `radialOffset` | `{ 0f }` | Move a label and badge toward the pivot in units of the 720 × 1280 design |
| `badge` | required | A composable per zero-based month, fitted to a 240 × 120 slot |

All twelve badges stay composed. The demo drives the dial with `state.seek(monthPosition)`,
where 0.5 is halfway from January to February. Calls to `seek` yield while
`state.isScrollInProgress` is true. The library leaves playback timing to the caller.

<br>

## Floating Edge Arc

- Drag vertically or scroll the wheel along the right-edge arc to bring each glowing orb
  into center focus, with a smoked-glass label pill beside the active orb.
- Tap a neighbor orb to glide it to center, tap the centered orb or label pill to confirm,
  or tap the dimmed backdrop or bottom-right close button to dismiss.
- Pair with `Modifier.floatingEdgeArcBackdropBlur` to blur an existing live stage smoothly
  in a graphics layer without recomposing it, or pass a `background` composable directly.

```kotlin
val state = rememberFloatingEdgeArcScrollState(initialIndex = 0, infinite = true)
var pickerOpen by remember { mutableStateOf(true) }
val blurProgress = animateFloatAsState(if (pickerOpen) 1f else 0f)

Box(Modifier.fillMaxSize()) {
    LiveStage(
        modifier = Modifier
            .fillMaxSize()
            .floatingEdgeArcBackdropBlur(radius = 9.dp, progress = { blurProgress.value }),
    )
    if (pickerOpen) {
        FloatingEdgeArcScroll(
            items = styles,
            label = { it.title },
            subtitle = { it.durationLabel },
            accentColor = { it.accentColor },
            state = state,
            onPreview = { index -> activeIndex = index },
            onItemClick = { index -> activeIndex = index; pickerOpen = false },
            onDismiss = { pickerOpen = false },
        ) { style, isVisible ->
            StyleOrbThumbnail(style, isVisible)
        }
    }
}
```

| Parameter | Default | Purpose |
| --- | --- | --- |
| `items` | required | Items displayed as circular orbs along the right-edge arc |
| `label` | required | Title shown in the floating label pill and accessibility semantics |
| `subtitle` | `{ null }` | Optional secondary line below the title in the label pill |
| `accentColor` | `Color(0xFF7DE8FF)` | Glow halo and luminous ring tint for the focused orb |
| `state` | `rememberFloatingEdgeArcScrollState()` | Read `currentIndex` or call `step`, `scrollTo` and `animateScrollTo` |
| `infinite` | `true` | Wrap continuously in both directions, or clamp with rubber-band resistance |
| `backdropBlurRadius` | `10.dp` | Blur radius applied when `background` is supplied |
| `scrimColor` | `Color.Black.copy(alpha = 0.14f)` | Dimming veil behind the arc and label pill |
| `stepDegrees` | `12.2f` | Angular spacing in degrees between adjacent orbs |
| `reducedMotion` | `false` | Settle snaps immediately and skip label pill transitions |
| `userScrollEnabled` | `true` | Enable vertical drag, fling and wheel input |
| `showCloseButton` | `true` | Show the circular close button at the bottom-right corner |
| `onPreview` | `null` | Called whenever the centered item index changes while browsing |
| `onItemClick` | `null` | Called when the centered orb or label pill is tapped |
| `onDismiss` | `null` | Called when the dimmed backdrop or close button is tapped |
| `background` | `null` | Optional backdrop composable rendered inside the picker with blur |
| `itemContent` | required | Composable rendered inside each circular orb slot |

<br>

## Every style

Each style is one composable, and every one of them shares the same shape:

```kotlin
val state = rememberTerraceScrollState(initialIndex = 2)

TerraceScroll(
    items = items,
    modifier = Modifier.fillMaxSize(),
    userScrollEnabled = true,          // false ignores drag, fling and wheel
    onItemClick = { index -> state.animateScrollTo(index) },
    state = state,
)

// state.currentIndex       the item at the front, observable
// state.isScrollInProgress dragging or still moving
// state.scrollTo(i)        jump there
// state.animateScrollTo(i) travel there with the style's own motion
// state.step(by)           a whole item on or back, where the style has an order
```

With `onItemClick` left null, a tap does the style's own thing, usually
bringing the tapped item to the front. Indices wrap, and a run goes the short
way round. Every size and feel constant is a parameter, with the look shown
in the demo as its default; each is documented in KDoc.

| Style | Items | Notes |
| --- | --- | --- |
| `InfiniteSpiralScroll` | `InfiniteSpiralItem` | cards wound onto a turning spiral; `motion`, `speed`, `direction`, `radius`, `cardsPerTurn`, `edgeFade`, `edgeBlur`, `grayscale` |
| `EdgeDistortionScroll` | `ImageBitmap` | an endless 2D lattice bending away at its borders; no current item, so its state has `offset`, `scrollBy`, `scrollTo(Offset)`; `distortion` and `aberration` need Android 13+ |
| `FlexCarouselScroll` | `FlexCarouselItem` | see above |
| `InfiniteMenuScroll` | `InfiniteMenuItem` | a sphere of tiles that turns the nearest to face you; `tileCount`, `tileSize`, `zoom`, `inertia`, `autoplay`, `grayscale`, `dim`; no `step` |
| `CartwheelScroll` | `CartwheelItem` | cards riding the rim of a wheel; `cardSize`, `rimRadius`, `spacing`, `hub`, `dampingRatio`, `stiffness` |
| `CardSphereScroll` | `ImageBitmap` | a field of cards that coasts and settles one at the front; `billboard`, `cardPerspective`, `coastDecay`, `snapSpeed`; no `step` |
| `LiftStackScroll` | `LiftStackItem` | a deck that runs up through itself; tap stands the top card up (`state.toggleLift()`); `markerColor`, `matColor`, `liftPace` |
| `CdRackScroll` | `CdRackItem` | see above |
| `DarkroomScroll` | `DarkroomItem` | see above |
| `DarkroomArchive` | `DarkroomItem` | see above |
| `CardWalletScroll` | any item type | five layouts for a finite collection of composable cards |
| `YearDialScroll` | twelve labels and composable badges | rotating month dial with continuous wrap and spring snapping |
| `FloatingEdgeArcScroll` | any item type | right-edge curved orb picker with luminous focus ring, smoked-glass label pill and `floatingEdgeArcBackdropBlur` |
| `GalleryWallScroll` | `GalleryWallItem` | paintings round the inside of a room; `frame` (`GalleryWallFrame`, `GalleryWallOrnament`), `labels`, `roomDepth`, `roomHalfWidth`, `gap`, `eyeLevel`, `stiffness` |
| `TerraceScroll` | `TerraceItem` | a deck stacked back both ways from the front card; `depth`, `shrink`, `levelStep`, `aspect`, `shadowColor` |
| `RunwayScroll` | `RunwayItem` | card plinths on a colour-banded runway with a margin index; `sections`, `contentColor`, `shadowColor`, settle spring; state adds `autoplay` and `animateScrollToSection` |

The library only scrolls. Everything the demos do on top of that — taking a CD
case out, walking into a painting, opening a card beside its text, intro runs,
the runway's paper pagodas — is demo code in `shared/`, built on the public
API or kept as the demo's own copy under `shared/.../showcase/`.

<br>

## Install

Not on Maven Central yet — include the module as a project dependency:

```kotlin
// settings.gradle.kts
include(":oddScroll")

// build.gradle.kts
commonMain.dependencies { implementation(project(":oddScroll")) }
```

Depends on `compose.foundation` only, no Material. Android needs API 24+.

## Run the demo

Choose a scroll style from the text menu. The curtain shows the demo's name
while it loads. Below 840 dp, use the back chip or system back to return to the
menu. From 840 dp, the menu stays on the left and the curtain covers only the
demo pane on the right.

```bash
./gradlew :desktopApp:run                         # desktop
./gradlew :androidApp:assembleDebug               # android
./gradlew :webApp:wasmJsBrowserDevelopmentRun     # web
```

For iOS, open [`iosApp`](./iosApp) in Xcode.

## Publishing

`oddScroll` goes out as `io.github.mejdi14:kmp-odd-scroll`; the version is in
[`oddScroll/build.gradle.kts`](./oddScroll/build.gradle.kts). The Maven Central
login and the signing key are read from `~/.gradle/gradle.properties`, never from
this repository; [`scripts/setup-publishing.sh`](./scripts/setup-publishing.sh)
makes the key and puts both there.

```bash
./gradlew :oddScroll:publishToMavenLocal      # to this machine, no key needed
./gradlew :oddScroll:publishToMavenCentral    # to the Central Portal, where it waits to be released
```

## Credits

Year Dial takes its motion and layout from [this year recap animation](https://pin.it/2oNMF7YQp).

Card Wallet is based on [Designer Elo’s business card interaction](https://twitter.com/Designer_Elo/status/2130246880877556103).
The demo draws the faces with Compose text and shapes.

The Midnight Darkroom photographs were created with OpenAI image generation for this project. The 1940s case is fictional.

Flex Carousel's paintings are museum scans from [Unsplash](https://unsplash.com)
([licence](https://unsplash.com/license)) by the
[National Gallery of Art](https://unsplash.com/@ngadc),
[Birmingham Museums Trust](https://unsplash.com/@birminghammuseumstrust),
[The Metropolitan Museum of Art](https://unsplash.com/@themet) and
[Tofan Teodor](https://unsplash.com/@tofanteodor).

The museum gallery ships relative depth maps and subject masks alongside each
painting. Depth Anything V2 Small estimated depth. The subject masks combine
hand-traced contours with selections from Apple Vision and SlimSAM. Each mask
uses the bundled scan's dimensions so the study can preserve fine edges and
openings when a cutout is enlarged.
[Depth Anything V2 Small](https://huggingface.co/depth-anything/Depth-Anything-V2-Small-hf) · [Apple Vision](https://developer.apple.com/documentation/vision/vngenerateforegroundinstancemaskrequest) · [SlimSAM](https://huggingface.co/Zigeng/SlimSAM-uniform-77).

In the gallery's walk through Monet's *Poppy Field*, the trees on the left
use foliage from the painting. ImageGen supplied the windmill tower and the
three sheep grazing in the distance on the right, beyond the river. The scene
generator paints the mill's fixed sails and the river with reflections of the
sky and mill.
See the [scene notes](scripts/poppy-field/README.md).

The walk into Homer's *Boys in a Pasture* starts from the
[Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Winslow_Homer_-_Boys_in_a_Pasture.jpg)
scan (public domain). Its scene generator paints the pasture, the sky, the
fence, the tree line and the two shade elms beyond the painting's edges in the
painting's own colours. See the [scene notes](scripts/boys-in-a-pasture/README.md).

The walk into Homer's *Snap the Whip* starts from the
[Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Winslow_Homer_-_Snap_the_Whip_(1872).jpg)
scan (public domain). Its scene generator rebuilds the schoolhouse behind the
boys and paints the meadow, the schoolyard, the sky, the woods, the far fields
and hills, and the two shade trees beyond the painting's edges in the
painting's own colours. See the [scene notes](scripts/snap-the-whip/README.md).

Step into Edward Hopper's 1927 *Automat* from the Des Moines Art Center for a
short walk and a full 360° turn inside the compact, enclosed cafeteria. Three
imagined views created with ImageGen extend the room beyond the painting.
[Painting reproduction via Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Automat-edward-hopper-1927.jpg) · [Compare the painting and the three views](scripts/automat/art-review.jpg).

The gallery presents the supplied photograph of Johannes Vermeer's *The Art of
Painting* as a worn paper print. Turn it over to see an imagined chalk study of
the model holding her book, created for the demo with ImageGen.
Step inside to see a girl leaning against the wall beside a Delft vase, watching
the model pose. An unfinished painting of two girls playing chess rests on the
artist’s desk, with a silver ewer on a side table nearby. John Lavery’s
*The Chess Players* (1929) hangs between the windows. Tap its frame to step into
the painting facing the players. Drag to turn toward the windows or the right wall,
or tilt up to the ceiling. The view stays where you release it. In the demo, the
framed painting already shows the mate-in-three puzzle. Tap the board or choose
**Play chess** to zoom in and play White. Tap or drag a painted piece.
The left player’s hand reaches into the close-up to move Black’s piece. Tap **Hint** to see the next winning
move. After you win, return to the chess room to see both girls looking at you.
The girl on the left scowls and the girl on the right smiles. ImageGen supplied
the two expressions. Your position and the girls’ reactions follow you back
into the frame in the studio.
[Painting reproduction via Wikimedia Commons](https://commons.wikimedia.org/wiki/File%3AThe_Chess_Players%2C_John_Lavery_%281929%29.jpg).

Osman Hamdi Bey’s *Two Musician Girls* hangs on the right wall of the chess room.
Turn right and tap the painting or choose **Step inside** to enter the Ottoman
courtyard. The view opens from the original painting onto a high carved balcony
with ten listeners as the musicians play an original tanbur and
tambourine duet. The seated player lifts her tambourine from the rug on the
opening phrase. She supports its lower rim with one hand and alternates
skin strikes, rim taps and shakes. ImageGen supplied the raised playing pose,
the fabric revealed by the lift, the courtyard illustration, the painted songbird poses,
the rose petals and the balcony figures viewed from below.
A marble fountain stands on the open paving to the musicians’ left. Water spills from its upper bowl
and sends ripples across the tiled basin. A golden-orange finch drinks from the near rim.
A blue-and-yellow songbird flies between the upper bowl and the opposite rim,
pausing on the stone at each end.
Drag down to look up at the balcony. The listeners lean in, lift their brows and smile.
A child, a man in a fez and a woman in red wave to the musicians in turn.
Two women scatter rose and apricot petals toward the musicians.
Swipe right to look left into the sultan’s alcove. He holds a hookah mouthpiece
to his lips. When the duet starts, he lowers it and exhales a curl of smoke.
The tapestry above the divan reimagines the waterfront from
[Matrakçı Nasuh’s view of Istanbul and Galata](https://commons.wikimedia.org/wiki/File:Matrak%C3%A7%C4%B1_Nasuh_-_%C4%B0stanbul.jpg).
ImageGen supplied the two panels of the alcove, the sultan’s ruby-red robe and raised arm, and the smoke.
The view stops at the side walls. Swipe left to look right into the garden,
where a white marble bench, red tulips
and a potted orange tree sit beside the stone lattice window. ImageGen supplied
the garden artwork. Choose **‹ Chess room** to return.
[Supplied reproduction via Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Osman_Hamdi_Bey_-_Two_Musician_Girls_-_Google_Art_Project.jpg) · [Duet close-up](media/two-musician-girls.mp4) · [Courtyard view](media/two-musician-girls-courtyard.webp) · [Garden panorama](media/two-musician-girls-garden.webp).

On the door wall, a celestial globe
stands on the linen chest and an elderly woman sits beside the peeking child.
ImageGen supplied the imagined studio furnishings and the views beyond the
original frame.
[Museum entry](https://www.khm.at/en/visit/only-in-vienna) · [Studio preview](scripts/vermeer/studio-preview.jpg) · [Scene notes](scripts/vermeer/README.md).

CD Rack's disc labels come from the
[LaunchBox Games Database](https://gamesdb.launchbox-app.com) and its manuals
from [Emu-Land](https://www.emu-land.net/library/manuals/psx). The artwork
belongs to each game's publisher and is shown only to illustrate the demo — swap
it for your own before using this anywhere real.

## Licence

The library is under [Apache 2.0](./LICENSE). The demos' pictures keep their
own licences, listed in the credits.

---

<div align="center">

If this is useful to you, a ⭐ helps other people find it.

Made by [@mejdi141](https://x.com/mejdi141) — follow along on [X](https://x.com/mejdi141).

</div>
