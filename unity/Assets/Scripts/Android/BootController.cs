using UnityEngine;

namespace Higurashi.Android
{
    /// <summary>Reads the launcher's selected data path before the game systems initialize.</summary>
    public sealed class BootController : MonoBehaviour
    {
        private void Awake()
        {
            AndroidPaths.RestoreGameRoot();
#if UNITY_ANDROID && !UNITY_EDITOR
            try
            {
                using (var player = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
                using (var activity = player.GetStatic<AndroidJavaObject>("currentActivity"))
                using (var intent = activity.Call<AndroidJavaObject>("getIntent"))
                {
                    AndroidPaths.SetGameRoot(intent.Call<string>("getStringExtra", "gamePath"));
                }
            }
            catch (System.Exception exception) { Debug.LogWarning("Could not read game path from launcher: " + exception.Message); }
#endif
            DontDestroyOnLoad(gameObject);
            gameObject.AddComponent<TouchGestureRouter>();
            gameObject.AddComponent<EdgeGestureBar>();
            Debug.Log("Higurashi Android booted. Game path: " + AndroidPaths.StreamingAssets);
        }
    }
}
