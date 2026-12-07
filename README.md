# materialBoard

A Material 3 Expressive keyboard for Android, written in pure Kotlin with no external libraries and no network permission.

*(Formerly NekoKeys. The package id `com.nekokeys.keyboard` is unchanged, so installing materialBoard over NekoKeys
updates it in place and keeps your learning data, clipboard history and settings.)*

| | |
|---|---|
| Language | Kotlin only |
| Dependencies | None (Android framework only) |
| Network permission | None |
| Min / target SDK | 29 (Android 10) / 34 (Android 14) |
| Languages | English, Indonesian, English • Indonesian, 日本語 (romaji → kana–kanji) |

---

## Features

### Typing
- **Layouts:** QWERTY with an optional number row, two symbol pages, numpad, emoji panel, one-handed mode
- **Glide typing** with position-aware correction
- **Autocorrect and suggestions** for English and Indonesian, plus a hybrid English • Indonesian mode that detects the language as you type
- **Smart prediction:** a small on-device language model (one GRU layer, int8, ~2.6 MB) re-ranks suggestions and corrections
  using the words before the cursor. Can be switched off (*Prediksi pintar*); without it the keyboard works as before
- **Cursor and delete gestures:** swipe on space to move the cursor, swipe from delete to remove several words
- **Clipboard:** multi-item history with pinning and automatic cleanup, optional latest screenshot, and a clipboard pill
  in the suggestion bar for what you just copied (tap to paste, ✕ to dismiss; hidden after 2 minutes, when you start typing,
  and in password fields)

### Japanese (日本語 QWERTY)
- **Romaji → kana as you type:** `nihongo` → にほんご, `kyou` → きょう, `kitte` → きって, `konnichiha` → こんにちは
  (`nn`, `n'`, `xn` = ん; `x`/`l` + vowel = small kana; `-` → ー; `z/` `z.` `zh`… → ・ … ←)
- **Automatic conversion** to kanji, hiragana or katakana in a candidate bar that updates on every key: whole-sentence
  conversion, completions (ありが → ありがとう), first phrase only, single words, ひらがな / カタカナ / ﾊﾝｶｸ, the letters as typed,
  number forms (2025 → 二千二十五), single kanji and symbols (まる → ○)
- **変換 / 確定:** space converts and steps through candidates with the current one highlighted in the text; enter commits;
  backspace goes back to the kana; picking a first-phrase candidate commits that part and keeps converting the rest
- **Expanded candidate list:** the arrow at the right of the bar opens all candidates in a scrollable grid with fling and overscroll
- **Layout:** `ー` at the end of the middle row, `、` / `。` in the bottom row (long-press: ？！…「」〜), あいう on the symbol pages,
  full-width symbol variants (「」『』【】※・￥)
- **Learning:** picked conversions come first next time and win in sentence conversion (e.g. 雨が降る after 降る was picked once);
  words typed one after another become next-word suggestions. Bounded (4,000 + 3,000 entries), local only, off in incognito and password fields
- **Settings:** include 日本語 in the language switch, prediction while typing, full-width space
- **Engine:** Mozc dictionary with 1.07 M entries (659 K readings) and the full 2,672 × 2,672 POS connection matrix,
  Viterbi forward/backward lattice search. Memory-mapped from app storage (≈ 0 MB Java heap), 1–10 ms per keystroke on a PC
- **Quality (`tools/jvm-tests/Test17.kt`):** Mozc's own regression set 36/40 top-1 (40/40 in the top 10);
  56 everyday sentences 45/56 top-1, 52/56 in the top 5

### Emoji and symbols
- 1,914 emojis (Emoji 17.0) in one scrolling list with category jump icons and section titles (English or Indonesian, following the phone language)
- Offline emoji search by name or keyword in English and Indonesian; the keyboard stays on screen while you type the search
- Skin tones, recently used emojis, kaomoji, custom GIF/sticker collections

### Look (Material 3 Expressive)
- **Palettes:** Wallpaper colors (Android 12+), Biru tinta, Ungu Keqing, Teal, Zaitun, Bata, Grafit, and Kustom
  (a full color scheme generated from one color picked on a color wheel or typed as hex). Every palette keeps text contrast at 6.4:1 or more
- **Light / dark / follow the phone**, plus a pure-black AMOLED mode
- **Key shapes:** Bulat, Kotak, Polos; adjustable key height (default 54 dp, same geometry as NekoKeys)
- **Photo background** with dimming, key preview bubble, haptics
- **Font:** Google Sans Flex (OFL, Latin subset, weight + roundness axes); kana and kanji use the phone's fonts
- **Settings app** in the same style: home tiles, connected button groups, expressive switches and sliders, palette swatches,
  and a live keyboard preview on the Tampilan and Gerak pages. Pages open instantly; only taps animate

