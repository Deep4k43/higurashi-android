using System.Collections.Generic;
using UnityEngine;

namespace Higurashi.Android
{
    /// <summary>PC-shaped input state populated by TouchGestureRouter on Android.</summary>
    public static class AndroidInput
    {
        private static readonly bool[] mouseHeld = new bool[3];
        private static readonly bool[] mouseDown = new bool[3];
        private static readonly bool[] mouseUp = new bool[3];
        private static readonly HashSet<KeyCode> held = new HashSet<KeyCode>();
        private static readonly HashSet<KeyCode> pressed = new HashSet<KeyCode>();
        private static readonly HashSet<KeyCode> released = new HashSet<KeyCode>();
        private static float scroll;

        public static Vector3 mousePosition { get; private set; }
        public static string inputString => string.Empty;
        public static string compositionString => string.Empty;
        public static Vector2 compositionCursorPos { get; set; }
        public static IMECompositionMode imeCompositionMode { get; set; }
        public static bool anyKeyDown => pressed.Count != 0 || mouseDown[0] || mouseDown[1] || mouseDown[2];
        public static int touchCount => 0;
        public static Touch[] touches => new Touch[0];

        public static Touch GetTouch(int index) { return new Touch(); }
        public static void BeginFrame()
        {
            for (int i = 0; i < 3; i++) { mouseDown[i] = false; mouseUp[i] = false; }
            pressed.Clear();
            released.Clear();
            scroll = 0f;
        }
        public static void SetMousePosition(Vector2 position) { mousePosition = position; }
        public static void SetMouseButton(int button, bool value)
        {
            if (button < 0 || button >= mouseHeld.Length) return;
            if (value && !mouseHeld[button]) mouseDown[button] = true;
            if (!value && mouseHeld[button]) mouseUp[button] = true;
            mouseHeld[button] = value;
        }
        public static void PulseMouseButton(int button) { SetMouseButton(button, true); SetMouseButton(button, false); }
        public static void SetKey(KeyCode key, bool value)
        {
            if (value && held.Add(key)) pressed.Add(key);
            else if (!value && held.Remove(key)) released.Add(key);
        }
        public static void PulseKey(KeyCode key) { pressed.Add(key); }
        public static void AddScroll(float value) { scroll += value; }
        public static bool GetMouseButton(int button) => button >= 0 && button < mouseHeld.Length && mouseHeld[button];
        public static bool GetMouseButtonDown(int button) => button >= 0 && button < mouseDown.Length && mouseDown[button];
        public static bool GetMouseButtonUp(int button) => button >= 0 && button < mouseUp.Length && mouseUp[button];
        public static bool GetKey(KeyCode key) => held.Contains(key);
        public static bool GetKeyDown(KeyCode key) => pressed.Contains(key);
        public static bool GetKeyUp(KeyCode key) => released.Contains(key);
        public static float GetAxis(string axisName) => axisName == "Mouse ScrollWheel" ? scroll : 0f;
    }
}
