#!/usr/bin/env python3
"""Fetch a public 07th-Mod C# branch without committing game assets."""
import argparse
import shutil
import subprocess
import tempfile
from pathlib import Path

REPOSITORY = "https://github.com/07th-mod/higurashi-assembly.git"
ARCS = {"oni", "wata", "tata", "hima", "mea", "tsumi", "mina", "matsuri", "rei", "console-arcs"}
PLUGIN_DLLS = {"Antlr3.Runtime.dll", "NVorbis.dll"}
SKIP_DIRS = {".git", "bin", "obj", "packages", "Properties"}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--arc", default="oni", choices=sorted(ARCS))
    parser.add_argument("--destination", type=Path, default=Path("unity/Assets/Scripts/Core"))
    parser.add_argument("--repository", default=REPOSITORY)
    args = parser.parse_args()
    branch = f"{args.arc}-mod" if args.arc != "console-arcs" else "console-arcs"
    destination = args.destination.resolve()
    if destination.exists():
        for previous in destination.iterdir():
            if previous.is_dir():
                shutil.rmtree(previous)
            else:
                previous.unlink()
    destination.mkdir(parents=True, exist_ok=True)

    with tempfile.TemporaryDirectory(prefix="higurashi-assembly-") as temp:
        checkout = Path(temp) / "assembly"
        subprocess.run(["git", "clone", "--depth", "1", "--single-branch", "--branch", branch,
                        args.repository, str(checkout)], check=True)
        copied = 0
        for source in checkout.rglob("*"):
            if not source.is_file():
                continue
            relative = source.relative_to(checkout)
            if any(part in SKIP_DIRS for part in relative.parts):
                continue
            if source.suffix.lower() == ".cs" and relative.as_posix() != "Properties/AssemblyInfo.cs":
                target = destination / relative
            elif source.name in PLUGIN_DLLS:
                target = destination.parents[1] / "Plugins" / source.name
            else:
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(source, target)
            copied += 1
        if not copied:
            raise SystemExit(f"No source or required managed plugins found on {branch}")
        print(f"Fetched {copied} source/plugin files from {branch} into {destination}")


if __name__ == "__main__":
    main()
