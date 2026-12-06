extends Node
## Maps touch to the PC control scheme.
##  1 tap = left click, 2-finger tap = right click / Esc, 3-finger tap = F10,
##  swipe up/down = mouse wheel (backlog), long-press or swipe right = Ctrl.

var game: Node

const LONG_PRESS := 0.42
const SWIPE_PX := 90.0
const SCROLL_STEP := 70.0

var _start_time := 0.0
var _start_pos := Vector2.ZERO
var _accum := Vector2.ZERO
var _max_fingers := 0
var _ctrl_held := false
var _consumed := false
var _scroll_carry := 0.0
var _active := false

func _unhandled_input(event: InputEvent) -> void:
	if event is InputEventScreenTouch:
		if event.pressed:
			if not _active:
				_active = true
				_start_time = Time.get_ticks_msec() / 1000.0
				_start_pos = event.position
				_accum = Vector2.ZERO
				_max_fingers = 1
				_consumed = false
				_scroll_carry = 0.0
			_max_fingers = max(_max_fingers, event.index + 1)
		else:
			if event.index == 0:
				_release()
	elif event is InputEventScreenDrag:
		_accum += event.relative
		if _max_fingers == 1 and abs(_accum.y) > abs(_accum.x) and abs(_accum.y) > SWIPE_PX:
			_scroll_carry += event.relative.y
			while abs(_scroll_carry) >= SCROLL_STEP:
				var dir := -1 if _scroll_carry > 0 else 1
				game.pc_wheel(dir)
				_scroll_carry -= sign(_scroll_carry) * SCROLL_STEP
				_consumed = true

func _process(_d: float) -> void:
	if not _active or _ctrl_held or _consumed: return
	if _max_fingers != 1: return
	if Time.get_ticks_msec() / 1000.0 - _start_time > LONG_PRESS and _accum.length() < 30.0:
		_ctrl_held = true
		game.pc_ctrl(true)

func _release() -> void:
	if not _active: return
	_active = false
	var dt := Time.get_ticks_msec() / 1000.0 - _start_time
	var still := _accum.length() < 30.0
	var swipe_right: bool = _accum.x > SWIPE_PX and abs(_accum.x) > abs(_accum.y)

	if _ctrl_held:
		_ctrl_held = false
		game.pc_ctrl(false)
	elif not _consumed:
		if swipe_right: game.pc_ctrl_tap()
		elif _max_fingers >= 3: game.pc_f10()
		elif _max_fingers == 2: game.pc_escape()
		elif still and dt < 0.6: game.pc_left_click()
	_max_fingers = 0
