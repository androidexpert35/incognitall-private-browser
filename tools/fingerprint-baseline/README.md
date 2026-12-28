# Fingerprint baseline diagnostic

This development-only page records browser-exposed values without shipping diagnostic code in
the Android application. It is intended for comparisons before and after browser-identity changes.

## Run locally

From the repository root on Windows:

```powershell
py -m http.server 8765 --directory tools/fingerprint-baseline
```

Open `http://10.0.2.2:8765` in IncognitAll when using the Android emulator. On a physical device,
use the development machine's reachable LAN address instead.

The page performs no external requests. Use **Copy JSON** or **Download JSON**, then compare:

1. repeated readings in one document;
2. reloads and a second tab on the same host;
3. different hostnames mapped to the same local server when available;
4. a completely new IncognitAll process/session;
5. the first page opened immediately after a cold start.

## Required invariants after removing custom spoofing

- `navigator.userAgent` reports the native Gecko identity, not Chromium or Chrome.
- `navigator.vendor` does not claim `Google Inc.` as part of an app override.
- three exports of an unchanged canvas are identical;
- the canvas remains unchanged after export;
- no hardcoded IncognitAll screen or WebGL persona is present;
- a new browser-engine upgrade is captured as a new baseline rather than hidden by a stale UA.

This is a diagnostic aid, not a forensic certification or an anonymity score.