### Motion
Springs everywhere on the keyboard: keys squash and morph toward a pill, one preview bubble glides between keys,
the suggestion pill slides and stretches, Japanese candidates slide in one after another, the space label rolls and shift pops.
Global level **Penuh / Halus / Mati** plus **speed and bounce for each animation** in Settings › Gerak, with a live preview and reset.

### Learning and privacy
- **Adaptive learning:** your own words and word pairs, with hard limits: 5,000 words, 40,000 pairs, 30 followers per word,
  and a gradual fade-out about every 200K keystrokes (2–4 months)
- **Settings › Privasi › Lihat & kelola data belajar:** see the words and word pairs the keyboard learned, select and delete them (optionally blocking a word from being learned again),
  add words by hand, and unblock words
- **Incognito** (and every password field): nothing is learned

---

## Install and build

### Requirements
- Android Studio (Flamingo or newer)
- Android SDK API 29+
- Kotlin 1.9+

### Steps
1. **Clone and open**
   ```bash
   git clone https://github.com/KalvinAngelitoAng/MaterialBoard.git
   ```
   In Android Studio: File › Open › the `MaterialBoard` folder, then wait for the Gradle sync.
2. **Enable USB debugging on the phone:** Settings › About phone › Software information › tap *Build number* 7 times,
   then Developer options › USB debugging. Connect the phone and allow the computer.
3. **Build and run:** Build Variants › `release` (optimized, debug-signed), then Run › Run 'app' (Shift+F10).
   Updating an existing NekoKeys install works as long as it was signed with the same key. If Android Studio offers to
   uninstall the old app first, cancel: uninstalling deletes your learning data.
4. **Turn the keyboard on:** open materialBoard, tap *Buka* on the *Belum aktif* card and enable materialBoard, then *Pilih*
   (or Settings › System › Languages & input › Default keyboard › materialBoard).

### Tested on
- Samsung Galaxy S24 Ultra (Android 14+)
- Pixel 8 emulator (API 35)

---

## Data files and tools

### English and Indonesian dictionaries
`assets/words_en.txt` (60,000 words) and `assets/words_id.txt` (50,000 words, including colloquial forms such as gue, nggak, banget, yg, dgn).
To rebuild or resize them:

```bash
pip install spylls
python3 tools/build_dictionaries.py --src <path/to/source/folder> --en 80000 --id 60000
```

The source is plain text, one word per line, most common first. 80K+ words: better coverage, about 9–10 MB in memory;
the default 60K + 50K: about 7 MB; 40K + 30K: about 4 MB, but rarer words may be missed.

### Language model
`assets/nekolm.bin` is trained and exported with the scripts in `tools/lm/` (Google Colab notebook included).
Step-by-step guide in Indonesian: `tools/lm/PANDUAN.md`; technical details: `tools/lm/README.md`.

### Japanese dictionary
`assets/ja_dict.bin` and `assets/ja_conn.bin` are generated from the open-source Mozc data:

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/google/mozc
(cd mozc && git sparse-checkout set src/data/dictionary_oss src/data/dictionary_manual src/data/single_kanji src/data/symbol)
python3 tools/build_japanese.py mozc
```

The two files are about 22 MB uncompressed (about 10 MB inside the APK). They are copied once to private app storage the first time
Japanese is used and memory-mapped from there; nothing is downloaded.

### Font and emoji data
`tools/build_font.py` makes `assets/fonts/mb_sans.ttf` from Google Sans Flex. `tools/build_emoji*.py` make the emoji list, names and search words.

### App icon from your own photo
The repo has a placeholder adaptive icon (`res/drawable/ic_launcher_*`). To use a photo:

1. Prepare a square photo, at least 512×512 px, with the subject in the middle.
2. Android Studio › right-click `app` › **New › Image Asset** › Icon type **Launcher Icons (Adaptive and Legacy)**.
3. **Foreground Layer:** Asset type *Image*, choose the photo, and adjust **Resize** until the important part sits inside
   the safe circle (66 of 108 dp; anything outside may be cut off by the launcher's mask).
4. **Background Layer:** a color (for example `#D5E3FF`).
5. **Options:** keep the name `ic_launcher`; Studio replaces the placeholder and generates every size.
6. Themed icons (Android 13+) are single-color silhouettes, so a photo can't be one: keep
   `drawable/ic_launcher_monochrome.xml` as the `<monochrome>` layer in `mipmap-anydpi-v26/ic_launcher.xml`
   (Image Asset may remove that line; add it back).

---

## Accuracy, memory and battery

| | English | Indonesian |
|---|---|---|
| Typo correction (mixed typos) | 90% | 93% |
| Glide typing top-1 / top-3 | 82% / 93% | 86% / 96% |

No false corrections on a 1,600-word corpus of valid words.

