---
name: Ruwano
description: A calm, premium dark Android launcher — dark gray, one yellow accent, honest status
colors:
  surface-screen: "#17161A"
  surface-raised: "#323137"
  surface-raised-pressed: "#4A4850"
  surface-highest: "#3E3D44"
  line-divider: "#4A4850"
  text-primary: "#F3F0E6"
  text-secondary: "#C9C7CE"
  text-link: "#F6D85D"
  action-primary: "#F6D85D"
  action-primary-label: "#2C2B30"
  control-border: "#85838F"
  disabled-label: "#9A98A2"
  selection-mark: "#F6D85D"
  status-success: "#34BC86"
  status-warning: "#FF8049"
  status-danger: "#FF8FB0"
typography:
  family: "IBM Plex Sans Arabic (bundled, SIL OFL), one family for Arabic and Latin"
  display: { fontSize: "88sp", lineHeight: "124sp", fontWeight: 200 }
  headline: { fontSize: "32sp", lineHeight: "48sp", fontWeight: 600 }
  title: { fontSize: "20sp", lineHeight: "30sp", fontWeight: 600 }
  title-medium: { fontSize: "17sp", lineHeight: "26sp", fontWeight: 500 }
  body: { fontSize: "16sp", lineHeight: "26sp", fontWeight: 400 }
  label: { fontSize: "13sp", lineHeight: "20sp", fontWeight: 500 }
rounded:
  chip: "8dp"
  input: "12dp"
  card: "12dp"
  dialog: "16dp"
  button: "12dp"
spacing:
  screen-margin: "20dp (Home 28dp)"
  card-inset: "18dp"
  scale: "4 / 8 / 12 / 16 / 24 / 32 / 48dp"
  between-cards: "12dp"
  section-gap: "28dp"
---

# Design System: Ruwano

## Overview

Ruwano is the Home screen of people who want calm and protection. It should feel like a premium, quiet object:
dark gray instead of flat black, one yellow accent, a single typeface that is equally at home
in Arabic and English, and status that is always said in words and backed by a real check.

Colors and sizes live in `app/src/main/java/com/ruwano/launcher/ui/RuwanoTokens.kt`, type in `ui/RuwanoTheme.kt`; shared building blocks in
`ui/Components.kt`. Screens never write an inline hex, `Color.White` or a raw font.

## Colors

The tokens of the Figma file "Ruwano Brand" (Tokens 2.3.4), dark values: the app is dark only. A token is named after what it does on
screen (`RuwanoTextLink`, `RuwanoSwitchTrackOn`), so several hold the same value: pick by the role, never by the look.

- **Surfaces:** screen `#17161A`, raised `#323137` (cards, dialogs, digit keys), highest `#3E3D44` (fields, menus, toasts), raised-pressed
  `#4A4850` (a row, a card or the second button under the finger), divider `#4A4850`. No pure black and no pure white anywhere, except the cover's own "Black" style and its preview.
- **Text:** primary `#F3F0E6`, secondary `#C9C7CE` (body, dates, hints), disabled `#9A98A2`.
- **Yellow** `#F6D85D`: the one main button, a link to a website (always underlined), what is on or chosen, progress, the breathing circle. Words and
  icons on yellow are always dark `#2C2B30`, never light.
- **Second button:** `#252428` with light words inside a `#85838F` border. The border carries it: its fill is close to the page. **Danger:** `#FF8FB0` with dark words.
- **Status:** success `#34BC86` (a real check passed), warning `#FF8049` (checking, worth a look), danger `#FF8FB0` (needs attention,
  errors). Always with a mark and a word: the mark has the color, the words stay in the text
  color. Pink words are only in the outlined danger button and in a row that removes something. The halo is 6%, behind the gray marks only.

**The Honest Status Rule.** Good green appears only when a real check passed (`ProtectionStatus.Active`, an observed
running filter). Every status is said in words; a mark only echoes the words and is hidden from TalkBack.

## Typography

One family, **IBM Plex Sans Arabic** (`res/font`, OFL in `assets/IBMPlexSansArabic-OFL.txt`), set on every Material text style so a
`Text` without a style still gets it. Hierarchy uses size *and* weight:

| Role | Style | Where |
| --- | --- | --- |
| Clock | displayLarge 88/124sp ExtraLight | Home |
| Big numbers | displayMedium 56/80, displaySmall 40/56, Light | Step-away timer, day counter, breathing |
| Screen title | headlineLarge 32/48sp SemiBold | `PageHeader`, setup, PIN, covers |
| Section/card title | titleLarge 20/30sp SemiBold | Support cards, mode cards |
| Row label | titleMedium 17/26sp Medium | switches, filter row |
| Body | bodyLarge 16/26sp, bodyMedium 15/24sp | text, the date on Home, a state with its mark |
| Line under a row's name | bodySmall 13/22sp | rows of a card, notes under an app's name |
| Button | labelLarge 15/24sp Medium | every button, `ArrowAction` |
| Section label | labelMedium 13/20sp Medium | above each card |
| Home favorite | `RuwanoHomeApp` 28/40sp Light | Home only |
| App list | `RuwanoAppList` 20/30sp Regular | the app list |
| AM/PM | `RuwanoClockPeriod` 22/32sp Regular | beside the clock |
| Digit key | `RuwanoKeypad` 30/40sp Light | the digit pad |

No letter spacing anywhere: it pulls joined Arabic letters apart. No Bold: 600 is the heaviest weight.
The four `Ruwano…` styles are Figma's too, outside Material's scale. A screen never sets a size of its own.

Digits are always Latin 0-9 (`LatinDigits`).

## Layout

Single column, capped at 600dp and centered on wide screens (`readingWidth()`), 20dp side margin (Home 28dp).
Settings-like pages group related rows in **cards** (`RuwanoCard`): 12dp corners, the same as buttons, rows padded 18dp inside, hairline
dividers, a chevron on tappable rows. A small label (`SectionHeader`) sits above each group. Cards are
separated by 12dp; groups by 28dp, with 12dp under a group's label. Every other gap and padding is a step of the scale
(`RuwanoSpace4` to `RuwanoSpace32`; no screen needs 48 now): a screen never types its own number (`SpacingScaleTest`). Depth comes from surface steps, never from shadows.

