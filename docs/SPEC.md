# MandarinWidget — Product & Technical Specification

## 1. Product Goal & Scope

**MandarinWidget** is a focused Android application (`minSdk = 31`, `targetSdk = 37`) designed for passive, constant exposure to Mandarin Chinese vocabulary through native **Home Screen** and **Lock Screen** widgets (`widgetCategory="home_screen|keyguard"`).

### Core Differentiators
- Independent per-widget configuration plus reusable built-in and user-saved templates.
- Progressive self-testing (**Hidden Mode**) directly on the widget (`Hanzi -> +Pinyin -> +Meaning`).
- Lightweight global Spaced Repetition (**SRS cooldowns**) with 1-tap *Reroll* (`↻`) vs. *I know this* (`✓`).
- Authentic Chinese typography (Sans, KaiTi, SongTi, Brush Calligraphy) and optional per-character/per-syllable tone coloring rendered identically in both the real widget and the in-app resizable preview.
- Flexible custom list ingestion (standard JSON/CSV/TSV, Pleco & Anki exports, plain-text Hanzi with local dictionary auto-enrichment).
- Optional 1-tap `🔊` Mandarin TTS directly from the widget, plus seamless Pleco and web dictionary integration.

### Explicit Non-Goals (v1)
- No persistent lock-screen notification fallback (native `keyguard` AppWidgets only).
- No user accounts, cloud sync, or backend servers (100% local-first).
- No full flashcard/quiz course modes outside passive widget exposure and quick inspection.
- No custom gallery photo backgrounds on widgets.
- No external `.ttf/.otf` font file import by users (curated bundled open-source CJK fonts only).

---

## 2. Architecture & Technical Decisions

| Concern | Decision | Rationale |
|---|---|---|
| Platform & Min SDK | Android 12+ (`minSdk = 31`, `compileSdk = 37`, `targetSdk = 37`) | Native Material You dynamic colors, `RemoteViews(Map<SizeF, RemoteViews>)`, `Typeface.CustomFallbackBuilder` (API 29+), `requestPinAppWidget`, `home_screen\|keyguard`. |
| App UI | Jetpack Compose + Material 3 | Clean declarative UI for Studio, Vocabulary, Settings, Onboarding, and Modal Word Detail. |
| Widget Engine | Pure `RemoteViews` (API 31+ responsive size map) + shared Bitmap renderers | Exact control over gradients, opacity (`0–100%`), borders, corner radius, custom CJK fonts, and flicker-free resizing. Avoids Glance compatibility issues with AGP 9.5 / Gradle 9.6 / Kotlin 2.2. |
| Persistence | Android `SQLiteOpenHelper` + typed Kotlin DAO/Repository + `kotlinx-serialization-json` | Zero KSP / annotation-processor friction on AGP 9.5 + Kotlin 2.2.10 + JDK 25; fast builds and full SQL indexing/deduplication. |
| Scheduling | `androidx.work:work-runtime-ktx` (`WorkManager`) | Battery-friendly periodic auto-rotation (`>= 15 min` granularity) with boot/package-update restoration. |
| UI Localization | English (`res/values/strings.xml`) + Spanish (`res/values-es/strings.xml`) | Follows system locale automatically. |

---

## 3. Vocabulary Data & Level Management

### 3.1 Built-in Datasets (HSK 2.0 & HSK 3.0)
- **Source**: `drkameleon/complete-hsk-vocabulary` (MIT License, CC-CEDICT-derived).
- **Asset**: Pre-processed, gzipped JSON at `app/src/main/assets/hsk_complete.json.gz`, seeded atomically into SQLite on first launch.
- **Included Lists**:
  - `hsk2`: **HSK 2.0** — levels `HSK 1` through `HSK 6`.
  - `hsk3`: **HSK 3.0** — levels `HSK 1` through `HSK 6`, and `HSK 7-9`.
- **Entry Fields**: `simplified`, `traditional`, `pinyin` (tone marks), `pinyinNumeric`, `meanings` (English list), `primaryMeaning`, `radical`, `classifiers` (measure words), `pos` (parts of speech), `frequency`, `level`.
- **Script Display**: Configurable per widget (`SIMPLIFIED`, `TRADITIONAL`, or `SIMPLIFIED_WITH_TRADITIONAL`).
- **Base Definition Language**: English (consistent with CC-CEDICT and Pleco). Custom lists may use any language.

