# `:core:model` (pure JVM)

## Purpose

Value types shared by every module.

## Public API

Implemented: `PhraseId`, `TakeId`, `Phrase`, `PhraseSource`, `Category`, `Take`, `TakeOrigin`, `Source`, `Outcome`, `HistoryEvent`, `Candidate`, `RejectReason`, `GateDecision`, `MatchStrength` (thresholds 0.60 and 0.30), `ExecutionProvider`, `AcceleratorInfo` (INV-09), `PhraseQuality`, `PhraseQualityStatus`, `WeakReason`, `VoiceModelInfo`, `SetupBy`, `UiLanguage`, `VoiceOutput`.

## Dependencies

None.

## Notes

Explicit API mode is on. No Android dependency is allowed (checked by `verifyModuleDependencies`).