- English + Indonesian dictionaries: about 7 MB; runtime heap about 3 MB; Japanese data is memory-mapped (≈ 0 MB heap)
- Learning data after a simulated 10 years: 0.1–0.7 MB; learning one entry takes about 1.5 µs
- Expected peak heap with both dictionaries and one month of learning: 10–15 MB

Measure on your phone:
```bash
adb shell dumpsys meminfo com.nekokeys.keyboard

adb shell dumpsys batterystats --reset
# use materialBoard for a day
adb shell dumpsys batterystats com.nekokeys.keyboard
```

---

## Privacy

materialBoard has no network permission, so it cannot connect anywhere: no telemetry, crash reporting, analytics,
cloud sync, remote dictionary updates, ads or tracking.

- Built-in dictionaries and the language model are read-only files inside the APK
- Learning data stays in private app storage, within the limits above, and can be viewed and deleted in Settings › Privasi
- Backup is turned off on purpose: learning data does not move to a new phone and is removed on uninstall
- Learning data is written atomically (temp file + fsync + rename), so a crash or power loss never leaves a half-written file

---

## Development

### Tests
The engine code (dictionaries, autocorrect, glide, language model, Japanese conversion, springs, learned-data management)
is tested on a normal JVM with `kotlinc` and `android.jar`, without a phone. See `tools/jvm-tests/README.md`.

### Source files (`app/src/main/java/com/nekokeys/keyboard/`)
| File | Role |
|---|---|
| `NekoIME.kt` | The input method service: input handling, suggestion bar, toolbar, Japanese composing |
| `KeyboardView.kt` | Draws the keys and handles touch, glide and the spring animations |
| `Layouts.kt` | Keyboard layouts, including Japanese QWERTY |
| `Predictor.kt` | Autocorrect, suggestions and the learning data |
| `NekoLM.kt`, `WordContext.kt` | On-device language model and the words it sees |
| `JaRomaji.kt` | Romaji → kana rules and the composing buffer |
| `JaDict.kt` | Memory-mapped Japanese dictionary and POS connection matrix |
| `JaConverter.kt` | Kana → kanji lattice / Viterbi conversion, candidates, learning |
| `JaEngine.kt` | One-time install and background loading of the Japanese data |
| `JaCandView.kt` | Japanese candidate bar and expanded grid |
| `SuggStrip.kt` | Animated suggestion bar |
| `Themes.kt` | Material 3 color schemes: palettes, wallpaper colors, schemes generated from one color |
| `Motion.kt` | Spring engine and the user-tunable motion settings |
| `MbUi.kt` | Expressive widgets: switch, connected button group, slider, swatches, shapes |
| `MbFont.kt` | Bundled Google Sans Flex |
| `SettingsActivity.kt` | The settings app |
| `LearnedDataActivity.kt` | View and manage learned words |
| `ColorWheelView.kt` | Color picker for the Kustom palette |
| `EmojiPanel.kt`, `EmojiGridView.kt`, `EmojiData.kt` | Emoji panel, grid and search |
| `ClipStore.kt`, `ClipPanel.kt`, `ClipProvider.kt` | Clipboard history and panel |
| `WallpaperStore.kt` | Photo background |
| `PickerActivity.kt` | Adds images to the GIF/sticker collection |
| `Prefs.kt` | Settings storage (SharedPreferences) |
| `Icons.kt`, `IconView.kt` | Icons drawn in code |

---

## Known limitations and plans

**Limitations**
- Swipe gestures are fixed (not customizable)
- No add-on dictionaries or multi-user profiles
- Learning data does not sync between devices (by design)

**Plans**
- [ ] Customizable gestures
- [ ] Dictionary selection
- [ ] More languages (Korean, …)
- [ ] Optional end-to-end encrypted backup
- [ ] Sticker pack manager

---

## Contributing and contact

This is a personal project, but bug reports are welcome. Please open an issue with your phone model and Android version,
the steps to reproduce, and screenshots if possible.

- Issues: https://github.com/KalvinAngelitoAng/MaterialBoard/issues
- Contact: kalvinangelitoang88@gmail.com

Licenses of the dictionaries, the Mozc data and the font: `NOTICE.md`.

---

## Changelog

### v0.1.0 beta (current)
- Renamed to materialBoard; Material 3 Expressive redesign of the keyboard and the settings app
- Palettes including Ungu Keqing and wallpaper colors, dark/AMOLED modes, key shapes, Google Sans Flex
- Spring motion with speed and bounce per animation
- Japanese QWERTY input with kana–kanji conversion (Mozc dictionary), learning and next-word suggestions
- On-device language model for smarter suggestions
- Viewer for learned data (view, delete, block words)
- English 60K and Indonesian 50K dictionaries, hybrid EN • ID mode, glide typing, Emoji 17.0, clipboard pill

**Status:** beta · **Last updated:** December 2026
