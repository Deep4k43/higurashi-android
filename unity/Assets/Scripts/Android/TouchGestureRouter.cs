using UnityEngine;

/// Maps touch to the PC control scheme and writes it into AndroidInput.
///  1-finger tap        left click
///  2-finger tap        right click + Escape
///  3-finger tap        F10
///  vertical swipe      mouse wheel (backlog scroll), fed continuously
///  long press / swipe right   hold / toggle Left Ctrl (skip)
public class TouchGestureRouter : MonoBehaviour
{
    public float longPressSeconds = 0.42f;
    public float swipeThresholdPx = 90f;
    public float scrollStepPx = 70f;

    private float _startTime;
    private Vector2 _accum;
    private int _maxFingers;
    private bool _ctrlHeld;
    private bool _consumed;
    private float _scrollCarry;
    private bool _active;

    private void Update()
    {
        int tc = Input.touchCount;
        if (tc == 0) { EndStroke(); return; }

        Touch t = Input.GetTouch(0);
        AndroidInput.SetPosition(t.position);
        _maxFingers = Mathf.Max(_maxFingers, tc);

        if (t.phase == TouchPhase.Began && tc == 1)
        {
            _active = true;
            _startTime = Time.unscaledTime;
            _accum = Vector2.zero;
            _maxFingers = 1;
            _consumed = false;
            _scrollCarry = 0f;
        }

        if (t.phase == TouchPhase.Moved) _accum += t.deltaPosition;

        if (_maxFingers == 1 && Mathf.Abs(_accum.y) > Mathf.Abs(_accum.x) &&
            Mathf.Abs(_accum.y) > swipeThresholdPx)
        {
            _scrollCarry += t.deltaPosition.y;
            while (Mathf.Abs(_scrollCarry) >= scrollStepPx)
            {
                float dir = Mathf.Sign(_scrollCarry);
                AndroidInput.SetScroll(dir);
                _scrollCarry -= dir * scrollStepPx;
                _consumed = true;
            }
        }

        if (!_ctrlHeld && !_consumed && _maxFingers == 1 &&
            Time.unscaledTime - _startTime > longPressSeconds && _accum.magnitude < 30f)
        {
            _ctrlHeld = true;
            AndroidInput.PressKey(KeyCode.LeftControl);
        }

        if (t.phase == TouchPhase.Ended || t.phase == TouchPhase.Canceled)
        {
            float dt = Time.unscaledTime - _startTime;
            bool still = _accum.magnitude < 30f;
            bool swipeRight = _accum.x > swipeThresholdPx && Mathf.Abs(_accum.x) > Mathf.Abs(_accum.y);

            if (_ctrlHeld) { AndroidInput.ReleaseKey(KeyCode.LeftControl); _ctrlHeld = false; }
            else if (!_consumed)
            {
                if (swipeRight) AndroidInput.TapKey(KeyCode.LeftControl);
                else if (_maxFingers >= 3) AndroidInput.TapKey(KeyCode.F10);
                else if (_maxFingers == 2) { AndroidInput.ClickMouse(1); AndroidInput.TapKey(KeyCode.Escape); }
                else if (still && dt < 0.6f) AndroidInput.ClickMouse(0);
            }
            EndStroke();
        }
    }

    private void EndStroke()
    {
        if (_ctrlHeld) { AndroidInput.ReleaseKey(KeyCode.LeftControl); _ctrlHeld = false; }
        _maxFingers = 0;
        _active = false;
    }

    private void LateUpdate()
    {
        AndroidInput.EndFrame();
    }
}
