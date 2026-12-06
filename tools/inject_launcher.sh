#!/usr/bin/env bash
# Injects the Compose :picker module into Unity's exported Android Studio
# project so it becomes an app module alongside :unityLibrary. Idempotent.
# Usage: bash tools/inject_launcher.sh build/Android
set -e
PROJ="${1:-build/Android}"
if [ ! -d "$PROJ" ]; then
  echo "!! exported project not found at $PROJ"; exit 1
fi
if [ ! -d "$PROJ/unityLibrary" ]; then
  echo "!! $PROJ has no unityLibrary module - is this a Unity androidStudioProject export?"; exit 1
fi

echo ">> copying picker module into $PROJ/picker"
rm -rf "$PROJ/picker"
cp -r picker "$PROJ/picker"

SETTINGS="$PROJ/settings.gradle"
[ -f "$SETTINGS" ] || SETTINGS="$PROJ/settings.gradle.kts"
if [ ! -f "$SETTINGS" ]; then
  echo "include ':unityLibrary'" > "$PROJ/settings.gradle"
  SETTINGS="$PROJ/settings.gradle"
fi

if ! grep -q "':picker'" "$SETTINGS" 2>/dev/null && ! grep -q '":picker"' "$SETTINGS" 2>/dev/null; then
  echo "include ':picker'" >> "$SETTINGS"
  echo ">> added :picker to $(basename "$SETTINGS")"
else
  echo ">> :picker already present in settings"
fi

# Make sure Compose + AndroidX are available to the whole project.
GP="$PROJ/gradle.properties"
touch "$GP"
grep -q "android.useAndroidX=true" "$GP" || echo "android.useAndroidX=true" >> "$GP"
grep -q "android.enableJetifier=true" "$GP" || echo "android.enableJetifier=true" >> "$GP"

echo ">> done. Build with: (cd $PROJ && ./gradlew :picker:assembleDebug)"
