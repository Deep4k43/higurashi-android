#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ARC="${1:-oni}"
case "$ARC" in
  oni|wata|tata|hima|mea|tsumi|mina|matsuri|rei|console-arcs) ;;
  *) echo "Usage: $0 [oni|wata|tata|hima|mea|tsumi|mina|matsuri|rei|console-arcs]" >&2; exit 2 ;;
esac

mkdir -p "$ROOT/unity/Assets/Scripts/Android" "$ROOT/unity/Assets/Scripts/Core" \
  "$ROOT/unity/Assets/Scenes" "$ROOT/unity/Assets/Editor" "$ROOT/unity/ProjectSettings" \
  "$ROOT/launcher/src/main/java/dev/sevenmod/higurashi/launcher" "$ROOT/tools"

if [[ ! -f "$ROOT/unity/ProjectSettings/ProjectVersion.txt" ]]; then
  cat > "$ROOT/unity/ProjectSettings/ProjectVersion.txt" <<'EOF'
m_EditorVersion: 2019.4.40f1
m_EditorVersionWithRevision: 2019.4.40f1 (ffc62b691db5)
EOF
fi

python3 "$ROOT/tools/fetch_assembly.py" --arc "$ARC" --destination "$ROOT/unity/Assets/Scripts/Core"
python3 "$ROOT/tools/patch_sources.py" --source "$ROOT/unity/Assets/Scripts/Core"
echo "Unity 2019.4.40f1 project prepared for ${ARC}-mod."
