---
name: Ruwano
description: A calm, premium dark Android launcher — deep ink, one violet accent, honest status
colors:
  ink: "#09080D"
  surface: "#16151E"
  surface-high: "#211F2C"
  hairline: "#2A2836"
  outline: "#636174"
  text: "#F6F5FB"
  text-secondary: "#CFCDDB"
  text-muted: "#9F9EB2"
  disabled: "#4C4A5A"
  accent: "#C6A8FF"
  brand: "#7B4BFF"
  magenta: "#D02F8C"
  good: "#6EE7B7"
  amber: "#FFC870"
  coral: "#FF9585"
typography:
  family: "Readex Pro (bundled, SIL OFL), one family for Arabic and Latin"
  display: { fontSize: "88sp", fontWeight: 200, letterSpacing: "-2.5sp" }
  headline: { fontSize: "32sp", fontWeight: 600 }
  title: { fontSize: "20sp", fontWeight: 600 }
  title-medium: { fontSize: "17sp", fontWeight: 500 }
  body: { fontSize: "16sp", fontWeight: 400 }
  label: { fontSize: "13sp", fontWeight: 500, letterSpacing: "0.4sp" }
rounded:
  chip: "12dp"
  input: "12dp"
  card: "12dp"
  dialog: "16dp"
  button: "12dp"
spacing:
  screen-margin: "20dp (Home 28dp)"
  card-inset: "18dp"
  between-cards: "12dp"
  section-gap: "28dp"
---

# Design System: Ruwano ("Nocturne")

## Overview

Ruwano is the Home screen of people who want calm and protection. It should feel like a premium, quiet object:
deep ink instead of flat black, one violet accent taken from the logo, a single typeface that is equally at home
in Arabic and English, and status that is always said in words and backed by a real check.

All tokens live in `app/src/main/java/com/ruwano/launcher/ui/RuwanoTheme.kt`; shared building blocks in
`ui/Components.kt`. Screens never write an inline hex, `Color.White` or a raw font.

## Colors

- **Ink** `#09080D` — the background, with a trace of the logo's indigo. OLED-friendly.
- **Surface** `#16151E` — cards, dialogs, sheets, the status chip, banners.
- **Surface high** `#211F2C` — inputs, digit keys, tonal buttons, focused search.
- **Hairline** `#2A2836` — dividers between rows inside a card.
- **Outline** `#636174` — borders of outlined buttons and unselected choices (3.3:1 on ink, 3.0:1 on surface).
- **Text** `#F6F5FB` / **secondary** `#CFCDDB` / **muted** `#9F9EB2` (7.6:1) / **disabled** `#4C4A5A`.
- **Accent** `#C6A8FF` — what is chosen or tappable: links, selected cards, PIN dots, section labels of note.
- **Brand** `#7B4BFF` — fills of primary buttons and switches (text `#F6F5FB` on it 4.5:1). A chosen chip takes a 16% tint of it,
  never the full fill: that would compete with the screen's one filled button.
- **Brand gradient** magenta `#D02F8C` → violet → indigo `#4757D6` — the logo, the breathing circle, the faint
  glow in the corner of Home. Never behind body text.
- **Status:** **Good** `#6EE7B7` (a real check passed), **Amber** `#FFC870` (checking, worth a look),
  **Coral** `#FF9585` (needs attention, errors, actions that weaken protection). Soft, never alarming.

**The Honest Status Rule.** Good green appears only when a real check passed (`ProtectionStatus.Active`, an observed
running filter). Every status is said in words; a dot or ✓ only echoes the words and is hidden from TalkBack.

## Typography

One family, **Readex Pro** (`res/font`, OFL in `assets/ReadexPro-OFL.txt`), set on every Material text style so a
`Text` without a style still gets it. Hierarchy uses size *and* weight:

