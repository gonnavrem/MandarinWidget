# MandarinWidget — Phased Implementation Plan

This document breaks down the build of **MandarinWidget** (specified in [`docs/SPEC.md`](SPEC.md)) into ordered, self-contained phases. Each phase defines **Objective Exit Criteria** that must be deterministically verified (via the Execute -> Verify -> Fix loop) before marking the phase complete.

---

## Phase 0 — Gradle Dependencies, Manifest & Open-Source Assets

**Goal**: Prepare the build configuration, Android manifest entries, localization scaffolding, and bundled vocabulary/font assets.

### Deliverables
- [x] Update `gradle/libs.versions.toml`, `build.gradle.kts`, and `app/build.gradle.kts`:
  - Add `org.jetbrains.kotlin.plugin.serialization` (matching Kotlin `2.2.10`) and `kotlinx-serialization-json`.
  - Add `androidx.work:work-runtime-ktx` and `androidx.compose.material:material-icons-extended`.
  - Add unit test dependencies (`kotlinx-coroutines-test`).
  - Do **not** add KSP or `org.jetbrains.kotlin.android` (AGP 9.5 provides built-in Kotlin).
- [x] Fetch and package open-source assets:
  - Download `drkameleon/complete-hsk-vocabulary` (`complete.min.json`, MIT) and pre-process into compact `app/src/main/assets/hsk_complete.json.gz`.
  - Download and bundle SIL OFL 1.1 Chinese fonts into `app/src/main/assets/fonts/`:
    - `lxgw_wenkai_lite.ttf` (*LXGW WenKai Lite* — KaiTi)
    - `zcool_xiaowei.ttf` or subsetted `noto_serif_sc.ttf` (SongTi/Serif)
    - `ma_shan_zheng.ttf` (*Ma Shan Zheng* — Brush Calligraphy)
  - Create `app/src/main/assets/LICENSES.txt` with MIT (HSK dataset / CC-CEDICT) and SIL OFL 1.1 notices.
- [x] Update `app/src/main/AndroidManifest.xml`:
  - `<queries>` for `plecoapi://` and `TTS_SERVICE`.
  - Stub/register manifest entries as appropriate (or prepare `<queries>` + theme/resources without referencing missing classes before they exist).
- [x] Create `app/src/main/res/values-es/strings.xml` and `Theme.MandarinWidget.TranslucentSheet` in `app/src/main/res/values/themes.xml`.

### Objective Exit Criteria (Deterministic Gate)
1. **Asset & License Integrity**:
   - `app/src/main/assets/hsk_complete.json.gz`, `app/src/main/assets/LICENSES.txt`, and all 3 bundled `.ttf` font files under `app/src/main/assets/fonts/` exist and are non-empty (`Length > 0`).
   - Decompressing and parsing `hsk_complete.json.gz` confirms:
     - Valid JSON array with `>= 10,000` total entries.
     - Every expected HSK 2.0 level (`old-1`..`old-6`) and HSK 3.0 level (`new-1`..`new-6`, `new-7`) has `> 0` entries.
     - Every entry has non-empty `simplified`, `pinyin`, and at least 1 English meaning.
   - `LICENSES.txt` contains both `"MIT"` and `"SIL Open Font License"`.
2. **Toolchain Guardrails**:
   - `app/build.gradle.kts` does **not** reference `kotlin.android` or `ksp`.
   - `app/src/main/AndroidManifest.xml` declares `<data android:scheme="plecoapi" />` and `android.intent.action.TTS_SERVICE` inside `<queries>`.
3. **Build Gate**:
   - `.\gradlew.bat assembleDebug` exits with code `0` (with configuration cache enabled).

---

## Phase 1 — Core Domain Models, Pinyin Engine & SRS Logic

**Goal**: Implement pure Kotlin domain models and deterministic business logic with comprehensive JVM unit-test coverage.

