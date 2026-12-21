# AGENTS.md — MandarinWidget

Guidance for AI coding agents working in this repository. Read [`docs/SPEC.md`](docs/SPEC.md) for the authoritative product/technical specification and [`docs/PLAN.md`](docs/PLAN.md) for the current phased roadmap before making structural changes.

---

## 1. Project Snapshot

- **App**: MandarinWidget (`io.github.gonnavrem.mandarinwidget`) — an Android 12+ Home Screen & Lock Screen Mandarin Chinese vocabulary exposure widget app.
- **Language / UI**: Kotlin, Jetpack Compose + Material 3 (app UI), pure `RemoteViews` API 31+ with shared high-DPI `Bitmap` renderers (widgets).
- **SDK Targets**: `minSdk = 31`, `compileSdk = 37`, `targetSdk = 37`, Java 11 bytecode compatibility.
- **Localization**: English base (`app/src/main/res/values/strings.xml`) and Spanish (`app/src/main/res/values-es/strings.xml`). Never hardcode user-facing UI strings in Kotlin or XML.

---

## 2. Critical Toolchain & Architecture Guardrails

Respect these invariants to avoid build breaks and architectural drift:

1. **AGP 9.5.3 + Gradle 9.6.0 + Kotlin 2.2.10 + JDK 25 Daemon**:
   - AGP 9 provides **built-in Kotlin support**. Do **not** apply `org.jetbrains.kotlin.android` in `app/build.gradle.kts` (it causes duplicate plugin/extension errors).
   - **No KSP / Room / Hilt / KAPT**: Persistence uses Android's native `SQLiteOpenHelper` behind typed Kotlin DAOs/Repositories + `kotlinx-serialization-json`. Do not introduce annotation processors unless explicitly requested.
   - `org.gradle.configuration-cache=true` is enabled in `gradle.properties`; keep Gradle scripts configuration-cache clean.
2. **Pure `RemoteViews` (API 31+), Not Jetpack Glance**:
   - Widgets use `RemoteViews(Map<SizeF, RemoteViews>)` across 4 adaptive breakpoints (`COMPACT`, `WIDE_STRIP`, `SQUARE`, `EXPANDED_CARD`) and `widgetCategory="home_screen|keyguard"`.
   - **Single Source of Truth for Rendering**: Both the real `AppWidgetProvider` and the Compose Studio preview must use `WidgetSurfaceRenderer` and `HanziBitmapRenderer` so preview and home/lock screen widgets match 1:1.
3. **Custom CJK Fonts**:
   - Android `RemoteViews` `TextView` cannot load arbitrary `.ttf` files directly; render Hanzi via `HanziBitmapRenderer` using bundled SIL OFL 1.1 fonts in `app/src/main/assets/fonts/`.
   - Always construct custom `Typeface` instances via `Typeface.CustomFallbackBuilder` (API 29+) with a system CJK fallback so rare custom-list characters never render as missing glyphs (`□`).
4. **Widget TTS**:
   - Triggered from a `BroadcastReceiver` using `goAsync()` (no foreground service or persistent notification) with `Locale.SIMPLIFIED_CHINESE` (`zh-CN`), releasing `TextToSpeech` cleanly on completion or timeout.
5. **External Intents & Package Visibility**:
   - Pleco deep-links use `plecoapi://x-callback-url/df?hw=<url_encoded_hanzi>` (with `<queries>` declared in `AndroidManifest.xml`), falling back automatically to the user's configured web dictionary when Pleco is not installed.
6. **Vocabulary Levels & Pool Invariants**:
   - `vocab_words.level` is `""` for unleveled entries.
   - Lists where all entries have `level == ""` are treated as **flat lists** (single ON/OFF toggle; never invent synthetic sub-levels).
   - Pool queries must deduplicate by `simplified` across selected lists/levels and gracefully fall back if all pool words are on SRS cooldown.

---

## 3. Target Package Layout (`app/src/main/java/io/github/gonnavrem/mandarinwidget/`)

```text
MandarinApplication.kt          # Manual DI container (AppContainer) + async DB seed trigger
MainActivity.kt                 # 3-tab Material 3 shell + first-launch onboarding gate
domain/
  model/                        # @Serializable domain & widget config models
  pinyin/                       # Numeric <-> tone-mark converter, tone extraction, spans
  srs/                          # Cooldown curves (Standard / Relaxed / Intensive)
  importexport/                 # SmartVocabImporter (JSON/CSV/TSV/Pleco/Anki/text) & VocabExporter
  dictionary/                   # Pleco deep-link & web dictionary launcher
  presets/                      # Built-in curated WidgetTemplate presets
data/
  db/                           # MandarinDatabaseHelper (SQLite) & HSK gzip asset seeder
  prefs/                        # SettingsStore (GlobalSettings StateFlow)
  repository/                   # MandarinRepository (pool engine, SRS, widgets, lists)
widget/
  render/                       # HanziFontProvider, HanziBitmapRenderer, WidgetSurfaceRenderer
  MandarinWidgetProvider.kt     # Responsive RemoteViews provider & click/pin actions
  WidgetTtsSpeaker.kt           # Lightweight zh-CN TTS helper for goAsync()
  WidgetRotationWorker.kt       # WorkManager periodic rotation + BootReceiver
ui/
  theme/                        # Material 3 theme (Material You dynamic color)
  studio/                       # Resizable Widget Studio preview, SourceLevelPicker, editors
  vocab/                        # HSK/custom lists, search, SRS filters, import/export dialogs
  settings/                     # Global settings, Pleco/web, SRS, TTS, licenses
  detail/                       # WordDetailSheet & translucent WordDetailActivity
  configure/                    # WidgetConfigureActivity (launcher/lockscreen picker entry)
  onboarding/                   # 3-card OnboardingScreen & reusable QuickGuideSheet
```

---

## 4. Build, Test & Verification Commands (Windows PowerShell)

Run from the repository root (`d:\Archivos\Documents\Repos\MandarinWidget`):

```powershell
# Run JVM unit tests (fast feedback for domain, pinyin, SRS, importer, pool logic)
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Run Android lint checks
.\gradlew.bat lintDebug
```

Notes for Windows PowerShell 5.1:
- Use `;` instead of `&&` when chaining commands, and check `$LASTEXITCODE`.
- Prefer running `testDebugUnitTest` after every domain/data change and `assembleDebug` at the end of each phase in [`docs/PLAN.md`](docs/PLAN.md).

---

## 5. Working Conventions

- **Keep changes phased**: Follow [`docs/PLAN.md`](docs/PLAN.md) sequentially and verify each phase gate before starting the next.
- **No silent scope creep**: Check [`docs/SPEC.md`](docs/SPEC.md) non-goals before adding features.
- **Unit test pure logic**: Every change to pinyin conversion, SRS intervals, smart importing, pool filtering/deduplication, or widget state transitions must include or update JVM unit tests in `app/src/test/`.
- **Open-source compliance**: Preserve MIT attribution for `drkameleon/complete-hsk-vocabulary` (CC-CEDICT) and SIL OFL 1.1 notices for bundled fonts in `app/src/main/assets/LICENSES.txt` and the Settings Licenses view.
