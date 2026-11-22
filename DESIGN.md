---
name: Ruwano
description: A calm, text-only black Android launcher with a single steady status ring
colors:
  true-black: "#000000"
  near-black-surface: "#111117"
  paper-white: "#FFFFFF"
  mid-gray: "#B0B0B0"
  outline-gray: "#5C5C69"
  light-gray: "#CCCCCC"
  dark-gray: "#444444"
  brand-orchid: "#DAA8ED"
  soft-amber: "#FFD27D"
  muted-coral: "#FFB4A9"
typography:
  display:
    fontFamily: "Roboto, sans-serif"
    fontSize: "72sp"
    fontWeight: 400
    lineHeight: "normal"
  headline:
    fontFamily: "Roboto, sans-serif"
    fontSize: "26sp"
    fontWeight: 400
  title:
    fontFamily: "Roboto, sans-serif"
    fontSize: "22sp"
    fontWeight: 400
  body:
    fontFamily: "Roboto, sans-serif"
    fontSize: "15sp"
    fontWeight: 400
  label:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
rounded:
  tile: "12dp"
spacing:
  xs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  xl: "24dp"
components:
  button-primary:
    backgroundColor: "{colors.brand-orchid}"
    textColor: "{colors.true-black}"
  button-text:
    backgroundColor: "transparent"
    textColor: "{colors.paper-white}"
  selectable-tile:
    backgroundColor: "transparent"
    rounded: "{rounded.tile}"
    padding: "16dp"
  selectable-tile-selected:
    backgroundColor: "transparent"
---

# Design System: Ruwano

## Overview

**Creative North Star: "The Steady Ring"**

Ruwano is built as the opposite of the colorful, icon-dense home screens it replaces: a flat black field, text where other launchers put imagery, and exactly one recurring shape — a thin ring beside the clock — that carries the only piece of information the app insists the user always be able to trust: is protection actually on. Everything else stays quiet so that ring can be the one thing that visually asserts itself.

The system has no illustration, no photography, no gradients, and (so far) no custom type: hierarchy is built entirely from size and from a tight three-step grayscale (white → light gray → mid gray), with a single accent color doing double duty as "this is active/confirmed/selected." This is a deliberate, confirmed rejection, not an oversight: the product brief bars anything that recreates the reference launcher's or Olauncher's look, and the non-shaming-language rule (D-20) rules out alarming reds or dense warning chrome — amber and a muted coral stand in for "checking" and "needs attention" instead of saturated warning colors.

**Key Characteristics:**
- Pure black canvas; nothing else competes for background attention.
- One accent color (Brand Orchid, from the logo) means "healthy / confirmed / selected" everywhere it appears — ring, PIN dots, primary buttons, selected setup tile.
- Hierarchy by size and grayscale step only; no bold or semibold weight exists anywhere in the app yet.
- Flat throughout: no shadows, no cards, no elevation — depth is never used to separate content.
- Exactly one shape token (12dp corner radius) outside default Material components.

## Colors

A near-monochrome black-and-grayscale system with three status colors reserved exclusively for protection state and confirmation, never for decoration.

### Primary
- **Brand Orchid** (`#DAA8ED`): the one recurring accent, taken from the logo's purple (OKLCH 0.80 0.11 316.6; the logo is a white mark on a magenta `#E11E94` to purple `#7A2A94` to indigo `#2C3792` gradient). Light enough for a black screen: 10.8:1 on black, and black text on it reads at 10.8:1. Not the logo's magenta, because a light magenta sits next to Muted Coral and "healthy" must never look like "something is wrong". It replaced Steady Jade (`#78CDAA`) at the same lightness, so nothing moved in the hierarchy. Means "healthy / active / confirmed / selected" wherever it appears — the protection ring when status is Active, filled PIN dots, the selected border on a setup mode tile, the fill of primary confirm buttons (e.g. "Reset counter").

