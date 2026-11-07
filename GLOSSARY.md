# Ruwano Android

A protection product against pornography for guardians protecting children and for adults locking themselves, delivered as a minimalist home screen plus add-ons that close the gaps a launcher cannot. Seeded from `docs/project-brief.md` section 4; terms marked in the brief as proposed are still being confirmed.

## Language

### Product shape

**Launcher**:
Ruwano as the phone's home screen. It is the core; every other component is an add-on that closes a gap the launcher cannot.
_Avoid_: Home app, shell

**App list**:
The text-only, alphabetical list of apps, with search and an alphabet scroller that includes Arabic letters.
_Avoid_: Drawer, app grid

**Base layer / Strong layer / Advanced layer**:
Protection tiers by permission cost. Base needs nothing sensitive beyond filtering consent and being the home screen. Strong is opt-in and disclosed. Advanced is later and strongest.
_Avoid_: Basic/premium tiers

### Modes

**Guardian**:
The person (parent or carer) who protects a child and holds the Guardian PIN. Not the same as Guardian mode, which is the phone's setting.
_Avoid_: Parent (carers count too)

**Guardian mode**:
Protection mode in which a guardian protects a child; the child sees only the allowlist.
_Avoid_: Parental mode, kid mode

**Self-lock mode**:
Protection mode in which an adult commits to protection that cannot be casually undone in a weak moment.
_Avoid_: Adult mode

**Allowlist**:
In Guardian mode, the only apps shown and launchable. Always includes the essentials.
_Avoid_: Whitelist

**Approved apps**:
The on-screen name for the allowlist. The child's screen says "approved", never "list" or "block".
_Avoid_: Allowed apps

**Essentials**:
Phone, emergency access, camera and basic system settings. Never hidden or paused.
_Avoid_: System apps

### Locking

**Guardian PIN**:
The guardian's secret that authorizes protected changes in Guardian mode.
_Avoid_: Parent code, password

**Delay**:
The waiting period in Self-lock mode before a protected change becomes available.
_Avoid_: Cooldown, timeout

**Asymmetric locking**:
Adding protection is immediate; reducing it is gated by the Guardian PIN or a delay.

**Delayed removal**:
A cancellable, in-app exit path with a visible countdown. When it ends, protection is removed.
_Avoid_: Exit, uninstall lock

**Turn off protection**:
The on-screen name for delayed removal ("48-hour wait"). Counts only time the phone is on.

**PIN wait**:
The pause after 5 wrong PIN tries ("Try again in 0:30"), doubling with each further 5. Never called "lockout" or "locked" on screen.
_Avoid_: Lockout, cooldown

**Gate**:
The rule that non-essential apps open only while protection is healthy, in Guardian mode.

### Status

**Protection status**:
Active, Checking or Needs attention, shown as a ring beside the clock. Never shows Active without a real check.

**Needs attention**:
A failed or unverifiable protection component, shown with a one-tap fix.

### Filtering

**Resolver**:
The disclosed external service that answers name lookups and filters domains.
_Avoid_: DNS server

**Domain pack**:
A named set of domains (an app, an image host, a category) that can be Closed.
_Avoid_: Blocklist

**Closed / Hidden / Filtered / Paused**:
User-facing states. Closed: unavailable. Hidden: images not shown. Filtered: handled by the resolver. Paused: temporarily unavailable.
_Avoid_: Blocked, banned, forbidden

**Blur**:
On-device concealment of explicit images in the Ruwano browser. Fail-closed: an image stays concealed until classified.

**Filter page**:
The calm page shown when a site is filtered, with an optional personal note.

### Support

**Step away**:
A voluntary calm pause of the Ruwano screen for a chosen time. Not a phone lockout.
_Avoid_: Panic button

**Day counter**:
A private, local, user-controlled counter. Not proof of anything.
_Avoid_: Streak

### Strong layer

**Settings guard**:
Strong-layer feature that stops changes on permission screens only.

**Screen scan / Shield**:
Strong-layer on-device scan of the screen; the shield hides the screen on detection. Nothing is stored or uploaded.

**Response ladder**:
The escalating reaction to a detection: shield, leave the app, pause that app, cut internet for a set time (Guardian mode only).
