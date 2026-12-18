# build-logic (included build)

## Purpose

Convention plugins and verification tasks shared by every module, so module build files stay short.

## Plugins

- `puriyum.root`: applied to the root project. Registers `verifyModuleDependencies` and makes `check` run the build-logic tests.
- `puriyum.android.application`: Android app settings, SDK levels, lint policy, and `verifyNoNetworkPermissions` per variant.
- `puriyum.android.library`: Android library settings. Explicit API mode for `:core:*`.
- `puriyum.android.feature`: library plus Compose, Hilt and the shared core modules.
- `puriyum.android.compose`, `puriyum.hilt`, `puriyum.serialization`: single-purpose add-ons.
- `puriyum.jvm.library`: Kotlin JVM, toolchain 17, explicit API, Android lint, Kover for `:core:dsp` and `:core:recognition`.
- `puriyum.detekt`: detekt and Spotless with ktlint.

## Verification tasks

- `verifyNoNetworkPermissions` and `verifyExportedComponents` run per app variant on the merged manifest. They are wired into `check` and every `assemble<Variant>`. Only the launcher activity may be exported.
- `verifyModuleDependencies` limits: it reads the declared dependencies of every subproject while the task graph is calculated, so it is not ready for project isolation. It checks `api`, `implementation`, `compileOnly`, `runtimeOnly` and variant configurations ending in `Implementation`, `Api`, `CompileOnly` or `RuntimeOnly`. It skips `ksp` and similar, and it judges Android libraries by the group prefix of direct dependencies only.

## Tests

`NoNetworkPermissionsTest`, `ExportedComponentScannerTest` and `ModuleDependencyRulesTest` run in `./gradlew check` through the included build.
