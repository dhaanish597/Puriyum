# Decisions

Every change to, or deviation from, `PURIYUM_SOURCE_OF_TRUTH.md` is recorded here with its date, reason and the alternatives considered. Architecture decisions with lasting impact also get an ADR in `docs/adr/`.

## D-001 Prototype file name (2026-12-18)

- Decision: the prototype file was renamed from `Puriyum prototype screens.html` to `Puriyum_prototype_screens.html`.
- Reason: §5 and §27 refer to it by the underscore name; a name without spaces is also easier in scripts.
- Alternatives: keep the original name and adapt every reference.

## D-002 Build on `main` without a worktree (2026-12-18)

- Decision: the overnight build commits directly to `main`.
- Reason: the repository had no commits and no remote, and the owner asked for small Conventional Commits in this folder. There is nothing to protect on another branch.
- Alternatives: a feature branch merged at the end. That adds no safety here.

## D-003 Python 3.12 from Homebrew for scripts (2026-12-18)

- Decision: `.venv` uses Homebrew Python 3.12, not the system Python 3.9.
- Reason: current numpy, librosa and transformers releases need a newer Python than 3.9.
- Alternatives: pin older library versions to Python 3.9. That would risk golden data that differs from current reference implementations.

## D-004 Use cases that span modules live in `:core:data` (2026-12-18)

- Decision: `TrainVoiceModelUseCase`, the recognise-utterance use case, the learning-from-use logic and `WipeAllDataUseCase` live in `:core:data`.
- Reason: §9.2 lists no domain module. These use cases need the repositories (`:core:data`), the recognition math and the `NeuralEncoder` interface (`:core:recognition`, an allowed dependency of `:core:data`). The encoder implementation from `:core:ml` is injected through Hilt, so `:core:data` never depends on `:core:ml`. Feature modules cannot share code with each other, so the use cases cannot live in a feature module.
- Alternatives: a new `:core:domain` module. That adds a module the source of truth does not list.

## D-005 Navigation routes live in `:core:ui` (2026-12-18)

- Decision: the `@Serializable` route types from §5.1 live in `:core:ui`. Each feature module exposes a `NavGraphBuilder` extension, and navigation that crosses features goes through callbacks wired in `:app`.
- Reason: feature modules must not depend on each other (§9.2), but they share route types.
- Alternatives: routes in `:app`, which would need features to depend on `:app` (forbidden).

## D-006 Compose BOM 2026.09.00 instead of the newest BOM (2026-12-18)

- Decision: the version catalog pins `androidx.compose:compose-bom` to 2026.09.00 (Compose 1.12.1), not 2026.12.00 or 2026.11.01 (Compose 1.13.x).
- Reason: Compose 1.13.0 and 1.13.1 declare `minCompileSdk` 37 with minor version 1 (`checkGenericDebugAarMetadata` demands compileSdk 37.1). The installed SDK is `platforms;android-37.0`, and AGP 9.5.3 supports API 37. Compose 1.12.1 needs only 37.0. compileSdk and targetSdk are 37.
- Alternatives: install `platforms;android-37.1` on every machine and in CI. Rejected for the prototype because it changes the environment; revisit when the SDK is updated.

## D-007 Kotlin 2.4.21 instead of 2.5.0 (2026-12-18)

- Decision: Kotlin is 2.4.21 (KSP 2.3.16, Hilt 2.61, AGP 9.5.3, Gradle 9.9.4).
- Reason: with Kotlin 2.5.0, `hiltJavaCompile` fails with "Provided Metadata instance has version 2.5.0, while maximum supported version is 2.4.0" because Hilt 2.61 bundles a kotlin-metadata-jvm that reads up to 2.4.0. One attempt at 2.4.21 built cleanly, so the limit is the Hilt compiler, not AGP or KSP. AGP 9.5.3 itself needed no step down; AGP 9 built-in Kotlin works with the Hilt and KSP plugins.
- Alternatives: force a newer `kotlin-metadata-jvm` onto the Hilt annotation processor classpath. More fragile than waiting for a Hilt release.

## D-008 detekt 1.23.8 with syntax-only rules for type-resolution checks (2026-12-18)

