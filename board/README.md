# materialBoard - Custom Android Input Method Editor

*(formerly NekoKeys; the package id `com.nekokeys.keyboard` is kept so existing learning data and clipboard history survive the update)*

A lightweight, privacy-focused keyboard application for Android built entirely in Kotlin without external dependencies or network permissions.

## Part of materialForU

materialBoard lives in the [materialForU](../README.md) repo as the `:board` module, next to `:vault`
(materialVault, an offline password manager, `com.materialvault`), `:archive` (materialArchive) and `:design:view`
(the shared Material 3 Expressive kit: colors, springs, widgets, font, icons, inline-chip format). materialVault fills
logins through the Android Autofill Framework; on Android 11+ matching logins appear as chips in materialBoard's
suggestion bar, and the keyboard never receives the username or password. See [vault/README.md](../vault/README.md)
and [vault/SECURITY.md](../vault/SECURITY.md).

---

## Features

### Core Input Methods
- **Multi-layout Support:** QWERTY layout with dual-mode symbol pages, dedicated numpad, and pill-shaped keys matching modern IME standards
- **Gesture Input:** Full glide typing support with position-aware autocorrection
- **Predictive Text:** Context-aware word prediction for English and Indonesian
- **Language Modes:** 
  - English (single)
  - Indonesian (single)
  - English • Indonesian (hybrid mode with automatic language detection)
  - **日本語 (Japanese)** — Gboard-style QWERTY romaji input with kana–kanji conversion (see below)

### Japanese Input (日本語 QWERTY)
- **Romaji → kana as you type:** `nihongo` → にほんご, `kyou` → きょう, `kitte` → きって, `konnichiha` → こんにちは
  (`nn`, `n'`, `xn` = ん; `x`/`l` + vowel = small kana; `-` → ー; `z/` `z.` `zh`… → ・ … ←)
- **Automatic conversion to kanji, hiragana or katakana:** a horizontal candidate bar updates on every key
  (whole-sentence conversion, completions such as ありが → ありがとう, first phrase only, single words,
  ひらがな / カタカナ / ﾊﾝｶｸ, the letters as typed, number forms like 2025 → 二千二十五, single kanji, symbols like まる → ○)
- **変換 / 確定:** space converts and steps through candidates with the choice highlighted in the text; enter commits;
  backspace returns from the conversion to the kana; picking a first-phrase candidate commits that part and keeps converting the rest
- **Expanded candidate list:** the arrow at the right of the bar opens every candidate in a grid over the keys
- **Layout:** `ー` at the end of the middle row, `、` / `。` in the bottom row (long-press: ？！…「」〜), あいう on the symbol pages,
  full-width symbol variants (「」『』【】※・￥)
- **Learning:** picked conversions come first next time and win in sentence conversion (e.g. 雨が降る after 降る was picked once);
  words typed after each other become next-word suggestions. Bounded (4,000 + 3,000 entries), local only, off in incognito / password fields
- **Engine:** 1.07 M-entry Mozc dictionary (659 K readings) + the full 2,672 × 2,672 Mozc POS connection matrix, Viterbi forward/backward
  lattice search; memory-mapped from app storage (≈ 0 MB Java heap), 1–10 ms per keystroke on a PC
- **Quality (tools/jvm-tests/Test17.kt):** Mozc's own regression set 36/40 top-1 (40/40 in the top 10); 56 everyday sentences 45/56 top-1, 52/56 in the top 5

### Dictionary & Correction Engine
- **English Dictionary:** 60,000 entries (frequency-sorted from subtitle corpus)
- **Indonesian Dictionary:** 50,000 entries (including colloquial variants: gue, nggak, banget, yg, dgn, etc.)
- **Autocorrect Performance:**
  - English: 90% typo correction rate (mixed typos)
  - Indonesian: 93% typo correction rate
  - Zero false positives on 1,600 valid word corpus
- **Glide Typing Accuracy:**
  - English: 82% top-1, 93% top-3 accuracy
  - Indonesian: 86% top-1, 96% top-3 accuracy

### Personalization Engine
- **Adaptive Learning:** Long-term learning from user input with hard memory limits:
  - Maximum 5,000 custom words
  - Maximum 40,000 word pairs
  - Maximum 30 follower words per term
  - Automatic fade-out mechanism every ~200K keystrokes (2-4 months)
