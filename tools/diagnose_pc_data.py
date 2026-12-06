#!/usr/bin/env python3
"""Diagnostic importer for your own Higurashi PC install.

Walks level0, resources.assets and sharedassets*.assets with UnityPy and writes
a JSON + Markdown report of the serialized scene/prefab hierarchy: every
GameObject, every MonoBehaviour and its serialized fields, and every UI sprite
(NGUI or UGUI). Use it to see exactly what GameSystem references before you
decide how to supply those assets to the native shell.

    pip install UnityPy
    python3 tools/diagnose_pc_data.py "/sdcard/Higurashi/HigurashiEp01_Data"
"""
import json, pathlib, sys

try:
    import UnityPy
except ImportError:
    sys.exit("pip install UnityPy first")

if len(sys.argv) < 2:
    sys.exit(__doc__)

data_dir = pathlib.Path(sys.argv[1]).expanduser().resolve()
if not data_dir.is_dir():
    sys.exit(f"not a folder: {data_dir}")

out_dir = data_dir.parent / "_Diagnostic"
out_dir.mkdir(exist_ok=True)

targets = [data_dir / "level0", data_dir / "resources.assets"]
targets += sorted(data_dir.glob("sharedassets*.assets"))
targets += sorted(data_dir.glob("level*"))
targets = [t for t in targets if t.is_file()]
if not targets:
    sys.exit(f"no Unity data files found in {data_dir}")

report = {
    "data_dir": str(data_dir),
    "files_scanned": [t.name for t in targets],
    "gameobjects": [],
    "monobehaviours": [],
    "ui_sprites": [],
    "summary": {},
}

KEY_TYPES = ("GameSystem", "MainController", "ScriptInterpreter", "UIController",
             "MODMenu", "MODSystem", "GameState", "TextWindow", "ConfigManager")

def safe(v, depth=0):
    """Serialise a UnityPy field value into something JSON-friendly."""
    if depth > 4:
        return "<deep>"
    if isinstance(v, (str, int, float, bool)) or v is None:
        return v
    if isinstance(v, (list, tuple)):
        return [safe(x, depth + 1) for x in v[:40]]
    if isinstance(v, dict):
        return {str(k): safe(val, depth + 1) for k, val in list(v.items())[:40]}
    # PPtr-like reference
    for attr in ("m_PathID", "path_id"):
        if hasattr(v, attr):
            ref = {"ref_path_id": getattr(v, attr, None)}
            fid = getattr(v, "m_FileID", getattr(v, "file_id", None))
            if fid is not None:
                ref["ref_file_id"] = fid
            return ref
    if hasattr(v, "__dict__"):
        return {str(k): safe(val, depth + 1) for k, val in list(vars(v).items())[:40]
                if not str(k).startswith("_")}
    return str(v)[:120]

mb_type_counts = {}

for t in targets:
    try:
        env = UnityPy.load(str(t))
    except Exception as e:
        print(f"  skip {t.name}: {e}")
        continue

    for obj in env.objects:
        try:
            tn = obj.type.name
            if tn == "GameObject":
                d = obj.read()
                name = getattr(d, "m_Name", "") or getattr(d, "name", "")
                comp = getattr(d, "m_Component", []) or []
                report["gameobjects"].append({
                    "name": name,
                    "path_id": obj.path_id,
                    "component_count": len(comp),
                    "file": t.name,
                })
            elif tn == "MonoBehaviour":
                d = obj.read()
                script_name = ""
                mref = getattr(d, "m_Script", None)
                if mref is not None:
                    try:
                        s = mref.read()
                        script_name = getattr(s, "m_ClassName", "") or getattr(s, "m_Name", "")
                    except Exception:
                        script_name = ""
                # typetree fields when available
                fields = {}
                try:
                    tree = d.read_typetree()
                    for k, v in tree.items():
                        if k.startswith("m_") and k in ("m_GameObject", "m_Enabled",
                                                        "m_Script", "m_ObjectHideFlags"):
                            continue
                        fields[k] = safe(v)
                except Exception:
                    fields = {"<typetree>": "unavailable"}
                mb_type_counts[script_name] = mb_type_counts.get(script_name, 0) + 1
                entry = {
                    "script": script_name,
                    "path_id": obj.path_id,
                    "file": t.name,
                    "is_key_type": any(k in script_name for k in KEY_TYPES) if script_name else False,
                    "fields": fields,
                }
                report["monobehaviours"].append(entry)
            elif tn in ("Sprite",):
                d = obj.read()
                name = getattr(d, "m_Name", "") or getattr(d, "name", "")
                report["ui_sprites"].append({"name": name, "path_id": obj.path_id, "file": t.name})
        except Exception as e:
            print(f"  skip {tn}: {e}")

report["summary"] = {
    "gameobjects": len(report["gameobjects"]),
    "monobehaviours": len(report["monobehaviours"]),
    "ui_sprites": len(report["ui_sprites"]),
    "monobehaviour_types": mb_type_counts,
    "key_types_found": sorted({m["script"] for m in report["monobehaviours"]
                               if m["is_key_type"] and m["script"]}),
}

(out_dir / "diagnostic.json").write_text(json.dumps(report, indent=1, ensure_ascii=False),
                                         encoding="utf-8")

# ---- Markdown ----
md = []
md.append(f"# Higurashi PC data diagnostic\n")
md.append(f"Source: `{data_dir}`\n")
md.append(f"Files scanned: {', '.join(report['files_scanned'])}\n")
s = report["summary"]
md.append("## Summary\n")
md.append(f"- GameObjects: {s['gameobjects']}")
md.append(f"- MonoBehaviours: {s['monobehaviours']}")
md.append(f"- UI sprites: {s['ui_sprites']}")
md.append(f"- Key types found: {', '.join(s['key_types_found']) or 'none detected'}\n")

md.append("## MonoBehaviour types (by count)\n")
md.append("| Script | Instances |")
md.append("|---|---|")
for name, cnt in sorted(s["monobehaviour_types"].items(), key=lambda x: -x[1]):
    md.append(f"| {name or '<unnamed>'} | {cnt} |")
md.append("")

md.append("## Key components and their serialized fields\n")
key = [m for m in report["monobehaviours"] if m["is_key_type"]]
if not key:
    md.append("_No GameSystem/MainController-style components were found in these files._\n")
    md.append("That usually means the core logic is compiled into Assembly-CSharp rather than")
    md.append("serialized into the scene. Compare the field names below against the fetched")
    md.append("`unity/Reference~/Core` source to map what each component needs.\n")
for m in key:
    md.append(f"### {m['script']}  (path_id {m['path_id']}, {m['file']})\n")
    md.append("| Field | Value / reference |")
    md.append("|---|---|")
    for fk, fv in m["fields"].items():
        val = json.dumps(fv, ensure_ascii=False)
        if len(val) > 90:
            val = val[:87] + "..."
        md.append(f"| {fk} | `{val}` |")
    md.append("")

md.append("## UI sprites (first 100)\n")
for sp in report["ui_sprites"][:100]:
    md.append(f"- {sp['name']}  ({sp['file']})")

(out_dir / "diagnostic.md").write_text("\n".join(md), encoding="utf-8")

print(f"wrote {out_dir/'diagnostic.json'}")
print(f"wrote {out_dir/'diagnostic.md'}")
print(f"GameObjects {s['gameobjects']}, MonoBehaviours {s['monobehaviours']}, "
      f"key types: {', '.join(s['key_types_found']) or 'none'}")
