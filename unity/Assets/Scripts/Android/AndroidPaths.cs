using System;
using System.IO;
using UnityEngine;

/// Resolves the StreamingAssets folder the Compose picker passed in through the
/// Android intent extra "gameRoot", plus a writable save folder. Nothing game
/// related ships in the APK; this only points at the user's own storage.
public static class AndroidPaths
{
    private static string _root;
    private static string _saves;
    private static bool _resolved;

    public static string GameRoot
    {
        get { if (!_resolved) Resolve(); return _root; }
    }

    public static string StreamingAssets { get { return GameRoot; } }

    public static string UiRoot
    {
        get
        {
            var root = GameRoot;
            if (string.IsNullOrEmpty(root)) return "";
            var parent = Path.GetDirectoryName(root);
            return string.IsNullOrEmpty(parent) ? root : Path.Combine(parent, "_AndroidUI");
        }
    }

    public static string SaveRoot
    {
        get
        {
            if (_saves == null)
            {
                _saves = Path.Combine(Application.persistentDataPath, "saves");
                try { Directory.CreateDirectory(_saves); } catch (Exception e) { Debug.LogWarning(e.Message); }
            }
            return _saves;
        }
    }

    public static bool HasValidRoot()
    {
        var r = GameRoot;
        return !string.IsNullOrEmpty(r) && Directory.Exists(r);
    }

    private static void Resolve()
    {
        _resolved = true;
        _root = "";
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
            using (var intent = activity.Call<AndroidJavaObject>("getIntent"))
            {
                _root = intent.Call<string>("getStringExtra", "gameRoot") ?? "";
            }
        }
        catch (Exception e) { Debug.LogWarning("[AndroidPaths] intent read failed: " + e.Message); }
#endif
        if (string.IsNullOrEmpty(_root))
        {
            var f = Path.Combine(Application.persistentDataPath, "gameroot.txt");
            if (File.Exists(f)) { try { _root = File.ReadAllText(f).Trim(); } catch { } }
        }
        if (!string.IsNullOrEmpty(_root))
        {
            var leaf = Path.GetFileName(_root.TrimEnd('/', '\\'));
            if (!string.Equals(leaf, "StreamingAssets", StringComparison.OrdinalIgnoreCase))
            {
                var sa = Path.Combine(_root, "StreamingAssets");
                if (Directory.Exists(sa)) _root = sa;
            }
        }
        Debug.Log("[AndroidPaths] game root = " + _root);
    }
}
