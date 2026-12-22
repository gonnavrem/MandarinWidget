# Phase Handoff

- **Completed Phase:** Phase 3 — Smart Flexible Vocabulary Importer & Exporter
- **Next Phase:** Phase 4 — Shared WYSIWYG Renderers, Responsive AppWidget, TTS & Rotation

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- `MandarinApplication.from(context).container` provides `databaseHelper`, `settingsStore`, `repository`, and `applicationScope` for `MandarinWidgetProvider`, `WidgetRotationWorker`, and `BootReceiver`.
- `MandarinRepository` widget/SRS/pool entry points ready for Phase 4:
  - `getWidgetState(widgetId)` / `getAllWidgetStates()` / `saveWidgetState(state)` / `deleteWidgetState(widgetId)`
  - `pickNextWord(config, recentWordIds, nowMillis)` / `getWordById(id)`
  - `markWordKnown(simplified, nowMillis)` / `recordWordShown(simplified, nowMillis)`
  - `consumePendingPin(token)` (for `ACTION_PIN_SUCCESS`)
- `HanziFont.assetFileName` maps bundled fonts (`lxgw_wenkai_lite.ttf`, `zcool_xiaowei.ttf`, `ma_shan_zheng.ttf`; `null` for `SYSTEM_SANS`).
- `PinyinUtils.extractTones(pinyin)`, `PinyinUtils.toneColor(tone, palette)`, and `PinyinUtils.buildToneColoredSpannable(pinyin, palette)` are ready for `HanziBitmapRenderer` and `RemoteViews` text styling.
- `DictionaryLauncher` provides Pleco/web routing helpers for widget tap actions (Phase 6 wires `WordDetailActivity`).
- Phase 6 consumer contracts from Phase 3:
  - `SmartVocabImporter.parse(rawInput, lookupByHanzi = repository::lookupDictionaryEntry): ImportPreviewResult` (call `result.toVocabWords(listId)` before `repository.insertWords(...)`).
  - `VocabExporter.exportToJson(list, words)` and `VocabExporter.exportToCsv(words)`.

## Environment / Build Gotchas
- `org.gradle.configuration-cache=true` is active and reuses cache cleanly across `testDebugUnitTest` and `assembleDebug`.

## Deferred Items (with Target Phase)
- None.

## Proposed SPEC.md Updates (Pending Approval)
- None.
