#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
EXPORT="${1:-$ROOT/build/unity-export}"
EXPORT="$(cd "$EXPORT" && pwd)"
LAUNCHER="$EXPORT/launcher"
UNITY_LIBRARY="$EXPORT/unityLibrary"

[[ -d "$LAUNCHER" && -d "$UNITY_LIBRARY" ]] || {
  echo "Expected Unity Android Studio export with launcher/ and unityLibrary/: $EXPORT" >&2
  exit 1
}

mkdir -p "$LAUNCHER/src/main/java/dev/sevenmod/higurashi/launcher"
cp "$ROOT/launcher/src/main/java/dev/sevenmod/higurashi/launcher/MainActivity.kt" \
   "$LAUNCHER/src/main/java/dev/sevenmod/higurashi/launcher/MainActivity.kt"
cp "$ROOT/launcher/src/main/AndroidManifest.xml" "$LAUNCHER/src/main/AndroidManifest.xml"
cp "$ROOT/launcher/build.gradle" "$LAUNCHER/build.gradle"

python3 - "$EXPORT" <<'PY'
from pathlib import Path
import re, sys

root = Path(sys.argv[1])
root_gradle = root / "build.gradle"
text = root_gradle.read_text(encoding="utf-8")
text = re.sub(r"com\.android\.tools\.build:gradle:[^'\"]+", "com.android.tools.build:gradle:7.4.2", text)
if "org.jetbrains.kotlin:kotlin-gradle-plugin" not in text:
    text = re.sub(r"(dependencies\s*\{)", r"\1\n        classpath 'org.jetbrains.kotlin:kotlin-gradle-plugin:1.6.21'\n", text, count=1)
root_gradle.write_text(text, encoding="utf-8")
if "mavenCentral()" not in text:
    with root_gradle.open("a", encoding="utf-8") as stream:
        stream.write("\nallprojects { repositories { mavenCentral() } }\n")

settings = root / "settings.gradle"
settings_text = settings.read_text(encoding="utf-8") if settings.exists() else ""
for module in ("launcher", "unityLibrary"):
    if not re.search(rf"['\"]:{module}['\"]", settings_text):
        settings_text += f"\ninclude ':{module}'\n"
settings.write_text(settings_text, encoding="utf-8")

unity_gradle = root / "unityLibrary" / "build.gradle"
if unity_gradle.exists():
    text = unity_gradle.read_text(encoding="utf-8")
    if "namespace " not in text:
        text = re.sub(r"(android\s*\{)", r"\1\n    namespace 'com.unity3d.player'\n", text, count=1)
    text = re.sub(r"compileSdkVersion\s+\d+", "compileSdkVersion 33", text)
    unity_gradle.write_text(text, encoding="utf-8")

wrapper = root / "gradle" / "wrapper" / "gradle-wrapper.properties"
wrapper.parent.mkdir(parents=True, exist_ok=True)
props = wrapper.read_text(encoding="utf-8") if wrapper.exists() else ""
props = re.sub(r"distributionUrl=.*", "distributionUrl=https\\://services.gradle.org/distributions/gradle-7.6.4-bin.zip", props)
if "distributionUrl=" not in props:
    props += "\ndistributionUrl=https\\://services.gradle.org/distributions/gradle-7.6.4-bin.zip\n"
wrapper.write_text(props, encoding="utf-8")
PY

if [[ ! -f "$EXPORT/gradlew" ]]; then
  gradle wrapper --gradle-version 7.6.4 --distribution-type bin --project-dir "$EXPORT"
fi
chmod +x "$EXPORT/gradlew"
echo "Compose launcher injected into Unity export at $EXPORT"
