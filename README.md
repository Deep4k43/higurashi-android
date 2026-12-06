# Higurashi Native 1:1 Visual Runtime

License-free native Android APK for your own PC Higurashi + 07th-Mod files.

## Data layout

Copy your PC install to storage, keeping:

`HigurashiEp02_Data/StreamingAssets/{Scripts,Update,CG,CGAlt,voice,BGM,SE}`

Run once for the PC UI textures:

pip install UnityPy
python3 tools/extract_ui.py "/storage/.../HigurashiEp02_Data"

This writes `_AndroidUI/layout.json` and extracted PNGs beside the data folder. The APK bundles no game files.

## Build

Push to GitHub. The workflow builds `higurashi-1to1-debug.apk` with no Unity licence or secrets.

## Controls

- 1 finger tap: left click / advance / select
- 2 finger tap: right click / Esc / backlog
- 3 finger tap: F10 settings
- swipe up/down: backlog
- long press / swipe right: Ctrl skip
- left edge bar: CTRL, ESC, F10, AUTO
