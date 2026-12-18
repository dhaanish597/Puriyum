# `:feature:onboarding` (Android library, Compose)

## Purpose

Welcome, Consent, ChoosePhrases, Record, Learning, QuickTest and ImportModel screens with their ViewModels.

## Public API

Planned (milestone M6). Nothing is implemented in the skeleton.

## Dependencies

`:core:designsystem`, `:core:ui`, `:core:model`, `:core:data`, `:core:audio`, `:core:recognition`. Never another feature module.

## Notes

Exposes a `NavGraphBuilder` extension that `:app` wires in. Hard-coded `Text("...")` literals are rejected by detekt (INV-10).