### 3.2 Levels, Flat Lists & Mixed Lists
Every word stores `level: String` (`""` when unleveled).

Widget source selection stores `selectedSources: Map<String, SelectedListScope>`, where:
```kotlin
@Serializable
data class SelectedListScope(
    val includeAll: Boolean = true,
    val levels: Set<String> = emptySet()
)
```

Behavior by list structure:
1. **Leveled list** (e.g., HSK 2.0, HSK 3.0, or custom lists with `level` / Pleco `// Category`):
   - Supports full list selection (`includeAll = true`, automatically picking up future categories added to that list) or specific levels (`includeAll = false`, `levels = setOf(...)`).
   - UI renders an expandable card with a **tri-state checkbox** (Off / Indeterminate / All) and 1-tap `FilterChip` items per level showing word counts (e.g., `HSK 2 · 772`).
2. **Flat list (no levels)** (all words in the list have `level == ""`):
   - Always stored with `includeAll = true` when enabled.
   - UI renders a single clean toggle/checkbox row with total word count—no expand chevron and no artificial "General" sub-level chip.
3. **Mixed custom list** (contains both leveled words and `""` unleveled words):
   - Unleveled entries are surfaced under a single `"Unleveled"` / `"Sin nivel"` chip (represented internally by `""` in `levels`) so no entries are ever unreachable.
4. **Cross-list Pool Deduplication**:
   - Pool queries deduplicate by `simplified` hanzi so overlapping selections (e.g., HSK 2.0 Level 1 + HSK 3.0 Level 1) do not double-weight shared words.
5. **Live Pool Summary**:
   - The Studio displays live pool metrics for the current selection (e.g., `1,140 words in pool · 980 available today`).

### 3.3 Custom Lists, Standard Format & Smart Importer
- **Canonical Standard Format (Import & Export)**:
  - **JSON (`mandarinwidget.v1`)**:
    ```json
    {
      "format": "mandarinwidget.v1",
      "name": "Travel Essentials",
      "description": "Useful phrases",
      "words": [
        {
          "hanzi": "机场",
          "traditional": "機場",
          "pinyin": "jīchǎng",
          "meaning": "airport",
          "level": "Transport"
        }
      ]
    }
    ```
  - **CSV / TSV**: header `hanzi,pinyin,meaning,level,traditional` (optional `level` and `traditional`).
- **Smart Flexible Importer** (supports file upload via SAF `OpenDocument` and direct paste text):
  1. **Canonical JSON** (`mandarinwidget.v1`) and generic JSON arrays with common key aliases (`simplified`/`hanzi`/`word`/`zh`, `pinyin`/`reading`, `meaning`/`definition`/`en`/`es`, `level`/`category`/`tag`).
  2. **Pleco Flashcard Export**: `// Category` headers + `simplified[traditional]\tpinyin\tdefinition` lines.
  3. **Anki / Delimited Text**: TSV, CSV, semicolon (`;`), or pipe (`|`), auto-detecting delimiter and optional header row.
  4. **Plain Text / Hanzi-Only**: one word per line, `hanzi - meaning`, or `hanzi (pinyin) meaning`.
- **Pinyin Normalization**: Numeric pinyin (`ni3 hao3`, `lv4`, `nv3`, `nu:3`) is automatically converted to tone-marked pinyin (`nǐ hǎo`, `lǜ`, `nǚ`) using standard placement rules.
- **Local Dictionary Auto-Enrichment**: Entries missing `pinyin`, `meaning`, or `traditional` are looked up by `simplified`/`traditional` against the bundled HSK database and auto-populated. The import preview dialog highlights detected format, detected levels, valid rows, and auto-enriched count before saving.
- **Manual Authoring & Export**: Users can create/rename/delete custom lists, add/edit/delete individual words (with an optional `level` field offering autocomplete from existing levels in that list), and export any custom list to JSON or CSV via SAF `CreateDocument`.

---

## 4. Rotation, SRS Cooldown & Widget Interactions

