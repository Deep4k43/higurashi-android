#!/usr/bin/env python3
import json, pathlib, sys
try:
    import UnityPy
except ImportError:
    sys.exit("pip install UnityPy first")
if len(sys.argv) < 2:
    sys.exit('usage: python3 tools/extract_ui.py "/path/HigurashiEp02_Data"')
data = pathlib.Path(sys.argv[1]).expanduser().resolve()
out = data.parent / "_AndroidUI"
out.mkdir(exist_ok=True)
targets = [data/"resources.assets"] + sorted(data.glob("sharedassets*.assets")) + sorted(data.glob("level*"))
nodes, tex = [], {}
hints = ("title","button","start","load","config","extra","tips","chapter","jump","menu","panel","background","saveload","history","return","on","off","arrow","thumb","slider")
def wanted(n): return any(h in n.lower() for h in hints)
for t in targets:
    if not t.exists(): continue
    env = UnityPy.load(str(t))
    for obj in env.objects:
        try:
            if obj.type.name in ("Texture2D","Sprite"):
                d = obj.read()
                name = getattr(d, "m_Name", "") or getattr(d, "name", "")
                if not name or not wanted(name) or name in tex: continue
                img = d.image
                if img and img.width >= 2 and img.height >= 2:
                    fn = f"{name}.png"; img.save(out/fn); tex[name.lower()] = fn
            elif obj.type.name == "RectTransform":
                d = obj.read()
                go = d.m_GameObject.read() if getattr(d, "m_GameObject", None) else None
                name = getattr(go, "m_Name", "") if go else ""
                if not name or not wanted(name): continue
                pos = getattr(d, "m_AnchoredPosition", None)
                size = getattr(d, "m_SizeDelta", None)
                low = name.lower()
                action = ""
                if "start" in low or low == "0-start": action = "start"
                elif "load" in low or "continue" in low or "saveload" in low: action = "load"
                elif "config" in low: action = "config"
                elif "jump" in low or "chapter" in low: action = "jump"
                elif "tips" in low or "extra" in low or "gallery" in low: action = "extra"
                elif "exit" in low or "return" in low: action = "exit"
                nodes.append({
                    "name": name, "sprite": "", "x": float(getattr(pos,"x",0) if pos else 0),
                    "y": float(getattr(pos,"y",0) if pos else 0), "w": float(getattr(size,"x",0) if size else 0),
                    "h": float(getattr(size,"y",0) if size else 0), "action": action
                })
        except Exception:
            pass
for n in nodes:
    low = n["name"].lower()
    if low in tex: n["sprite"] = tex[low]
    else:
        for k,v in tex.items():
            if k in low or low in k:
                n["sprite"] = v; break
(out/"layout.json").write_text(json.dumps({"refWidth":1280,"refHeight":720,"nodes":nodes}, indent=1), encoding="utf-8")
print(f"wrote {len(tex)} textures and {len(nodes)} nodes to {out}")