### Neutral
- **True Black** (`#000000`): the launcher's entire background; also the text color placed on top of Brand Orchid (so primary buttons read as dark text on a light-orchid fill, the one place a dark-on-light pairing exists).
- **Near-Black Surface** (`#111117`, a trace of the logo's indigo): the one slightly-raised surface in the app, used only for the search field's container.
- **Paper White** (`#FFFFFF`): primary text — clock, favorites, headings, primary button fallback text.
- **Light Gray** (`#CCCCCC`): secondary body copy (tips text, dialog body text).
- **Mid Gray** (`#B0B0B0`): de-emphasized text — the date line, helper captions, list secondary lines. Raised from `#888888` after usability finding P11 (gray text read as faded on low-end screens); it is now about 9.6:1 on black.
- **Outline Gray** (`#5C5C69`, the same trace of indigo): borders of outlined buttons and unselected tiles; 3.2:1 on black, above the 3:1 a control outline needs.
- **Dark Gray** (`#444444`): disabled glyphs and disabled button text only.

### Status (reserved)
- **Soft Amber** (`#FFD27D`): "Checking" protection status and other in-progress/caution states. Never used decoratively.
- **Muted Coral** (`#FFB4A9`): "Needs attention" protection status and error/warning text. Deliberately muted rather than a hard red, matching the brief's ban on alarming or shaming language (D-20).

### Named Rules
**The One Accent Rule.** Brand Orchid is the only color in the system that means "good." If something is orchid, it is healthy, confirmed, or selected — never used for anything else, and nothing else is used for those meanings.

**The Complete-Scheme Rule.** `RuwanoTheme` sets every Material 3 color role (`primary` is Paper White, so a plain text button reads as a plain action; `primaryContainer`, `secondary` and `tertiary` are Brand Orchid; surface containers are Near-Black Surface; `outline` is Outline Gray; `error` is Muted Coral), so a dialog, switch, checkbox or text field without explicit `colors =` still lands on this palette. Before this, unset roles fell back to stock Material purple (the purple "OK" in the old pause dialog).

**The Named-Token Rule.** Screens never write `Color.White`, `Color.LightGray`, `Color.Gray` or an inline hex. Every color comes from a token in `RuwanoTheme.kt`: `RuwanoWhite`, `RuwanoBlack`, `RuwanoLightGray`, `RuwanoMuted`, `RuwanoDarkGray`, `RuwanoSurface`, `RuwanoOutline`, `RuwanoAccent`, `RuwanoAmber`, `RuwanoCoral`. Every Switch uses `ruwanoSwitchColors()` and every Checkbox `ruwanoCheckboxColors()`. The off switch's thumb (`#888890`) and track (`#212128`), with the same trace of indigo, exist only inside `ruwanoSwitchColors()`; they are control parts, not text colors.

## Typography

**Body Font:** Roboto (Android system default; no custom font family is bundled).

**Character:** Plain and utilitarian by necessity — this is a minimalist, text-only interface, so type *is* the UI. Hierarchy is carried entirely by size and by the white → light gray → mid gray scale; no weight variation exists anywhere in the codebase today (every `Text` is default/Regular).

### Hierarchy
- **Display** (400, 72sp): the clock on the home screen. The only oversized text in the app.
- **Headline** (400, 26sp, 31sp line height): every screen title, unified — setup, PIN entry, Forgot PIN, Finish removal, Protection, and every secondary page through the shared `PageHeader`. Lowered from 28sp after usability finding P11 (titles wrapped onto two cramped lines on small phones).
- **Tappable row** (400, 26sp): an app name the user can tap to open — favorites, the Browser shortcut, and the full app list. This used to render at 26sp on Home and 23sp in the full list for the identical role; it is now one size in both places.
- **Title** (400, 22sp): section headings inside Support, the groups on "Your list", and the setup mode-choice tiles. A section heading also carries `heading()` semantics.
- **Settings row** (400, 20sp): a tappable or switchable line in Settings and Support — every `MenuRow`, and the label of a switch row (website filter, screen cover, daily reminder). Not a heading: it sits beside other rows of the same size.
- **Body** (400, 14–17sp): dialog body copy, tips body, helper text. This is the size most on-screen text actually uses.
- **Label** (400, 12–15sp): the "Settings" link, helper captions, the least emphasized line on a screen.

### Named Rules
**The One Role, One Size Rule.** Two call sites rendering the same kind of thing (a screen title, a tappable app name) must use the exact same `fontSize`, never a value that merely looks close. A new size for an existing role is a bug, not a variant.

### Named Rules
**The No-Weight Rule.** Emphasis is never done with bold. It is done by making text bigger, or by moving it from mid gray up to light gray or white. Introducing a bold weight anywhere would break the only hierarchy language this system currently has — confirm intentionally before adding one.

### Named Rules
**The Latin Digits Rule.** Digits are 0-9 in every language, Arabic included: the clock, counts, waits, the PIN pad and the numbers written into texts. Arabic phones format numbers as ٠-٩ by default, so Ruwano sets the locale's numbering system to Latin (`LatinDigits`, applied by `LatinDigitsContext`). Before, one screen could show "48 ساعة" next to "٢٠ من ٢٠" (owner's choice after the USB test of 0.6.9, 2026-11-21).

