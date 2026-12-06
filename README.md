Higurashi Android - Unity shell + diagnostic
============================================

Honest scope. This repo builds a Unity 2019.4.40f1 Android shell that compiles
and runs on its own, plus the tools to decide how to supply the real 07th-Mod
core. It does NOT fake the PC GameSystem or its prefab graph.

Parts
-----
unity/            Compiling Android shell: AndroidPaths, AndroidInput,
                  TouchGestureRouter, EdgeGestureBar, a shell Bootstrap with an
                  on-screen diagnostic HUD, a valid Boot.unity scene, and a
                  BuildScript that exports an Android Studio project.
picker/           Kotlin + Compose Material 3 chapter picker. Named 'picker' so
                  it does not collide with Unity's own exported 'launcher'
                  module. Passes the chosen StreamingAssets path to
                  UnityPlayerActivity via the gameRoot intent extra.
tools/fetch_assembly.py    Stage 07th-mod/higurashi-assembly (oni-mod) into
                           unity/Reference~/Core (a tilde folder Unity ignores).
tools/patch_sources.py     Safe Unity 5.x -> 2019.4 rewrites on that reference
                           copy, and a review list of what regex cannot fix.
tools/diagnose_pc_data.py  UnityPy importer: scans your PC HigurashiEp01_Data and
                           reports every prefab, MonoBehaviour + fields, and UI
                           sprite as JSON + Markdown.
tools/inject_launcher.sh   Adds :picker to Unity's exported Gradle project.
.github/workflows/build-apk.yml    Builds the shell APK once UNITY_LICENSE is set.
.github/workflows/get-license.yml  Emits a .alf for manual activation (best effort).

Order of work
-------------
1. Add UNITY_EMAIL, UNITY_PASSWORD and UNITY_LICENSE secrets.
   Run get-license.yml, activate the .alf at license.unity3d.com/manual, paste
   the .ulf into UNITY_LICENSE. If the container rejects it, activate via Unity
   Hub locally and use that .ulf.
2. Push. build-apk.yml compiles the shell and produces higurashi-1to1-apk.
   Install it; the diagnostic HUD confirms your folder is readable on device.
3. Run tools/diagnose_pc_data.py against your install. Read _Diagnostic/
   diagnostic.md to see exactly what the real core references.
4. Stage the core (fetch_assembly.py + patch_sources.py) and, guided by the
   diagnostic, decide how to supply the scene/prefab content and wire a small
   GameCoreLauncher.Launch(string) that Bootstrap already looks for.

You must own the PC games. No game assets are contained in this repo or APK.
