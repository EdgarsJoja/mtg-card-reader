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

Use **Fast** for quick flipping; switch to **Careful** if cards get double-counted. Identical copies in a row
each count once as long as the title leaves the camera view briefly between them.

### Online vs offline

* **Online (default):** the ~35k card-name list is fetched once from Scryfall (`/catalog/card-names`, ~0.7 MB,
  refreshed weekly) so recognition itself is local; only the printing lookup for each *new* card uses the network.
* **Offline:** Settings → *Offline card data* → **Download**. Streams Scryfall's `default_cards` bulk file
  (~500 MB, never stored whole) and imports English paper printings into the local database. After that,
  scanning works with no connection. **Update** re-downloads; **Delete** removes it. Existing decks are unaffected.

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
  ui/          Compose screens: decks, scanner, deck detail, settings
```

Tips for best results: good even lighting (or the torch button), hold the deck so the title bar sits inside
the guide frame, and avoid strong glare on foil titles. English cards only.

Card data and images are provided by [Scryfall](https://scryfall.com); this app is not affiliated with
Scryfall or Wizards of the Coast.
