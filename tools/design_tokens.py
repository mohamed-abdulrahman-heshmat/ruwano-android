#!/usr/bin/env python3
"""Writes design/design-tokens.json from the Android app, the source of truth for Ruwano's look and words.

Colors, type, corners and button sizes are read from the Kotlin tokens and theme; every user-facing string
(English and Arabic, with plurals) is read from res/values*/. The few things the code cannot say on its own (what
each color means, and the light theme that Android does not have but Windows needs) are written below, next to
the values they describe.

    python3 tools/design_tokens.py           # write design/design-tokens.json
    python3 tools/design_tokens.py --check   # fail if the file is out of date or a color pair fails WCAG AA

CI runs --check, so a color, string or size changed in the app without regenerating this file fails the build.
The other Ruwano repositories keep a copy of this file and test their own tokens against it.
"""

import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
THEME = ROOT / "app/src/main/java/com/ruwano/launcher/ui/RuwanoTheme.kt"
TOKENS = ROOT / "app/src/main/java/com/ruwano/launcher/ui/RuwanoTokens.kt"
ICON_BACKGROUND = ROOT / "app/src/main/res/drawable/ic_launcher_background.xml"
WINDOW_COLORS = ROOT / "app/src/main/res/values/colors.xml"
RES = ROOT / "app/src/main/res"
OUT = ROOT / "design/design-tokens.json"

# What each color is for: the role's name in the JSON, the Kotlin token (without the "Ruwano" prefix) it is read from,
# and its meaning. The role names are older than the app's tokens (Figma "Ruwano Brand", Tokens 2.4.1) and stay as they
# are, because the other repositories read them by name. The app has more tokens than there are roles here.
ROLES = {
    "ink": ("SurfaceScreen", "The page behind everything."),
    "surface": ("SurfaceRaised", "Cards, dialogs, sheets, the status chip, banners."),
    "surfaceHigh": ("SurfaceHighest", "Inputs, menus, toasts, disabled buttons."),
    "pressed": ("SurfaceRaisedPressed", "Pressed rows and cards."),
    "hairline": ("LineDivider", "Lines between rows inside a card. Decoration only."),
    "outline": ("ControlBorder", "Borders of fields, second buttons and unselected choices."),
    "text": ("TextPrimary", "Primary text."),
    "textSecondary": ("TextSecondary", "Body copy under a title."),
    "textMuted": ("TextSecondary", "Dates, hints, captions."),
    "disabled": ("DisabledLabel", "Disabled glyphs and text only."),
    "accent": ("TextLink", "Links to a website (always underlined), what is chosen: selected cards, PIN dots."),
    "brand": ("ActionPrimaryBackground", "Fill of the one main button and of switches that are on."),
    "onBrand": ("ActionPrimaryLabel", "Text on the brand fill."),
    "gradientStart": ("ActionPrimaryBackground", "The brand color: there is no gradient any more."),
    "gradientEnd": ("ActionPrimaryBackground", "The brand color: there is no gradient any more."),
    "good": ("StatusSuccess", "A real check passed (protection on, filter running). Never without one."),
    "amber": ("StatusWarning", "Checking, worth a look."),
    "coral": ("StatusDanger", "Needs attention, errors, steps that weaken protection."),
    "onCoral": ("ActionDangerLabel", "Text on the coral fill."),
    "switchOffThumb": ("SwitchThumbOff", "A switch that is off: thumb."),
    "switchOffTrack": ("SwitchTrackOff", "A switch that is off: track."),
}

# Android is dark-only. Ruwano for Windows follows the system theme, so it needs a light set: the light values of the
# same Figma tokens. These are the only colors not taken from the Android code.
# Open until the Windows design is final: one role cannot hold two light values, so the light theme here differs from
# Figma in four places. Switches and chosen segments are dark with yellow in Figma, `brand` is yellow; the mark of what
# is chosen is #A18414, `accent` is the link's dark; the second button is dark with a #151515 border, and there is no
# role for its fill or label; the yellow button's border #A18414 has no role.
LIGHT = {
    "ink": "#FBF9F2",
    "surface": "#F3F0E6",
    "surfaceHigh": "#E7E3D7",
    "pressed": "#DED9CA",
    "hairline": "#DED9CA",
    "outline": "#77747D",
    "text": "#2C2B30",
    "textSecondary": "#5C5A62",
    "textMuted": "#5C5A62",
    "disabled": "#77747D",
    "accent": "#2C2B30",
    "brand": "#F6D85D",
    "onBrand": "#2C2B30",
    "gradientStart": "#F6D85D",
    "gradientEnd": "#F6D85D",
    "good": "#28795E",
    "amber": "#B8470F",
    "coral": "#97123A",
    "onCoral": "#FBF9F2",
    "switchOffThumb": "#5C5A62",
    "switchOffTrack": "#E7E3D7",
}