## Layout

Every screen is a single vertical column, left-aligned (mirrored under RTL), on a full-black canvas with no grid or card structure. Content opens with generous side padding (24dp horizontal is the standard screen margin, paired with 16dp vertical rhythm around major blocks) and falls back to tighter 8–12dp steps between closely related lines (a label and the value under it, or rows in a list). There is no breakpoint system — the app stays single-column and density stays constant at every size; on a wide screen (landscape, tablet, unfolded phone) the column stops at 600dp and is centered (`Modifier.readingWidth()`), and the PIN pad stops at 400dp; RTL mirroring (via `LocalLayoutDirection`) is the one layout dimension that actually changes per context, used specifically to keep the digit pad left-to-right even when the rest of the UI is RTL.

## Elevation & Depth

Flat, deliberately. There are no shadows anywhere in the codebase and no tonal-surface layering beyond the single near-black search-field container (`#111117` on `#000000`, a 1-step lift). Depth is never used to separate content; order and grayscale value do that job instead.

### Named Rules
**The Flat-By-Default Rule.** Nothing in this app should cast a shadow or sit on an elevated card. If a new screen feels like it needs a shadow to separate two things, the real problem is usually that it needs more vertical space or a grayscale step, not elevation.

## Shapes

Almost entirely shapeless: text sits directly on black with no containers to give it a corner radius. The one deliberate shape token is a **12dp-radius bordered tile** (Brand Orchid when selected, Outline Gray when not; see Selectable Tile) used for the Guardian/Self-lock mode choice in setup — the system's only "card-like" selectable surface. Everywhere else that a Material 3 default component supplies its own shape (the stadium-shaped `Button`/`TextButton`, the rounded `AlertDialog` surface), that default is inherited unmodified rather than designed; its colors come from the Complete-Scheme Rule under Colors.

## Components

### Protection Ring (removed in 0.3.1)
**Removed by the owner's decision after user test 2 (P5, P6).** On the phone the ring was pushed against the screen edge by the clock and date, covered the last digits of the date, and read as an unexplained pink shape. The home page now states a problem as one amber sentence at the bottom, and each state is shown on the page where it is changed. The principle below still holds for every state the app shows: never "On" or "Active" without a real check. The original spec is kept for reference:

The one piece of chrome the whole brand is built around. A thin 4dp-stroke arc, 28dp box, drawn beside the clock: a full closed circle in Brand Orchid when status is Active, a full closed circle in Soft Amber while Checking, and a 270°-open arc in Muted Coral when Needs Attention — the gap in the ring is itself the "something is wrong" signal, not just the color change. Tapping it opens the status detail with a one-tap fix. Never render it as a closed green circle unless a real check passed (Product Principle: never show "Active" without verification).

### Buttons
- **Shape:** inherited Material 3 default (stadium/pill), not restyled.
- **Primary (`Button`):** Brand Orchid fill, True Black text — used for the one confirming action in a confirmation pair (e.g. "Reset counter," "Yes").
- **Text (`TextButton`):** no fill, Paper White text, used for the paired cancel/dismiss action and for every dialog's "OK"/"Close." This is the far more common button in the app.
- **Outlined (`OutlinedButton`):** used sparingly for a secondary action that needs more visual weight than a TextButton but must not compete with the primary orchid button.