### Deliverables
- [x] `domain/model/Models.kt`: `@Serializable` models (`VocabList`, `VocabWord`, `WordProgress`, `SelectedListScope`, `WidgetConfig`, `WidgetInstanceState`, `WidgetTemplate`, `GlobalSettings`) and enums (`ScriptMode`, `DisplayMode`, `RotationMode`, `ManualControlStyle`, `HanziFont`, `ToneColorTarget`, `TonePalette`, `ColorSchemeMode`, `BackgroundStyle`, `HanziTapAction`, `WebDictionary`, `SrsPreset`, `WidgetBreakpoint`).
- [x] `domain/pinyin/PinyinUtils.kt`:
  - Numeric-to-tone-mark converter (`ni3 hao3` -> `nǐ hǎo`, `lv4`/`nu:3` -> `lǜ`/`nǚ`, proper vowel precedence `a/e`, `ou`, last vowel).
  - Per-syllable tone extractor (`1..5`) supporting both numeric and tone-marked pinyin.
  - Tone palette color resolver (`PLECO_CLASSIC`, `PASTEL_SOFT`, `HIGH_CONTRAST`, `INK_WARM`) and tone-colored text span helper.
- [x] `domain/srs/SrsEngine.kt`:
  - Interval curves (`STANDARD`, `RELAXED`, `INTENSIVE`), streak progression, mastery transition, and cooldown checks.
- [x] `domain/dictionary/DictionaryLauncher.kt`:
  - Pleco URI builder (`plecoapi://x-callback-url/df?hw=<encoded>`), Pleco installed check, automatic fallback to configured web dictionary, and `{hanzi}` URL template formatting.
- [x] `domain/presets/BuiltInPresets.kt`:
  - Curated built-in `WidgetTemplate` presets (Material You Minimal, Lockscreen Translucent, Ink & Paper KaiTi, Midnight Neon Tones, Study Hidden Mode).

### Objective Exit Criteria (Deterministic Gate)
1. **Unit Test Suites Exist & Pass (0 failures, 0 skipped)**:
   - `PinyinUtilsTest`: verifies numeric -> tone-mark conversion (`ni3 hao3`, `lv4`, `nv3`, `nu:3`, `hao3`, `liu2`, `dui4`, `guo2`, `ma5`/neutral tone), tone extraction from both numeric and diacritic pinyin, and palette color lookup for tones `1..5`.
   - `SrsEngineTest`: verifies exact interval schedules for all 3 presets (`STANDARD`: `1d,3d,7d,21d,60d->mastered`; `RELAXED`: `2d,5d,14d,30d->mastered`; `INTENSIVE`: `12h,1d,3d,7d,14d,30d->mastered`), cooldown active/expired boundary checks, and reset behavior.
   - `WidgetConfigSerializationTest`: verifies JSON encode/decode round-trip equality for `WidgetConfig`, `SelectedListScope`, `GlobalSettings`, and all `BuiltInPresets` (minimum 5 valid presets with unique IDs).
   - `DictionaryLauncherTest`: verifies URL-encoded Pleco URI generation, all 4 built-in web dictionary URLs (MDBG, Wiktionary, Dong Chinese, YellowBridge), and custom `{hanzi}` template substitution.
2. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0`.
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 2 — Local SQLite Storage, HSK Seeding & Pool Repository

**Goal**: Build fast, KSP-free local storage with atomic HSK seeding, level-aware pool selection with cross-list deduplication, and reactive state flows.

### Deliverables
- [x] `data/db/MandarinDatabaseHelper.kt`:
  - Tables: `vocab_lists`, `vocab_words` (indexed on `(list_id, level)`, `simplified`, `traditional`), `word_progress`, `widget_instances`, `widget_templates`, `pending_pins`.
  - Atomic first-launch seeding from `assets/hsk_complete.json.gz` (HSK 2.0 + HSK 3.0) + built-in templates, idempotent across restarts.
- [x] `data/prefs/SettingsStore.kt`:
  - `SharedPreferences`-backed JSON store for `GlobalSettings` exposing `StateFlow<GlobalSettings>`.
- [x] `data/repository/PoolSelector.kt` (pure testable pool-filtering/deduplication/selection engine) + `data/repository/MandarinRepository.kt`:
  - Level-aware source filtering supporting leveled lists (`includeAll` or specific `levels`), flat lists (`level == ""`), and mixed lists (`""` surfaced as unleveled).
  - Cross-list deduplication by `simplified`.
  - SRS cooldown filtering (`respectCooldown`), recent-word avoidance window (up to 25 IDs), and graceful fallback when all pool words are on cooldown/mastered.
  - Live pool statistics (`totalUniqueWords`, `availableTodayWords`).
  - Full CRUD for custom lists, words, widget instances, templates, pending pins, and SRS progress / favorites.
- [x] `MandarinApplication.kt` (manual `AppContainer` + async IO seed trigger) registered in `AndroidManifest.xml`.

### Objective Exit Criteria (Deterministic Gate)
1. **Unit Test Suites Exist & Pass (0 failures, 0 skipped)**:
   - `PoolSelectorTest`: deterministically verifies:
     - Partial level filtering within a leveled list (only selected levels returned).
     - Flat list (`level == ""` for all entries) enabled with `includeAll = true` returns all entries and reports zero synthetic sub-levels.
     - Mixed list (both leveled and `""` entries) cleanly separates named levels and `""` unleveled entries.
     - Cross-list deduplication by `simplified` (overlapping HSK 2.0 + HSK 3.0 words counted once in pool & stats).
     - Cooldown & mastery exclusion when `respectCooldown = true`, inclusion when `respectCooldown = false`.
     - Recent-word window avoids immediate repeats when alternatives exist.
     - Graceful fallback returns least-recently-shown word (never `null`/crash) when 100% of pool words are on cooldown or mastered.
   - `HskSeedParserTest`: reads `app/src/main/assets/hsk_complete.json.gz` directly in JVM test and asserts expected HSK 2.0 (6 levels) and HSK 3.0 (7 levels) entry parsing with 0 malformed rows.
2. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0`.
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 3 — Smart Flexible Vocabulary Importer & Exporter

**Goal**: Enable seamless custom vocabulary ingestion from canonical formats, Pleco, Anki, CSV/TSV, and plain text with automatic local dictionary enrichment.

### Deliverables
- [x] `domain/importexport/SmartVocabImporter.kt`:
  - Auto-detector for canonical JSON (`mandarinwidget.v1`), generic JSON arrays (with common field aliases), Pleco exports (`// Category` + `simp[trad]\tpinyin\tmeaning`), Anki/TSV/CSV/semicolon/pipe files (with delimiter & header sniffing), and plain text / Hanzi-only lines (`hanzi`, `hanzi - meaning`, `hanzi (pinyin) meaning`).
  - Automatic numeric pinyin normalization via `PinyinUtils`.
  - Local dictionary lookup callback (`lookupByHanzi`) to enrich missing `pinyin`, `meaning`, and `traditional`, returning structured `ImportPreviewResult` (detected format, detected levels, parsed entries, enriched count, skipped lines).
- [x] `domain/importexport/VocabExporter.kt`:
  - Canonical `mandarinwidget.v1` JSON and RFC-4180 CSV serialization.

### Objective Exit Criteria (Deterministic Gate)
1. **Unit Test Suites Exist & Pass (0 failures, 0 skipped)**:
   - `SmartVocabImporterTest` covering at minimum 8 distinct scenarios:
     1. Canonical `mandarinwidget.v1` JSON import.
     2. Generic JSON array with aliased keys (`word`, `reading`, `definition`, `tag`).
     3. Pleco multi-category export (`// Category` + `简[繁]\tpinyin\tmeaning`) preserving levels, traditional forms, and normalized pinyin.
     4. Headered CSV with quoted commas in definitions.
     5. Headerless TSV (Anki-style) and semicolon/pipe-delimited text.
     6. Numeric pinyin normalization inside imported rows (`ni3 hao3` -> `nǐ hǎo`).
     7. Plain-text Hanzi-only input auto-enriched via stubbed local dictionary lookup (verifying exact `enrichedCount` and populated `pinyin`/`meaning`/`traditional`).
     8. Empty/comment/malformed lines skipped cleanly without throwing exceptions.
   - `VocabExporterTest`: verifies lossless export -> re-import round-trip for both `mandarinwidget.v1` JSON and CSV (including entries with commas, quotes, and empty/non-empty `level`).
2. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0`.
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 4 — Shared WYSIWYG Renderers, Responsive AppWidget, TTS & Rotation

**Goal**: Build the complete widget engine with pixel-accurate shared renderers, 4 responsive layouts, progressive hidden mode, TTS playback, WorkManager auto-rotation, and programmatic pinning.

### Deliverables
- [x] `widget/render/WidgetRenderers.kt`:
  - `HanziFontProvider`: loads & caches bundled CJK fonts via `Typeface.CustomFallbackBuilder` + system CJK fallback.
  - `HanziBitmapRenderer`: density-aware Hanzi rendering with auto-scaling for 1–4+ characters and per-character tone coloring.
  - `WidgetSurfaceRenderer`: Material You dynamic token resolution, solid + opacity (`0–100%`), linear gradients, borders, and rounded corners.
- [x] Widget XML resources:
  - `res/xml/mandarin_widget_info.xml` (`home_screen|keyguard`, `horizontal|vertical` resize, `reconfigurable|configuration_optional`).
  - 4 responsive layouts (`res/layout/`): `widget_layout_compact.xml`, `widget_layout_wide_strip.xml`, `widget_layout_square.xml`, `widget_layout_expanded.xml`.
  - Vector drawables for compact widget controls (`ic_widget_reroll`, `ic_widget_check`, `ic_widget_speak`, `ic_widget_reveal`).
- [x] `widget/WidgetInteractionLogic.kt` (pure testable state machine for breakpoint resolution, reveal-stage transitions, and rotation due checks) + `widget/MandarinWidgetProvider.kt`:
  - Builds API 31+ `RemoteViews(mapOf(SizeF -> RemoteViews))` across all 4 breakpoints.
  - Handles `ACTION_CARD_TAP`, `ACTION_REROLL`, `ACTION_MARK_KNOWN`, `ACTION_SPEAK_TTS`, `ACTION_PIN_SUCCESS`, `onDeleted`, and `onUpdate`.
- [x] `widget/WidgetTtsSpeaker.kt` (`goAsync()` `zh-CN` TTS with speech rate, clean shutdown, missing-voice fallback).
- [x] `widget/WidgetRotationWorker.kt` & `widget/BootReceiver.kt` (periodic `WorkManager` auto-scheduled only when `AUTO`/`HYBRID` widgets exist; registered in `AndroidManifest.xml`).

### Objective Exit Criteria (Deterministic Gate)
1. **Manifest & Resource Verification**:
   - `res/xml/mandarin_widget_info.xml` contains `home_screen|keyguard`, `horizontal|vertical`, and `reconfigurable`.
   - All 4 adaptive layout XML files exist under `app/src/main/res/layout/`.
   - `AndroidManifest.xml` registers `MandarinWidgetProvider` and `BootReceiver`.
   - `HanziFontProvider` uses `Typeface.CustomFallbackBuilder` (no raw `Typeface.createFromAsset` without system fallback).
2. **Unit Test Suites Exist & Pass (0 failures, 0 skipped)**:
   - `WidgetInteractionLogicTest`: deterministically verifies:
     - Breakpoint mapping across boundary `widthDp × heightDp` pairs (`COMPACT`, `WIDE_STRIP`, `SQUARE`, `EXPANDED_CARD`).
     - Tap state machine for `FULL_CARD` (opens target immediately), `HIDDEN_PROGRESSIVE` (`0->1->2->open`), and `HIDDEN_ALL_AT_ONCE` (`0->2->open`).
     - Reveal stage resets to `0` on `REROLL`, `MARK_KNOWN`, and auto-rotation.
     - Rotation due predicate (`now - lastRotatedAt >= intervalMinutes * 60_000L`) for `MANUAL`, `AUTO`, and `HYBRID`.
3. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0`.
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 5 — Widget Studio (Interactive Resizable Preview) & Configuration Activity

**Goal**: Deliver the flagship interactive Widget Studio with live drag-to-resize preview, full customization panels, direct pinning, and launcher configuration flow.

### Deliverables
- [x] `ui/studio/WidgetPreviewCanvas.kt`:
  - Composable preview stage with backdrop toggle (*Light Home*, *Dark Home*, *Lock Screen*), draggable resize handles snapping to grid cells (`2×1`, `3×1`, `4×1`, `2×2`, `3×2`, `4×2`, `4×3`), live size/breakpoint indicator, and interactive tap testing (reveal, `↻`, `✓`, `🔊`) powered by `WidgetSurfaceRenderer` and `HanziBitmapRenderer`.