# Pairs that carry meaning: (foreground, background, minimum ratio). 4.5:1 for text, 3:1 for parts of controls.
PAIRS = [
    ("text", "ink", 4.5), ("text", "surface", 4.5), ("text", "surfaceHigh", 4.5),
    ("textSecondary", "ink", 4.5), ("textSecondary", "surface", 4.5),
    ("textMuted", "ink", 4.5), ("textMuted", "surface", 4.5), ("textMuted", "surfaceHigh", 4.5),
    ("accent", "ink", 4.5), ("accent", "surface", 4.5), ("accent", "surfaceHigh", 4.5),
    ("onBrand", "brand", 4.5), ("onCoral", "coral", 4.5),
    ("good", "ink", 4.5), ("good", "surface", 4.5),
    ("amber", "ink", 4.5), ("amber", "surface", 4.5),
    ("coral", "ink", 4.5), ("coral", "surface", 4.5),
    ("outline", "ink", 3.0), ("outline", "surface", 3.0),
    ("switchOffThumb", "switchOffTrack", 3.0),
]


def luminance(hex6):
    def chan(c):
        c = c / 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4

    r, g, b = (int(hex6[i:i + 2], 16) for i in (1, 3, 5))
    return 0.2126 * chan(r) + 0.7152 * chan(g) + 0.0722 * chan(b)


