# `:app` (Android application)

## Purpose

Hosts the Hilt `Application`, `MainActivity`, the navigation graph, the manifest and the build flavors. It is the only module that knows every other module.

## Public API

Implemented: `PuriyumApp`, `MainActivity` (AppCompat, so per-app language works), `PuriyumNavHost` with one placeholder screen per route. Later milestones replace the placeholders with feature graphs.

## Dependencies

All modules. Nothing may depend on `:app`.

## Notes

Manifest: INTERNET, ACCESS_NETWORK_STATE and ACCESS_WIFI_STATE are removed with `tools:node="remove"`; `verifyNoNetworkPermissions` fails the build if they come back. Release signing reads `PURIYUM_RELEASE_*` from `~/.gradle/gradle.properties` and falls back to the debug key with a warning.

Debug builds strip the Compose tooling and test activities with `src/debug/AndroidManifest.xml`, and `ProfileInstallReceiver` is removed, so no component except the launcher activity is exported (`verifyExportedComponents`).
