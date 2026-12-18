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
