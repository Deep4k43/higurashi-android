extends Control
## Translucent left-edge strip: CTRL, ESC, F10, AUTO. Fades when idle so the
## 1:1 PC screen stays uncluttered.

var game: Node
const IDLE_FADE := 3.0
var _last_touch := 0.0

func _ready() -> void:
	set_anchors_preset(Control.PRESET_LEFT_WIDE)
	mouse_filter = Control.MOUSE_FILTER_IGNORE
	custom_minimum_size = Vector2(76, 0)
	var vb := VBoxContainer.new()
	vb.set_anchors_preset(Control.PRESET_CENTER_LEFT)
	vb.offset_top = -150; vb.offset_bottom = 150
	vb.add_theme_constant_override("separation", 8)
	add_child(vb)
	for item in [["CTRL", "ctrl"], ["ESC", "esc"], ["F10", "f10"], ["AUTO", "auto"]]:
		var b := Button.new()
		b.text = item[0]
		b.custom_minimum_size = Vector2(66, 58)
		b.add_theme_font_size_override("font_size", 13)
		b.pressed.connect(func():
			_last_touch = Time.get_ticks_msec() / 1000.0
			match item[1]:
				"ctrl": game.pc_ctrl_tap()
				"esc": game.pc_escape()
				"f10": game.pc_f10()
				"auto": game.pc_auto()
			)
		vb.add_child(b)
	modulate.a = 0.30

func _input(event: InputEvent) -> void:
	if event is InputEventScreenTouch or event is InputEventScreenDrag:
		_last_touch = Time.get_ticks_msec() / 1000.0

func _process(_d: float) -> void:
	var idle := Time.get_ticks_msec() / 1000.0 - _last_touch
	var target := 0.30 if idle < IDLE_FADE else 0.10
	modulate.a = lerpf(modulate.a, target, 0.08)
