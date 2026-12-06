#!/usr/bin/env python3
"""Apply only the safe, well-defined Unity 5.x -> 2019.4 compatibility rewrites
to the staged reference core. Idempotent. It reports what it changed and what it
deliberately leaves for human review, rather than claiming a clean compile.

    python3 tools/patch_sources.py unity/Reference~/Core
"""
import pathlib, re, sys

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else "unity/Reference~/Core")

INPUT_MEMBERS = ["GetMouseButtonDown", "GetMouseButtonUp", "GetMouseButton",
                 "GetKeyDown", "GetKeyUp", "GetKey", "GetAxisRaw", "GetAxis",
                 "mousePosition", "anyKeyDown", "anyKey"]

PINVOKE_USER32 = re.compile(r"\[DllImport\(\s*\"user32[^\"]*\"[^\]]*\]\s*[^;{}]*;", re.S)
SCREEN_FS = re.compile(r"Screen\.fullScreen\s*=\s*[^;]+;")

# legacy scene API -> SceneManager
LOADLEVEL = re.compile(r"Application\.LoadLevel(?:Async)?\s*\(\s*([^)]+)\)")
LOADEDNAME = re.compile(r"Application\.loadedLevelName")
LOADEDIDX = re.compile(r"Application\.loadedLevel\b")

def needs_scenemanager(text):
    return any(x in text for x in ["Application.LoadLevel", "Application.loadedLevel"])

def patch(text):
    notes = []
    for m in INPUT_MEMBERS:
        text = re.sub(rf"(?<![\w.])Input\.{m}\b", f"AndroidInput.{m}", text)
    text = text.replace("UnityEngine.Input.", "AndroidInput.")
    text = text.replace("Application.streamingAssetsPath", "AndroidPaths.StreamingAssets")
    text = text.replace("Application.persistentDataPath", "AndroidPaths.SaveRoot")
    text = text.replace("Application.dataPath", "AndroidPaths.GameRoot")

    before = text
    text = PINVOKE_USER32.sub("", text)
    if text != before: notes.append("stripped user32 DllImport")

    before = text
    text = SCREEN_FS.sub("", text)
    if text != before: notes.append("removed Screen.fullScreen assignment")

    if needs_scenemanager(text):
        text = LOADLEVEL.sub(r"SceneManager.LoadScene(\1)", text)
        text = LOADEDNAME.sub("SceneManager.GetActiveScene().name", text)
        text = LOADEDIDX.sub("SceneManager.GetActiveScene().buildIndex", text)
        if "using UnityEngine.SceneManagement;" not in text:
            text = "using UnityEngine.SceneManagement;\n" + text
        notes.append("shimmed legacy scene API to SceneManager")
    return text, notes

changed = 0
review = []
for f in ROOT.rglob("*.cs"):
    src = f.read_text(encoding="utf-8", errors="replace")
    out, notes = patch(src)
    # flag the hard cases that regex cannot safely fix
    for pat, why in [(r"\bWWW\b", "uses WWW (deprecated; port to UnityWebRequest)"),
                     (r"\bNGUI|UILabel|UISprite|UIPanel", "NGUI UI types (verify UI pipeline)"),
                     (r"\bRPC\b|NetworkView", "legacy networking"),
                     (r"GUIText|GUITexture", "removed GUIText/GUITexture")]:
        if re.search(pat, out):
            review.append((str(f.relative_to(ROOT)), why))
    if out != src:
        f.write_text(out, encoding="utf-8")
        changed += 1

print(f"patched {changed} files under {ROOT}")
if review:
    print("\nNeeds human review (regex cannot safely auto-fix):")
    seen = set()
    for path, why in review:
        key = (path, why)
        if key in seen: continue
        seen.add(key)
        print(f"  {path}: {why}")
else:
    print("no manual-review flags raised")
