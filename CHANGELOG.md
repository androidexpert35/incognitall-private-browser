# Changelog

All notable changes to IncognitAll Private Browser are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

## [1.0] - 2026-12-29

### Added
- The privacy policy, in the settings under About and privacy.
- Home button, which shows the New tab screen in the same tab. Back returns to the page.
- Favourites: pages you save, encrypted on the phone and kept after a wipe. They are in a sheet
  behind the star and on the New tab screen.
- Italian, Spanish and Portuguese translations. The app follows the language of the phone.
- Ultra says that it uses a single tab: when you choose it, in the tab list, and with a notice when
  you try to open another one.
- Links can open in the current tab from their menu in Ultra.
- A notification while the session is active. Tapping it wipes the session and closes the app. It
  says when the automatic wipe is set to run and, after you leave, counts down to it.
- You choose how soon the session is wiped after you leave: 1, 5 or 30 minutes, or never. Ultra also
  offers at once, which stays its default.

### Changed
- Back and Forward moved from the bottom bar to the top of the menu, beside Reload.
- Screens now move from where they are opened, in place of a fade: the settings rise from the
  bottom, their pages slide in from the side, and the tab list rises from behind a still bottom
  bar. Back plays the same movement in reverse and, on Android 14 and later, follows the finger.
- The menu of a link or an image has a new look and shows the site and the address of the link.
- The page stays ready below the other screens, so it no longer shows blank on the way back.
- Removing the app from the recent apps list now wipes the session at once.
- The automatic wipe stays on time while the phone sleeps.

### Fixed
- Back works in a tab that a page opened: from its first page it closes the tab and returns to the
  page that opened it.
- A page can no longer turn into an ad right after a tap on it opened a new tab.
- Opening a link in a new tab no longer replaces the page when no more tabs fit.
- In Ultra, the new tab button asks before it closes the page, and a long press on an image without
  a link no longer opens an empty menu.
- Back no longer gets stuck on a page that forwards by itself: it skips the pages you never touched.
- Errors no longer show a technical message in English in place of the text written for the user.
