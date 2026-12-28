# Quality and privacy

## Documentation and tests

- Give public classes, interfaces, functions, and properties useful KDoc. Lead with business purpose. Use `@property` for constructor properties, `@param` for other parameters, `@return` for non-`Unit` results, and `@throws` only for declared exceptional behavior. Explain why in inline comments; avoid narrating obvious code.
- New non-trivial logic needs meaningful tests. Prioritize use cases, ViewModels, policy decisions, and failure/cancellation paths. Use the test dependencies actually configured in the module: JUnit 4, Truth, coroutine test tools, and suitable fakes. Add MockK or Turbine only when justified by a test.
- Run the narrowest relevant Gradle build/test task after implementation, then expand only if a remaining risk requires it. Record a build limitation rather than claiming tests passed.

## Privacy and security

- The browser starts private. Do not persist history, cookies, cache, URLs, titles, queries, page content, or session residue beyond the documented settings and session lifecycle. The one exception is favourites: the address and title of a page the user explicitly saves, encrypted with a Keystore key and kept after a wipe.
- No analytics or telemetry without explicit product approval and user disclosure. Do not log private browsing content in production; prefer removing sensitive logs entirely. A debug guard alone is insufficient if logs can expose user data unexpectedly.
- Store sensitive durable data with the project's existing encryption/Keystore approach. Never write it to plain preferences or ad hoc temporary exports.
- Keep GeckoView permission requests, site storage, cookie policies, and secure-exit cleanup explicit. Handle denied permissions and cleanup failures without a crash or silent success claim.
- Avoid unnecessary Android permissions and do not expose a JavaScript bridge without a reviewed, minimal contract.
- Follow the privacy promise in the [roadmap](../../ROADMAP.md): never claim the app leaves no traces or is RAM-only.

## Risky code

Besides the areas general agent rules already treat as risky, code changes to these parts of IncognitAll always need the high-risk review level:

- data wiping and the session lifecycle;
- Gecko preferences and runtime settings, protection levels, and anything that writes to disk.

Changes to comments or docs alone do not count.

## Patterns to avoid

No `!!`, `GlobalScope`, framework types in domain models, manually paired callback registration without `callbackFlow`, polling a callback-backed API, mutable collections in UI state, route string concatenation, XML/DataBinding for new screens, or unreviewed dependencies. Use safe calls, structured coroutines, domain mapping, immutable UI types, typed routes, Compose, and the existing library stack.

CoreUI-specific constraints in [CoreUI section 14](CoreUI-Usage.md) also apply. If a rule conflicts with a live API or an existing path, inspect the actual code and surface the conflict before changing unrelated behavior.
