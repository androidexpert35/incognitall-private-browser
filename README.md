<p align="center">
  <img src="docs/images/banner.png" alt="IncognitAll: private session, every time. A private-only browser for Android." width="100%">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-FF7D59?style=flat-square&labelColor=181411" alt="Android 10 or later">
  <img src="https://img.shields.io/badge/Engine-GeckoView-A8D3E1?style=flat-square&labelColor=181411" alt="GeckoView engine">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-F2EAE4?style=flat-square&labelColor=181411" alt="Kotlin and Jetpack Compose">
  <img src="https://img.shields.io/badge/Status-in%20development-E8C07A?style=flat-square&labelColor=181411" alt="In development">
</p>

**Most browsers have a private mode. IncognitAll has nothing else.** There is no history to clear and no "normal" window to open by mistake. You browse, you leave, and the session is wiped.

<p align="center">
  <a href="#what-you-get">Features</a> ·
  <a href="#pick-your-level">Protection levels</a> ·
  <a href="#what-happens-when-you-wipe">The wipe</a> ·
  <a href="#what-it-cannot-do">Limits</a> ·
  <a href="#build-it">Build</a>
</p>

---

<table>
  <tr>
    <td width="25%"><img src="docs/images/new-tab.png" alt="New tab screen with favourites and the Wipe button"></td>
    <td width="25%"><img src="docs/images/shields.png" alt="The six active protections for the open site"></td>
    <td width="25%"><img src="docs/images/level.png" alt="Choosing the Hardened protection level"></td>
    <td width="25%"><img src="docs/images/tabs.png" alt="List of open tabs"></td>
  </tr>
  <tr>
    <td align="center"><b>Start clean</b></td>
    <td align="center"><b>See what protects you</b></td>
    <td align="center"><b>Choose how strict</b></td>
    <td align="center"><b>Keep tabs in reach</b></td>
  </tr>
</table>

## What you get

🔥 **One button to end it all.** Wipe sits in the middle of the bar. Tap it and confirm, or hold it to wipe at once. Forget to, and the app does it for you after you leave.

🛡️ **Ads and trackers blocked.** The app downloads EasyList and EasyPrivacy, and refuses matching requests before they leave your phone.

🍪 **Fewer cookie banners.** Notices are hidden or answered with a refusal where the site allows one. Third-party tracking cookies are blocked.

🚫 **No surprise popups.** Popups and redirects you did not ask for are stopped.

🔒 **HTTPS only, encrypted DNS.** Every page loads over HTTPS, and site names are looked up through DNS over HTTPS.

🕶️ **Hidden from other eyes.** Screenshots are blocked, and the app's content does not show in the recent apps list.

⭐ **Favourites that stay private.** Save the pages you want to keep. They are encrypted with a key in the Android Keystore, and they are the only browsing data a wipe leaves behind.

📭 **No account, no analytics.** Gecko's telemetry and crash reports are off too.

You also get find in page, desktop site, adjustable text size, reopening a closed tab, and a choice of search engine, with DuckDuckGo as the default.

## Pick your level

One choice sets everything. Change it when the moment calls for it.

| | 🌤️ Daily | 🔐 Hardened | 🧊 Ultra |
| --- | :---: | :---: | :---: |
| **Made for** | Everyday browsing | Sensitive browsing | One thing, then gone |
| JavaScript | On | On | On, can be turned off |
| Third-party cookies | Trackers blocked¹ | All blocked | All blocked |
| Ads and trackers | Blocked¹ | Blocked | Blocked |
| Fingerprint protection | Basic | Full | Full |
| WebRTC | On | Off | Off |
| WebGL and Web Audio | On | On | Off |
| Tabs | Many | Many | One |
| **Wipe after you leave¹** | **5 minutes** | **1 minute** | **At once** |

¹ Default, adjustable in the settings.

The stricter the level, the more sites may break. That is the trade, and the app tells you so.

## What happens when you wipe

```mermaid
flowchart LR
    A([🔥 Wipe]) --> B[Close tabs,<br>clear clipboard]
    B --> C[Destroy the<br>session key]
    C --> D[Clear and stop<br>the engine]
    D --> E[Delete the<br>profile]
    E --> F([Clean<br>start])
```

If the app is killed halfway, the next start finishes the cleanup before you can browse.

While a session is open, the disk cache is off and private media is buffered in memory. What sites store goes through Gecko's private mode, which encrypts it with keys kept only in memory.

## What it cannot do

A privacy app should be clear about its limits. IncognitAll **cannot**:

- hide your activity from your internet provider or from the sites you visit. It is not a VPN and it is not Tor;
- remove Android's own record that you used the app;
- protect an open app from someone who analyses the phone's memory.

DNS lookups currently go to Cloudflare, the only provider for now. The app has not had an external security audit.

## Under the hood

IncognitAll runs on **[GeckoView](https://mozilla.github.io/geckoview/)**, Mozilla's engine for Android, not on the system WebView. A weekly check compares the pinned version with Mozilla's stable release.

```mermaid
flowchart TB
    UI["<b>presentation</b><br>Jetpack Compose · ViewModels"] --> D["<b>domain</b><br>Protection levels · session rules · use cases"]
    DATA["<b>data</b><br>GeckoView · filter lists · encrypted storage"] --> D
    DATA <--> EXT["<b>built-in extension</b><br>Network and cosmetic filters · cookie notices"]
```

| | |
| --- | --- |
| Language and UI | Kotlin, Jetpack Compose, Material 3, [CoreUI](https://github.com/androidexpert35/CoreUI) |
| Browser engine | GeckoView 162 |
| Dependency injection | Hilt |
| Network and encryption | OkHttp with DNS over HTTPS, Android Keystore, Tink |
| Android | 10 and later (API 29), targeting API 36 |

To go deeper: [content blocking](docs/CONTENT_BLOCKING.md) · [architecture](docs/AI/ARCHITECTURE.md) · [roadmap](ROADMAP.md) · [changelog](CHANGELOG.md)

## Build it

You need a recent Android Studio, and a GitHub token with the `read:packages` scope, because CoreUI is served by GitHub Packages.

1. Add your credentials to `local.properties`, which Git ignores:

   ```properties
   gpr.user=your-github-username
   gpr.key=your-github-token
   ```

2. Build the debug app. On Windows, use `.\gradlew.bat`:

   ```bash
   ./gradlew assembleDebug
   ```

3. Run the tests:

   ```bash
   ./gradlew testDebugUnitTest                      # unit tests
   ./gradlew connectedDebugAndroidTest              # on a device or emulator
   node --test "tools/extension-tests/*.test.js"    # filter rules, Node 20 or later
   ```

For signed builds, see the [release guide](docs/RELEASING.md).

## Status

IncognitAll is in active development, and is developed in the open. Until a licence is added, all rights are reserved.

Still open: downloads and file upload. The [roadmap](ROADMAP.md) has the rest.

## Thanks to

Mozilla for GeckoView, the authors of [EasyList and EasyPrivacy](https://easylist.to/), Fanboy's cookie list and [I don't care about cookies](https://www.i-dont-care-about-cookies.eu/), and the designers of [Schibsted Grotesk](https://github.com/schibsted/schibsted-grotesk).

<p align="center"><br><b>Private session, every time.</b> 👻</p>
