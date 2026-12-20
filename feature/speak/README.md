# `:feature:speak` (Android library, Compose)

## Purpose

Screens and ViewModels for everyday speaking: Speak home (06) with HeardYou bottom sheet, Did you mean? (07), Medicine check (08), Conversation (09), Not sure (10), and Quick phrase board (11).

## Public API

- `NavGraphBuilder.speakGraph(...)`: registers Speak, DidYouMean, MedicineCheck, NotSure, Conversation, and Board destinations.
- `PendingSafetyHolder`: singleton holding the active `PendingSafetyConfirmation` for the MedicineCheck route.
- Screen composables, ViewModels, UI state/event/effect types, and thin adapter interfaces for recognition and learning.

## Dependencies

`:core:designsystem`, `:core:ui`, `:core:model`, `:core:data`, `:core:audio`, `:core:dsp`, `:core:speech`, `:core:recognition`. Never another feature module.

## Invariants

- Audio output only flows through `SpeakAuthorization` created from UI `ClickEvent` handlers (INV-01).
- Critical phrases always pass `MedicineCheck` from every entry point (INV-02).
- `REJECT` navigates to `NotSure` in silence (INV-03).
- Push-to-talk capture stops on `ON_STOP` (INV-08).
- All user-visible strings come from `values/` and `values-ta/` (INV-10).
