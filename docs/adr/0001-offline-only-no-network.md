# ADR-0001: Offline-only architecture with no network permissions

## Status

Accepted

## Date

2026-12-18

## Context

Puriyum processes sensitive voice recordings from stroke survivors and people with cerebral palsy or Parkinson's disease. Users must be able to trust that their voice never leaves the phone, even when used at a pharmacy counter, clinic or home without internet access. Competition judging and privacy review also require verifiable proof rather than policy promises.

## Decision

Puriyum has zero network access by design (INV-04, INV-07):

- `app/src/main/AndroidManifest.xml` explicitly removes `android.permission.INTERNET`, `android.permission.ACCESS_NETWORK_STATE` and `android.permission.ACCESS_WIFI_STATE` using `tools:node="remove"`.
- `app/src/main/AndroidManifest.xml` sets `android:allowBackup="false"`, `android:fullBackupContent="false"` and `android:usesCleartextTraffic="false"`.
- `build-logic` wires `verifyNoNetworkPermissions` into both `check` and `assemble` tasks so any merged manifest containing a network permission fails the build.
- `config/detekt/detekt.yml` forbids imports of `java.net.*`, `javax.net.*`, `okhttp3.*` and `retrofit2.*` (with `FileProvider` helpers requiring a targeted `@Suppress` only if needed).
- Model transfer between phones uses encrypted local `.puriyum` files via the Android share sheet (and P2 QR streams later), never a server.

## Consequences

- **Positive**: Privacy claim is provably enforced at build time and visible in Android app settings. Works identically in airplane mode and areas with poor connectivity. Eliminates cloud hosting cost, account management and remote data breach risk.
- **Negative**: No remote crash reporting, analytics or OTA model updates. Tamil TTS voices and live-caption speech packs must be installed separately by the user through Android system settings. Third-party libraries that silently add network permissions or telemetry initializers must be audited and stripped (see [ADR-0005](0005-ort-telemetry-removal-and-d011-int8-packaging.md)).

## Alternatives

- **Optional cloud sync with consent toggle**: Rejected because it requires declaring `INTERNET` in the manifest, weakening the absolute offline guarantee and introducing server/compliance burden.
- **Runtime offline toggle only**: Rejected because Android still grants `INTERNET` permission at install time, so evaluators and users cannot verify that nothing leaves the device.
