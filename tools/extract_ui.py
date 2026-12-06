#!/usr/bin/env python3
"""Extract the real PC title screen / menu UI from your own Higurashi install.

Run ONCE per chapter, on PC or in Termux:

    pip install UnityPy
    python3 tools/extract_ui.py "/sdcard/Higurashi/HigurashiEp01_Data"

Writes <parent>/_AndroidUI/ with every UI texture as PNG plus layout.json
holding each element's name, size, Unity anchored position and depth. The
APK stays empty of game data; the runtime reads this folder at startup.

After it runs, open layout.json and set "action" on the title buttons to one
of: start, load, jump, extra, config. The runtime wires taps to those.
"""
import json
import pathlib
import sys

try:
    import UnityPy
except ImportError:
    sys.exit("pip install UnityPy first")

if len(sys.argv) < 2:
    sys.exit(__doc__)

data_dir = pathlib.Path(sys.argv[1]).expanduser().resolve()
if not data_dir.is_dir():
    sys.exit(f"not a folder: {data_dir}")

out = data_dir.parent / "_AndroidUI"
out.mkdir(exist_ok=True)

targets = [data_dir / "level0", data_dir / "resources.assets"]
targets += sorted(data_dir.glob("sharedassets*.assets"))
targets += sorted(data_dir.glob("level*"))
targets = [t for t in targets if t.is_file()]
if not targets:
    sys.exit(f"no Unity data files found in {data_dir}")

UI_HINTS = ("title", "menu", "button", "btn", "logo", "window", "msg",
            "frame", "config", "save", "load", "tips", "extra", "cursor",
            "name", "select", "bg_menu")

textures = {}   # name -> png filename
nodes = []
seen_png = set()

def wanted(name: str) -> bool:
    low = name.lower()
    return any(h in low for h in UI_HINTS)

for t in targets:
    try:
        env = UnityPy.load(str(t))
    except Exception as e:
        print(f"  skip {t.name}: {e}")
        continue

    for obj in env.objects:
        try:
            if obj.type.name in ("Texture2D", "Sprite"):
                d = obj.read()
                name = getattr(d, "m_Name", "") or getattr(d, "name", "")
                if not name or not wanted(name) or name in seen_png:
                    continue
                img = d.image
                if img is None or img.width < 4 or img.height < 4:
                    continue
                png = f"{name}.png"
                img.save(out / png)
                seen_png.add(name)
                textures[name.lower()] = png

            elif obj.type.name == "RectTransform":
                d = obj.read()
                go = d.m_GameObject.read() if getattr(d, "m_GameObject", None) else None
                if go is None:
                    continue
                go_name = getattr(go, "m_Name", "") or getattr(go, "name", "")
                if not go_name or not wanted(go_name):
                    continue
                pos = getattr(d, "m_AnchoredPosition", None)
                size = getattr(d, "m_SizeDelta", None)
                scale = getattr(d, "m_LocalScale", None)
                nodes.append({
                    "name": go_name,
                    "sprite": "",
                    "x": round(float(getattr(pos, "x", 0.0)), 2),
                    "y": round(float(getattr(pos, "y", 0.0)), 2),
                    "w": round(float(getattr(size, "x", 0.0)), 2),
                    "h": round(float(getattr(size, "y", 0.0)), 2),
                    "scale": round(float(getattr(scale, "x", 1.0)), 3),
                    "depth": 0,
                    "action": "",
                })
        except Exception as e:
            print(f"  skip {obj.type.name}: {e}")

# Best-effort: attach a texture to each node by name match.
for n in nodes:
    low = n["name"].lower()
    if low in textures:
        n["sprite"] = textures[low]
        continue
    for tex_name, png in textures.items():
        if tex_name in low or low in tex_name:
            n["sprite"] = png
            break

# Guess actions from the element names so the fallback is usable immediately.
ACTION_HINTS = [("start", "start"), ("new", "start"), ("load", "load"),
                ("jump", "jump"), ("chapter", "jump"), ("tips", "extra"),
                ("extra", "extra"), ("omake", "extra"), ("config", "config"),
                ("option", "config"), ("setting", "config")]
for n in nodes:
    low = n["name"].lower()
    for hint, action in ACTION_HINTS:
        if hint in low:
            n["action"] = action
            break

# Stable draw order: biggest elements first so panels sit behind buttons.
nodes.sort(key=lambda n: -(n["w"] * n["h"]))
for i, n in enumerate(nodes):
    n["depth"] = i

doc = {"refWidth": 1280, "refHeight": 720, "nodes": nodes}
(out / "layout.json").write_text(json.dumps(doc, indent=1), encoding="utf-8")

print(f"wrote {len(seen_png)} textures and {len(nodes)} nodes to {out}")
print("Open layout.json and check the 'action' values on the title buttons.")