- Decision: detekt stays on 1.23.8, the newest stable (2.0 is alpha only). The checks that need type resolution (`UnsafeCallOnNullableType`, `GlobalCoroutineUsage`, `ForbiddenMethodCall`) do not run in plain `detekt`, so equivalents are used: custom rules `NoNonNullAssertion` and `NoRunBlocking` in `:tools:detekt-rules`, and `ForbiddenImport` for `kotlinx.coroutines.GlobalScope`.
- `GlobalScope` is caught by its import only; a fully qualified use is not reported. `ForbiddenImport` now forbids `java.net.*` as a whole (source of truth 22.1); a FileProvider helper that needs `java.net.URI` must use a targeted `@Suppress` with a reason.
- INV-10 (no hard-coded `Text("...")` in feature modules) is a custom detekt rule, `NoHardcodedComposeText`, in the same module, with unit tests. It also flags literals passed as `text =`, `contentDescription =` and `label =` on any call, and literals with escapes; other parameter names are out of scope (see the rule KDoc). It worked on the first attempt, so the Gradle regex fallback was not needed.
- Reason: type resolution with Kotlin 2.4 and AGP 9 is unproven for detekt 1.23.8, and a scratch run showed `!!` was not reported without it.
- Alternatives: detekt 2.0 alpha (not stable).

## D-009 Note: wrapper download fails inside the JVM in this environment (2026-12-18)

- Decision: the Gradle 9.9.4 distribution was installed into `~/.gradle/wrapper/dists` by hand from the verified zip (SHA-256 `b2e94884...f9b`, pinned in `gradle-wrapper.properties`). The committed wrapper is standard.
- Reason: `./gradlew` timed out downloading from the GitHub release redirect when run by the JVM here, while `curl` worked. A normal machine or CI downloads it as usual.
- Alternatives: none needed.

## D-010 MFCC follows python_speech_features conventions (2026-12-18)

- Decision: the Kotlin MFCC matches the `python_speech_features` reference used for the golden data (§25.2 item 2), whose details differ from the wording of §12.1: natural log with a machine-epsilon floor instead of `log(max(e, 1e-10))`, symmetric Hamming window (`numpy.hamming`), power spectrum scaled by 1/NFFT, c0 replaced with the natural log of the frame energy as that library defines it, and CMVN with the population standard deviation.
- Reason: §25.2 requires matching the reference within 1e-3, and the reference is the stronger, checkable contract. The differences do not change the recognition design: every feature is standardised per utterance and compared with DTW.
- Alternatives: write a custom NumPy reference that follows §12.1 literally. That loses the benefit of a well-known third-party reference.

## D-011 The fp32 encoder is not packaged in the generic APK (2026-12-18)

- Decision: only the int8 Whisper tiny encoder is committed and packaged (`app/src/main/assets/models/`). The fp32 encoder is fetched into `models_cache/` with `scripts/fetch_models.sh --with-fp32`, for evaluation and the P2 `snapdragon` flavor. In the generic flavor the NNAPI candidate (which §17 runs with the fp32 model) is skipped, so the generic build runs the encoder on XNNPACK or CPU and the UI says "on this phone".
- Reason: §24 sets a 45 MB APK budget for the generic build; the fp32 model alone is about 33 MB on top of the int8 model and the ONNX Runtime native libraries.
- Alternatives: NNAPI with the int8 model (quality and op support vary by vendor and are unmeasured), or exceeding the APK budget.

## D-012 DTW band follows the diagonal for unequal lengths (2026-12-18)

- Decision: the Sakoe-Chiba band of §13.1 (radius r = max(8, ceil(0.25 x max(n, m)))) is centred on the straight line from the first cell to the last cell, so cell (i, j) is allowed when |j - i x (m - 1) / (n - 1)| <= r. For equal lengths this is exactly the literal |i - j| <= r.
- Reason: with the literal rule, the end cell (n - 1, m - 1) is unreachable whenever the lengths differ by more than r (for example 100 versus 50 frames), so DTW would return infinity for a slow and a fast take of the same phrase. Dysarthric speech varies a lot in speed, so this case is common.
- Edge case: when the centre line climbs more than 2r + 1 columns per row (a very short sequence against a long one), a row's first column is lowered to one column after the previous row's last column so the band stays connected; if the end cell is still outside the band (one frame against a longer sequence) the distance is infinity.
- Alternatives: the literal rule with a widened radius, which changes the cost budget the source of truth set.

## D-013 Design system details: fonts, Robolectric SDK, haptics (2026-12-18)

