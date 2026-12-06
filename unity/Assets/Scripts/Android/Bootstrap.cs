using System;
using System.IO;
using System.Reflection;
using UnityEngine;

/// Shell entry point. It does NOT fake the game core. It validates the chosen
/// folder, installs the input shim and edge bar, and shows a diagnostic HUD.
/// When a compiled 07th-Mod core is present (added later by you), it looks for
/// an optional integration type "GameCoreLauncher" and calls its static
/// Launch(string gameRoot). Until then it reports exactly what is missing.
public class Bootstrap : MonoBehaviour
{
    private string[] _lines = new string[0];
    private bool _coreStarted;

    private void Awake()
    {
        DontDestroyOnLoad(gameObject);
        Application.targetFrameRate = 60;
        Screen.sleepTimeout = SleepTimeout.NeverSleep;

        gameObject.AddComponent<TouchGestureRouter>();
        gameObject.AddComponent<EdgeGestureBar>();

        Diagnose();
        TryStartCore();
    }

    private void Diagnose()
    {
        var root = AndroidPaths.StreamingAssets;
        var list = new System.Collections.Generic.List<string>();
        list.Add("Higurashi Android shell - diagnostic");
        list.Add("");
        list.Add("game root : " + (string.IsNullOrEmpty(root) ? "<none passed in>" : root));

        if (string.IsNullOrEmpty(root) || !Directory.Exists(root))
        {
            list.Add("");
            list.Add("No StreamingAssets folder was supplied.");
            list.Add("Return to the picker and choose a HigurashiEpXX_Data folder.");
            _lines = list.ToArray();
            return;
        }

        list.Add("Scripts/   : " + State(Path.Combine(root, "Scripts")));
        list.Add("Update/    : " + State(Path.Combine(root, "Update")));
        list.Add("CG/        : " + State(Path.Combine(root, "CG")));
        list.Add("CGAlt/     : " + State(Path.Combine(root, "CGAlt")));
        list.Add("BGM/       : " + State(Path.Combine(root, "BGM")));
        list.Add("SE/        : " + State(Path.Combine(root, "SE")));
        list.Add("voice/     : " + State(Path.Combine(root, "voice")));
        list.Add("_AndroidUI : " + State(AndroidPaths.UiRoot));
        list.Add("");
        list.Add("save folder: " + AndroidPaths.SaveRoot);
        _lines = list.ToArray();
    }

    private static string State(string path)
    {
        try
        {
            if (!Directory.Exists(path)) return "missing";
            int n = Directory.GetFileSystemEntries(path).Length;
            return "ok (" + n + " entries)";
        }
        catch (Exception e) { return "error: " + e.Message; }
    }

    /// Optional hook. When you add a compiled core plus a small GameCoreLauncher
    /// class with "public static void Launch(string gameRoot)", this calls it.
    private void TryStartCore()
    {
        var t = Type.GetType("GameCoreLauncher");
        if (t == null)
        {
            foreach (var asm in AppDomain.CurrentDomain.GetAssemblies())
            {
                t = asm.GetType("GameCoreLauncher");
                if (t != null) break;
            }
        }
        if (t == null) return;
        var m = t.GetMethod("Launch", BindingFlags.Public | BindingFlags.Static);
        if (m == null) return;
        try
        {
            m.Invoke(null, new object[] { AndroidPaths.StreamingAssets });
            _coreStarted = true;
        }
        catch (Exception e) { Debug.LogError("GameCoreLauncher.Launch failed: " + e); }
    }

    private void OnGUI()
    {
        if (_coreStarted) return;
        var style = new GUIStyle(GUI.skin.label)
        {
            fontSize = Mathf.RoundToInt(Screen.height * 0.028f),
            alignment = TextAnchor.UpperLeft,
            wordWrap = true
        };
        style.normal.textColor = Color.white;
        GUI.Label(new Rect(Screen.width * 0.12f, Screen.height * 0.08f,
            Screen.width * 0.76f, Screen.height * 0.84f),
            string.Join("\n", _lines), style);
    }
}
