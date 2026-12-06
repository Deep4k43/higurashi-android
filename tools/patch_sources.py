#!/usr/bin/env python3
"""Patch 07th-Mod sources for Android and Unity 2019.4 compatibility."""
import argparse
import json
import re
from pathlib import Path

ANDROID_NS = "Higurashi.Android"


def replace_audio_www(path: Path, source: str) -> str:
    if path.name != "AudioLayerUnity.cs" or "new WWW(" not in source:
        return source
    source = source.replace("using UnityEngine;", "using UnityEngine;\nusing UnityEngine.Networking;")
    old = '''\t\t\tWWW audioLoader = new WWW("file://" + path);
\t\t\tyield return audioLoader;
\t\t\tloadedName = filename;
\t\t\taudioClip = audioLoader.audioClip;'''
    new = '''\t\t\tusing (UnityWebRequest audioLoader = UnityWebRequestMultimedia.GetAudioClip("file://" + path, type))
\t\t\t{
\t\t\t\tyield return audioLoader.SendWebRequest();
\t\t\t\tloadedName = filename;
\t\t\t\taudioClip = (audioLoader.isNetworkError || audioLoader.isHttpError)
\t\t\t\t\t? null : DownloadHandlerAudioClip.GetContent(audioLoader);
\t\t\t}'''
    if old not in source:
        raise RuntimeError(f"Could not locate legacy WWW audio loader in {path}")
    return source.replace(old, new, 1)


def android_movie_renderer() -> str:
    return '''#if UNITY_ANDROID
using Assets.Scripts.Core;
using UnityEngine;
using UnityEngine.Video;

namespace MOD.Scripts.Core.Movie
{
    // Unity 2019 removed MovieTexture/WWW.movie; Android uses VideoPlayer instead.
    public class TextureMovieRenderer : MonoBehaviour, IMovieRenderer
    {
        private VideoPlayer player;
        private AudioSource audioSource;
        private RenderTexture renderTexture;
        private MovieInfo movieInfo;

        public void Init(MovieInfo info)
        {
            movieInfo = info;
            audioSource = gameObject.AddComponent<AudioSource>();
            audioSource.volume = info.Volume;
            renderTexture = new RenderTexture(1280, 720, 0, RenderTextureFormat.ARGB32);
            renderTexture.Create();
            movieInfo.Layer.MODMaterial.SetTexture("_Primary", renderTexture);
            player = gameObject.AddComponent<VideoPlayer>();
            player.playOnAwake = false;
            player.source = VideoSource.Url;
            player.url = info.PathWithExt;
            player.renderMode = VideoRenderMode.RenderTexture;
            player.targetTexture = renderTexture;
            player.audioOutputMode = VideoAudioOutputMode.AudioSource;
            player.SetTargetAudioSource(0, audioSource);
            player.EnableAudioTrack(0, true);
            player.isLooping = false;
            player.loopPointReached += OnFinished;
            player.errorReceived += OnError;
            player.prepareCompleted += OnPrepared;
            player.Prepare();
            enabled = true;
        }

        private void OnPrepared(VideoPlayer source) { source.Play(); }
        private void OnFinished(VideoPlayer source) { Finished(); }
        private void OnError(VideoPlayer source, string message)
        {
            Debug.LogError("Error playing video: " + message);
            Finished();
        }

        public void Quit()
        {
            if (player != null) player.Stop();
            if (audioSource != null) audioSource.Stop();
            enabled = false;
        }

        public void Finished()
        {
            Quit();
            GameSystem.Instance.PopStateStack();
        }

        private void OnDestroy()
        {
            Quit();
            if (renderTexture != null)
            {
                renderTexture.Release();
                Destroy(renderTexture);
            }
        }
    }
}
#endif
'''