- **Material 3 Expressive look (keyboard and app):**
  - Palettes: Wallpaper colors (Android 12+), Biru tinta, Ungu Keqing, Teal, Zaitun, Bata, Grafit, and Kustom (a full scheme generated from one color)
  - Light / dark / follow the phone, plus pure-black AMOLED mode
  - Key shapes: Bulat, Kotak, Polos; key height; number row; key preview; haptics; photo background with dimming
  - Font: Google Sans Flex (OFL, subset to Latin, weight + roundness axes); kana/kanji use the phone's fonts
- **Motion (springs everywhere):** keys squash and morph toward a pill, one preview bubble glides between keys,
  the suggestion pill slides and stretches, Japanese candidates slide in one after another, the space label rolls,
  shift pops, palette changes spread in a circle. Global level (Penuh / Tenang / Mati) plus **speed and bounce per
  animation** in Settings › Gerak, with a live preview
  - Color wheel interface with hex code input
- **Wallpaper Support:** Custom image backgrounds from device storage

### Emoji & Symbol Panel
- **Complete Emoji Support:** 1,914 emojis (Emoji 17.0 compatible)
- **Single Scroll View:** All emojis in optimized scrollable layout
- **Category Navigation:** Icon-based quick-jump to emoji categories
- **Section Titles:** Every category has its own title ("Recent emoji", "Smileys and emotions", ...), in English or Indonesian following the phone language
- **Emoji Search:** Search by name or keyword in English and Indonesian (offline, 212 KB of data bundled in the APK); the keyboard stays on screen while you type
- **Advanced Features:**
  - Skin tone modifiers
  - Recency tracking for frequently-used emojis
  - Kaomoji support
  - Custom GIF/sticker collections

### Additional Input Methods
- **Clipboard Manager:** Multi-item clipboard with:
  - Pin/unpin functionality
  - Automatic cleanup
  - Optional latest screenshot access
  - **Clipboard pill:** text, image or screenshot you just copied appears in the suggestion bar (like Gboard); tap to paste, ✕ to dismiss. It disappears after 2 minutes or when you start typing, and never appears in password fields
- **One-Handed Mode:** Optimized layout for single-hand operation
- **Cursor Navigation:** Spacebar swiping for cursor movement
- **Batch Delete:** Multi-word deletion via delete key swipe

---

## Memory & Battery Profile

**Memory Footprint:**
- Full dictionary (both languages): ~7 MB
- Adaptive learning data (10-year simulation): 0.1–0.7 MB
- Runtime heap: ~3 MB

**Performance Metrics:**
- Word learning time: ~1.5 microseconds per entry
- Predictable scaling for 10-year data projection
- No network overhead (zero network permissions)

**Battery Impact:**
Measure on your device:
```bash
adb shell dumpsys batterystats --reset
# Use materialBoard for one full day cycle
adb shell dumpsys batterystats com.nekokeys.keyboard
```

Memory snapshot:
```bash
adb shell dumpsys meminfo com.nekokeys.keyboard
```

---

## Installation & Setup

### Prerequisites
- Android Studio with Android Gradle Plugin 9.2 support
- Android SDK Platform 37 (the app still runs on API 29+)
- JDK 17+ (Gradle provisions its own daemon JDK, see `gradle/gradle-daemon-jvm.properties`)

### Build Instructions

1. **Clone & Open Project**
   ```bash
   git clone https://github.com/KalvinAngelitoAng/MaterialForU.git
   cd MaterialForU
   ```

2. **Sync Gradle**
   - Open in Android Studio
   - File > Open > select the MaterialForU folder
   - Wait for Gradle sync to complete

3. **Enable Developer Mode (Device)**
   - Settings > About phone > Software information
   - Tap "Build number" 7 times
   - Navigate to Settings > Developer options > enable USB debugging
   - Connect device via USB and authorize connection

4. **Build & Deploy**
   - Android Studio: Build Variants > select `release` (optimized + debug-signed)
   - Run > Run 'board' (or press Shift+F10), or from a terminal: `./gradlew :board:assembleRelease`

