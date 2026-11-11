# Changelog

## 0.3.0 (versionCode 3)

### Fixed
- The app no longer closes when you tap "Allow usage access" or "Allow display over other apps" on phones that lack those screens. You see a message instead (P1).
- The Ready, Protection and Status screens no longer show protection as complete when it is not. In child mode, they warn when blocked apps can still open, or apps can still be installed, from inside other apps (P2, P3).
- Settings guard now also stops a child from allowing "install unknown apps" and from installing APK files (child mode only) (P3).
- The website filter (DNS) is now off until you turn it on. The screens show whether it is really running (P5).

### Changed
- Ready: the title follows the real state. Every line says on or off, with a real Fix button and a Continue button (P6).
- Protection: grouped into clear sections. Actions that weaken protection are in coral at the end. Each permission step shows ✓ once granted (P7).
- Approved apps: checkboxes, search, an "N of M approved" count, Approve all and Clear all, and warnings for app stores and chat apps. Arabic names come first on an Arabic phone (P8).
- A paused app now shows a full-screen notice with the time left, without blaming the child (P9).
- Simpler wording in English and Arabic, a privacy card, higher-contrast text, an aligned back arrow, and 48dp touch targets (P10, P11).
