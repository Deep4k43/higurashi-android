Higurashi Android 1:1 (Godot 4.3)
=================================

An open-source Godot 4.3 engine that plays the PC versions of Higurashi When
They Cry with the 07th-Mod data, reading your own StreamingAssets folders from
phone storage. No game files are bundled in the APK. You must own the games.

Build
-----
Push to GitHub. .github/workflows/build-apk.yml uses barichello/godot-ci:4.3,
which ships Godot, the Android export templates, the Android SDK and a debug
keystore, so the APK builds with no accounts, secrets or license keys.
Download higurashi-1to1-debug-apk from the Actions run.

On device
---------
1. Copy each PC install so the path looks like
   /sdcard/Higurashi/HigurashiEp01_Data/StreamingAssets/...
2. Grant all-files access the first time the app asks.
3. Open the app; chapters found in storage show a Play button.

Exact PC title screen
---------------------
Run tools/extract_ui.py once per chapter, against your own install:

    pip install UnityPy
    python3 tools/extract_ui.py "/sdcard/Higurashi/HigurashiEp01_Data"

It writes _AndroidUI/ next to StreamingAssets with the real UI textures and a
layout.json of their coordinates. The runtime rebuilds that hierarchy, so the
title screen is your own game's, pixel for pixel. Without it the app falls
back to a clean built-in title.

Touch controls
--------------
  one finger tap        left click: advance text, select menu item
  two finger tap        right click / Esc: pause, save, load, config
  three finger tap      F10: 07th-Mod settings menu
  swipe up or down      mouse wheel: open and scroll the backlog
  long press or swipe right   hold Ctrl: skip / fast forward
  left edge bar         CTRL, ESC, F10, AUTO

Performance
-----------
Tuned for a Mali-G57 MC2: textures decode on worker threads, anything above
2048px is downsampled, mipmaps plus bilinear filtering are generated, an LRU
holds 96 textures, and the interpreter preloads the next 20 instructions'
backgrounds and sprites so advancing never waits on storage.

What is 1:1 and what is not
---------------------------
1:1: every background, sprite, voice and BGM comes from your install at full
resolution; the title screen and menu layout come from your install's own UI
textures and coordinates; ADV and NVL metrics follow them.

Reimplemented: the script interpreter's control flow and the lip-sync and
blink timing. The real 07th-Mod Assembly-CSharp is Unity C# and cannot run
inside Godot. Command coverage lives in engine/Interpreter.gd; unknown
commands are skipped rather than crashing, so add arcs incrementally.
