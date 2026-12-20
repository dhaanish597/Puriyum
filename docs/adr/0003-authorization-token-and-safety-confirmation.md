# ADR-0003: Authorization token and mandatory safety confirmation for speech output

## Status

Accepted

## Date

2026-12-20

## Context

In assistive communication for dysarthria, speaking a wrong phrase out loud causes embarrassment and confusion. Speaking a wrong medicine, pain or emergency phrase out loud at a pharmacy or hospital can cause real harm. A UI-only convention ("remember to check `phrase.critical` before calling TTS") is easy to break when new entry points such as Phrase Board, Quick Reply or History replay are added.

## Decision

Enforce INV-01 and INV-02 in the Kotlin type system (`core/recognition/src/main/kotlin/app/puriyum/core/recognition/SpeakAuthorization.kt`):

- `SpeechOutput.speak()` accepts only a `SpeakAuthorization` instance.
- `SpeakAuthorization` has a `private constructor` and an `internal companion object` factory, so neither feature modules nor recognition outputs can construct it directly.
- Creating a `UserSelection` or `UserTap` requires a `SelectionOrigin` token (`ClickEvent` in `:core:ui`), which is only created inside UI click handlers (D-016).
- `SelectionAuthorizer.authorize(selection, phrase, source)` checks `phrase.critical`. Non-critical phrases receive `Authorized(SpeakAuthorization)`. Critical phrases always receive `NeedsSafetyConfirmation(PendingSafetyConfirmation)`, regardless of `Source` (voice, board, quick reply or history replay).
- Only `PendingSafetyConfirmation.confirm(tap: UserTap)` upgrades a pending critical phrase to a `SpeakAuthorization` on the Medicine check screen. `PendingSafetyHolder` carries the pending handle across navigation in `:feature:speak`.
- `AndroidTtsEngine` in `:core:speech` is `internal` so callers cannot bypass `SpeechOutput`.

## Consequences

- **Positive**: It is a compile-time error (and blocked in JVM bytecode visibility) for the recogniser or confidence gate to speak automatically. Every entry point for critical phrases enforces the second "Yes, say it" confirmation. Covered by automated tests (`SpeakAuthorizationTest`, `GateNeverSpeaksTest`, `SafetyConfirmationTest`).
- **Negative**: Adds slight boilerplate when wiring new UI actions that speak, and requires routing cross-feature replays (such as critical History items) through `PendingSafetyHolder` and the Medicine check screen.

## Alternatives

- **Boolean flag `confirmed: Boolean` on `speak()`**: Rejected because any caller can pass `true` accidentally or bypass the Medicine check screen.
- **UI-level check only**: Rejected because a future screen or helper calling TTS directly could skip safety confirmation.
