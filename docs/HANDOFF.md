# Phase Handoff

- **Completed Phase:** Phase 6 — Vocabulary Hub, Word Detail Sheet & Settings
- **Next Phase:** Phase 7 — Onboarding, Quick Guide, Full Localization & App Shell

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- Tab screens ready for `MainActivity` 3-tab `NavigationBar` shell:
  - `WidgetStudioScreen(viewModel, onConfigureComplete = null, onConfigureCancel = null)` — `WidgetStudioViewModel(repository, initialConfigureWidgetId = null)`
  - `VocabularyScreen(repository, modifier)`
  - `SettingsScreen(repository, onOpenQuickGuide = {}, onReplayOnboarding = {}, modifier)` — tapping "Replay Welcome Guide" sets `hasCompletedOnboarding = false` in `SettingsStore` and invokes `onReplayOnboarding`.
- Onboarding gate state: `repository.settings: StateFlow<GlobalSettings>` (`hasCompletedOnboarding: Boolean`).
- `WordDetailActivity` receives `MandarinWidgetProvider.EXTRA_WORD_ID` (`Long`) and optional `EXTRA_WIDGET_ID` (`Int`) to match the source widget's font & tone-color configuration.
- Localization: `res/values/strings.xml` and `res/values-es/strings.xml` are at exact parity (271 keys each).

## Environment / Build Gotchas
- `androidx.lifecycle:lifecycle-viewmodel-compose` is not in `app/build.gradle.kts`; instantiate `WidgetStudioViewModel` via `ViewModelProvider(activity, factory)`.
- `lintDebug` is part of Phase 7's exit gate (0 Error-severity lint issues required alongside exact EN/ES string parity).

## Deferred Items (with Target Phase)
- Wire `WidgetStudioScreen`, `VocabularyScreen`, `SettingsScreen`, `OnboardingScreen`, and `QuickGuideSheet` into `MainActivity` 3-tab shell (Phase 7).

## Proposed SPEC.md Updates (Pending Approval)
- None.
