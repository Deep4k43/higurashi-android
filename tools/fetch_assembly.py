#!/usr/bin/env python3
"""Stage 07th-mod/higurashi-assembly (oni-mod) into a SEPARATE reference target.

It copies the C# into unity/Reference~/Core so Unity ignores it (trailing-tilde
folders are not imported). This keeps the compiling shell clean while you work
on the core out of band. It does not wire the core into the shell and makes no
claim that the whole arc builds.

    python3 tools/fetch_assembly.py --arc oni-mod
"""
import argparse, pathlib, shutil, subprocess, sys

REPO = "https://github.com/07th-mod/higurashi-assembly.git"
ARCS = ["oni-mod", "wata-mod", "tata-mod", "hima-mod", "mea-mod",
        "tsumi-mod", "mina-mod", "matsuri-mod", "rei-mod", "console-arcs"]

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--arc", default="oni-mod", choices=ARCS)
    ap.add_argument("--dest", default="unity/Reference~/Core")
    ap.add_argument("--cache", default=".cache/higurashi-assembly")
    a = ap.parse_args()

    cache = pathlib.Path(a.cache)
    if not cache.exists():
        cache.parent.mkdir(parents=True, exist_ok=True)
        subprocess.check_call(["git", "clone", "--filter=blob:none", "--no-checkout", REPO, str(cache)])
    subprocess.check_call(["git", "-C", str(cache), "fetch", "origin", a.arc])
    subprocess.check_call(["git", "-C", str(cache), "checkout", "-f", f"origin/{a.arc}"])

    dest = pathlib.Path(a.dest)
    if dest.exists():
        shutil.rmtree(dest)
    dest.mkdir(parents=True)

    n = 0
    for src in cache.rglob("*.cs"):
        rel = src.relative_to(cache)
        if {p.lower() for p in rel.parts} & {"obj", "bin", ".git", "properties"}:
            continue
        out = dest / rel
        out.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, out)
        n += 1
    print(f"staged {n} C# files from {a.arc} into {dest}")
    print("This is a reference copy only. It is not compiled into the shell.")
    if n == 0:
        sys.exit("nothing copied - check the branch name")

if __name__ == "__main__":
    main()
