using System.IO;
using UnityEngine;

namespace Higurashi.Android
{
    /// <summary>Routes the decompiled PC assembly to the user-selected game data directory.</summary>
    public static class AndroidPaths
    {
        private static string gameRoot;

        public static string StreamingAssets
        {
            get
            {
                if (!string.IsNullOrEmpty(gameRoot)) return gameRoot;
                return Application.streamingAssetsPath;
            }
        }

        public static string SaveRoot => Path.Combine(Application.persistentDataPath, "Higurashi");

        public static void SetGameRoot(string path)
        {
            if (string.IsNullOrEmpty(path)) return;
            gameRoot = path.TrimEnd('/', '\\');
            PlayerPrefs.SetString("higurashi.gameRoot", gameRoot);
            PlayerPrefs.Save();
        }

        public static void RestoreGameRoot()
        {
            if (string.IsNullOrEmpty(gameRoot))
                gameRoot = PlayerPrefs.GetString("higurashi.gameRoot", string.Empty);
        }
    }
}