def rewrite(path: Path, source: str) -> bool:
    original = source
    source = replace_audio_www(path, source)
    source = re.sub(r"\b(?:UnityEngine\.)?Input\s*\.", ANDROID_NS + ".AndroidInput.", source)
    source = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*streamingAssetsPath\b",
                    ANDROID_NS + ".AndroidPaths.StreamingAssets", source)
    source = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*persistentDataPath\b",
                    ANDROID_NS + ".AndroidPaths.SaveRoot", source)

    # Unity 5 scene-loading calls were deprecated; use the supported SceneManager API.
    scene_rewritten = False
    for old_name, new_name in (("LoadLevelAsync", "LoadSceneAsync"), ("LoadLevel", "LoadScene"),
                               ("LoadLevelAdditiveAsync", "LoadSceneAsync"), ("LoadLevelAdditive", "LoadScene")):
        updated = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*" + old_name + r"\s*\(",
                         "SceneManager." + new_name + "(", source)
        scene_rewritten |= updated != source
        source = updated
    for old_name, new_value in (("loadedLevelName", "SceneManager.GetActiveScene().name"),
                                ("loadedLevel", "SceneManager.GetActiveScene().buildIndex")):
        updated = re.sub(r"\b(?:UnityEngine\.)?Application\s*\.\s*" + old_name + r"\b",
                         new_value, source)
        scene_rewritten |= updated != source
        source = updated
    if scene_rewritten and "using UnityEngine.SceneManagement;" not in source:
        source = re.sub(r"(using UnityEngine;\s*)", r"\1using UnityEngine.SceneManagement;\n", source, count=1)

    if path.name == "KeyHook.cs" and "#if UNITY_ANDROID" not in source:
        source = ("#if UNITY_ANDROID\n"
                  "namespace Assets.Scripts.Core { public class KeyHook { public KeyHook() {} public void Unhook() {} } }\n"
                  "#else\n" + source + "\n#endif\n")
    elif "using Steamworks;" in source and not source.lstrip().startswith("#if false"):
        source = "#if false // Steamworks is unavailable in this Unity project\n" + source + "\n#endif\n"

    # Avoid resolving a Windows P/Invoke on Android.
    if path.name == "MODSystem.cs" and "#if UNITY_STANDALONE_WIN" not in source:
        source = re.sub(
            r"(?m)^([ \t]*)\[DllImport\(\"ntdll\.dll\"\)\]\s*\n([ \t]*private static extern string wine_get_version\(\);)",
            r'#if UNITY_STANDALONE_WIN\n\1[DllImport("ntdll.dll")]\n\2\n#else\n\1private static string wine_get_version() { return null; }\n#endif',
            source)

    if source == original:
        return False
    path.write_text(source, encoding="utf-8", newline="")
    return True


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=Path("unity/Assets/Scripts/Core"))
    args = parser.parse_args()
    root = args.source.resolve()
    if not root.is_dir():
        raise SystemExit(f"Source directory does not exist: {root}; run tools/fetch_assembly.py first")
    sources = list(root.rglob("*.cs"))
    required_ngui = {"UIButton.cs", "NGUITools.cs", "UIRoot.cs", "UILabel.cs"}
    missing_ngui = sorted(name for name in required_ngui if not any(path.name == name for path in sources))
    if missing_ngui:
        raise SystemExit("Fetched 07th-Mod sources are missing required NGUI files: " + ", ".join(missing_ngui))

    uses_ugui = any("using UnityEngine.UI;" in path.read_text(encoding="utf-8-sig") for path in sources)
    if uses_ugui:
        project = next((candidate for candidate in (root, *root.parents)
                        if (candidate / "ProjectSettings" / "ProjectVersion.txt").is_file()), None)
        if project is not None:
            manifest_path = project / "Packages" / "manifest.json"
            manifest_path.parent.mkdir(parents=True, exist_ok=True)
            manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.exists() else {}
            dependencies = manifest.setdefault("dependencies", {})
            dependencies.setdefault("com.unity.ugui", "1.0.0")
            manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")

    changed = sum(rewrite(path, path.read_text(encoding="utf-8-sig")) for path in sources)

    legacy_movie = root / "MOD.Scripts.Core.Movie" / "TextureMovieRenderer.cs"
    if legacy_movie.is_file():
        legacy = legacy_movie.read_text(encoding="utf-8-sig")
        if not legacy.startswith("#if !UNITY_ANDROID"):
            legacy_movie.write_text("#if !UNITY_ANDROID\n" + legacy + "\n#endif\n", encoding="utf-8")
            changed += 1
        android_movie = legacy_movie.with_name("AndroidTextureMovieRenderer.cs")
        if not android_movie.exists():
            android_movie.write_text(android_movie_renderer(), encoding="utf-8")
            changed += 1

    # No-op Steam implementation lets Android builds omit the Steamworks binary.
    stub = root / "Assets.Scripts.Core.SteamWorks" / "SteamController.cs"
    stub.parent.mkdir(parents=True, exist_ok=True)
    stub.write_text("""using UnityEngine;
namespace Assets.Scripts.Core.SteamWorks {
    public class SteamController : MonoBehaviour {
        public void Close() { }
        public void CheckTipsAchievements() { }
        public void AddAchievement(string id) { }
    }
}
""", encoding="utf-8")
    print(f"Patched {changed} C# files for Android and Unity 2019.4 compatibility")


if __name__ == "__main__":
    main()
