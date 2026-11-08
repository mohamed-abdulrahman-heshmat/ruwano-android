---
name: Ruwano
description: A calm, text-only black Android launcher with a single steady status ring
colors:
  true-black: "#000000"
  near-black-surface: "#111111"
  paper-white: "#FFFFFF"
  mid-gray: "#888888"
  light-gray: "#CCCCCC"
  dark-gray: "#444444"
  steady-jade: "#78CDAA"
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
    fontSize: "28sp"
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
    backgroundColor: "{colors.steady-jade}"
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
- One accent color (steady jade green) means "healthy / confirmed / selected" everywhere it appears — ring, PIN dots, primary buttons, selected setup tile.
- Hierarchy by size and grayscale step only; no bold or semibold weight exists anywhere in the app yet.
- Flat throughout: no shadows, no cards, no elevation — depth is never used to separate content.
- Exactly one shape token (12dp corner radius) outside default Material components.

## Colors

A near-monochrome black-and-grayscale system with three status colors reserved exclusively for protection state and confirmation, never for decoration.

### Primary
- **Steady Jade** (`#78CDAA`): the one recurring accent. Means "healthy / active / confirmed / selected" wherever it appears — the protection ring when status is Active, filled PIN dots, the selected border on a setup mode tile, the fill of primary confirm buttons (e.g. "Reset counter").

### Neutral
- **True Black** (`#000000`): the launcher's entire background; also the text color placed on top of Steady Jade (so primary buttons read as dark text on a light-jade fill, the one place a dark-on-light pairing exists).
- **Near-Black Surface** (`#111111`): the one slightly-raised surface in the app, used only for the search field's container.
- **Paper White** (`#FFFFFF`): primary text — clock, favorites, headings, primary button fallback text.
- **Light Gray** (`#CCCCCC`): secondary body copy (tips text, dialog body text).
- **Mid Gray** (`#888888`): de-emphasized text — the date line, the "Settings" link, list secondary lines.
- **Dark Gray** (`#444444`): the unselected border on a setup mode tile; the quietest value in the system, used only for inactive outlines.

### Status (reserved)
- **Soft Amber** (`#FFD27D`): "Checking" protection status and other in-progress/caution states. Never used decoratively.
- **Muted Coral** (`#FFB4A9`): "Needs attention" protection status and error/warning text. Deliberately muted rather than a hard red, matching the brief's ban on alarming or shaming language (D-20).

### Named Rules
**The One Accent Rule.** Steady Jade is the only color in the system that means "good." If something is jade, it is healthy, confirmed, or selected — never used for anything else, and nothing else is used for those meanings.

**The Unstyled-Default Trap.** `MaterialTheme`'s `darkColorScheme()` is only partially overridden (`background` and `surface` are forced to true black; every other M3 color role — `primary`, `onSurface`, dialog containers, default `Button`/`TextButton` tinting where not given explicit `colors =` — still resolves to the stock Material 3 dark-theme purple-gray palette). Any new screen that reaches for an unstyled M3 default control will visually clash with the rest of the app; always pass explicit colors.

## Typography

**Body Font:** Roboto (Android system default; no custom font family is bundled).

**Character:** Plain and utilitarian by necessity — this is a minimalist, text-only interface, so type *is* the UI. Hierarchy is carried entirely by size and by the white → light gray → mid gray scale; no weight variation exists anywhere in the codebase today (every `Text` is default/Regular).

### Hierarchy
- **Display** (400, 72sp): the clock on the home screen. The only oversized text in the app.
- **Headline** (400, 28sp): every screen and dialog title, unified — setup, PIN entry, Forgot PIN, Finish removal, Protection, the Recap step. This used to drift between 24sp and 28sp depending on which file wrote it; it is now one size everywhere.
- **Tappable row** (400, 26sp): an app name the user can tap to open — favorites, the Browser shortcut, and the full app list. This used to render at 26sp on Home and 23sp in the full list for the identical role; it is now one size in both places.
- **Title** (400, 22sp): section headings inside Support and the setup mode-choice tiles.
- **Body** (400, 14–17sp): dialog body copy, tips body, helper text. This is the size most on-screen text actually uses.
- **Label** (400, 12–15sp): the "Settings" link, helper captions, the least emphasized line on a screen.

### Named Rules
**The One Role, One Size Rule.** Two call sites rendering the same kind of thing (a screen title, a tappable app name) must use the exact same `fontSize`, never a value that merely looks close. A new size for an existing role is a bug, not a variant.

### Named Rules
**The No-Weight Rule.** Emphasis is never done with bold. It is done by making text bigger, or by moving it from mid gray up to light gray or white. Introducing a bold weight anywhere would break the only hierarchy language this system currently has — confirm intentionally before adding one.

## Layout

Every screen is a single vertical column, left-aligned (mirrored under RTL), on a full-black canvas with no grid or card structure. Content opens with generous side padding (24dp horizontal is the standard screen margin, paired with 16dp vertical rhythm around major blocks) and falls back to tighter 8–12dp steps between closely related lines (a label and the value under it, or rows in a list). There is no responsive breakpoint system — the app is phone-only, single-column, and density stays constant regardless of screen size; RTL mirroring (via `LocalLayoutDirection`) is the one layout dimension that actually changes per context, used specifically to keep the digit pad left-to-right even when the rest of the UI is RTL.

