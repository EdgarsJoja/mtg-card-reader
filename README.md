# MTG Card Reader

Android app that reads a Magic: The Gathering deck hands-free: point the camera at the deck,
flip through the cards, and each card is recognized and saved automatically. Decks can be
exported as CSV, a plain decklist (Arena / Moxfield / MTGO format) or JSON.

## Build & run

Requirements: Android Studio (Ladybug or newer, bundled JDK 17+), Android SDK 35, a phone with a camera.

1. Open this folder in Android Studio and let Gradle sync.
2. Run the `app` configuration on a physical device (the emulator camera is not useful for scanning).
3. Unit tests: `./gradlew testDebugUnitTest`

Command line: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

## How it works

| Step | Where |
|---|---|
| CameraX frames → on-device ML Kit text recognition (bundled model, no network) | `scan/CardAnalyzer.kt` |
| Title = top-most line that fuzzy-matches a known card name; set code + collector number read from the bottom-left print | `scan/TextRegionExtractor.kt` |
| Fuzzy matching: exact hit, then trigram candidates + OCR-weighted Levenshtein (`1`↔`l`, `0`↔`o`…) | `scan/NameIndex.kt` |
| Hands-free commit: a name must be stable for N frames; the same name counts again only after the card leaves the view (a "flip") | `scan/ScanSession.kt` |
| Printing lookup: offline DB → Scryfall API (cached locally) | `data/CardRepository.kt` |

Scan sensitivity presets (Settings → Scanning):

| Preset | Frames to commit | Flip gap |
|---|---|---|
| Fast | 2 | 180 ms |
| Balanced (default) | 3 | 300 ms |
| Careful | 4 | 550 ms |

A card is saved when its title is read in N of the last N+2 camera frames (missed frames are tolerated) and clearly
beats any other reading. The status chip shows the progress as dots; **tap the chip to add the card immediately**.
Use **Fast** for quick flipping; switch to **Careful** if cards get double-counted. Identical copies in a row
each count once as long as the title leaves the camera view briefly between them.

### Online vs offline

* **Online (default):** the ~35k card-name list is fetched once from Scryfall (`/catalog/card-names`, ~0.7 MB,
  refreshed weekly) so recognition itself is local; only the printing lookup for each *new* card uses the network.
* **Offline:** Settings → *Offline card data* → **Download**. Streams Scryfall's `default_cards` bulk file
  (~500 MB, never stored whole) and imports English paper printings into the local database. After that,
  scanning works with no connection. **Update** re-downloads; **Delete** removes it. Existing decks are unaffected.

## UI highlights

* **Scanner:** glowing corner-bracket viewfinder with a sweeping scan beam, haptic + beep on detection,
  a glow tinted by the saved card's colors, the card image flies into the "recent" strip, rolling counter.
  If a read was uncertain (match score < 0.9) a **"Did you mean…?"** row offers alternatives for ~4 s;
  tapping one swaps the card. The 🔍 button adds a card by name (works offline from the local name index).
* **Deck screen:** hero header with the art of the deck's key card (priciest non-land), mana-curve chart,
  color donut, jump-to-section chips, list ⇄ grid ("binder") toggle with stacked copies.
  Tap a card to open the full-screen viewer: swipe between cards, tilt the phone (or long-press and drag)
  for a foil sheen, adjust quantity, move to sideboard, change printing.
* **Scanner camera:** tap to focus, pinch or the 1×/2× button to zoom (hold the phone farther away for sharper
  focus), and hints when it's too dark (one-tap torch) or a glare spot hides the title.
* **Format check:** chips for Standard, Pioneer, Modern, Legacy, Vintage, Pauper and Commander on the deck screen;
  tap one for the list of problems (banned / not legal cards, copy limits, deck & sideboard size). Legality data
  comes from Scryfall (offline data or online lookup). Commander color identity isn't checked yet.
* **Draw odds:** exact hypergeometric probabilities, on the play or on the draw — lands in the opening hand
  (keepable / too few / flood), chance to hit each land drop T1–T6 (flagged when low), odds of drawing a specific
  card (in the card viewer) or any card of a section (tap the section header).
* **Add by name (no camera):** "Add card" button on a deck, or "New deck" on the deck list. Type a name
  (offline-capable search), tap a result to add it to main or side; the sheet stays open for the next card, with Undo.
* **Organize decks:** search deck names and the cards inside decks, sort by recent / name / value / size,
  free-form tags with filter chips.
* **Themes:** Settings → Appearance. *Default* (wallpaper colors on Android 12+) or one of five mana themes —
  White, Blue, Black, Red, Green — each with light and dark variants, plus System / Light / Dark.
  Mana schemes are generated from seed colors with Material 3 tone mapping (`ui/theme/ManaPalette.kt`);
  unit tests check text contrast for every theme and mode.
* **App icon:** pixel-art "mana wheel lens" (48×48 grid, flat colors), original artwork generated by
  `python3 tools/gen_icon.py app/src/main/res preview.svg`.

## Export formats

* **CSV** – `quantity,name,set_code,set_name,collector_number,rarity,board,scryfall_id,type_line,mana_cost,price_usd`
* **TXT** – `4 Lightning Bolt (M10) 146`, followed by a `Sideboard` section
* **JSON** – deck metadata plus full card list incl. Scryfall IDs, colors, prices, image URLs

Export via the share sheet (email, Drive, Sheets…) or *Save to file*.

## Project layout

```
app/src/main/java/com/mtgreader/
  scan/        OCR analyzer, name index, title/set extraction, commit state machine
  data/        repositories, Room DB (data/db), Scryfall client + bulk import worker (data/scryfall)
  export/      CSV / TXT / JSON exporters
  ui/          Compose screens: decks, scanner, deck detail (+ stats, card viewer), settings
tools/         gen_icon.py – launcher icon generator
```

Tips for best results: good even lighting (or the torch button), hold the deck so the title bar sits inside
the guide frame, and avoid strong glare on foil titles. English cards only.

Card data and images are provided by [Scryfall](https://scryfall.com); this app is not affiliated with
Scryfall or Wizards of the Coast.
