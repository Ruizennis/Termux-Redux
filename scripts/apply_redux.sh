#!/usr/bin/env bash
set -euo pipefail

W="$HOME/Termux-Redux"
APP_GRADLE="$W/app/app/build.gradle"
APP_MANIFEST="$W/app/app/src/main/AndroidManifest.xml"
APP_STRINGS="$W/app/app/src/main/res/values/strings.xml"
APP_LAYOUT="$W/app/app/src/main/res/layout/activity_termux.xml"
STY_GRADLE="$W/styling/app/build.gradle"
STY_MANIFEST="$W/styling/app/src/main/AndroidManifest.xml"
STY_ACTIVITY="$W/styling/app/src/main/java/com/termux/styling/TermuxStyleActivity.kt"
STY_LAYOUT="$W/styling/app/src/main/res/layout/layout.xml"

python3 - <<'PY'
from pathlib import Path
import re

W = Path.home() / "Termux-Redux"

def replace_once(path: Path, pattern: str, replacement: str, flags=0):
    text = path.read_text(encoding="utf-8")
    new_text, count = re.subn(pattern, replacement, text, count=1, flags=flags)
    if count == 0:
        raise RuntimeError(f"Pattern not matched in {path}: {pattern}")
    path.write_text(new_text, encoding="utf-8")

# 1. Rebrand app/app/build.gradle for side-by-side install
app_gradle = W / "app/app/build.gradle"
replace_once(
    app_gradle,
    r'(defaultConfig\s*\{\s*)',
    r'\1applicationId "com.redux.termux.app"\n        ',
)
app_gradle_txt = app_gradle.read_text(encoding="utf-8")
app_gradle_txt = app_gradle_txt.replace(
    'manifestPlaceholders.TERMUX_PACKAGE_NAME = "com.termux"',
    'manifestPlaceholders.TERMUX_PACKAGE_NAME = "com.redux.termux.app"',
).replace(
    'manifestPlaceholders.TERMUX_APP_NAME = "Termux"',
    'manifestPlaceholders.TERMUX_APP_NAME = "Termux Redux"',
).replace(
    'manifestPlaceholders.TERMUX_STYLING_APP_NAME = "Termux:Styling"',
    'manifestPlaceholders.TERMUX_STYLING_APP_NAME = "Termux Redux:Styling"',
)
app_gradle.write_text(app_gradle_txt, encoding="utf-8")

# 2. Rebrand strings.xml entities
strings_xml = W / "app/app/src/main/res/values/strings.xml"
s_txt = strings_xml.read_text(encoding="utf-8")
s_txt = s_txt.replace(
    '<!ENTITY TERMUX_PACKAGE_NAME "com.termux">',
    '<!ENTITY TERMUX_PACKAGE_NAME "com.redux.termux.app">',
).replace(
    '<!ENTITY TERMUX_APP_NAME "Termux">',
    '<!ENTITY TERMUX_APP_NAME "Termux Redux">',
).replace(
    '<!ENTITY TERMUX_STYLING_APP_NAME "Termux:Styling">',
    '<!ENTITY TERMUX_STYLING_APP_NAME "Termux Redux:Styling">',
)
strings_xml.write_text(s_txt, encoding="utf-8")

# 3. Drop sharedUserId in app manifest so it coexists with stock com.termux
app_manifest = W / "app/app/src/main/AndroidManifest.xml"
m_txt = app_manifest.read_text(encoding="utf-8")
m_txt = re.sub(r'\s*android:sharedUserId="\$\{TERMUX_PACKAGE_NAME\}"', '', m_txt)
m_txt = re.sub(r'\s*android:sharedUserLabel="@string/shared_user_label"', '', m_txt)
app_manifest.write_text(m_txt, encoding="utf-8")

# 4. Add wallpaper/border/custom bg ImageView behind DrawerLayout in activity_termux.xml
layout_xml = W / "app/app/src/main/res/layout/activity_termux.xml"
l_txt = layout_xml.read_text(encoding="utf-8")
bg_layer = '''        <ImageView
            android:id="@+id/redux_bg_image"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:scaleType="centerCrop"
            android:contentDescription="@null"
            android:visibility="gone" />

        <View
            android:id="@+id/redux_border_overlay"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:clickable="false"
            android:focusable="false"
            android:visibility="gone" />

        <androidx.drawerlayout.widget.DrawerLayout'''
if 'redux_bg_image' not in l_txt:
    l_txt = l_txt.replace('        <androidx.drawerlayout.widget.DrawerLayout', bg_layer, 1)
    layout_xml.write_text(l_txt, encoding="utf-8")

# 5. Rebrand styling/app/build.gradle & AndroidManifest.xml
sty_gradle = W / "styling/app/build.gradle"
sty_gradle.write_text(
    sty_gradle.read_text(encoding="utf-8").replace(
        'applicationId "com.termux.styling"',
        'applicationId "com.redux.termux.styling"',
    ),
    encoding="utf-8",
)

sty_manifest = W / "styling/app/src/main/AndroidManifest.xml"
sm_txt = re.sub(r'\s*android:sharedUserId="com\.termux"', '', sty_manifest.read_text(encoding="utf-8"))
sty_manifest.write_text(sm_txt, encoding="utf-8")

# 6. Update TermuxStyleActivity target package constant
sty_act = W / "styling/app/src/main/java/com/termux/styling/TermuxStyleActivity.kt"
sa_txt = sty_act.read_text(encoding="utf-8").replace(
    'createPackageContext("com.termux", Context.CONTEXT_IGNORE_SECURITY)',
    'createPackageContext("com.redux.termux.app", Context.CONTEXT_IGNORE_SECURITY)',
)
sty_act.write_text(sa_txt, encoding="utf-8")
print("Applied base Redux patches.")
PY