5. **Activate Keyboard**
   - Open materialBoard on the device
   - Tap "Buka" in the "Belum aktif" card (enable materialBoard), then "Pilih"
   - Go to Settings > System > Languages & input > Default keyboard
   - Select materialBoard

### Supported Devices
- **Tested:** Samsung Galaxy S24 Ultra (Android 14+)
- **Minimum:** Android 10 (API 29)
- **Recommended:** Android 12+ (API 31+)

---

## Dictionary Management

### Custom Dictionary Building

Rebuild or resize dictionaries using the provided utility:

```bash
python3 tools/build_dictionaries.py \
  --src <path/to/source/folder> \
  --en 80000 \
  --id 60000
```

**Requirements:**
```bash
pip install spylls
```

**Source Format:**
- Plain text file, one word per line
- Ordered by frequency (most common first)
- Example:
  ```
  the
  and
  to
  of
  a
  ```

**Dictionary Size Tuning:**
- Larger dictionaries (80K+ words): better coverage, higher memory cost (~9-10 MB)
- Default dictionaries (60K+50K): balanced coverage and memory (~7 MB)
- Smaller dictionaries (40K+30K): lower memory (~4 MB), potential misses on less common words

### Japanese Dictionary

`board/src/main/assets/ja_dict.bin` and `ja_conn.bin` are generated from the open-source Mozc data:

```bash
git clone --depth 1 --filter=blob:none --sparse https://github.com/google/mozc
(cd mozc && git sparse-checkout set src/data/dictionary_oss src/data/dictionary_manual src/data/single_kanji src/data/symbol)
python3 tools/build_japanese.py mozc
```

The two files are about 22 MB uncompressed (about 10 MB inside the APK). They are copied once to private app
storage the first time Japanese is used and memory-mapped from there; nothing is downloaded at runtime.

### App Icon

materialBoard's icon belongs to the materialForU icon family (same cookie shape and layout as materialVault and
materialArchive, in materialBoard's Biru tinta palette, with the keyboard glyph of the shared icon set). The three
`res/drawable/ic_launcher_*` files are generated by `tools/design/app_icons.mjs`; see [design/README.md](../design/README.md).

To use a photo instead (it then no longer matches the family):

