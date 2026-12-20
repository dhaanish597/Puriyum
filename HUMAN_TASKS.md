# Human tasks

Ordered list of tasks that only Dhaanish can perform (`PURIYUM_SOURCE_OF_TRUTH.md` section 31).

1. **Connect a phone and install the APK**
   - Connect the Samsung Galaxy F15 (or another Android 8.0+ test phone) with USB debugging enabled.
   - Build and install the debug APK:
     ```bash
     export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
     export ANDROID_HOME=$HOME/Library/Android/sdk
     ./gradlew assembleGenericDebug
     adb install -r app/build/outputs/apk/generic/debug/app-generic-debug.apk
     ```

2. **Install offline Tamil TTS and speech packs on the phone**
   - Open Settings -> System -> Languages -> Text-to-speech (Google "Speech Recognition & Synthesis") and download Tamil voice data.
   - Open On-device speech recognition and download the offline Tamil speech pack for live captions if supported on the device.

3. **Run native-speaker Tamil string review**
   - Review every Tamil string listed in [docs/TRANSLATIONS_TO_REVIEW.md](docs/TRANSLATIONS_TO_REVIEW.md) against `PURIYUM_SOURCE_OF_TRUTH.md` Appendix A.
   - Also review `core/data/src/main/assets/phrases/seed_ta_v1.json` for natural spoken Tamil.
   - Record approved edits for a follow-up PR/commit.

4. **Run the manual device test plan**
   - Walk through [docs/TEST_PLAN.md](docs/TEST_PLAN.md) with airplane mode ON throughout.
   - Record real measured timings (cold start, training, incremental retrain, encode/recognition latencies, 15 min battery drop, active execution provider) in [docs/PERFORMANCE.md](docs/PERFORMANCE.md).
   - Note any bugs or UX issues found during testing.

5. **Capture real screenshots and demo video**
   - Take real screenshots from the test phone and save a combined strip at `docs/images/screens.png` (update [README.md](README.md) to display it). Do not use mock screenshots.
   - Record the 2 to 3 minute demo video following `PURIYUM_SOURCE_OF_TRUTH.md` section 32.2 (with airplane mode visible in the status bar).

6. **Configure release signing locally**
   - Generate or locate your release keystore (for example `~/.puriyum/release.jks`).
   - Add these properties to `~/.gradle/gradle.properties` (never commit them to the repo):
     - `PURIYUM_RELEASE_STORE_FILE`
     - `PURIYUM_RELEASE_STORE_PASSWORD`
     - `PURIYUM_RELEASE_KEY_ALIAS`
     - `PURIYUM_RELEASE_KEY_PASSWORD`
   - Rebuild `./gradlew assembleGenericRelease` so the release APK is signed with the real key instead of the debug fallback.

7. **Create the GitHub repository and push when ready**
   - Create the repository on GitHub and push `main`.
   - Note: the GitHub Actions workflow is committed at [`.github/workflows/ci.yml`](.github/workflows/ci.yml) and has **not yet run** because there is no remote yet. Confirm the first CI run turns green after pushing.
   - Attach the signed release APK as GitHub Release `v0.1.0-prototype` if submitting publicly.

8. **Real-user testing (consent required)**
   - Any evaluation with dysarthric speakers must use informed consent. Never record anyone without it.
   - Update [docs/EVALUATION.md](docs/EVALUATION.md) once real consented datasets are measured.
