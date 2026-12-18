# `:tools:detekt-rules` (pure JVM, detekt plugin)

## Purpose

Custom detekt rules that the standard rule sets cannot express without type resolution.

## Public API

Implemented: `NoHardcodedComposeText` (INV-10, applied to feature modules), `NoNonNullAssertion`, `NoRunBlocking` (tests excluded). Registered by `PuriyumRuleSetProvider` under the rule set id `puriyum`.

## Dependencies

detekt API (compile only). Every other module loads this module through `detektPlugins`.

## Notes

Each rule has unit tests with violating and accepted snippets. The configuration is in `config/detekt/detekt.yml`.