### 4.1 Rotation & Controls
- **Rotation Modes (per widget)**: `MANUAL`, `AUTO`, or `HYBRID` (both).
- **Auto Intervals**: `15m`, `30m`, `1h`, `3h`, `6h`, `12h`, `24h`. Executed via a single periodic `WorkManager` job checking `now - lastRotatedAt >= autoIntervalMinutes` per active widget.
- **Manual Control Styles (per widget)**:
  - `REROLL_AND_KNOWN`: `↻` (*Next / Reroll*) + `✓` (*I know this / Cooldown*).
  - `REROLL_ONLY`: `↻` only.
  - `NONE`: pure automatic rotation (minimal layout).
- **Optional Widget TTS Button**: Per-widget toggle (`showTtsButton: Boolean`) showing a compact `🔊` button on the widget. Defaults to `false` on ultra-compact / lock-screen presets to prevent accidental pocket playback, and easily enabled for home-screen widgets.

### 4.2 Lightweight SRS (Cooldown Engine)
- Tracked **globally per word** (`word_progress` keyed by `simplified`), with a per-widget toggle `respectCooldown: Boolean` (default `true`; when `false`, the widget draws purely from the full selected pool).
- Pressing `✓` increments `knownStreak` and sets `cooldownUntil = now + stageDuration`; exceeding the final stage sets `isMastered = true`.
- Pressing `↻` rotates to a different word (avoiding the widget's recent window of up to 25 words) without advancing SRS progress.
- **Configurable SRS Presets (Global Settings)**:
  - `STANDARD` (default): `1d -> 3d -> 7d -> 21d -> 60d -> Mastered`
  - `RELAXED`: `2d -> 5d -> 14d -> 30d -> Mastered`
  - `INTENSIVE`: `12h -> 1d -> 3d -> 7d -> 14d -> 30d -> Mastered`
- **Pool Exhaustion Fallback**: If every word in a widget's selected pool is currently on cooldown or mastered, the engine falls back gracefully to the least-recently-shown word in the pool instead of breaking or displaying empty state.

### 4.3 Hidden Mode & Card Tap Resolution
Each widget instance maintains `revealStage: Int` (`0 = Hanzi only`, `1 = Hanzi + Pinyin`, `2 = Full`), which automatically resets to `0` on every word rotation (manual or automatic).

| `displayMode` | Initial State | Tap on Card / Hanzi |
|---|---|---|
| `FULL_CARD` | Stage 2 (Hanzi + Pinyin + Meaning) | Immediately triggers configured **Hanzi Tap Action** |
| `HIDDEN_PROGRESSIVE` | Stage 0 (Hanzi only + subtle reveal hint) | `0 -> 1` (+Pinyin) -> `1 -> 2` (+Meaning) -> Stage 2 tap triggers **Hanzi Tap Action** |
| `HIDDEN_ALL_AT_ONCE` | Stage 0 (Hanzi only + subtle reveal hint) | `0 -> 2` (+Pinyin & Meaning) -> Stage 2 tap triggers **Hanzi Tap Action** |

### 4.4 Word Detail, Pleco & External Dictionaries
- **Global Setting — `hanziTapAction`**:
  - `IN_APP_DETAIL` (default): Opens `WordDetailActivity` (translucent theme, `excludeFromRecents="true"`) rendering a Material 3 Modal Bottom Sheet with: hero Hanzi (configured font + tone colors), traditional form, pinyin, all meanings, HSK badges, radical, classifiers/measure words, `🔊` TTS playback, copy Hanzi, favorite toggle, SRS status & mark-known/reset actions, and direct buttons to **Open in Pleco** / **Open in Web Dictionary**.
  - `DIRECT_PLECO`: Fires `plecoapi://x-callback-url/df?hw=<url_encoded_hanzi>` if Pleco is installed; otherwise falls back automatically to `preferredWebDictionary`.
  - `DIRECT_WEB`: Opens `preferredWebDictionary` directly in browser.
- **Supported Web Dictionaries**:
  - MDBG (`https://www.mdbg.net/chinese/dictionary?page=worddict&wdrst=0&wdqb={hanzi}`)
  - Wiktionary (`https://en.wiktionary.org/wiki/{hanzi}#Chinese`)
  - Dong Chinese (`https://www.dong-chinese.com/dictionary/search/{hanzi}`)
  - YellowBridge (`https://www.yellowbridge.com/chinese/dictionary.php?word={hanzi}`)
  - Custom URL template containing `{hanzi}` placeholder.
- **TTS Execution (`WidgetTtsSpeaker`)**: Triggered from widget `🔊` via `BroadcastReceiver.goAsync()` (up to 10 s window, zero foreground service/notification), using `Locale.SIMPLIFIED_CHINESE` (`zh-CN`) at the user's configured speech rate (`0.6x–1.2x`, default `0.85x`). Gracefully notifies the user if Chinese voice data is missing.

---

## 5. Visual Customization, Adaptive Layouts & Widget Studio

### 5.1 Typography & Tone Coloring
- **Bundled Fonts (`app/src/main/assets/fonts/`, SIL OFL 1.1)**:
  - `SYSTEM_SANS`: System `Typeface.SANS_SERIF` (Noto Sans CJK SC — 0 extra bytes).
  - `KAITI_WENKAI`: *LXGW WenKai Lite* (clean textbook KaiTi).
  - `SONGTI_SERIF`: *Noto Serif SC* / *ZCOOL XiaoWei* (editorial SongTi/Serif).
  - `BRUSH_CALLIGRAPHY`: *Ma Shan Zheng* (expressive brush script).
- All custom fonts are constructed via `Typeface.CustomFallbackBuilder` with automatic system CJK fallback so rare characters in custom lists never render as missing glyphs (`□`).
- **Bitmap Rendering for Hanzi**: `HanziBitmapRenderer` draws Hanzi onto a density-scaled `Bitmap` with auto-fit scaling for multi-character words (e.g., 4-character chengyu) and optional per-character tone coloring.
- **Tone Coloring**:
  - Target: `NONE`, `PINYIN_ONLY`, `HANZI_ONLY`, `BOTH`.
  - Palettes (Tones 1 / 2 / 3 / 4 / 5): `PLECO_CLASSIC`, `PASTEL_SOFT`, `HIGH_CONTRAST`, `INK_WARM`.
- **Configurable Font Sizes**: Independent controls for Hanzi, Pinyin, and Meaning sizes, proportionally clamped per widget breakpoint.

### 5.2 Colors & Backgrounds
- **Color Scheme Modes**: `MATERIAL_YOU` (dynamic system tokens respecting light/dark), `PRESET` (curated themes), or `CUSTOM`.
- **Background Styles**:
  - `MATERIAL_YOU_SURFACE`: Dynamic surface + optional opacity.
  - `SOLID`: Custom ARGB color + opacity slider (`0%` fully transparent to `100%` opaque).
  - `GRADIENT`: 2-color linear gradient with angle + opacity.
- **Border & Corners**: Optional stroke (color, width, opacity) and configurable corner radius (or Material You adaptive rounding).
- Rendered via shared `WidgetSurfaceRenderer` used identically by `MandarinWidgetProvider` and the Compose Studio preview.

### 5.3 Adaptive Breakpoints (`RemoteViews(Map<SizeF, RemoteViews>)`)

| Class | Threshold (`widthDp × heightDp`) | Typical Grid | Layout Characteristics |
|---|---|---|---|
| `COMPACT` | `w <= 160dp && h <= 95dp` | `2×1` / Lock Screen | Centered Hanzi + compact Pinyin (or reveal hint), concise 1-line meaning, minimal corner icon(s). |
| `WIDE_STRIP` | `w > 160dp && h <= 95dp` | `3×1`, `4×1` | Horizontal split: Left Hanzi (+ tiny badge), Center Pinyin + 1–2 line meaning, Right compact action column/row. |
| `SQUARE` | `w <= 190dp && h > 95dp` | `2×2` | Top badge + optional `🔊`, Center hero Hanzi + Pinyin + meaning, Bottom subtle `↻` / `✓` pills. |
| `EXPANDED_CARD` | `w > 190dp && h > 95dp` | `3×2`, `4×2`, `4×3` | Spacious card: top HSK/list badge + optional traditional form, large hero Hanzi, tone-colored Pinyin, multi-line meaning, full action bar. |

### 5.4 Interactive Resizable Widget Studio & Pinning
- Context switcher at top: **New Draft**, list of **Active Placed Widgets** (live-editable), and **Templates** (built-in + user-saved).
- **Resizable Preview Stage**:
  - Backdrop toggle: *Light Home*, *Dark Home*, *Lock Screen*.
  - Draggable edge/corner resize handles snapping smoothly to grid dimensions (`2×1`, `3×1`, `4×1`, `2×2`, `3×2`, `4×2`, `4×3`) with live size & breakpoint badge.
  - Live interactive preview: tapping tests progressive reveal, `↻`, `✓`, and `🔊`.
- **Pin Flow**: **Add Widget** saves a pending pin token and invokes `AppWidgetManager.requestPinAppWidget(provider, extras, successCallback)` so the pinned `appWidgetId` immediately receives the exact draft configuration and word. Launchers without programmatic pin support display a quick setup guide and offer saving the draft as a template for `WidgetConfigureActivity`.
- Includes a discreet *"How to add to Lock Screen?"* shortcut opening the lock-screen guide.

---

## 6. Navigation, Onboarding & General-Audience Guidance

### 6.1 Three-Tab App Shell
1. **Studio (`Estudio`)**: Resizable preview, active widget switcher, templates, and 4 compact editor sub-tabs (*Content*, *Rotation*, *Text*, *Style & Background*).
2. **Vocabulary (`Vocabulario`)**: HSK 2.0 & 3.0 cards with mastery progress and level browsing, custom lists (create, manual word editor, smart import file/paste, export JSON/CSV), global search, and status filter chips (`All`, `On Cooldown`, `Mastered`, `Favorites`).
3. **Settings (`Ajustes`)**: Hanzi tap action, Pleco status + web dictionary selector, SRS preset & progress summary/reset, TTS speech rate + test button + system TTS shortcut, **Quick Guide**, replay onboarding, and open-source licenses/attributions.

### 6.2 Onboarding & Contextual Help
- **First-Launch Welcome (`OnboardingScreen`)** — 3 sleek, skippable cards (~15 s):
  1. *Mandarin at a glance*: Home & Lock Screen exposure using HSK 2.0/3.0 or your own lists.
  2. *Self-test without opening the app*: Visual diagram of progressive reveal (`Hanzi -> Pinyin -> Meaning`), `↻` vs. `✓` cooldown, and Hanzi tap for detail/Pleco.
  3. *Quick Start*: 1-tap initial pool picker (`HSK 3.0 Level 1`, `HSK 3.0 Levels 1–2`, `HSK 2.0 Level 1`, or *Customize myself*) that pre-configures the Studio draft ready for **Add Widget**.
- **Contextual Micro-Hints**:
  - Studio hint when 0 widgets are placed (*"Drag edges to test sizes · Tap the card to test hidden mode"*).
  - Importer dialog includes *"Accepted formats & examples"* with copyable snippets (Hanzi-only, CSV, Pleco).
  - Pin button area links to *"How to add to Lock Screen?"* (Android 15/16+ and One UI / LockStar).
- **Quick Guide (`QuickGuideSheet`)**: Always accessible from Settings.

---

## 7. Data Schema Overview (SQLite)

- `vocab_lists(id TEXT PK, name TEXT, description TEXT, is_builtin INTEGER, created_at INTEGER)`
- `vocab_words(id INTEGER PK AUTOINCREMENT, list_id TEXT, level TEXT, simplified TEXT, traditional TEXT, pinyin TEXT, pinyin_numeric TEXT, meanings_json TEXT, primary_meaning TEXT, radical TEXT, classifiers_json TEXT, pos_json TEXT, frequency INTEGER)`
  - Indexes: `(list_id, level)`, `(simplified)`, `(traditional)`
- `word_progress(simplified TEXT PK, known_streak INTEGER, cooldown_until INTEGER, is_mastered INTEGER, is_favorite INTEGER, last_seen_at INTEGER, times_shown INTEGER)`
- `widget_instances(widget_id INTEGER PK, config_json TEXT, current_word_id INTEGER, reveal_stage INTEGER, last_rotated_at INTEGER, recent_word_ids_json TEXT)`
- `widget_templates(id TEXT PK, name TEXT, is_builtin INTEGER, config_json TEXT, created_at INTEGER)`
- `pending_pins(token TEXT PK, config_json TEXT, preview_word_id INTEGER, created_at INTEGER)`
- Global preferences stored in `SharedPreferences` (`global_settings_json`) and exposed reactively via `StateFlow`.
