using UnityEngine;

/// Translucent left-edge strip for Ctrl / Esc / F10 / Auto, drawn outside the
/// 16:9 stage so the PC screen stays uncluttered. Fades out when idle.
public class EdgeGestureBar : MonoBehaviour
{
    public float idleFadeSeconds = 3f;
    private float _lastTouch;
    private GUIStyle _style;

    private struct Item { public string label; public KeyCode key; }
    private readonly Item[] _items =
    {
        new Item { label = "CTRL", key = KeyCode.LeftControl },
        new Item { label = "ESC",  key = KeyCode.Escape },
        new Item { label = "F10",  key = KeyCode.F10 },
        new Item { label = "AUTO", key = KeyCode.A }
    };

    private void Update()
    {
        if (Input.touchCount > 0) _lastTouch = Time.unscaledTime;
    }

    private void OnGUI()
    {
        float idle = Time.unscaledTime - _lastTouch - idleFadeSeconds;
        float alpha = Mathf.Max(Mathf.Clamp01(1f - idle), 0.10f) * 0.35f;
        if (_style == null)
        {
            _style = new GUIStyle(GUI.skin.button);
            _style.fontSize = Mathf.RoundToInt(Screen.height * 0.022f);
        }
        float w = Screen.width * 0.062f;
        float h = Screen.height * 0.11f;
        float y = (Screen.height - h * _items.Length) * 0.5f;
        Color prev = GUI.color;
        GUI.color = new Color(1f, 1f, 1f, alpha);
        for (int i = 0; i < _items.Length; i++)
        {
            var r = new Rect(2f, y + i * h, w, h - 4f);
            if (GUI.Button(r, _items[i].label, _style))
            {
                AndroidInput.TapKey(_items[i].key);
                _lastTouch = Time.unscaledTime;
            }
        }
        GUI.color = prev;
    }
}
