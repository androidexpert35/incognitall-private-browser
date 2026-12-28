# Architecture and data

## Layer boundaries

- **Domain:** keep business models, repository contracts, policies, and use cases free of Android and Gecko types. A use case exposes one focused operation, usually `operator fun invoke`, and depends on domain contracts.
- **Data:** own Android, GeckoView, network, storage, and callback APIs. Implement domain repositories here. Map framework data into domain models at the boundary. Wrap fallible repository operations in CoreUI `Resource<T>` with a suitable `ResourceError`; do not leak framework exceptions into presentation. Preserve coroutine cancellation when catching failures.
- **Presentation:** ViewModels coordinate use cases and expose one-way screen state. Compose renders immutable state and sends user events upward. Avoid adding new direct references to data implementations in ViewModels.

Existing exceptions are evidence of project evolution, not templates to reproduce. If a task touches a conflicting path, inspect callers and tests before deciding whether a local fix or a separate migration is appropriate.

## Dependency injection

The app uses Hilt: `IncognitAllApp` has `@HiltAndroidApp`, activities use `@AndroidEntryPoint`, ViewModels use `@HiltViewModel`, and bindings live in `di/`. Prefer constructor injection. Long-lived browser services belong in the existing Hilt graph. Domain use cases need no Android framework imports or direct knowledge of DI. `CoreUiStringProvider.init(this)` runs in `IncognitAllApp.onCreate()` before ViewModels are created.

## Coroutines and callback APIs

- Use structured scopes (`viewModelScope`, lifecycle scopes, or an explicitly owned service scope). No `GlobalScope`.
- Inject dispatchers at the layer boundary; do not hardcode `Dispatchers.IO` inside repositories. Cancellation must propagate.
- Compose related domain flows into one screen snapshot with `combine` where appropriate.
- Wrap Android or third-party register/unregister callbacks in `callbackFlow`; emit the current value when available, use `trySend` in callbacks, and clean up with `awaitClose`. Collect in an owned scope so cancellation unregisters listeners. Do not replace a push callback with a polling loop.

For callbacks whose registration can fail, close the flow or return the repository's `Resource.Error` as appropriate. GeckoView delegates and browser events require careful ownership: one `GeckoSession`/view lifecycle, cleanup on cancellation and session exit, and no framework objects in domain state.

## Data, storage, and browser engine

- Keep low-level storage keys, database names, and protocol constants close to their data source. Map source records to domain types explicitly.
- Never persist private browsing state by default. Settings and intentional durable data must have clear ownership and cleanup rules.
- GeckoView is the current embedded engine. `BrowserEngine` is the domain-facing contract; `GeckoViewBrowserEngine` and delegates are implementation details. Do not introduce Android `WebView` APIs based on the old guidelines.
- Avoid recreating browser sessions on Compose recomposition. Browser state crossing the data boundary must use domain models or `Resource<T>`, not Gecko types.
- Keep extension message contracts and privacy controls consistent with the implemented engine; consult source and feature documentation in the [project README](../../README.md) before changing them.

## File organization

Prefer one public type per Kotlin file. Keep feature ViewModels and their state/event/effect types together under `presentation/viewmodel/<feature>/`; screens and reusable components belong under `presentation/screen/<feature>/components/` or the shared screen area. Put cross-feature navigation definitions under `presentation/navigation/`. Follow the current package layout for the file being changed; do not move unrelated code just to match a diagram.
