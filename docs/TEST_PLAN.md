# Manual Device Test Plan

Device checklist from `PURIYUM_SOURCE_OF_TRUTH.md` section 25.5. Run on a real Android phone (first target: Samsung Galaxy F15, Android 14). Record pass/fail, date, device model, OS version and any issues found.

## Test session info

- Device model: ______________________
- Android version: ___________________
- App version / APK: `0.1.0-prototype` (generic)
- Date: ______________________________
- Tester: ____________________________
- Airplane mode ON for entire test: `[ ] Yes`

## 1. Install and airplane mode

- [ ] Turn on airplane mode and confirm Wi-Fi and mobile data are off.
- [ ] Install APK via `adb install -r app/build/outputs/apk/generic/debug/app-generic-debug.apk`.
- [ ] Confirm app launches cleanly to the Welcome screen (cold start time noted in `docs/PERFORMANCE.md`).
- [ ] Confirm Android app info lists only Microphone and Vibrate permissions (no Internet permission).

## 2. Permissions

- [ ] Deny microphone permission when first prompted; confirm the rationale card and "Open settings" button appear without crashing.
- [ ] Grant microphone permission; confirm recording can begin immediately.
- [ ] Background the app while recording; confirm microphone indicator turns off immediately (INV-08).

## 3. Onboarding with 10 phrases

- [ ] On Welcome, switch language between Tamil and English and confirm text updates immediately.
- [ ] On Consent, confirm Continue stays disabled until the consent checkbox is checked.
- [ ] Select "Myself", "With therapist" or "With family", optionally enter a name, and continue.
- [ ] On ChoosePhrases, pick 10 phrases including at least 1 medicine/critical phrase.
- [ ] On Record, record 2 takes for each of the 10 phrases. Confirm take quality warnings fire on silence or very loud input.
- [ ] On Learning, confirm progress advances through all 4 stages offline with airplane mode still on.
- [ ] Record total training time in `docs/PERFORMANCE.md`.
- [ ] Confirm Learning copy says "on this phone" (not "on the AI chip") on the `generic` build (INV-09).

## 4. Quick test

- [ ] Complete all 5 QuickTest prompts.
- [ ] Confirm matched/missed feedback displays correctly and finishes to Speak home.

## 5. Recognition: 20 quiet + 20 noisy

### Quiet room (20 trials)

- [ ] Say 20 enrolled phrases in a quiet room (include at least 2 critical phrases).
- [ ] Count: Confident = ___ / 20, Ambiguous (DidYouMean) = ___ / 20, Reject (NotSure) = ___ / 20, Correct top-1 = ___ / 20.
- [ ] Confirm no audio plays automatically before a user tap (INV-01).
- [ ] Confirm Reject stays silent and opens Not sure (INV-03).

### Noisy room with TV on (20 trials)

- [ ] Say 20 enrolled phrases with a TV playing at normal room volume nearby.
- [ ] Count: Confident = ___ / 20, Ambiguous (DidYouMean) = ___ / 20, Reject (NotSure) = ___ / 20, Correct top-1 = ___ / 20.
- [ ] Say 3 random non-enrolled utterances; confirm Puriyum stays quiet or asks rather than speaking a wrong guess.

## 6. Medicine / safety flow (INV-02)

- [ ] Trigger a critical phrase via **voice recognition** (HeardYou -> Say it); confirm Medicine check opens before speaking.
- [ ] Tap "No, go back"; confirm nothing is spoken.
- [ ] Trigger a critical phrase from the **Quick Phrase Board**; confirm Medicine check opens before speaking.
- [ ] Trigger a critical phrase from **History replay**; confirm Medicine check opens before speaking.
- [ ] Tap "Yes, say it" on Medicine check; confirm the phrase is spoken clearly at calm speed (0.9x).

## 7. Quick Phrase Board

- [ ] Open the Phrase Board and filter by category chips.
- [ ] Tap a non-critical phrase; confirm it speaks immediately.
- [ ] Enable dwell-to-select in Caregiver settings; confirm holding a phrase triggers haptic feedback and selects it.

## 8. History

- [ ] Open History and confirm spoken, confirmed, board and stayed-quiet entries appear accurately under Today.
- [ ] Confirm the 30-day auto-delete notice is visible.
- [ ] Replay one non-critical phrase (speaks) and one critical phrase (opens Medicine check first).

## 9. Conversation and live captions

- [ ] Open Conversation screen; confirm spoken phrase appears with "you confirmed" label.
- [ ] Toggle "Show them" and confirm text rotates 180 degrees for the listener.
- [ ] Test quick replies (Yes, No, Please wait, Thank you).
- [ ] Test live captions with the offline Tamil speech pack installed (or confirm the honest missing-pack help card appears if not installed).
- [ ] Leave the screen or press Home; confirm live caption listening stops (INV-08).

## 10. Caregiver mode and On-device AI panel

- [ ] Open Caregiver tools from Privacy, create a 4-digit PIN, and confirm unlock works.
- [ ] Enter a wrong PIN repeatedly and verify lockout countdown works.
- [ ] Verify dashboard stats, weak phrase list and 7-day chart render with real data.
- [ ] Teach 1 new phrase (2 takes) and confirm model retrains offline; record incremental retrain time.
- [ ] Add 1 family-only word and verify it can be recognized or played from the board.
- [ ] Open the On-device AI panel from Privacy; record active execution provider, last encode time and latency ring buffer values in `docs/PERFORMANCE.md`.

## 11. Export / import between two phones

- [ ] In Caregiver mode on Phone A, tap "Move model to another phone" and record the 6-digit pairing code.
- [ ] Share the generated `.puriyum` file offline (for example Quick Share / Bluetooth / USB cable) to Phone B.
- [ ] On Phone B (Welcome -> "I already have a voice model" or Privacy -> Import), select the `.puriyum` file.
- [ ] Test a wrong 6-digit code; confirm import fails cleanly with an error message.
- [ ] Enter the correct 6-digit code; confirm phrases and takes import, model retrains, and recognition works on Phone B.

## 12. Battery drop (15 min of use)

- [ ] Note starting battery %: _____ % (screen brightness ~50%, airplane mode ON).
- [ ] Use the app actively for 15 minutes (board, recognition attempts, conversation screen, caregiver review).
- [ ] Note ending battery %: _____ %. Drop: _____ %.
- [ ] Note whether phone felt warm or hot during training or repeated recognition.

## 13. Privacy proof and Delete everything (INV-06)

- [ ] Open Privacy -> "See proof"; confirm Android reports no network permissions.
- [ ] Confirm recordings count and model version match current data.
- [ ] Tap "Delete everything", confirm the dialog, and verify the app returns to Welcome.
- [ ] Relaunch the app; confirm it opens to Welcome with no phrases, history, PIN or voice model remaining.
