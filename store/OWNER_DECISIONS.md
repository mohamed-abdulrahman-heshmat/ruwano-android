# Owner decisions

Decisions taken without asking during the 0.6.2 pass. One line each: what, why, alternatives. Change any of
them by telling the developer; nothing here is final.

## Screen cover (problem 1)

- **Whole-screen cover for explicit pictures is kept.** When the explicit-picture model judges the whole screen as explicit, the whole screen is covered for 4 seconds and checked again every 0.7 s. Why: it is the only protection when no person box is found (close-ups). Measured on the launcher, Settings and a text page: the model answered "neutral" 0.84-1.00 and never asked for the cover. Alternatives: cover only person boxes (misses close-ups); let the user switch it off (already possible: "Explicit pictures" switch).
- **Ruwano's own screens are not scanned and never covered** (home screen, its settings, the "not available" page; not in split screen). Why: they are text only, and the owner expects them fully visible. Cost: a picture in a notification pulled down over Ruwano's home is not covered until another app is in front. Alternative: scan them like any app.
- **Doubtful faces (score under 0.60) get a second look**, alone in their own square, and are dropped when the face model finds nothing there. Why: text and patterns scored 0.36-0.45 as faces in one piece of the screen. Real faces on the test page were confirmed (0.34 -> 0.97). Alternative: raise the score bar (loses small real faces).
- **Some app icons are still taken for faces** (on the Pixel launcher: 1-3 round icons, scores 0.42-0.57, confirmed by the second look). Sensitivity default left at "High". Why: raising the bar would also uncover small real faces. Alternatives: default "Medium"/"Low" (setting exists), or never cover areas smaller than an icon.
- **A person box covers the whole person**, so a photo that is mostly one person is covered almost entirely; text next to it stays open. Left as is.

### Options of the reference app, and what Ruwano has (nothing built in this pass)

- Blur strength: **exists** ("Strength" 1-10, for Pixelate and Blur).
- Smart blur / Full blur: **partly**. Ruwano has cover styles Pixelate, Blur, Black, Gray over the found areas only; there is no "blur the whole picture" style.
- Grayscale: **exists** ("No colors" for Pixelate and Blur).
- Images / videos / both: **does not exist**. Ruwano covers what is on the screen, picture or video alike.
- Per-platform choice (Facebook, Instagram, YouTube, Google): **does not exist**. The cover works over every app.
- In-app browser mode vs system-wide mode: **system-wide only**. Ruwano has no browser of its own.
- Male / female choice: **exists** (Everyone, Women, Men), plus faces / people / both and a sensitivity level.

## Consent screens (problem 2)

- **The screen-capture notice is shown every time the cover is switched on**, not only the first time. Why: Android asks every time too, and "once" would need a stored flag that a reviewer cannot see. Alternative: show once and remember.
- **The usage-access notice is shown every time the "Allow usage access" step is pressed.** Same reason.
- **The capture notice says Ruwano "sees everything shown on the screen, in every app, including messages and notifications".** Why: that is what screen sharing gives, and the notice must not be softer than the truth. Alternative: softer wording.