def contrast(a, b):
    la, lb = sorted((luminance(a), luminance(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


def read_colors(source):
    # 0xAARRGGBB: only the scrim is see-through, and it has no role here.
    found = {name: "#" + argb[2:].upper()
             for name, argb in re.findall(r"internal val Ruwano(\w+) = Color\(0x([0-9A-Fa-f]{8})\)", source)}
    missing = sorted({kotlin for kotlin, _ in ROLES.values()} - set(found))
    if missing:
        sys.exit(f"RuwanoTokens.kt has no {missing}")
    return {role: found[kotlin] for role, (kotlin, _) in ROLES.items()}


def read_typography(theme):
    weights = {"ExtraLight": 200, "Light": 300, "Normal": 400, "Medium": 500, "SemiBold": 600}
    scale = {}
    # Material's roles only: the styles for one part of the app (`internal val Ruwano...`) are not in the shared file.
    pattern = r"^ +(\w+) = style\((\d+), (\d+), FontWeight\.(\w+)\)"
    for role, size, line, weight in re.findall(pattern, theme, re.MULTILINE):
        scale[role] = {
            "size": int(size),
            "lineHeight": int(line),
            "weight": weights[weight],
            "letterSpacing": 0.0,
        }
    if "bodyLarge" not in scale:
        sys.exit("No type scale found in RuwanoTheme.kt")
    return scale


def read_dp(source, name):
    match = re.search(rf"val {name} = (\d+)\.dp\b", source)
    if not match:
        sys.exit(f"{name} not found")
    return int(match.group(1))


def read_icon_gradient():
    xml = ICON_BACKGROUND.read_text(encoding="utf-8")
    # One solid color since the Ruwano Brand icon: the same color at both ends keeps the shape of the file.
    color = re.search(r'android:fillColor="(#[0-9A-Fa-f]{6})"', xml).group(1).upper()
    return [{"offset": 0.0, "color": color}, {"offset": 1.0, "color": color}]


def unescape(text):
    text = text.strip()
    if len(text) >= 2 and text[0] == '"' and text[-1] == '"':
        text = text[1:-1]
    return text.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")


def read_strings(folder):
    strings, plurals, arrays = {}, {}, {}
    for path in sorted((RES / folder).glob("*.xml")):
        root = ET.parse(path).getroot()
        for el in root:
            name = el.get("name")
            if el.get("translatable") == "false":
                continue
            if el.tag == "string":
                strings[name] = unescape("".join(el.itertext()))
            elif el.tag == "plurals":
                plurals[name] = {item.get("quantity"): unescape("".join(item.itertext())) for item in el}
            elif el.tag == "string-array":
                arrays[name] = [unescape("".join(item.itertext())) for item in el]
    return {"strings": dict(sorted(strings.items())), "plurals": dict(sorted(plurals.items())),
            "arrays": dict(sorted(arrays.items()))}


def build():
    theme = THEME.read_text(encoding="utf-8")
    sizes = TOKENS.read_text(encoding="utf-8")
    dark = read_colors(sizes)
    window = re.search(r'name="ruwano_window">#FF([0-9A-Fa-f]{6})<', WINDOW_COLORS.read_text(encoding="utf-8"))
    if not window or "#" + window.group(1).upper() != dark["ink"]:
        sys.exit("res/values/colors.xml ruwano_window must repeat RuwanoSurfaceScreen")
    if set(LIGHT) != set(ROLES):
        sys.exit(f"LIGHT and ROLES differ: {sorted(set(LIGHT) ^ set(ROLES))}")

    roles = {role: {"dark": dark[role], "light": LIGHT[role], "meaning": ROLES[role][1]} for role in sorted(dark)}

    report = []
    for fg, bg, need in PAIRS:
        for mode in ("dark", "light"):
            ratio = contrast(roles[fg][mode], roles[bg][mode])
            report.append({"fg": fg, "bg": bg, "mode": mode, "ratio": round(ratio, 2), "min": need,
                           "pass": ratio >= need})

    radius = read_dp(sizes, "RuwanoRadius")
    tokens = {
        "$schema": "Ruwano design tokens, generated by ruwano-android/tools/design_tokens.py. Do not edit by hand.",
        "source": "ruwano-android",
        "colors": roles,
        "tints": {
            "chosen": {"color": "brand", "alpha": 0.16,
                       "use": "Not used on Android any more: a chosen card is a 2dp accent border without a tint."},
            "featureOff": {"color": "coral", "alpha": 0.12, "use": "Not used on Android any more: turning protection down is an outlined danger button."},
            "statusDot": {"color": "any status", "alpha": 0.06, "use": "Halo behind a status mark."},
        },
        "gradients": {
            "brand": [dark["gradientStart"], dark["brand"], dark["gradientEnd"]],
            "brandUse": "One solid color: the breathing circle. The faint glow on Home is gone.",
            "icon": read_icon_gradient(),
            "iconUse": "The tile of the launcher icon: one solid color, with the yellow mark on it.",
        },
        "typography": {
            "family": "IBM Plex Sans Arabic",
            "license": "SIL OFL 1.1",
            "weights": [200, 300, 400, 500, 600],
            "digits": "Latin 0-9 in every language",
            "unit": "sp",
            "scale": read_typography(theme),
        },
        "shape": {
            "radius": radius,
            "dialog": read_dp(sizes, "RuwanoRadiusLarge"),
            "small": read_dp(sizes, "RuwanoRadiusSmall"),
            "unit": "dp",
            "use": "One corner for buttons, inputs and cards; dialogs and sheets one step more, chips one less.",
        },
        "spacing": {
            "unit": "dp",
            "screenMargin": read_dp(sizes, "RuwanoScreenEdge"),
            "screenMarginHome": read_dp(sizes, "RuwanoHomeEdge"),
            "cardInset": read_dp(sizes, "RuwanoCardInset"),
            "betweenCards": read_dp(sizes, "RuwanoCardGap"),
            "sectionGap": read_dp(sizes, "RuwanoSectionGap"),
            "readingWidth": read_dp(sizes, "RuwanoReadingWidth"),
        },
        "buttons": {
            "height": read_dp(sizes, "RuwanoControlHeight"),
            "radius": radius,
            "label": "labelLarge",
            "primary": {"fill": "brand", "text": "onBrand", "use": "The one main action of a screen."},
            "tonal": {"fill": "surfaceHigh", "text": "text", "use": "A second action, and the way out of every dialog. Replaces outlined buttons."},
            "danger": {"fill": "coral", "text": "onCoral", "use": "The last step before something is removed."},
            "dangerQuiet": {"fill": "featureOff tint", "text": "coral",
                            "use": "Not used on Android any more: turning protection down is an outlined danger button."},
            "text": {"text": "accent", "use": "A link to a website outside the app, nothing else. A step inside the app is a button, or words and an arrow in the text color."},
            "disabled": {"fill": "surfaceHigh", "text": "disabled"},
            "decision": "A decision dialog: the way on is a full-width filled button, the way out the second button under it. When it turns protection down, the way out is the main button on top and turning off is an outlined danger button under it.",
        },
        "rules": [
            "What can be tapped looks tappable, and nothing else does.",
            "Good green appears only when a real check passed; every status is said in words.",
            "A state is never a filled box: a mark in the state's color and the word in the text color.",
            "No shadows: depth comes from surface steps.",
            "Vocabulary: Closed, Hidden, Not available, Filtered, Paused. Never blocked, banned or forbidden.",
        ],
        "contrast": report,
        "text": {"en": read_strings("values"), "ar": read_strings("values-ar")},
    }
    return tokens


def main():
    tokens = build()
    failed = [p for p in tokens["contrast"] if not p["pass"]]
    rendered = json.dumps(tokens, ensure_ascii=False, indent=2) + "\n"
    if "--check" in sys.argv:
        problems = []
        if failed:
            problems += [f"contrast {p['fg']} on {p['bg']} ({p['mode']}): {p['ratio']}:1 < {p['min']}:1" for p in failed]
        if not OUT.exists() or OUT.read_text(encoding="utf-8") != rendered:
            problems.append("design/design-tokens.json is out of date: run python3 tools/design_tokens.py")
        if problems:
            print("\n".join(problems))
            sys.exit(1)
        print("design-tokens.json matches the app; every color pair passes WCAG AA.")
        return
    OUT.parent.mkdir(exist_ok=True)
    OUT.write_text(rendered, encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)}")
    for p in failed:
        print(f"FAILS: {p['fg']} on {p['bg']} ({p['mode']}): {p['ratio']}:1 < {p['min']}:1")


if __name__ == "__main__":
    main()