A page that is read or changed is a `PageFrame` (24dp under it). A step of something (setup, the PIN, turning protection off, "Not
available") is a `ScreenFrame`: 16dp above and below, its actions at the bottom. Drawn outside the launcher, a page stands on `screenSurface()`.

## Components

- **PageHeader** — back arrow on its own row, then the large title.
- **RuwanoCard / CardDivider / SectionHeader** — the grouping system (`LocalRowInset` lets `MenuRow` and `SwitchRow`
  pad themselves inside a card and stay flush in dialogs).
- **Rows** — `MenuRow`, `SwitchRow`, `PageRow`, `ExpandRow`: the name is titleMedium in white, the line under it bodySmall in muted,
  56dp or taller, a `CardDivider` between two of them. A card of rows is not padded; the rows pad themselves.
- **MenuRow** — an optional value or short line under the name, chevron inside cards.
- **SwitchRow** — whole row toggles; 52x32dp, yellow track with a dark 24dp thumb when on, a 16dp thumb in a bordered track when off.
- **RadioMark** — every "pick one" mark: a 24dp ring, a 12dp dot when chosen.
- **PrimaryButton** — full width, 52dp, yellow with dark words, 12dp corners. One per screen. Every filled button is
  drawn by `RuwanoButton` (its pressed and disabled colors, border and focus ring).
- **TonalButton** — the secondary action: dark fill, light text, a 1.5dp border. Replaces outlined buttons.
  Full width: a step beside the main one, and the way out of every dialog.
- **SmallButton** — the second button as wide as its words, 48dp high, 24dp at the sides: a quiet step on its own ("End the break"), or something done to one part of the page (Resume, Clear search). `danger` for the step before a removal.
- **ArrowAction** — the small button's look (SmallButton) with a 20dp chevron, 24dp before the words and 16dp after the arrow:
  it opens another page, or the choices of a row.
  Centred when it is a way out that must not compete with the page's one action: "Guardian unlock" under the main button of every cover
  page, and at the end of the bedtime page (Guardian mode; the trial gets "Bedtime settings"). Above it on the bedtime page,
  "Emergency call" is a TonalButton with a phone mark: a safety action is a button.
- A link to a website outside the app is yellow and underlined, and nothing else is. No screen has one now, so there is no part for it.
- **DangerButton** — the last step before something is removed: filled danger pink, dark text, same size as PrimaryButton.
- **DangerOutlineButton** — a step that turns protection down, on a page, in a card or in a dialog: danger text inside a danger border, no fill;
  pressed, the second button's fill.
- **FooterButtons** — the bottom of every full screen with a way back and a way on (setup, PIN, Forgot PIN, turning
  protection off): TonalButton "Back" + PrimaryButton (or DangerOutlineButton), side by side, the way on wider. Never a
  bare arrow, a small "OK" or a text-only "Not now".
- **All apps handle** (Home) — a chevron and "All apps" in muted text at the bottom, one tap opens the list;
  swiping up anywhere does the same. The only sign on Home that the apps are there.
- **Just for today button** (Home) — a square like the app list's gear with the three waves, and its name small under it, one tap
  target in the bottom end corner; "All apps" stays centred, level with the square. Only when switched on in Settings (off by
  default). It opens the page and starts nothing.
- **Just for today page** — only the help for a hard moment, each one tap away: note, breathing, a trusted person,
  a break. The day counter and the journal are `PageRow`s at the end; the counter opens inside `SupportPage`, not as a route.
- **Protection page** — SummaryCard, then what waits, then cards of `PageRow`s: the part's name and, under it, its real state
  (mark and words) or what it holds. A part's switches and steps live on its own page, never on the first one. The pages are
  inside `ProtectionScreen`, not routes, so one PIN covers them.
- **SearchField** — every search uses it, never a TextField of its own: lens, 12dp corners, 52dp (`RuwanoTextField`, like every text field), a cross only while there are words.
  Under it, `dragHidesKeyboard()` on the list and `NoAppsFound` when nothing matches, with "Clear search".
- **AppPickPage** — every page to choose apps on (approved apps, the filter, links, the cover). In this order: title, search, how many
  are chosen with what can be done to all of them, then the list: `PickHint`, then `GroupLabel` groups Chosen, always on, Suggested
  or New, Other apps. Rows are `AppTickRow`. A ticked app keeps its place until the page is opened again. Each tick is saved at once, so
  there is no Done. A part of protection offers only the apps it has something to do in (`AppFit`): the ones without a sign of it
  wait under `moreApps` (no row to open when they are the whole list), and the last line says which apps are not there. A row that
  cannot be changed says why under its name in a search, where there are no groups. Approved apps lists every app. A main button stays at the bottom only when the page is a step ("Continue").
- **EmptyApps / EmptyNote / BusyRing** — a list of apps that is loading, failed (with Retry) or found nothing; any other empty page; a wait.
- **ConfirmInPlace** — a question inside a card before something that cannot be brought back: words, danger button, "Keep" as the second button under it.
- **WaitingNote** — a change that waits: the time left and the way to call it off.
- **StatusNote** — every sentence that says a state (`StatusKind`): its icon on the first line, then the words in the text color. Works: green
  circle with a check. Warning: orange triangle. Problem: pink circle with a cross. Neutral: gray dot and gray words. 20dp, or
  16dp with bodySmall, and 8dp to the words.
- **State marks** — a state is never a filled box (that reads as a button): the same icon and the word,
  or a StatusMark before a sentence (the icon in a 28dp space; not known and optional are gray).
- **Notifications** (Settings, both modes) — two switches and no pages. "Ruwano's notifications" is on only when the choice, the app's
  notifications and its channels in Android all allow it; off in Android, "Off in Android" sits under it. "Other apps' notifications" is
  off only while Android gives the access; until then it stays on, with a warning under it and the way to App info.
- **ChoiceCard** — selectable card with a radio mark; selected = 2dp yellow border and a filled mark, no tint.
- **AddChip** (quick picks of the approved apps) — a plus sign and the words in the second button's colors, 8dp corners.
- **ChoiceChip** (journal mood) — 8dp corners, gray label; chosen = check mark, yellow fill, dark label. Never colour alone.
- **Pinned action** — on a page with a text field, the main button sits under the scrolling body
  (`PageFrame(bottomBar = …)`), so the keyboard never hides it.
- **Voice note** (journal) — "Record your voice" is a TonalButton with a microphone; while recording, a danger dot,
  the time and a tonal Stop; a note is a surface row with a round play mark in the second button's colors, "Voice note" and its
  length, and "Delete voice note" as a small danger button under it. Save stays the one filled button.
- **Digit pad** — 70dp keys with 12dp corners on surface, 12dp apart both ways, always left-to-right; PIN dots are 14dp yellow circles, 11dp from the tenth digit.
- **BrandMark** — the yellow mark alone (`ic_brand_mark`), on setup and the loading screen: 48dp or wider, a quarter of its width free around it.
- **App icon** — the yellow mark on a `#2C2B30` tile, 49.5dp wide in the 108dp file. Below 48dp (notifications)
  the brand's one-color close-up `ic_notification`, its circle 86% of the canvas.
- **Quick Settings icons** — one color, 24dp, each says what its button is about: a globe for the website filter (`ic_tile_filter`), a
  crossed eye for the screen cover (`ic_tile_cover`), three waves for Just for today (`ic_tile_support`).
- **Dialogs** — Material 3 on Surface with 16dp corners (from the theme's shapes). A dialog that asks for a
  decision is a `DecisionDialog`, of one `DecisionKind`. Normal: the way on is the yellow button, the way out the second button, full
  width, 12dp under it. Danger (removes something): the way on is filled pink. Protect (turns protection down): the way out is the yellow
  button and comes first, turning off is the danger outline under it; so does approving many apps at once. A dialog with nothing to say no
  to (the last tip of the tutorial) has the way on alone. Menus, lists to pick one from
  and notices are a `MenuDialog`: "Close" as the second button, full width; on a second step "Back" and "Close" share one row equally.

## Affordance

What can be tapped looks tappable, and nothing else does:

| Type | Look | When |
| --- | --- | --- |
| Main | yellow, full width | the one main thing on a screen |
| Second | dark with a border, full width, 52dp | a step beside the main one, and the way out of every dialog |
| Small | the second button, as wide as its words, 48dp | a quiet step on its own, or something done to one part of the page |
| Danger | pink fill for the last step of a removal; pink border and words for the step before it, and for turning protection down | removes something or turns protection down |
| Arrow | words in the text color and a chevron | opens another page, or the choices of a row |
| Link | yellow, underlined | opens a website outside the app, nothing else |

- **Also tappable:** rows in cards that end in a chevron, a switch or a radio mark; selectable cards with a radio mark.
- **Not tappable:** body text in white or gray, status lines with their mark, section labels, cards
  without a chevron. A line of text with no arrow is never an action.
- **Home** stays free of a sign on the clock, the date and the app names: that is the owner's text-only design, and the tutorial teaches it.

**A layout never changes with the length of the words.** Who or what a row is about may wrap or be cut; its buttons keep their place and
size. No `FlowRow` for buttons.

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

## Words

The same words as Ruwano for Windows and the browser extension. Boards 48 and 49 of the Brand file hold the full list.

| Say (English) | Say (Arabic) | Not |
|---|---|---|
| Ruwano | Ruwano (Latin letters, also inside Arabic) | روانو, this app, this program |
| WhatsApp, YouTube, Android and other product names | the same Latin letters | واتساب, يوتيوب, أندرويد |
| Website filter | فلتر المواقع | filtering, DNS filter, التصفية as a name |
| filtered, filters | مُصفّى, يصفّي | مُرشَّح, يرشّح, مُفلتَر |
| Turn on, Turn off | تشغيل, إيقاف | enable, disable, تفعيل |
| On, Off (a switch) | مفعّل, متوقف | |
| is running (after a real check) | يعمل | مفعّل without a check |
| Daily limit | الحد اليومي | time limit, الوقت اليومي |
| pictures; explicit pictures | الصور; الصور الإباحية | images, الصور الفاضحة |
| lower protection | تخفيف الحماية | loosen, weaken |
| Needs a look | يحتاج إلى مراجعة | انتباه, نظرة |
| Remove (comes back) / Delete (does not) | إزالة / حذف | |
| again (a state) / try again | من جديد / مرة أخرى | مجددًا |

- Buttons: a verb in English ("Turn on filter"), an action noun in Arabic («تشغيل الفلتر»). Sentence case, no full stop, no dots.
- The way out of a step that lowers protection names what stays: "Keep hidden", «إبقاؤها مخفية». "Not now" declines an offer; "Cancel" leaves
  something already begun.
- An error says what did not happen, then what to do. No blame, no exclamation mark, no long dash, no contractions, American spelling.
- `WordsTest` keeps the words that can be checked by a machine.

## Design tokens

`design/design-tokens.json` is this design written out for the other parts of Ruwano (Windows, the logo, the
product map): every color with its meaning (dark, and a light set for Windows), the type scale, corners, spacing,
buttons, and every string in English and Arabic. `tools/design_tokens.py` writes it from `RuwanoTokens.kt`,
`RuwanoTheme.kt` and `res/values*/`; run it after changing any of them. CI runs it with `--check`, which fails when the
file is out of date or a color pair falls under WCAG AA (4.5:1 for text, 3:1 for parts of controls).

## Reviewing a change

`DesignShots` (unit test) renders the main screens with Robolectric; the **Design screenshots** workflow runs it on
`design/**` branches and uploads the PNGs as the `design-shots` artifact. Nothing replaces a check on a real phone.
