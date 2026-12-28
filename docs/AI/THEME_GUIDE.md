# IncognitAll theme guide

The code in `presentation/ui/theme/` is authoritative: check it before copying a value from here.

## Theme

`IncognitAllPrivateBrowserTheme { }` provides one dark `ColorScheme` and the typography. There is no light theme, and dynamic (wallpaper) color is deliberately not used.

| File | Content |
| --- | --- |
| `Color.kt` | Palette |
| `Theme.kt` | Palette to Material roles |
| `Type.kt` | Schibsted Grotesk and the type scale |
| `ProportionalDensity.kt` | Mockup-unit layout |
| `AppWindows.kt` | Scaled dialogs, menu and sheet |
| `Motion.kt` | Motion values |

## Colors

Use `MaterialTheme.colorScheme` in components. No color literals outside `Color.kt`.

| Token | Value | Material role | Use |
| --- | --- | --- | --- |
| `Ground` | `#171311` | `background`, `surface` | Screen background |
| `Chrome` | `#231D1A` | `surfaceContainerLow` to `surfaceContainerHigh` | Bars, sheets, menus, dialogs, inactive tabs |
| `Raised` | `#352C27` | `surfaceContainerHighest`, `surfaceVariant` | Fields, cards |
| `Line` | `#3D322C` | `outlineVariant` | Dividers |
| `TextPrimary` | `#F1E9E2` | `onSurface`, `onBackground` | Text |
| `TextMuted` | `#C9BDB3` | `onSurfaceVariant` | Secondary text |
| `DisabledIcon` | `#8F837A` | `outline` | Unavailable actions, field borders |
| `Protection` / `OnProtection` | `#A8D3E0` / `#10262D` | `primary` / `onPrimary`, reversed for containers | Shield, selection, primary button |
| `Warning` | `#E8C27A` | `tertiary`; on `Raised` as its container | Reduced protection, something not blocked |
| `Wipe` / `OnWipe` | `#FF7A55` / `#2A0E05` | none | **Only** the wipe action |

`error` stays at the Material default.

## Typography

Schibsted Grotesk (OFL, license in `assets/licenses/`) is bundled in `res/font` as one variable font, weights 400 to 700. No downloadable fonts. The Material type scale uses it without extra letter spacing; titles and large labels are semibold. When a mockup gives another size or weight, set it on the `Text` with `copy()`.

## Proportions

`MainActivity` wraps the app in `ProportionalDensity`, so **one mockup px (390 wide) is written as one dp or sp**. Do not add per-screen correction factors.

- The scale is the smallest screen width divided by 390, at least 0.82, and 1 from 600 dp.
- The user's font size is kept. A bar with a fixed height caps it at 1.3 with `CappedFontScale { }`; scrolling content does not.
- Touch areas stay at least 48 real dp: Material minimum sizes and small clickables are already adjusted. Rows with a smaller minimum of their own, such as menu items, take `Modifier.minimumTouchHeight()`.
- Dialogs, popups, menus and sheets open a window with the system density. Use `AppAlertDialog`, `AppDatePickerDialog`, `AppDropdownMenu` and `AppModalBottomSheet`; wrap any new kind of window content in `ProportionalDensity`.
- Web content is not scaled: Gecko controls it.

## Icons

Use the app's own icons, the `R.drawable.ic_*` vectors, tinted by `Icon`. They replace Material icons on every screen the redesign touches. `back`, `fwd` and `undo` mirror in right-to-left layouts.

## Visual checks

`MainActivity` sets `FLAG_SECURE`, so screenshots of the app are black; keep the flag. In `androidTest`, draw content with `setAppContent` and save it with `saveCapture` (`testing/ComposeCapture.kt`). Gradle copies the images to `app/build/outputs/connected_android_test_additional_output/`.
