Higurashi Android - native launcher and 07th-Mod script runtime

What this is
------------
An open-source Android app that plays the PC versions of Higurashi When They Cry
(Chapters 1-8 + Rei / Hou+ console arcs) with the 07th-Mod data, by reading the
original StreamingAssets folder directly. Nothing from the game is bundled; you
select your own folders from device storage, exactly like ONScripter-RU does for
Umineko.

You must legally own the PC games. Do not redistribute an APK containing game data.

Requirements on device
----------------------
- Android 7.0 (API 24) or newer
- The PC game folders copied to the phone, keeping the structure:
  HigurashiEp01_Data/StreamingAssets/{Update,Scripts,CG,CGAlt,SE,BGM,voice}
- Roughly the same disk space the PC install needs

First run
---------
1. Tap ADD GAME FOLDER and pick the parent folder that holds your chapters.
   Every StreamingAssets folder found underneath is added as its own library entry.
2. The first scan builds a file index. Big installs can take 10-60 seconds.
3. Grant All-files access when asked. It is optional but makes loading much faster,
   because the app then reads real file paths instead of going through SAF.

Touch controls
--------------
- One finger tap          advance text, or finish the current line instantly
- Two finger tap          open the backlog
- Long press and hold     fast forward while held
- Swipe right             toggle skip mode
- Swipe left              hide or show the text box
- Floating button         quick save, quick load, auto-read, chapter jump, exit

Building
--------
Push to GitHub. The workflow in .github/workflows/build-apk.yml builds and signs
app-debug.apk with the standard Android debug key and uploads it as an artifact.
Tagging a commit v1.0.0 style also publishes a GitHub Release.

Local build (needs JDK 17 and the Android SDK):
  gradle assembleDebug

Known limits
------------
- Sprite X placement uses a reference width you can change in Settings. Mod sprites
  are usually pre-centred, so the default looks right in most scenes.
- Scene masks and filtering effects fall back to a plain cross fade.
- Only the mod script commands listed in VnRuntime.kt are implemented; anything
  else is skipped safely instead of crashing.
