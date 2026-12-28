# Content blocking

How the built-in WebExtension and the native code block ads, cookie notices, popups and redirects.

## Cookie Consent Suppression WebExtension

The built-in GeckoView extension still lives under [`app/src/main/assets/farbling_extension`](../app/src/main/assets/farbling_extension), but cookie-consent suppression is now split into its own assets and message namespace instead of sharing the ad cosmetic script. The execution order is intentional: `tcf-stub.js` is the first content script in `manifest.json`, and the background script also attempts a `browser.contentScripts.register(..., world: "MAIN")` registration for the same stub. If MAIN-world registration is unavailable, the manifest fallback injects the same stub through a `<script>` tag at `document_start`.

The filter lists for ads and for cookie notices are kept apart, because each has its own switch and cookie notices stay visible on allowlisted sites. `BlocklistRepositoryImpl` loads the lists into `ExtensionRulesHolder`, and `CookieConsentController` sends them to the extension as text, once for each load and each time the extension connects. In the extension, `network-filter.js` decides which requests are refused, `cosmetic-filter.js` finds the elements to hide, and `content-blocker.js` applies both. Styles are inserted by the browser (`tabs.insertCSS`), so a page can neither refuse nor find them. `cosmetic.js` reports the classes and ids of the page, so each page gets only the selectors it needs. `cookie-heuristic.js` answers notices the lists miss, but leaves alone those that offer a subscription instead of a refusal.

The default allowlist is in `cookie-allowlist.json`. The matching has its own tests in [`tools/extension-tests`](../tools/extension-tests/README.md).

### Native Message Contract

- Android -> extension:
  - `content-blocker/rules`: one kind of list (`adNetwork`, `cookieNetwork`, `adCosmetic`, `cookieCosmetic`) as text.
  - `content-blocker/state`: whether ads and trackers are blocked.
  - `cookie-consent/update-state`: global enable flag and allowlist snapshots.
- Extension -> Android:
  - `content-blocker/blocked`: how many requests were refused, without their addresses.
  - `cookie-consent/request-state`: requests a replay of the latest cookie-consent config.

### Integration Points

- [`GeckoViewBrowserEngine.kt`](../app/src/main/java/com/tony/incognitall/data/browser/GeckoViewBrowserEngine.kt) still owns session lifecycle, popup blocking, and page delegates, but it now delegates all extension transport to [`CookieConsentController.kt`](../app/src/main/java/com/tony/incognitall/data/browser/CookieConsentController.kt).
- [`BlocklistRepositoryImpl.kt`](../app/src/main/java/com/tony/incognitall/data/blocklist/BlocklistRepositoryImpl.kt) separates the rules of the cookie lists from those of EasyList and EasyPrivacy.

## Redirect And Popup Blocking

[`RedirectBlocker.kt`](../app/src/main/java/com/tony/incognitall/data/browser/RedirectBlocker.kt) is the native-side policy owner for popup denial, redirect suppression, and the no-cache loop mitigation. It is constructed once with the shared [`AdblockEngine.kt`](../app/src/main/java/com/tony/incognitall/data/blocklist/AdblockEngine.kt) and reuses the existing built-in extension transport by calling `CookieConsentController.pushExtensionMessage(...)`. `GeckoViewBrowserEngine.buildSessionFlow(...)` now consults `redirectBlocker.shouldDenyLoadRequest(...)` from `NavigationDelegate.onLoadRequest`, forwards every committed URL through `redirectBlocker.onLocationCommitted(...)`, and creates a fresh unopened `GeckoSession` from `onNewSession(...)` only when the blocker has pre-authorized that popup/new-tab request. The session-scoped redirect suppression map is kept entirely in-memory and is cleared on engine destroy.

Some ad scripts open the tapped link in a new tab and send the page behind it to an ad. For 5 seconds after a page opened a tab, `RedirectBlocker` refuses to let that page go to another site, unless the user touched a link to it (redirects included), typed the address, or the site is in the popup allowlist. This also stops a button or form that leads to another site in those seconds, because it cannot be told from a script. Tabs opened for a sign-in or payment site do not start this limit. Going back from the first page of a tab closes it and returns to the tab that opened it. Back skips the pages the user never touched, so a page that forwards by itself cannot trap it.

### Message Contract

- Android -> extension:
  - `redirect-blocker/config`: popup allowlist domains, video-player domains, suppression TTL.
- Extension -> Android:
  - `redirect-blocker/gesture`: trusted gesture token emitted by `gesture-tracker.js` after a validated `pointerdown`.
  - `redirect-blocker/chain-detected`: 3+ cross-domain top-level hops inside the background chain tracker window. Not connected: it could break signing in with another site.

`gesture-tracker.js` runs at `document_start`, injects its main-world overrides, and forwards gesture telemetry through `browser.runtime.sendMessage(...)`; `background.js` bridges those messages to the existing native port. `redirect-chain-tracker.js` listens to `webNavigation` and `webRequest` in the same background page and marks suspicious redirect bursts without introducing a second extension or a second filter-list source of truth.

### Filter-List Interaction

This feature does not fetch or own filter lists. Redirect classification still comes from the ad-blocker subsystem’s EasyList / EasyPrivacy snapshot through `AdblockEngine.shouldBlock(...)` and the already-shipped `network_rules` extension message. The only new shipped assets are the popup and video-player allowlists under [`app/src/main/assets/farbling_extension`](../app/src/main/assets/farbling_extension), which are local policy files and not independently updated at runtime.
