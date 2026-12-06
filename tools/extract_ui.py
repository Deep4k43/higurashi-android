#!/usr/bin/env python3
"""Extract UI hierarchy metadata and texture PNGs from a user-owned Unity install.

Install UnityPy with `python -m pip install UnityPy`, then pass the game data
folder that contains level0 and resources.assets. The output stays beside the
input and is not copied into this repository or the APK.
"""
import argparse
import json
import re
from pathlib import Path


def safe_name(value: str) -> str:
    value = re.sub(r"[^A-Za-z0-9_.-]+", "_", value).strip("._")
    return value[:120] or "unnamed"


def path_id(value):
    if isinstance(value, dict):
        return value.get("m_PathID", value.get("path_id"))
    return None


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game_data", type=Path, help="Unity *_Data folder or its resources.assets file")
    parser.add_argument("--output", type=Path, help="Output folder (default: sibling _AndroidUI)")
    args = parser.parse_args()
    source = args.game_data.expanduser().resolve()
    if not source.exists():
        raise SystemExit(f"Input does not exist: {source}")
    try:
        import UnityPy
    except ImportError as exc:
        raise SystemExit("UnityPy is required. Install it with: python -m pip install UnityPy") from exc

    output = (args.output or (source.parent / "_AndroidUI")).resolve()
    textures = output / "textures"
    textures.mkdir(parents=True, exist_ok=True)
    environment = UnityPy.load(str(source))
    hierarchy = []
    texture_count = 0
    for index, obj in enumerate(environment.objects):
        try:
            tree = obj.read_typetree()
        except Exception:
            tree = {}
        name = str(tree.get("m_Name", "")) if isinstance(tree, dict) else ""
        item = {"pathId": int(obj.path_id), "type": obj.type.name, "name": name}
        if obj.type.name in {"GameObject", "RectTransform", "Transform", "Canvas", "CanvasRenderer", "MonoBehaviour"}:
            if isinstance(tree, dict):
                item["fields"] = {key: value for key, value in tree.items()
                                  if key in {"m_Layer", "m_IsActive", "m_Enabled", "m_AnchorMin", "m_AnchorMax",
                                             "m_AnchoredPosition", "m_SizeDelta", "m_Pivot", "m_LocalPosition",
                                             "m_LocalScale", "m_RootOrder"}}
                if obj.type.name == "GameObject":
                    item["components"] = [path_id(entry.get("component"))
                                          for entry in tree.get("m_Component", [])
                                          if isinstance(entry, dict)]
                elif obj.type.name in {"RectTransform", "Transform"}:
                    item["gameObject"] = path_id(tree.get("m_GameObject"))
                    item["parent"] = path_id(tree.get("m_Father"))
                    item["children"] = [path_id(child) for child in tree.get("m_Children", [])]
            hierarchy.append(item)
        if obj.type.name == "Texture2D":
            try:
                image = obj.read().image
                if image is not None:
                    filename = f"{index:05d}_{safe_name(name)}_{obj.path_id}.png"
                    image.save(textures / filename)
                    item["png"] = f"textures/{filename}"
                    hierarchy.append(item)
                    texture_count += 1
            except Exception as exc:
                item["textureError"] = str(exc)
                hierarchy.append(item)

    output.mkdir(parents=True, exist_ok=True)
    manifest = {"format": 1, "source": source.name, "objects": hierarchy}
    (output / "ui-hierarchy.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(f"Wrote {len(hierarchy)} UI object records and {texture_count} textures to {output}")


if __name__ == "__main__":
    main()
