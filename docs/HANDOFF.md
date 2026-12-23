# Phase Handoff

- **Completed Phase:** Phase 4 — Shared WYSIWYG Renderers, Responsive AppWidget, TTS & Rotation
- **Next Phase:** Phase 5 — Widget Studio (Interactive Resizable Preview) & Configuration Activity

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- Shared renderers (`widget/render/WidgetRenderers.kt`) for `WidgetPreviewCanvas`:
  - `WidgetSurfaceRenderer.resolveColors(context, config, forceDarkMode: Boolean? = null): ResolvedWidgetColors`
  - `WidgetSurfaceRenderer.renderBackgroundBitmap(context, config, widthPx, heightPx, forceDarkMode: Boolean? = null): Bitmap`
  - `HanziBitmapRenderer.renderHanziBitmap(context, hanzi, pinyin, config, resolvedColors, maxWidthPx, maxHeightPx, scaleMultiplier = 1.0f): Bitmap`
  - `HanziFontProvider.getTypeface(context, font)`
- Shared interaction/display logic (`widget/WidgetInteractionLogic.kt`):
  - `resolveBreakpoint(widthDp, heightDp)`, `resolveCardTap(displayMode, revealStage)`, `isPinyinVisible`, `isMeaningVisible`, `shouldShowRevealHint`, `primaryHanziText`, `secondaryTraditionalText`
- Widget pinning & live update (`widget/MandarinWidgetProvider.kt`):
  - `MandarinWidgetProvider.ACTION_PIN_SUCCESS` + `EXTRA_PENDING_PIN_TOKEN` (pair with `repository.savePendingPin(config, previewWordId)`)
  - `MandarinWidgetProvider.updateWidget(context, widgetId)` / `updateAllWidgets(context)`
  - `WidgetRotationWorker.syncSchedule(context, repository.getAllWidgetInstances())`
- Interactive TTS in Studio preview: `WidgetTtsSpeaker.speak(context, text, speechRate)`
- Phase 6 consumer contracts:
  - `SmartVocabImporter.parse(rawInput, lookupByHanzi = repository::lookupDictionaryEntry)` + `VocabExporter.exportToJson` / `exportToCsv`

## Environment / Build Gotchas
- `org.gradle.configuration-cache=true` reuses cache cleanly across `testDebugUnitTest` and `assembleDebug`.

## Deferred Items (with Target Phase)
- Wire `android:configure` in `res/xml/mandarin_widget_info.xml` to `WidgetConfigureActivity` (Phase 5).
- Route `HanziTapAction.IN_APP_DETAIL` in `MandarinWidgetProvider.openWordTarget` to `WordDetailActivity` instead of `MainActivity` (Phase 6).

## Proposed SPEC.md Updates (Pending Approval)
- None.
