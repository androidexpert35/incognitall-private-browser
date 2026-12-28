# Project guide

## Current baseline

IncognitAll is a privacy-focused Android browser (`com.tony.incognitall`). The app uses Kotlin 2.3.21, Android Gradle Plugin 9.3.1, Jetpack Compose with Material 3 (BOM 2026.05.00), GeckoView, CoreUI 1.2.0, Hilt, coroutines, and Flow. The app targets SDK 36 and supports Android 10 (API 29) and later. The version catalog and Gradle files are authoritative for exact versions and modules.

The Gradle build contains a single module, `:app`. CoreUI is an external dependency. Preferences use DataStore; privacy-related storage also uses the libraries already declared in the version catalog. Do not add a new framework merely because an older document proposes one.

## Repository map

| Path | Purpose |
| --- | --- |
| `app/src/main/java/com/tony/incognitall/domain/` | Domain models, repository contracts, use cases, session policy |
| `app/src/main/java/com/tony/incognitall/data/` | Android/Gecko integrations, storage, repository implementations |
| `app/src/main/java/com/tony/incognitall/presentation/` | Compose screens, ViewModels, navigation, theme |
| `app/src/main/java/com/tony/incognitall/di/` | Hilt modules and bindings |
| `tools/` | Development and verification tooling |
| `docs/AI/` | Current shared agent instructions and technical guides |
| `ROADMAP.md` | Product promise, protection modes, and planned work |

## Working rules

- Read the relevant source and tests before editing. Follow actual public APIs and established feature structure when an example in these guides is stale.
- Keep changes scoped to the request. Surface a material conflict between instructions and code rather than silently broadening the task.
- Respect clean architecture and the existing Hilt graph. Prefer constructor injection; use cases remain ordinary Kotlin classes even when Hilt constructs them.
- Use the project libraries and patterns already present. Add dependencies only when needed for the requested feature.
- Update the affected guide in `docs/AI/` if a deliberate change alters a standing rule.

## Work package handoff

For delegated coding, define file ownership and acceptance criteria before work starts. Implement only the assigned package, inspect its callers, and report any conflict or ambiguous requirement to the reviewer. Do not commit, push, or rewrite Git history unless explicitly assigned. Report changed paths, behavior, relevant Gradle/test commands and their results, and any remaining risk. The primary agent reviews delegated changes before reporting completion.

## Known drift

Some existing ViewModels depend directly on infrastructure; do not copy that coupling into new code without a concrete reason.
