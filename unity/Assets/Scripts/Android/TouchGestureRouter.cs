using UnityEngine;

namespace Higurashi.Android
{
    /// <summary>Maps touch gestures to the mouse and keyboard events expected by 07th-Mod.</summary>
    public sealed class TouchGestureRouter : MonoBehaviour
    {
        private Vector2 downAt;
        private float downTime;
        private bool primaryHeld;
        private bool fastForward;
        private bool multiGestureSent;
        private float nextScroll;

        private void Update()
        {
            AndroidInput.BeginFrame();
            if (Input.touchCount == 0)
            {
                primaryHeld = false;
                if (fastForward) { AndroidInput.SetKey(KeyCode.LeftControl, false); fastForward = false; }
                multiGestureSent = false;
                return;
            }

            Touch first = Input.GetTouch(0);
            AndroidInput.SetMousePosition(first.position);
            if (Input.touchCount >= 3 && !multiGestureSent)
            {
                AndroidInput.PulseKey(KeyCode.F10);
                multiGestureSent = true;
            }
            else if (Input.touchCount >= 2 && !multiGestureSent && Input.GetTouch(1).phase == TouchPhase.Began)
            {
                AndroidInput.PulseMouseButton(1);
                AndroidInput.PulseKey(KeyCode.Escape);
                multiGestureSent = true;
            }

            if (Input.touchCount == 1)
            {
                if (first.phase == TouchPhase.Began)
                {
                    downAt = first.position;
                    downTime = Time.unscaledTime;
                    primaryHeld = true;
                    AndroidInput.SetMouseButton(0, true);
                }
                if (primaryHeld && first.phase == TouchPhase.Moved)
                {
                    float dy = first.position.y - downAt.y;
                    float dx = first.position.x - downAt.x;
                    if (Mathf.Abs(dy) > 64f && Time.unscaledTime >= nextScroll)
                    {
                        AndroidInput.AddScroll(dy > 0 ? 1f : -1f);
                        nextScroll = Time.unscaledTime + 0.09f;
                    }
                    if ((Time.unscaledTime - downTime > 0.55f || dx > 110f) && !fastForward)
                    {
                        AndroidInput.SetKey(KeyCode.LeftControl, true);
                        fastForward = true;
                    }
                }
                if (first.phase == TouchPhase.Ended || first.phase == TouchPhase.Canceled)
                {
                    AndroidInput.SetMouseButton(0, false);
                    primaryHeld = false;
                    if (fastForward) { AndroidInput.SetKey(KeyCode.LeftControl, false); fastForward = false; }
                }
            }
        }

        private void LateUpdate()
        {
            // Mouse down/up pulses are consumed by the game in Update before this method runs.
        }
    }
}
