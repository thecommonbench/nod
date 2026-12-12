#!/usr/bin/env python3
# Adds Phosphor icons as vector drawables: scripts/icon.py fill/police-car regular/gear
import pathlib, re, sys, urllib.request

RES = pathlib.Path(__file__).parent.parent / "app/src/main/res/drawable"
for style, name in (arg.split("/") for arg in sys.argv[1:]):
    file = name if style == "regular" else f"{name}-{style}"
    url = f"https://raw.githubusercontent.com/phosphor-icons/core/main/assets/{style}/{file}.svg"
    svg = urllib.request.urlopen(url).read().decode()
    # Phosphor SVGs are only <path> elements; duotone marks its pale layer with opacity.
    paths = ""
    for d, alpha in re.findall(r'<path d="([^"]+)"(?: opacity="([^"]+)")?', svg):
        fade = f' android:fillAlpha="{alpha}"' if alpha else ""
        paths += f'    <path android:fillColor="#000000"{fade} android:pathData="{d}" />\n'
    (RES / f"ic_{file.replace('-', '_')}.xml").write_text(
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp"'
        f' android:viewportWidth="256" android:viewportHeight="256">\n{paths}</vector>\n')