### Selectable Tile
Used in setup's Guardian-vs-Self-lock choice and the delay picker. 12dp corner radius, 16dp internal padding, full width. Selected: 2dp Brand Orchid border, a 14% orchid tint and a `✓` at the end of the title. Unselected: 1dp Outline Gray border. The tint and mark were added after usability finding P11: a thin border alone did not read as "chosen", and state must not rest on color alone.

### PIN Dots
A row of filled circular glyphs (`●`, 22sp, Brand Orchid), 48dp tall, centered. The count entered is announced to assistive tech; the digits themselves never are.

### Digit Pad
A 3×3 grid of equal-weight number keys plus a bottom row (blank spacer, 0, delete). Forced to LTR layout even inside an RTL screen, so digit order never flips. No visible key background or border — purely typographic, matching the text-only brand rule.

### Back Button (confirmed exception to text-only)
Every screen's back control is `Icons.AutoMirrored.Filled.ArrowBack` (Material icons-core) in an `IconButton`, White when enabled / Dark Gray when disabled, 24dp glyph. It was added deliberately after the text-label back control ("‹ Back" / "رجوع ›") read as broken rather than minimal — confirmed by direct request, not a drift back toward icon-dense chrome. It is one of the few control icons; see "Two kinds of icon" under Do's and Don'ts for the full list and for opt-in app icons.

### Page Header
`PageHeader`: the back arrow, then the Headline title, on one row. The arrow's 48dp target is shifted 12dp outward so its glyph sits on the 24dp content edge.

### Paused Cover
A paused app opens a full-screen black cover (not a dialog): the app name as Headline, who paused it and the time left as body, one orchid "Go back" button, and in Guardian mode an outlined "Parent: enter PIN" button. Nothing behind it is visible or tappable.

### Dialogs (`AlertDialog`)
Material 3 dialog chrome on the Near-Black Surface (see the Complete-Scheme Rule) used for confirmations, pause notices, and the gate-closed and app-menu sheets. Title and body follow the Headline/Body type roles; the confirm action is almost always a plain `TextButton`, reserving the filled orchid `Button` for destructive-adjacent or affirming choices that need extra weight.

## Do's and Don'ts

### Do:
- **Do** keep Brand Orchid exclusive to "healthy / confirmed / selected" states — the ring, filled PIN dots, the selected tile border, and primary confirm buttons.
- **Do** build hierarchy with size and the white/light-gray/mid-gray scale, not with font weight, until a weight system is deliberately introduced.
- **Do** keep `RuwanoTheme`'s color scheme complete when adding a Material component that reads a new role.
- **Do** state every status in words ("on", "off", "Done"); a `✓` or `!` mark may accompany the words but never replaces them, and is hidden from TalkBack.
- **Do** use the Material `Checkbox` and `Switch` for choices; they are controls, not iconography.
- **Do** use Soft Amber only for in-progress/caution and Muted Coral only for needs-attention/error — never as decoration.

### Don't:
- **Don't** introduce a shadow, card, or elevated surface anywhere; this system is flat by design (see The Flat-By-Default Rule).
- **Don't** add icons, imagery, or color gradients to the launcher surfaces — the brief's text-only, calm-friction identity is a confirmed rejection of iconography, not an unfinished state. The named exceptions are the control icons and the opt-in app icons in the next bullet; they do not open the door to icons anywhere else.
- **Two kinds of icon, two rules (owner's decision, 2026-11-19).**
  - *Control icons* are always shown, whatever the setting: the back arrow, the Settings gear beside app search, and the Phone and Camera buttons on Step Away. They name an action, sit beside or above a word where there is room, and are never app logos.
  - *App icons* are **off by default** and appear only when the person turns on Settings → General → "Show app icons". When on, they appear wherever an app is named, so the choice reads the same everywhere: Home, the app list, Hidden apps, Approved apps, the screen cover's app picker, app menu titles, and the paused and closed covers. All go through one composable, `AppIcon` (32dp in rows and titles, 56dp over a cover title, corners a quarter of the size). They are decorative (TalkBack reads the name only) and never replace the name.
- **Don't** use a hard/saturated red for warnings; Muted Coral exists specifically to avoid alarming or shaming tone (D-20).
- **Don't** add a second accent color. One accent, one meaning, is the whole point of The One Accent Rule.
