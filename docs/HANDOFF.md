# Phase Handoff

- **Completed Phase:** Phase 5 — Widget Studio (Interactive Resizable Preview) & Configuration Activity
- **Next Phase:** Phase 6 — Vocabulary Hub, Word Detail Sheet & Settings

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- `MandarinWidgetProvider.EXTRA_WORD_ID` is already passed by `openWordTarget()` for `HanziTapAction.IN_APP_DETAIL` (currently targeting `MainActivity`; Phase 6 retargets this to `WordDetailActivity`).
- Dictionary & TTS helpers ready for `WordDetailSheet` and `SettingsScreen`:
  - `DictionaryLauncher.isPlecoInstalled(context)`, `openPlecoOrFallback(context, hanzi, settings)`, `openWebDictionary(context, hanzi, dictionary, customTemplate)`
  - `WidgetTtsSpeaker.speak(context, text, speechRate)`
- Import / Export contracts ready for `VocabularyScreen` & `ImportDialog`:
  - `SmartVocabImporter.parse(rawInput, lookupByHanzi = repository::lookupDictionaryEntry): ImportPreviewResult`
  - `VocabExporter.exportToJson(listName, description, words)` / `VocabExporter.exportToCsv(words)`
- Studio entry points ready for Phase 7 `MainActivity` 3-tab shell:
  - `WidgetStudioViewModel(repository, initialConfigureWidgetId = null)` (extends `ViewModel`, manages own `CoroutineScope`—no `lifecycle-viewmodel-compose` dependency required)
  - `WidgetStudioScreen(viewModel, onConfigureComplete = null, onConfigureCancel = null)`
- Translucent sheet theme `Theme.MandarinWidget.TranslucentSheet` is already defined in `res/values/themes.xml`.
- Localization: `res/values/strings.xml` and `res/values-es/strings.xml` are at exact parity (134 keys each).

## Environment / Build Gotchas
- `androidx.lifecycle:lifecycle-viewmodel-compose` is not in `app/build.gradle.kts`; instantiate `ViewModel`s via `ViewModelProvider(activity, factory)` or `remember` with `SupervisorJob` scopes.
- `requestPinAppWidget` success callback uses `PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE` on an explicit `ComponentName` intent so Android 12+ populates `EXTRA_APPWIDGET_ID`.

## Deferred Items (with Target Phase)
- Route `HanziTapAction.IN_APP_DETAIL` in `MandarinWidgetProvider.openWordTarget` to `WordDetailActivity` (Phase 6).
- Wire `WidgetStudioScreen`, `VocabularyScreen`, `SettingsScreen`, and `OnboardingScreen` into `MainActivity` 3-tab shell (Phase 7).

## Proposed SPEC.md Updates (Pending Approval)
- None.