- [x] `ui/studio/SourceLevelPicker.kt`:
  - Live pool counter (`totalUniqueWords` / `availableTodayWords`).
  - Expandable cards with tri-state checkboxes and level `FilterChip`s for leveled/mixed lists; clean single toggle rows for flat lists.
- [x] `ui/studio/WidgetStudioScreen.kt` & `WidgetStudioViewModel.kt`:
  - Top switcher (New Draft / Active Widgets / Templates).
  - 4 compact editor sub-tabs: *Content*, *Rotation*, *Text*, *Style & Background*.
  - **Add Widget** (`requestPinAppWidget` + pending pin token + graceful launcher fallback), **Save Changes** (live-updating placed widget), **Save Template**, contextual micro-hint when 0 widgets exist, and *"How to add to Lock Screen?"* link.
- [x] `ui/configure/WidgetConfigureActivity.kt` registered in `AndroidManifest.xml` and referenced in `res/xml/mandarin_widget_info.xml`.

### Objective Exit Criteria (Deterministic Gate)
1. **Rendering Parity & Wiring Checks**:
   - `WidgetPreviewCanvas.kt` directly invokes `WidgetSurfaceRenderer` and `HanziBitmapRenderer` (no divergent Compose-only font/background drawing).
   - `WidgetConfigureActivity` is registered in `AndroidManifest.xml` with `android.appwidget.action.APPWIDGET_CONFIGURE` and referenced by `android:configure` in `res/xml/mandarin_widget_info.xml`.
2. **Unit Test Suites Exist & Pass (0 failures, 0 skipped)**:
   - `GridSnapCalculatorTest` (or `StudioLogicTest`): verifies drag-delta snapping onto all 7 valid grid presets (`2×1`..`4×3`) and tri-state checkbox computation (`OFF`, `INDETERMINATE`, `ALL`) for leveled, flat, and mixed lists.
3. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0`.
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 6 — Vocabulary Hub, Word Detail Sheet & Settings

**Goal**: Complete the remaining two app tabs and the standalone translucent word detail experience.

### Deliverables
- [ ] `ui/detail/WordDetailSheet.kt` & `ui/detail/WordDetailActivity.kt` (registered in `AndroidManifest.xml` with `Theme.MandarinWidget.TranslucentSheet` and `excludeFromRecents="true"`):
  - Hero Hanzi (configured font + tone colors), traditional form, tone-marked pinyin, full meanings, HSK tags, radical, classifiers, `🔊` TTS, copy, favorite, SRS mark-known/reset, **Open in Pleco**, and **Open in Web Dictionary**.
- [ ] `ui/vocab/VocabularyScreen.kt`, `ListDetailSheet.kt`, `ImportDialog.kt`, `WordEditorDialog.kt`:
  - HSK 2.0 & 3.0 cards with mastery progress bars and level browser.
  - Custom lists CRUD with optional level field + existing-level autocomplete.
  - File import (`OpenDocument`) & Paste Text import with *"Accepted formats & examples"* copyable snippets and structured preview confirmation.
  - Export JSON/CSV (`CreateDocument`).
  - Search bar + status filter chips (`All`, `On Cooldown`, `Mastered`, `Favorites`).
- [ ] `ui/settings/SettingsScreen.kt`:
  - Hanzi tap action, Pleco installed badge + web dictionary & custom `{hanzi}` template, SRS preset + mastery stats + confirmed progress reset, TTS speech rate + test voice + Android TTS settings shortcut, Quick Guide trigger, replay onboarding, and licenses viewer (reads `assets/LICENSES.txt`).

### Objective Exit Criteria (Deterministic Gate)
1. **Manifest & Wiring Verification**:
   - `WordDetailActivity` is registered in `AndroidManifest.xml` with `android:excludeFromRecents="true"` and `Theme.MandarinWidget.TranslucentSheet`.
   - `MandarinWidgetProvider` routes `IN_APP_DETAIL` taps to `WordDetailActivity`, `DIRECT_PLECO` to `DictionaryLauncher.openPlecoOrFallback()`, and `DIRECT_WEB` to `DictionaryLauncher.openWebDictionary()`.
2. **Build & Test Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0` (all prior + new tests green, 0 skipped).
   - `.\gradlew.bat assembleDebug` exits with code `0`.

