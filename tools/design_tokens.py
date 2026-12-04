#!/usr/bin/env python3
"""Writes design/design-tokens.json from the Android app, the source of truth for Ruwano's look and words.

Colors, type, corners and button sizes are read from the Kotlin theme and components; every user-facing string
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
COMPONENTS = ROOT / "app/src/main/java/com/ruwano/launcher/ui/Components.kt"
ICON_BACKGROUND = ROOT / "app/src/main/res/drawable/ic_launcher_background.xml"
WINDOW_COLORS = ROOT / "app/src/main/res/values/colors.xml"
RES = ROOT / "app/src/main/res"
OUT = ROOT / "design/design-tokens.json"

# What each color is for. Keys are the Kotlin names without the "Ruwano" prefix.
MEANINGS = {
    "Black": ("ink", "The background (deep ink). Also text on light fills."),
    "Surface": ("surface", "Cards, dialogs, sheets, the status chip, banners."),
    "SurfaceHigh": ("surfaceHigh", "Inputs, digit keys, tonal buttons, focused search."),
    "Hairline": ("hairline", "Lines between rows inside a card. Decoration only."),
    "Outline": ("outline", "Borders of outlined buttons and unselected choices."),
    "White": ("text", "Primary text; text on the brand fill."),
    "LightGray": ("textSecondary", "Body copy under a title."),
    "Muted": ("textMuted", "Dates, hints, captions."),
    "DarkGray": ("disabled", "Disabled glyphs and text only."),
    "Accent": ("accent", "What is chosen or tappable: links, selected cards, PIN dots, focus."),
    "Brand": ("brand", "Fill of the one main button and of switches that are on."),
    "Magenta": ("gradientStart", "Only inside the brand gradient."),
    "Indigo": ("gradientEnd", "Only inside the brand gradient."),
    "Good": ("good", "A real check passed (protection on, filter running). Never without one."),
    "Amber": ("amber", "Checking, worth a look."),
    "Coral": ("coral", "Needs attention, errors, steps that weaken protection."),
    "SwitchOffThumb": ("switchOffThumb", "A switch that is off: thumb."),
    "SwitchOffTrack": ("switchOffTrack", "A switch that is off: track."),
}

# Android is dark-only. Ruwano for Windows follows the system theme, so it needs a light set: the same roles,
# each deepened until it passes WCAG AA on white. These are the only colors not taken from the Android code.
LIGHT = {
    "ink": "#FFFFFF",
    "surface": "#F6F5FB",
    "surfaceHigh": "#EEEDF5",
    "pressed": "#E4E2EE",
    "hairline": "#E4E2EE",
    "outline": "#7E7C8E",
    "text": "#09080D",
    "textSecondary": "#4C4A5A",
    "textMuted": "#5E5C6E",
    "disabled": "#B4B2C2",
    "accent": "#6236D0",
    "brand": "#7B4BFF",
    "onBrand": "#FFFFFF",
    "good": "#0B6E4F",
    "amber": "#845A0F",
    "coral": "#A8402F",
    "onCoral": "#FFFFFF",
    "switchOffThumb": "#7E7C8E",
    "switchOffTrack": "#E4E2EE",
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


def read_colors(theme):
    found = {}
    for name, argb in re.findall(r"internal val Ruwano(\w+) = Color\(0x([0-9A-Fa-f]{8})\)", theme):
        found[name] = "#" + argb[2:].upper()
    missing = set(MEANINGS) - set(found)
    unknown = set(found) - set(MEANINGS)
    if missing or unknown:
        sys.exit(f"RuwanoTheme.kt and MEANINGS differ: missing {sorted(missing)}, not described {sorted(unknown)}")
    dark = {}
    for kotlin, (role, _) in MEANINGS.items():
        dark[role] = found[kotlin]
    # Roles the code expresses through another color.
    dark["pressed"] = dark["switchOffTrack"]
    dark["onBrand"] = dark["text"]
    dark["onCoral"] = dark["ink"]
    return dark


def read_typography(theme):
    weights = {"ExtraLight": 200, "Light": 300, "Normal": 400, "Medium": 500, "SemiBold": 600, "Bold": 700}
    scale = {}
    pattern = r"(\w+) = style\((\d+), (\d+), FontWeight\.(\w+)(?:, (-?[\d.]+))?\)"
    for role, size, line, weight, tracking in re.findall(pattern, theme):
        scale[role] = {
            "size": int(size),
            "lineHeight": int(line),
            "weight": weights[weight],
            "letterSpacing": float(tracking) if tracking else 0.0,
        }
    if "bodyLarge" not in scale:
        sys.exit("No type scale found in RuwanoTheme.kt")
    return scale


def read_dp(source, name):
    match = re.search(rf"val {name} = (\d+)\.dp", source)
    if not match:
        sys.exit(f"{name} not found")
    return int(match.group(1))


def read_icon_gradient():
    xml = ICON_BACKGROUND.read_text(encoding="utf-8")
    stops = re.findall(r'android:offset="([\d.]+)" android:color="(#[0-9A-Fa-f]{6})"', xml)
    return [{"offset": float(o), "color": c.upper()} for o, c in stops]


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
    components = COMPONENTS.read_text(encoding="utf-8")
    dark = read_colors(theme)
    window = re.search(r'name="ruwano_window">#FF([0-9A-Fa-f]{6})<', WINDOW_COLORS.read_text(encoding="utf-8"))
    if not window or "#" + window.group(1).upper() != dark["ink"]:
        sys.exit("res/values/colors.xml ruwano_window must repeat RuwanoBlack")
    missing_light = set(dark) - set(LIGHT)
    for role in sorted(missing_light):
        if role not in ("gradientStart", "gradientEnd"):
            sys.exit(f"LIGHT has no value for {role}")

    roles = {}
    for role in sorted(dark):
        meaning = next((m for _, (r, m) in MEANINGS.items() if r == role), None)
        roles[role] = {
            "dark": dark[role],
            "light": LIGHT.get(role, dark[role]),
            "meaning": meaning or {
                "pressed": "Tonal buttons, toasts and pressed rows.",
                "onBrand": "Text on the brand fill.",
                "onCoral": "Text on the coral fill.",
            }[role],
        }

    report = []
    for fg, bg, need in PAIRS:
        for mode in ("dark", "light"):
            ratio = contrast(roles[fg][mode], roles[bg][mode])
            report.append({"fg": fg, "bg": bg, "mode": mode, "ratio": round(ratio, 2), "min": need,
                           "pass": ratio >= need})

    radius = read_dp(theme, "RuwanoRadius")
    tokens = {
        "$schema": "Ruwano design tokens, generated by ruwano-android/tools/design_tokens.py. Do not edit by hand.",
        "source": "ruwano-android",
        "colors": roles,
        "tints": {
            "chosen": {"color": "brand", "alpha": 0.16, "use": "A chosen chip or card: never the full fill."},
            "featureOff": {"color": "coral", "alpha": 0.12, "use": "Turning one feature off inside its card."},
            "statusDot": {"color": "any status", "alpha": 0.16, "use": "Halo behind a status mark."},
        },
        "gradients": {
            "brand": [dark["gradientStart"], dark["brand"], dark["gradientEnd"]],
            "brandUse": "The brand mark, the breathing circle, the faint glow on Home. Never behind body text.",
            "icon": read_icon_gradient(),
            "iconUse": "The launcher icon only (the pinwheel mark on a square).",
        },
        "typography": {
            "family": "Readex Pro",
            "license": "SIL OFL 1.1",
            "weights": [200, 300, 400, 500, 600, 700],
            "digits": "Latin 0-9 in every language",
            "unit": "sp",
            "scale": read_typography(theme),
        },
        "shape": {
            "radius": radius,
            "dialog": 16,
            "small": 8,
            "unit": "dp",
            "use": "One corner for buttons, inputs, chips and cards; dialogs and sheets one step more.",
        },
        "spacing": {
            "unit": "dp",
            "screenMargin": 20,
            "screenMarginHome": 28,
            "cardInset": read_dp(components, "CARD_INSET"),
            "betweenCards": 12,
            "sectionGap": 28,
            "readingWidth": 600,
        },
        "buttons": {
            "height": read_dp(components, "BUTTON_HEIGHT"),
            "radius": radius,
            "label": "labelLarge (titleMedium size on a full-width PrimaryButton)",
            "primary": {"fill": "brand", "text": "onBrand", "use": "The one main action of a screen."},
            "tonal": {"fill": "surfaceHigh", "text": "text", "use": "A second action. Replaces outlined buttons."},
            "danger": {"fill": "coral", "text": "onCoral", "use": "A step that turns protection down."},
            "dangerQuiet": {"fill": "featureOff tint", "text": "coral",
                            "use": "Turning one feature off inside its card."},
            "text": {"text": "accent", "use": "A text action; coral when it removes something."},
            "disabled": {"fill": "surfaceHigh", "text": "disabled"},
            "decision": "A decision dialog: the way on is a full-width filled button, the way out a text button under it.",
        },
        "rules": [
            "What can be tapped looks tappable, and nothing else does.",
            "Good green appears only when a real check passed; every status is said in words.",
            "A state is never a filled box: a dot or mark and the word in the state's color.",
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
