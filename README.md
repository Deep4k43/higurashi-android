# Higurashi Android · Unity + 07th-Mod

This project builds a Unity 2019.4 Android player around the public 07th-Mod C# assembly source. Game assets stay on the owner's device; they are not stored in this repository or bundled into CI artifacts.

## Prepare a chapter

```sh
bash setup_1to1_project.sh oni
```

The first argument selects an upstream `<arc>-mod` branch (`oni`, `wata`, `tata`, `hima`, `mea`, `tsumi`, `mina`, `matsuri`, `rei`, or `console-arcs`). The script fetches C# and required managed libraries, then patches input and storage APIs for Android. The source checkout is generated locally under `unity/Assets/Scripts/Core` and is ignored by Git.

To build the Unity export in GitHub Actions, configure repository secrets `UNITY_LICENSE`, `UNITY_EMAIL`, and `UNITY_PASSWORD`. The workflow exports an Android Studio project, injects the Compose launcher, builds and uploads `higurashi-1to1.apk`. Unity licensing is required for this step.

On the phone, enter the path to your own `StreamingAssets` directory in the launcher. The app contains no game files. Unity builds cannot be run locally in a plain shell; use Unity 2019.4.40f1 with the Android Build Support module or the configured GitHub workflow.

## Extract UI from your own install

```sh
python3 -m pip install UnityPy
python3 tools/extract_ui.py /path/to/HigurashiEp01_Data
```

This writes `_AndroidUI/ui-hierarchy.json` and texture PNGs next to the supplied game-data folder. Nothing from that output should be committed or uploaded.
