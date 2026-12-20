# `:core:ui` (Android library, Compose)

## Purpose

Shared UI helpers and the type-safe navigation routes.

## Public API

- `app.puriyum.core.ui.navigation`: the `@Serializable` routes and `TeachMode`.
- `app.puriyum.core.ui.text`: `BilingualText(primary, secondary)`, `isTamilUi()`, `isTamilLanguage(tag)`, `enSub(@StringRes)` and `enSubKeyFor(key)` for the `_en_sub` convention (section 7).
- `app.puriyum.core.ui.input`: `Modifier.dwellClickable(enabled, dwellMs, onClick)`, the pure `DwellMachine` behind it, and the `ClickEvent` selection origin marker.
- `app.puriyum.core.ui.permission`: `rememberRecordAudioPermissionState`, `PermissionStatus`, `permissionStatus(...)`, `Context.openAppSettings()`, `appSettingsIntent(...)`.

## Dependencies

`:core:designsystem`, `:core:model`, activity-compose, core-ktx, lifecycle-runtime-compose.

## Notes

Explicit API mode is on. Robolectric tests run on SDK 35 (`src/test/resources/robolectric.properties`).