| Role | Style | Where |
| --- | --- | --- |
| Clock | displayLarge 88sp ExtraLight, tight tracking | Home |
| Big numbers | displayMedium/Small, Light | Step-away timer, day counter, PIN keys |
| Screen title | headlineLarge 32sp SemiBold | `PageHeader`, setup, PIN, covers |
| Section/card title | titleLarge 20sp SemiBold | Support cards, mode cards |
| Row label | titleMedium 17sp Medium | switches, filter row |
| Body | bodyLarge 16sp / bodyMedium 15sp | text, menu rows (17sp) |
| Section label | labelMedium 13sp Medium, tracked | above each card |
| Home favorite | 27sp Light, -0.3sp | Home only; the app list uses 21sp Regular |

Digits are always Latin 0-9 (`LatinDigits`).

## Layout

Single column, capped at 600dp and centered on wide screens (`readingWidth()`), 20dp side margin (Home 28dp).
Settings-like pages group related rows in **cards** (`RuwanoCard`): 12dp corners, the same as buttons, rows padded 18dp inside, hairline
dividers, a chevron on tappable rows. A small tracked label (`SectionHeader`) sits above each group. Cards are
separated by 12dp; groups by 28dp. Depth comes from surface steps, never from shadows.

## Components

- **PageHeader** — back arrow on its own row, then the large title.
- **RuwanoCard / CardDivider / SectionHeader** — the grouping system (`LocalRowInset` lets `MenuRow` and `SwitchRow`
  pad themselves inside a card and stay flush in dialogs).
- **Rows** — `MenuRow`, `SwitchRow`, `PageRow`, `ExpandRow`: the name is titleMedium in white, the line under it bodyMedium in muted,
  56dp or taller, a `CardDivider` between two of them. A card of rows is not padded; the rows pad themselves.
- **MenuRow** — optional trailing value, chevron inside cards.
- **SwitchRow** — whole row toggles; violet track when on.
- **PrimaryButton** — full width, 52dp, brand violet, 12dp corners. One per screen.
- **TonalButton** — the secondary action: surface-high fill, white text. Replaces outlined buttons.
- **QuietLink** — a centred text action in the accent with a 48dp touch target, for a way out that must not compete
  with the page's one action: "Guardian unlock" under the main button of every cover page, and at the end of the
  bedtime page (Guardian mode; the trial gets "Bedtime settings"). Above it on the bedtime page,
  "Emergency call" is a TonalButton with a phone mark: a safety action is a button, not a link beside another link.
- **DangerButton** — a step that turns protection down: filled coral, dark text, same size as PrimaryButton.
  Inside a feature card, turning one feature off is the quieter form: coral text on a 12% coral tint.
- **FooterButtons** — the bottom of every full screen with a way back and a way on (setup, PIN, Forgot PIN, turning
  protection off): TonalButton "Back" + PrimaryButton (or DangerButton), side by side, the way on wider. Never a
  bare arrow, a small "OK" or a text-only "Not now".
- **All apps handle** (Home) — a chevron and "All apps" in muted text at the bottom, one tap opens the list;
  swiping up anywhere does the same. The only sign on Home that the apps are there.
- **Just for today line** (Home) — a QuietLink above the All apps handle, only when switched on in Settings (off by default).
  Its name alone: no icon and no explanation on Home, since others see that page. It opens the page and starts nothing.
- **Just for today page** — only the help for a hard moment, each one tap away: note, the one thing to do, breathing, a trusted person,
  a break. The day counter and the journal are `PageRow`s at the end; the counter opens inside `SupportPage`, not as a route.
- **Protection page** — SummaryCard, then what waits, then cards of `PageRow`s: the part's name and, under it, its real state
  (dot and words) or what it holds. A part's switches and steps live on its own page, never on the first one. The pages are
  inside `ProtectionScreen`, not routes, so one PIN covers them.
- **SearchField** — every search uses it, never a TextField of its own: lens, 12dp corners, a cross only while there are words.
  Under it, `dragHidesKeyboard()` on the list and `NoAppsFound` when nothing matches, with "Clear search".