---

## Phase 7 — Onboarding, Quick Guide, Full Localization & App Shell

**Goal**: Tie all screens together with welcoming general-audience onboarding, contextual guidance, and complete EN/ES localization.

### Deliverables
- [ ] `ui/onboarding/OnboardingScreen.kt`:
  - 3 skippable welcome cards culminating in 1-tap Quick Start level selection directly into a ready-to-pin Studio draft.
- [ ] `ui/onboarding/QuickGuideSheet.kt`:
  - Reusable visual guide covering progressive hidden mode, `↻` vs. `✓` SRS cooldowns, Home & Lock Screen setup (Android 15/16+, Samsung One UI / LockStar), custom import formats, and Pleco integration.
- [ ] Update `MainActivity.kt` and `ui/theme/Theme.kt`:
  - 3-tab Material 3 `NavigationBar` (*Studio*, *Vocabulary*, *Settings*) with clean state preservation and first-launch onboarding gate (`GlobalSettings.hasCompletedOnboarding`).
- [ ] Complete `app/src/main/res/values/strings.xml` (English) and `app/src/main/res/values-es/strings.xml` (Spanish) with zero hardcoded user-facing strings.

### Objective Exit Criteria (Deterministic Gate)
1. **Localization Parity (Exact Key Match)**:
   - Automated XML comparison confirms `res/values/strings.xml` and `res/values-es/strings.xml` contain the **exact same set of `<string name="...">` keys** (0 missing in ES, 0 orphan keys in ES, 0 empty values).
2. **No Hardcoded User-Facing Strings**:
   - Audit of `ui/**/*.kt` confirms user-facing labels/buttons/titles use `stringResource(R.string.*)` / `context.getString(R.string.*)`.
3. **Full Automated Quality Gate**:
   - `.\gradlew.bat testDebugUnitTest` exits with code `0` (0 failed, 0 skipped).
   - `.\gradlew.bat lintDebug` exits with code `0` with **0 Error-severity lint issues**.
   - `.\gradlew.bat assembleDebug` exits with code `0` and produces `app/build/outputs/apk/debug/app-debug.apk`.

---

## Phase 8 — End-to-End Verification & Polish

**Goal**: Verify the built APK end-to-end on a real Android 12+ device or emulator and resolve any visual or runtime polish issues found.

### Objective Exit Criteria (Manual QA Sign-Off)
Every item below must be observed passing on an Android 12+ device/emulator (and any fix re-verified with `testDebugUnitTest`, `lintDebug`, and `assembleDebug`):
1. [ ] First-launch onboarding completes via 1-tap Quick Start and opens Studio with a pre-configured draft ready to pin.
2. [ ] Studio preview handles snap cleanly across `2×1`, `4×1`, `2×2`, `4×2`; backdrop switcher toggles Light Home / Dark Home / Lock Screen; 0% opacity, gradients, all 4 CJK fonts, and tone colors render crisply.
3. [ ] **Add Widget** pins a widget onto the Home Screen matching the Studio preview 1:1 (word, style, pool, mode).
4. [ ] Real widget interactions work: progressive reveal (`Hanzi -> Pinyin -> Meaning -> Detail/Pleco`), `↻` reroll, `✓` SRS cooldown, `🔊` TTS `zh-CN` playback, and smooth layout adaptation on launcher resize.
5. [ ] Compact translucent preset placed on a compatible Lock Screen host renders legibly.
6. [ ] Level selection behaves accurately: partial HSK levels, flat custom list (single toggle, no sub-levels), mixed custom list (`Unleveled` chip), and cross-HSK deduplication.
7. [ ] Pleco export and Hanzi-only pasted text import cleanly with local auto-enrichment, and custom lists export cleanly to JSON and CSV.
8. [ ] Pleco deep-link (`plecoapi://`) opens Pleco when installed and falls back automatically to MDBG/Wiktionary when uninstalled.
9. [ ] Switching device locale between English and Spanish renders all UI screens cleanly with zero untranslated or truncated critical controls.
