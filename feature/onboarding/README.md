# `:feature:onboarding` (Android library, Compose)

## Purpose

Screens and ViewModels for the onboarding flow: Welcome (01), Privacy and consent (02), Choose phrases (03), Record a phrase (04), Learning on the phone (05), and QuickTest (step 5 of 5).

## Public API

- `NavGraphBuilder.onboardingGraph(navController, onFinished, onOpenImport)` wires all six type-safe routes from `:core:ui`.
- Route and stateless screen composables plus Hilt ViewModels under `welcome`, `consent`, `choose`, `record`, `learning`, and `quicktest`.
- Thin adapter interfaces (`SeedPackSource`, `AirplaneModeStatus`, `VoiceModelTrainer`, `UtteranceRecognizer`, `ConfirmedSampleLearner`) bound via Hilt in `OnboardingModule`.

## Dependencies

`:core:designsystem`, `:core:ui`, `:core:model`, `:core:data`, `:core:audio`, `:core:recognition`, `:core:dsp`, `androidx-appcompat`. Never another feature module.

## Notes

- All user-visible strings live in `res/values/strings.xml` and `res/values-ta/strings.xml` (INV-10).
- `RecordRoute` and `QuickTestRoute` stop capture on `Lifecycle.Event.ON_STOP` (INV-08).
- Honest accelerator copy uses `LearningCopy.locationFor(...)` (INV-09).
- Unit tests use JUnit, Turbine, Truth, coroutines-test, and Robolectric (`sdk=35` per D-013).
