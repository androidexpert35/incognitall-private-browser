# UI, state, and navigation

## State flow

Feature ViewModels use CoreUI `BaseViewModel<UI_TYPE, UI_EVENT, UI_EFFECT>`. Expose immutable UI state; send user intents through `onEvent`/`handleEvent`; use one-shot effects for transient actions rather than storing them in screen state. Use `launchUiStateUpdate` for suitable async `Resource<T>` fetches and CoreUI's error mapping. Read [CoreUI sections 8 and 13](CoreUI-Usage.md) before changing these APIs.

Use `@Immutable` UI models and `ImmutableList`/`ImmutableMap` for collection state. Combine related flows in the ViewModel. Collect with lifecycle-aware Compose APIs. Keep business logic out of Composables and do not expose mutable flows to the UI.

## Screens and components

Use CoreUI `AppBaseScreen` for screens that fit its loading/content/error policy; consult its actual signature and current screen examples before refactoring a browser surface with custom overlays. Prefer a single public screen entry point and private stateless content; place reusable controls in separate component files. Use stable keys in lazy lists. Use `Column` with scrolling for short fixed layouts. Hoist state and callbacks where it simplifies recomposition. Provide light and dark previews for substantial reusable UI components.

Keep animation durations in the existing `presentation/ui/theme/Motion.kt` when a shared timing token fits. Follow [the theme guide](THEME_GUIDE.md), then verify current values in `Color.kt`, `Theme.kt`, and `Type.kt`.

## Navigation and strings

Keep typed route definitions in `presentation/navigation/AppRoutes.kt` and graph registration in the existing navigation setup. Use CoreUI navigation helpers instead of constructing route strings or passing `NavController` into a ViewModel. Read [CoreUI section 9](CoreUI-Usage.md) before editing routes.

CoreUI keeps a navigation command for 30 seconds and delivers it only while the activity is resumed. A command that follows slow work can therefore expire while the user is in another app: keep the outcome in the screen state and let the destination navigate when it is in front, as `LeaveFinishedGuide` does.

Put user-facing Compose text in string resources and resolve with `stringResource()`. ViewModels use an injected `StringResolver`; domain logic must not depend on Android string resources. Never hardcode user-visible English in production Kotlin files. Read [CoreUI section 11](CoreUI-Usage.md) for resolver behavior and tests.

### Translations

The app is in English (`values`), Italian (`values-it`), Spanish (`values-es`) and Brazilian Portuguese (`values-pt`). A new string goes in all four files, unless it is a proper name or a symbol: then mark it `translatable="false"` in `values` only. Write what a native speaker would say, not a literal translation, and keep the text about as long as the English one: labels, tiles and buttons must stay on one line, and other texts on the same number of lines. Reuse the terms already in the file, such as the names of the levels. Do not build a sentence from pieces whose gender or number can change; use `plurals` for counts, with a `many` quantity in the three translations.

### Screen transitions and back

`presentation/navigation/ScreenTransitions.kt` chooses the movement between two destinations (`screenMovement`) and holds the transitions, dimming and corners; `AppNavigation.kt` only wires them to the `NavHost`. It must wire the `predictivePop*` ones too: Navigation 2.10 gives the back gesture its own transitions and shrinks the screen when they are left out (`BackGestureDeviceTest`). The tab switcher moves only its list (`tabsMotion`), and stays still below a settings page that rises over it. Timings are in `Motion.kt`. Every movement must follow the destination's own transition, because the `NavHost` drives it from the back gesture (`android:enableOnBackInvokedCallback`, Android 14 and later).

The browser is not inside its destination: `BrowserLayer` keeps it below the `NavHost`, and `browserCover` blocks it while another screen covers it. Keep it composed before the `NavHost`, as the order of the back handlers depends on it. A sheet that opens a settings page stays while it slides down (`HideWhenLeaving`); prompts and other sheets wait for the browser to be in front.

### Introductory guide

`GuideScreen` shows once, on the first run, as an overlay that `AppNavigation` composes above the `NavHost`; `guide_completed` in DataStore remembers it and a wipe keeps it. The settings open it again as the destination `settingsGuide`, with a ViewModel of its own. The choices are a draft until the last page. If the session is still starting, the overlay steps aside (`GuideUiState.coversBrowser`), because the browser shows the progress of the startup and its Retry.

## Images

Check the existing image pipeline before adding one. If Coil is introduced for favicons or remote images, provide placeholders, an error state, and a meaningful content description (or `null` when decorative). Avoid parsing page HTML or decoding images on the main thread.
