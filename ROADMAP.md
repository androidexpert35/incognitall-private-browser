# Roadmap

## The rule

No browsing data in clear text on disk; keys for site data only in RAM. Every session is always private.

Favourites are the only browsing data that outlives a session: pages the user explicitly saves, encrypted with an Android Keystore key. A wipe keeps them, and the app says so.

Not promised: protection against live RAM analysis of an open app, Android usage records, or traces kept by ISPs and sites. Never claim that the app "leaves no traces" or is "RAM-only".

## Modes

| | Daily (default) | Hardened | Ultra |
| --- | --- | --- | --- |
| JavaScript | On | On | On, with a switch to turn it off (so videos work) |
| Web audio | On | On | Off |
| WebGL | On | On | Off |
| WebRTC | On | Off | Off |
| Fingerprint protection | Baseline | Full | Full |
| Tabs | Many | Many | One |
| Wipe in background | After 5 min | After 1 min | Immediate |

The user can choose the delay of the wipe in background (1, 5 or 30 minutes, or never; in Ultra also immediately), in the guide of the first run or in the settings. The table shows the recommended delay, which returns when the level changes. With "never" the session lasts until the user wipes it or the app closes; the next start removes what is left of it.

In all modes: encrypted site storage on, media cache in RAM, no camera or microphone. Web audio stays off in Ultra because video sound does not need it: a YouTube video played with sound on the emulator without it.

In the code and in stored settings the levels keep their first names: `PRIVATE` is Daily and `MAXIMUM` is Ultra. The Ultra JavaScript setting works; its control comes with the new settings screen.

## Block 1: engine and bug fixes (implemented, phone check pending)

1. CoreUI 1.0.5 and GeckoView 162.
2. Private-mode media stays in a memory cache of at most 16 MiB per stream.
3. Profile wipe crash: **fix unconfirmed until tried on a phone** (see below).
4. The clipboard is cleared on exit, and on leaving the app only if something was copied in it. It is no longer cleared at startup.
5. Encrypted site storage, including private-mode service workers, is on in every mode. The site-storage toggle is gone.
6. Page prompts work: select menus, date and time, alert, confirm, text, HTTP sign-in, and leave page.
7. A tab whose content process dies reopens privately and reloads, at most twice a minute.
8. `SecureCache` was unused and is gone.
9. A weekly GitHub workflow checks that GeckoView is current.

**Wipe crash:** the old code truncated profile files that Gecko could still have memory-mapped, a likely cause of the `SIGBUS`. Files are now only unlinked. In addition, Gecko's default fast shutdown ends the whole process with `_exit()`, which could cut the wipe short; it is disabled, and the wipe waits up to 5 seconds for Gecko's `onShutdown` signal before deleting the profile. Steps that do not need Gecko run before its shutdown, and startup cleanup covers anything left behind.

## Block 2: protection modes and usability

The three modes above (implemented, phone check pending), find in page, desktop site, text size, and reopen closed tab (kept in RAM only).

Earlier emulator measurement on Gecko 154: the baseline fingerprint setting used by Daily was indistinguishable from no protection, while the full one randomised canvas output per site and session.

## Block 3: one phone check

In Ultra, load known text plus a video, then inspect the app files while the app is open and after exit. Try 5-6 real sites by hand, including YouTube.

## Later, to decide

Downloads and file upload.

## Out of scope

Fingerprint research, external audit, and a RAM-backed profile.
