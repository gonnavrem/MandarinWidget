# Phase Handoff

- **Completed Phase:** Phase 7 — Onboarding, Quick Guide, Full Localization & App Shell
- **Next Phase:** Phase 8 — End-to-End Verification & Polish

## Deviations from SPEC / PLAN
- None.

## Key Contracts / Signatures for Next Phase
- App entry point: `MainActivity` hosts the onboarding gate (`!settings.hasCompletedOnboarding`) -> `OnboardingScreen` (3 cards + 1-tap `QuickStartOption` pre-configuring `WidgetStudioViewModel`) -> 3-tab Material 3 `NavigationBar` (*Studio*, *Vocabulary*, *Settings*) + `QuickGuideSheet`.
- Built APK ready for device/emulator QA: `app/build/outputs/apk/debug/app-debug.apk`.
- Localization: `res/values/strings.xml` and `res/values-es/strings.xml` are at exact parity (318 keys each, 0 missing, 0 orphan, 0 empty).

## Environment / Build Gotchas
- Compose lint rule `LocalContextGetResourceValueCall` is Error-severity under `lintDebug`; always use `stringResource(...)` or `LocalResources.current.getString(...)` inside Composables rather than `LocalContext.current.getString(...)`.
- Strings containing literal `%` (e.g., `100% offline` / `100% sin conexión`) must carry `formatted="false"` to avoid `StringFormatInvalid` lint errors.
- Phase 8 requires a connected Android 12+ physical device or emulator for manual QA sign-off across the 9 checklist items in `docs/PLAN.md`.

## Deferred Items (with Target Phase)
- End-to-end device/emulator QA and any visual/runtime polish found (Phase 8).

## Proposed SPEC.md Updates (Pending Approval)
- None.