## Elevation & Depth

Flat, deliberately. There are no shadows anywhere in the codebase and no tonal-surface layering beyond the single near-black search-field container (`#111111` on `#000000`, a 1-step lift). Depth is never used to separate content; order and grayscale value do that job instead.

### Named Rules
**The Flat-By-Default Rule.** Nothing in this app should cast a shadow or sit on an elevated card. If a new screen feels like it needs a shadow to separate two things, the real problem is usually that it needs more vertical space or a grayscale step, not elevation.

## Shapes

Almost entirely shapeless: text sits directly on black with no containers to give it a corner radius. The one deliberate shape token is a **12dp-radius bordered tile** (1dp stroke, Steady Jade when selected, Dark Gray when not) used for the Guardian/Self-lock mode choice in setup — the system's only "card-like" selectable surface. Everywhere else that a Material 3 default component supplies its own shape (the stadium-shaped `Button`/`TextButton`, the rounded `AlertDialog` surface), that default is inherited unmodified rather than designed — see the Unstyled-Default Trap under Colors.

## Components

### Protection Ring (signature component)
The one piece of chrome the whole brand is built around. A thin 4dp-stroke arc, 28dp box, drawn beside the clock: a full closed circle in Steady Jade when status is Active, a full closed circle in Soft Amber while Checking, and a 270°-open arc in Muted Coral when Needs Attention — the gap in the ring is itself the "something is wrong" signal, not just the color change. Tapping it opens the status detail with a one-tap fix. Never render it as a closed green circle unless a real check passed (Product Principle: never show "Active" without verification).

### Buttons
- **Shape:** inherited Material 3 default (stadium/pill), not restyled.
- **Primary (`Button`):** Steady Jade fill, True Black text — used for the one confirming action in a confirmation pair (e.g. "Reset counter," "Yes").
- **Text (`TextButton`):** no fill, Paper White text, used for the paired cancel/dismiss action and for every dialog's "OK"/"Close." This is the far more common button in the app.
- **Outlined (`OutlinedButton`):** used sparingly for a secondary action that needs more visual weight than a TextButton but must not compete with the primary jade button.

### Selectable Tile
Used once, in setup's Guardian-vs-Self-lock choice. 1dp border, 12dp corner radius, 16dp internal padding, full width. Border color is the only state signal: Steady Jade when selected, Dark Gray when not — no fill change, no checkmark.

### PIN Dots
A row of filled circular glyphs (`●`, 22sp, Steady Jade), 48dp tall, centered. The count entered is announced to assistive tech; the digits themselves never are.

### Digit Pad
A 3×3 grid of equal-weight number keys plus a bottom row (blank spacer, 0, delete). Forced to LTR layout even inside an RTL screen, so digit order never flips. No visible key background or border — purely typographic, matching the text-only brand rule.

### Back Button (confirmed exception to text-only)
Every screen's back control is `Icons.AutoMirrored.Filled.ArrowBack` (Material icons-core) in an `IconButton`, White when enabled / Dark Gray when disabled, 24dp glyph. This is the one piece of iconography in the system, added deliberately after the text-label back control ("‹ Back" / "رجوع ›") read as broken rather than minimal — confirmed by direct request, not a drift back toward icon-dense chrome. It stays scoped to back navigation only; do not extend it to menu rows, the app list, or any other control.

### Dialogs (`AlertDialog`)
Default, unrestyled Material 3 dialog chrome (see the Unstyled-Default Trap) used for confirmations, pause notices, and the gate-closed and app-menu sheets. Title and body follow the Headline/Body type roles; the confirm action is almost always a plain `TextButton`, reserving the filled jade `Button` for destructive-adjacent or affirming choices that need extra weight.

## Do's and Don'ts

### Do:
- **Do** keep Steady Jade exclusive to "healthy / confirmed / selected" states — the ring, filled PIN dots, the selected tile border, and primary confirm buttons.
- **Do** build hierarchy with size and the white/light-gray/mid-gray scale, not with font weight, until a weight system is deliberately introduced.
- **Do** pass explicit `colors =` to every `Button`/`TextButton`/`AlertDialog` rather than relying on the partially-overridden `darkColorScheme()`.
- **Do** use Soft Amber only for in-progress/caution and Muted Coral only for needs-attention/error — never as decoration.

### Don't:
- **Don't** introduce a shadow, card, or elevated surface anywhere; this system is flat by design (see The Flat-By-Default Rule).
- **Don't** add icons, imagery, or color gradients to the launcher surfaces — the brief's text-only, calm-friction identity is a confirmed rejection of iconography, not an unfinished state. The one named exception is the back-navigation arrow (see Back Button); it does not open the door to icons anywhere else.
- **Don't** use a hard/saturated red for warnings; Muted Coral exists specifically to avoid alarming or shaming tone (D-20).
- **Don't** add a second accent color. One accent, one meaning, is the whole point of The One Accent Rule.