- **AppPickPage** — every page to choose apps on (approved apps, the filter, links, the cover). In this order: title, search, how many
  are chosen with what can be done to all of them, then the list: `PickHint`, then `GroupLabel` groups Chosen, always on, Suggested
  or New, Other apps. Rows are `AppTickRow`. A ticked app keeps its place until the page is opened again. Each tick is saved at once, so
  there is no Done. A part of protection offers only the apps it has something to do in (`AppFit`): the ones without a sign of it
  wait under `moreApps` (no row to open when they are the whole list), and the last line says which apps are not there. A row that
  cannot be changed says why under its name in a search, where there are no groups. Approved apps lists every app. A main button stays at the bottom only when the page is a step ("Continue").
- **EmptyApps / EmptyNote / BusyRing** — a list of apps that is loading, failed (with Retry) or found nothing; any other empty page; a wait.
- **ConfirmInPlace** — a question inside a card before something that cannot be brought back: words, coral button, "Keep" as text under it.
- **WaitingNote** — a change that waits: the time left and the way to call it off.
- **State marks** — a state is never a filled box (that reads as a button): a dot and the word in the state's color,
  or a StatusMark before a sentence.
- **ChoiceCard** — selectable card with a radio mark; selected = violet border, violet tint, filled mark.
- **Choice chip** (journal mood) — outline chip, gray label; chosen = check mark, violet border, 16% violet tint,
  white label. Never colour alone.
- **Pinned action** — on a page with a text field, the main button sits under the scrolling body
  (`PageFrame(bottomBar = …)`), so the keyboard never hides it.
- **Voice note** (journal) — "Record your voice" is a TonalButton with a microphone; while recording, a coral dot,
  the time and a tonal Stop; a note is a surface row with a round play mark in a violet tint, "Voice note" and its
  length, and "Remove voice note" as coral text under it. Save stays the one filled button.
- **Digit pad** — 70dp round keys on surface, always left-to-right; PIN dots are 14dp violet circles.
- **BrandMark** — the launcher icon's two layers, on setup.
- **Dialogs** — Material 3 on Surface with 16dp corners (from the theme's shapes). A dialog that asks for a
  decision is a `DecisionDialog`: the way on is a full-width filled button (violet, coral when it turns protection
  down), the way out a full-width text button under it. Menus, lists to pick one from
  and notices are a `MenuDialog`: one text button, "Close", and "Back" on a second step.

## Affordance

What can be tapped looks tappable, and nothing else does:

- **Tappable:** filled buttons (violet, tonal, coral); text actions in the accent (coral when they remove
  something); rows in cards that end in a chevron, a switch or a radio mark; selectable cards with a radio mark.
- **Not tappable:** body text in white or gray, status lines with a dot or a round mark, section labels, cards
  without a chevron. A gray or white line of text is never the only form of an action.

## Icons

Control icons (back, settings, search, chevrons, phone, camera) come from Material icons-core. App icons are
opt-in (Settings → General → "Show app icons") and drawn through `AppIcon`; they never replace the name.
Every app icon is drawn in Ruwano's own soft square (corners a quarter of the side: 8dp at 32dp), whatever mask the
phone maker uses.

## Product rules that the design keeps

- Vocabulary: Closed, Hidden, Not available, Filtered, Paused — never "blocked", "banned", "forbidden".
- Never show protection as on/active without a real check.
- Calm, non-shaming tone: no hard reds, no fear framing.
- Full Arabic RTL; every string in `values/` and `values-ar/`.

## Design tokens

`design/design-tokens.json` is this design written out for the other parts of Ruwano (Windows, the logo, the
product map): every color with its meaning (dark, and a light set for Windows), the type scale, corners, spacing,
buttons, and every string in English and Arabic. `tools/design_tokens.py` writes it from `RuwanoTheme.kt`,
`Components.kt` and `res/values*/`; run it after changing any of them. CI runs it with `--check`, which fails when the
file is out of date or a color pair falls under WCAG AA (4.5:1 for text, 3:1 for parts of controls).

## Reviewing a change

`DesignShots` (unit test) renders the main screens with Robolectric; the **Design screenshots** workflow runs it on
`design/**` branches and uploads the PNGs as the `design-shots` artifact. Nothing replaces a check on a real phone.