1. Prepare a square photo, at least 512×512 px, subject in the middle.
2. Android Studio › right-click `app` › **New › Image Asset** › Icon type **Launcher Icons (Adaptive and Legacy)**.
3. **Foreground Layer**: Asset type *Image*, choose the photo, adjust **Resize** until the important part sits inside
   the safe circle (66 of 108 dp; anything outside may be cut off by the launcher's mask).
4. **Background Layer**: a color (for example `#D5E3FF`).
5. **Options**: keep the name `ic_launcher`; Studio overwrites the placeholder and generates every size.
6. Themed icons (Android 13+) are single-color silhouettes, so a photo cannot be one: keep
   `drawable/ic_launcher_monochrome.xml` as the `<monochrome>` layer in `mipmap-anydpi-v26/ic_launcher.xml`
   (Image Asset may remove that line; add it back).

### Source Attribution
See `NOTICE.md` for dictionary sources and licensing information.

---

## Privacy & Data Policy

### What materialBoard Does NOT Do
- No network connections
- No telemetry
- No crash reporting
- No analytics
- No cloud synchronization
- No dictionary updates from remote sources
- No ad SDKs or tracking

### Data Retention
- **Built-in Dictionaries:** Read-only from APK (English 60K, Indonesian 50K)
- **Adaptive Learning:** Stored locally only, bounded by strict limits
- **Backup Behavior:** Intentionally disabled—learning data will not sync to new devices or persist after uninstall

### Data Storage
- Adaptive learning stored via atomic writes (temp file + fsync + rename)
- Single-writer pattern ensures crash safety
- Data structure survives OS shutdown without corruption

**View current data size:** Settings > Privacy (in-app)

---

## Development & Testing

### Build Variants
- **Debug:** Full logging, unoptimized, debug-signed
- **Release:** Optimized, signed with the shared release key (`mb.keystore`, see the root README) when it is configured,
  otherwise debug-signed (suitable for beta testing)

### Custom Testing

#### Memory Usage
```bash
adb shell dumpsys meminfo com.nekokeys.keyboard
```

Expected output for full dictionary + 1 month learning data: 10-15 MB peak heap

#### Battery Impact
```bash
# Reset stats
adb shell dumpsys batterystats --reset

# Use keyboard for target duration
# Then dump report
adb shell dumpsys batterystats com.nekokeys.keyboard
```

#### Logcat Monitoring
materialBoard writes no log lines of its own (nothing about what you type). For crashes and system messages
about the keyboard service:
```bash
adb logcat --pid=$(adb shell pidof com.nekokeys.keyboard)
```

#### Performance Profiling
- Android Studio: Profiler > CPU, Memory, Energy tabs
- Typical idle drain: <1% per hour
- Active typing drain: varies by device (test with provided battery script)

---

## Architecture Overview

### Core Components
- **NekoIME.kt:** Main IME service and input handling
- **KeyboardView.kt:** Keyboard layout rendering and touch event processing
- **EmojiPanel.kt / EmojiGridView.kt:** Emoji selection and display
- **Predictor.kt:** Autocorrect and word prediction engine
- **Themes.kt:** Theme management and color customization
- **Prefs.kt:** User preference persistence
- **ClipStore.kt / ClipPanel.kt:** Clipboard management
- **WallpaperStore.kt:** Wallpaper storage and rendering
- **Layouts.kt:** Keyboard layout definitions (incl. Japanese QWERTY)
- **Themes.kt:** Material 3 color schemes (palettes, wallpaper colors, generated custom schemes)
- **Motion.kt:** Spring engine and the user-tunable motion settings
- **MbUi.kt / SettingsActivity.kt:** Expressive widgets (switch, connected button group, slider, swatches, shapes) and the settings app
- **SuggStrip.kt:** Animated suggestion bar
- **MbFont.kt:** Bundled Google Sans Flex
- **JaRomaji.kt:** Romaji → kana rules and the composing buffer
- **JaDict.kt:** Memory-mapped Japanese dictionary + POS connection matrix reader
- **JaConverter.kt:** Kana → kanji lattice / Viterbi conversion, candidate list, learning history
- **JaEngine.kt:** One-time asset install and background loading
- **JaCandView.kt:** Scrollable candidate bar and expanded candidate grid
- **Icons.kt / IconView.kt:** Icon rendering

### Data Structures
- Dictionary: Memory-mapped binary format for fast lookup
- Adaptive Learning: SQLite-backed key-value store with bounded size
- Theme Cache: JSON serialization for quick restoration

---

## Known Limitations & Future Work

### Current Limitations
- No gesture customization (hardcoded swipe actions)
- No plugin system for additional dictionaries
- No multi-user profile support
- Learning data does not sync across devices and is never moved by a phone-to-phone transfer (by design)

### Planned Improvements
- [ ] Customizable gesture mappings
- [ ] Dictionary selection UI
- [ ] More languages (Korean, …); Japanese is done (see *Japanese Input* above)
- [ ] Backup of learning data as an encrypted file you export and import yourself (like materialVault's `.mvlt`),
      never a cloud service: materialBoard has no INTERNET permission
- [ ] Sticker pack manager

---

## Contributing

This is a personal project, but feedback and bug reports are welcome. Please open an issue with:
- Device model and Android version
- Reproduction steps
- Screenshots/logs if applicable

---

## License

Apache License 2.0, see [`LICENSE`](../LICENSE). Third-party data and fonts: [`NOTICE.md`](../NOTICE.md).

---

## Support & Feedback

- **Issues:** https://github.com/KalvinAngelitoAng/MaterialForU/issues
- **Contact:** kalvinangelitoang88@gmail.com

---

## Changelog

### v1.0.0-beta (Current, `versionName` 1.0.0-beta, tag `board-v1.0.0-beta`)
- Initial beta release
- Full dictionary support (EN 60K, ID 50K)
- 7 themes + custom color engine
- Renamed to materialBoard; Material 3 Expressive redesign of keyboard and app; tunable spring motion
- Emoji 17.0 support (1,914 emojis)
- Adaptive learning with bounded memory
- Glide typing with position-aware autocorrection
- Hybrid EN•ID language mode
- Japanese QWERTY input with kana–kanji conversion (Mozc dictionary), learning and next-word suggestions

---

**Status:** 🔄 Beta Testing  
**Last Updated:** December 2026

Built with ❤️ in pure Kotlin