- Fonts: google/fonts publishes Inter and Noto Sans Tamil only as variable TTFs, so the app bundles the variable fonts and selects weights with `FontVariation.weight` (API 26+). Compose cannot fall back between two bundled families per glyph, so `PuriyumText` and `BilingualText` choose Noto Sans Tamil when a string contains Tamil characters and Inter otherwise. Feature screens use those components instead of raw `Text`. OFL texts are in `core/designsystem/src/main/assets/licences/`.
- Robolectric: Robolectric 4.18.1 does not run SDK 37 on Java 17, so every module with Robolectric tests pins `sdk=35` in `src/test/resources/robolectric.properties`. Production code still compiles and targets API 37.
- Haptics: the dwell-to-select tick uses `HapticFeedbackType.LongPress`, the documented fallback in §6.5, because a softer tick type is not available in the pinned Compose version.
- File naming: four component files that hold a small family of related composables (`Buttons.kt`, `StatTile.kt`, `StageRow.kt`, `CategoryChips.kt`) suppress detekt `MatchingDeclarationName` at file level.
- Alternatives: static font instances generated locally (adds a tool step), Robolectric snapshot builds (not stable).

## D-014 Seed phrase pack has 21 default phrases (2026-12-20)

- Decision: `core/data/src/main/assets/phrases/seed_ta_v1.json` keeps 21 phrases marked `default: true`, matching the table in §8 of the source of truth rather than the prose count "20".
- Reason: the §8 table is the row-by-row specification of the seed pack (6 categories, 37 phrases, 21 defaults).
- Alternatives: drop one default row arbitrarily to match the prose number.

## D-015 SQLCipher 4.22.0 passphrase array retention (2026-12-20)

- Decision: `DataModule.provideDatabase` loads a fresh copy of the database passphrase via `databaseKey.load()` and does not zero that array immediately after constructing `SupportOpenHelperFactory(passphrase)`.
- Reason: `javap` on `sqlcipher-android-4.22.0-runtime.jar` confirmed that `SupportOpenHelperFactory(byte[])` passes the array reference directly to `SupportHelper` and `SQLiteOpenHelper.mPassword` without copying it. Zeroing it immediately would cause SQLCipher to open `puriyum.db` with all-zero bytes.
- Alternatives: fork or reflect into `SQLiteOpenHelper` internals. Rejected as brittle across SQLCipher updates.

## D-016 `SelectionOrigin` interface and `HeadAugmenter` ordering (2026-12-20)

- Decision: `SelectionOrigin` lives in `:core:model` as a `public interface` implemented by `ClickEvent` in `:core:ui`, because `:core:recognition` is pure JVM and cannot depend on `:core:ui`. `HeadAugmenter` applies frame-subset re-pooling, then within-class mixup, then Gaussian noise and L2 re-normalisation.
- Reason: keeping `:core:recognition` Android-free (§9.2) requires sharing the marker interface through `:core:model`. Applying mixup before noise + L2 re-normalisation guarantees unit-norm outputs and consistent noise scale.
- Alternatives: move `SelectionOrigin` to `:core:ui` (would violate `:core:recognition` dependency rules) or add a separate marker module (unnecessary complexity).

## D-017 `TrainingProgress` uses counts instead of a message string (2026-12-20)

- Decision: `TrainingProgress` carries `(stage, fraction, completedItems, totalItems)` instead of the `(stage, fraction, message)` signature sketched in §14.1.
- Reason: INV-10 requires all user-visible text to come from Android string resources (`values/` and `values-ta/`), so `:core:data` emits structured counts and the UI renders localized messages.
- Alternatives: return English strings from `:core:data` (violates INV-10 and breaks Tamil UI).

## D-018 Removal of ONNX Runtime telemetry initializer and WorkManager service allowlist (2026-12-20)

- Decision: `app/src/main/AndroidManifest.xml` removes `ai.onnxruntime.TelemetryInitializer` and `androidx.work.impl.diagnostics.DiagnosticsReceiver` using `tools:node="remove"`. `ExportedComponentScanner` allowlists `androidx.work.impl.background.systemjob.SystemJobService` only when guarded by `android:permission="android.permission.BIND_JOB_SERVICE"`.
- Reason: `javap -c` on `onnxruntime-android` 1.32.0 confirmed `ai.onnxruntime.TelemetryInitializer.onCreate()` instantiates `ai.onnxruntime.telemetry.HttpClient`, which violates INV-07. WorkManager requires `SystemJobService` to remain exported with `BIND_JOB_SERVICE` on API 23+ for daily history retention.
- Alternatives: drop WorkManager and lose scheduled 30-day retention, or allow arbitrary exported services (weakens §22.3).
