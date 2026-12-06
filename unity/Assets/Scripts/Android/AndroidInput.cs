using System.Collections.Generic;
using UnityEngine;

/// Virtual PC mouse + keyboard the gesture router writes into. patch_sources.py
/// rewrites the fetched core's Input.* calls to come through here, so the real
/// game logic keeps believing it reads a desktop mouse. In the shell it simply
/// backs the touch router and edge bar.
public static class AndroidInput
{
    private class Btn { public bool down, held, up; }

    private static readonly Btn[] Mouse = { new Btn(), new Btn(), new Btn() };
    private static readonly Dictionary<KeyCode, Btn> Keys = new Dictionary<KeyCode, Btn>();
    private static Vector3 _pos;
    private static float _scroll;
    private static bool _anyDown;
    private static readonly List<int> _relMouse = new List<int>();
    private static readonly List<KeyCode> _relKey = new List<KeyCode>();

    public static Vector3 mousePosition { get { return _pos; } }
    public static bool anyKeyDown { get { return _anyDown; } }
    public static bool anyKey { get { return Mouse[0].held || Mouse[1].held; } }

    public static bool GetMouseButton(int b) { return M(b).held; }
    public static bool GetMouseButtonDown(int b) { return M(b).down; }
    public static bool GetMouseButtonUp(int b) { return M(b).up; }

    public static bool GetKey(KeyCode k) { Btn b; return Keys.TryGetValue(k, out b) && b.held; }
    public static bool GetKeyDown(KeyCode k) { Btn b; return Keys.TryGetValue(k, out b) && b.down; }
    public static bool GetKeyUp(KeyCode k) { Btn b; return Keys.TryGetValue(k, out b) && b.up; }

    public static float GetAxis(string axis) { return axis == "Mouse ScrollWheel" ? _scroll : 0f; }
    public static float GetAxisRaw(string axis) { return GetAxis(axis); }

    public static int touchCount { get { return Input.touchCount; } }
    public static Touch GetTouch(int i) { return Input.GetTouch(i); }

    public static void SetPosition(Vector2 p) { _pos = new Vector3(p.x, p.y, 0f); }
    public static void SetScroll(float v) { _scroll = v; }

    public static void PressMouse(int b) { var x = M(b); x.down = true; x.held = true; _anyDown = true; }
    public static void ReleaseMouse(int b) { var x = M(b); x.up = true; x.held = false; }
    public static void ClickMouse(int b) { PressMouse(b); _relMouse.Add(b); }

    public static void PressKey(KeyCode k) { var x = K(k); x.down = true; x.held = true; _anyDown = true; }
    public static void ReleaseKey(KeyCode k) { var x = K(k); x.up = true; x.held = false; }
    public static void TapKey(KeyCode k) { PressKey(k); _relKey.Add(k); }

    public static void EndFrame()
    {
        for (int i = 0; i < _relMouse.Count; i++) ReleaseMouse(_relMouse[i]);
        _relMouse.Clear();
        for (int i = 0; i < _relKey.Count; i++) ReleaseKey(_relKey[i]);
        _relKey.Clear();
        for (int i = 0; i < Mouse.Length; i++) { Mouse[i].down = false; Mouse[i].up = false; }
        foreach (var kv in Keys) { kv.Value.down = false; kv.Value.up = false; }
        _scroll = 0f;
        _anyDown = false;
    }

    private static Btn M(int b) { return Mouse[Mathf.Clamp(b, 0, 2)]; }
    private static Btn K(KeyCode k)
    {
        Btn b;
        if (!Keys.TryGetValue(k, out b)) { b = new Btn(); Keys[k] = b; }
        return b;
    }
}
