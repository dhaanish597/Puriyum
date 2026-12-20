# `:core:designsystem` (Android library, Compose)

## Purpose

Theme, colour and type tokens, bundled fonts, and the shared components (source of truth section 6).

## Public API (package `app.puriyum.core.designsystem`)

- `theme`: `PuriyumTheme` (composable and accessor object), `PuriyumColors`, `PuriyumTypography`, `PuriyumShapes`, `Spacing`, `TouchTarget`, `PuriyumFonts`, `PuriyumText` (picks Inter or Noto Sans Tamil per string), `fontFamilyFor`, `containsTamil`.
- `components`: `PrimaryButton`, `SecondaryButton`, `DangerButton`, `ChoiceCard`, `PhraseCard`, `TagPill`, `StepHeader`, `MicButton`, `Waveform`, `ProgressRing`, `StageRow`, `MeterBar`, `OfflinePill`, `BottomNav`, `CategoryChips`, `PhraseTile` (and `phraseGlyph`), `StatTile`, `WeekBarChart`, `ConfirmDialog`, `PinPad` with `PinEntry` and `PinDots`.

Components take every user-visible string and every content description as a parameter; the caller passes resource strings. Each file has `@Preview` functions in Tamil and English.

## Fonts

`res/font/inter_variable.ttf` (Inter 4 variable, wght and opsz axes) and `res/font/noto_sans_tamil_variable.ttf` (Noto Sans Tamil variable, wght and wdth axes), both from the google/fonts repository. Weights 400 to 800 come from `FontVariation.weight` (API 26+). The OFL 1.1 licence texts are in `src/main/assets/licences/`.

## Dependencies

Compose (BOM), Material 3, `material-icons-extended` (exposed as `api` so features can use the same icons).

## Notes

Touch targets: 48 dp minimum, 56 dp for primary actions, 96 dp for board tiles, 120 dp or more for the mic. Explicit API mode is on. Light theme only. Robolectric tests run on SDK 35 (`src/test/resources/robolectric.properties`) because Robolectric 4.18 needs Java 21 for SDK 37.
