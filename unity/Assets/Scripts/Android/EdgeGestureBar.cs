using UnityEngine;

namespace Higurashi.Android
{
    /// <summary>Small fallback controls for auto, skip, MODMenu and the PC context menu.</summary>
    public sealed class EdgeGestureBar : MonoBehaviour
    {
        private GUIStyle style;
        private float lastTouch;

        private void OnGUI()
        {
            if (style == null) style = new GUIStyle(GUI.skin.button) { fontSize = 12 };
            Color old = GUI.color;
            GUI.color = new Color(1f, 1f, 1f, Time.unscaledTime - lastTouch < 3f ? 0.58f : 0.25f);
            GUILayout.BeginArea(new Rect(4, Screen.height * 0.28f, 68, 180));
            if (GUILayout.Button("Auto", style)) { AndroidInput.PulseKey(KeyCode.A); lastTouch = Time.unscaledTime; }
            if (GUILayout.Button("Skip", style)) { AndroidInput.SetKey(KeyCode.LeftControl, true); lastTouch = Time.unscaledTime; }
            if (GUILayout.Button("Menu", style)) { AndroidInput.PulseKey(KeyCode.F10); lastTouch = Time.unscaledTime; }
            if (GUILayout.Button("Back", style)) { AndroidInput.PulseKey(KeyCode.Escape); lastTouch = Time.unscaledTime; }
            GUILayout.EndArea();
            GUI.color = old;
        }
    }
}
