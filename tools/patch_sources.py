#!/usr/bin/env python3
"""Apply Android path/input shims and Unity 2019.4 Android compatibility patches."""
import argparse
import re
from pathlib import Path

ANDROID_NS = "Higurashi.Android"


def rewrite(path: Path, source: str) -> bool:
    original = source
    source = re.sub(r"\b(?:UnityEngine\.)?Input\s*\.", ANDROID_NS + ".AndroidInput.", source)
    source = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*streamingAssetsPath\b",
                    ANDROID_NS + ".AndroidPaths.StreamingAssets", source)
    source = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*persistentDataPath\b",
                    ANDROID_NS + ".AndroidPaths.SaveRoot", source)

    # Unity 2019.4 Android has no Windows global keyboard hook or Steam runtime.
    if path.name == "KeyHook.cs" and "#if UNITY_ANDROID" not in source:
        source = ("#if UNITY_ANDROID\n"
                  "namespace Assets.Scripts.Core { public class KeyHook { public KeyHook() {} public void Unhook() {} } }\n"
                  "#else\n" + source + "\n#endif\n")
    elif "using Steamworks;" in source and not source.lstrip().startswith("#if false"):
        # The assembly does not ship a Steamworks.NET reference for Unity 2019.
        source = "#if false // Steamworks is unavailable in this Unity project\n" + source + "\n#endif\n"

    # Never resolve the Windows ntdll import from the Android player.
    if path.name == "MODSystem.cs":
        source = source.replace(
            '[DllImport("ntdll.dll")]\n\t\tprivate static extern string wine_get_version();',
            '#if UNITY_STANDALONE_WIN\n\t\t[DllImport("ntdll.dll")]\n'
            '\t\tprivate static extern string wine_get_version();\n'
            '#else\n\t\tprivate static string wine_get_version() { return null; }\n#endif',
        )
    if source == original:
        return False
    path.write_text(source, encoding="utf-8", newline="")
    return True


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=Path("unity/Assets/Scripts/Core"))
    args = parser.parse_args()
    root = args.source.resolve()
    if not root.is_dir():
        raise SystemExit(f"Source directory does not exist: {root}; run tools/fetch_assembly.py first")
    changed = sum(rewrite(path, path.read_text(encoding="utf-8-sig")) for path in root.rglob("*.cs"))

    # Retain call sites while making Steam achievements no-op on Android.
    stub = root / "Assets.Scripts.Core.SteamWorks" / "SteamController.cs"
    stub.parent.mkdir(parents=True, exist_ok=True)
    stub.write_text("""using UnityEngine;
namespace Assets.Scripts.Core.SteamWorks {
    public class SteamController : MonoBehaviour {
        public void Close() { }
        public void CheckTipsAchievements() { }
        public void AddAchievement(string id) { }
    }
}
""", encoding="utf-8")
    print(f"Patched {changed} C# files for Android and Unity 2019.4 compatibility")


if __name__ == "__main__":
    main()
