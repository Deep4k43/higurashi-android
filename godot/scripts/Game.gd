extends Control
## The 1:1 stage: PC title screen from layout.json, then ADV/NVL rendering,
## sprite layers with lip-sync and blinking, backlog, F10 menu.

var chapter := {}
var current_script := ""
var speaker_name := ""
var full_text := ""
var visible_chars := 0
var pending_choices := []
var backlog := []
var nvl_mode := false

var _bg: TextureRect
var _bg_prev: TextureRect
var _sprite_root: Control
var _sprites := {}           # layer -> {node, name, base}
var _adv_box: Panel
var _name_label: Label
var _text_label: RichTextLabel
var _nvl_box: Panel
var _nvl_label: RichTextLabel
var _choice_box: VBoxContainer
var _flash: ColorRect
var _stage: Control
var _interp: Interpreter
var _title_layer: Control
var _settings := {"english": true, "text_speed": 45, "auto_delay": 1400,
	"lipsync": true, "sprite_spread": 1.0, "nvl": false}
var _lip_until := 0.0
var _blink_at := 0.0

func _ready() -> void:
	set_anchors_preset(Control.PRESET_FULL_RECT)
	_build_stage()
	_build_adv()
	_build_nvl()
	_build_choices()
	_build_input()
	_show_title()

# ---------------- stage construction ----------------

func _build_stage() -> void:
	var back := ColorRect.new()
	back.color = Color.BLACK
	back.set_anchors_preset(Control.PRESET_FULL_RECT)
	add_child(back)

	_stage = Control.new()
	_stage.set_anchors_preset(Control.PRESET_FULL_RECT)
	_stage.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(_stage)

	_bg_prev = TextureRect.new()
	_bg_prev.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_bg_prev.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	_bg_prev.set_anchors_preset(Control.PRESET_FULL_RECT)
	_bg_prev.modulate.a = 0.0
	_bg_prev.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_stage.add_child(_bg_prev)

	_bg = TextureRect.new()
	_bg.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	_bg.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	_bg.set_anchors_preset(Control.PRESET_FULL_RECT)
	_bg.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_stage.add_child(_bg)

	_sprite_root = Control.new()
	_sprite_root.set_anchors_preset(Control.PRESET_FULL_RECT)
	_sprite_root.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_stage.add_child(_sprite_root)

	_flash = ColorRect.new()
	_flash.color = Color(1, 1, 1, 0)
	_flash.set_anchors_preset(Control.PRESET_FULL_RECT)
	_flash.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_stage.add_child(_flash)

func _build_adv() -> void:
	_adv_box = Panel.new()
	_adv_box.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	_adv_box.offset_left = 70; _adv_box.offset_right = -70
	_adv_box.offset_top = -190; _adv_box.offset_bottom = -24
	var sb := StyleBoxFlat.new()
	sb.bg_color = Color(0.04, 0.035, 0.06, 0.74)
	sb.set_corner_radius_all(8)
	sb.content_margin_left = 26; sb.content_margin_right = 26
	sb.content_margin_top = 14; sb.content_margin_bottom = 14
	_adv_box.add_theme_stylebox_override("panel", sb)
	_adv_box.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(_adv_box)

	var vb := VBoxContainer.new()
	vb.set_anchors_preset(Control.PRESET_FULL_RECT)
	vb.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_adv_box.add_child(vb)

	_name_label = Label.new()
	_name_label.add_theme_font_size_override("font_size", 22)
	_name_label.add_theme_color_override("font_color", Color("ffd27a"))
	vb.add_child(_name_label)

	_text_label = RichTextLabel.new()
	_text_label.bbcode_enabled = false
	_text_label.scroll_active = false
	_text_label.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_text_label.add_theme_font_size_override("normal_font_size", 26)
	_text_label.add_theme_color_override("default_color", Color("f2ecee"))
	_text_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	vb.add_child(_text_label)

func _build_nvl() -> void:
	_nvl_box = Panel.new()
	_nvl_box.set_anchors_preset(Control.PRESET_FULL_RECT)
	_nvl_box.offset_left = 90; _nvl_box.offset_right = -90
	_nvl_box.offset_top = 60; _nvl_box.offset_bottom = -60
	var sb := StyleBoxFlat.new()
	sb.bg_color = Color(0.03, 0.03, 0.05, 0.80)
	sb.set_corner_radius_all(6)
	sb.content_margin_left = 30; sb.content_margin_right = 30
	sb.content_margin_top = 24; sb.content_margin_bottom = 24
	_nvl_box.add_theme_stylebox_override("panel", sb)
	_nvl_box.visible = false
	_nvl_box.mouse_filter = Control.MOUSE_FILTER_IGNORE
	add_child(_nvl_box)

	_nvl_label = RichTextLabel.new()
	_nvl_label.set_anchors_preset(Control.PRESET_FULL_RECT)
	_nvl_label.bbcode_enabled = false
	_nvl_label.scroll_following = true
	_nvl_label.add_theme_font_size_override("normal_font_size", 24)
	_nvl_label.add_theme_color_override("default_color", Color("f2ecee"))
	_nvl_label.mouse_filter = Control.MOUSE_FILTER_IGNORE
	_nvl_box.add_child(_nvl_label)

func _build_choices() -> void:
	_choice_box = VBoxContainer.new()
	_choice_box.set_anchors_preset(Control.PRESET_CENTER)
	_choice_box.offset_left = -300; _choice_box.offset_right = 300
	_choice_box.offset_top = -120; _choice_box.offset_bottom = 120
	_choice_box.add_theme_constant_override("separation", 12)
	_choice_box.visible = false
	add_child(_choice_box)

func _build_input() -> void:
	var router = preload("res://input/TouchRouter.gd").new()
	router.game = self
	add_child(router)
	var bar = preload("res://input/EdgeBar.gd").new()
	bar.game = self
	add_child(bar)

# ---------------- PC title screen ----------------

func _show_title() -> void:
	_title_layer = preload("res://ui/TitleScreen.gd").new()
	_title_layer.game = self
	_title_layer.chapter = chapter
	add_child(_title_layer)
	_adv_box.visible = false

func start_story(from_script := "") -> void:
	if is_instance_valid(_title_layer):
		_title_layer.queue_free()
	_adv_box.visible = true
	_interp = Interpreter.new()
	_interp.stage = self
	_interp.settings = _settings
	add_child(_interp)
	var entry := from_script if from_script != "" else _interp.entry_script(chapter.get("kw", []))
	if entry == "":
		set_text("", "No readable scripts in this folder.")
		return
	_interp.start(entry)
	_interp.run()

# ---------------- stage API used by the interpreter ----------------

func set_background(name: String, ms: int) -> void:
	var tex := TexCache.get_texture(name) if name != "" else null
	_bg_prev.texture = _bg.texture
	_bg_prev.modulate.a = 1.0 if _bg.texture != null else 0.0
	_bg.texture = tex
	if ms <= 16 or _bg_prev.texture == null:
		_bg_prev.modulate.a = 0.0
		return
	var tw := create_tween()
	tw.tween_property(_bg_prev, "modulate:a", 0.0, ms / 1000.0)
	tw.tween_callback(func(): _bg_prev.texture = null)

func set_sprite(layer: int, name: String, pos: int, ms: int) -> void:
	if name == "":
		fade_sprite(layer, ms); return
	var tex := TexCache.get_texture(name)
	if tex == null: return
	var e = _sprites.get(layer, null)
	var node: TextureRect
	if e == null:
		node = TextureRect.new()
		node.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
		node.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
		node.mouse_filter = Control.MOUSE_FILTER_IGNORE
		node.modulate.a = 0.0
		_sprite_root.add_child(node)
		_sprites[layer] = {"node": node, "name": name, "base": name}
	else:
		node = e["node"]
		e["name"] = name; e["base"] = name
	node.texture = tex
	_place(node, pos)
	node.z_index = layer
	var tw := create_tween()
	tw.tween_property(node, "modulate:a", 1.0, max(ms, 16) / 1000.0)

func _place(node: TextureRect, pos: int) -> void:
	var spread: float = _settings.get("sprite_spread", 1.0)
	var frac := 0.5
	if abs(pos) > 40:
		frac = 0.5 + pos / 1280.0
	else:
		match pos:
			1: frac = 0.30
			2: frac = 0.70
			3: frac = 0.16
			4: frac = 0.84
			5: frac = 0.40
			6: frac = 0.60
			7: frac = 0.24
			8: frac = 0.76
			_: frac = 0.50
	frac = 0.5 + (frac - 0.5) * spread
	var vp := get_viewport_rect().size
	var h := vp.y
	var w := h * (float(node.texture.get_width()) / float(node.texture.get_height()))
	node.size = Vector2(w, h)
	node.position = Vector2(vp.x * frac - w * 0.5, 0)

func move_sprite(layer: int, pos: int) -> void:
	var e = _sprites.get(layer, null)
	if e: _place(e["node"], pos)

func fade_sprite(layer: int, ms: int) -> void:
	var e = _sprites.get(layer, null)
	if e == null: return
	var node = e["node"]
	_sprites.erase(layer)
	var tw := create_tween()
	tw.tween_property(node, "modulate:a", 0.0, max(ms, 16) / 1000.0)
	tw.tween_callback(func(): node.queue_free())

func fade_all(ms: int) -> void:
	for k in _sprites.keys().duplicate(): fade_sprite(k, ms)

func clear_sprites() -> void:
	for k in _sprites.keys().duplicate(): fade_sprite(k, 0)

func clear_visuals() -> void:
	clear_sprites()
	_bg.texture = null; _bg_prev.texture = null
	set_text("", "")

func shake(power: int, ms: int) -> void:
	var amp := clampf(float(power), 1.0, 60.0)
	var steps := clampi(ms / 40, 1, 40)
	var tw := create_tween()
	for i in steps:
		var decay := 1.0 - float(i) / float(steps)
		tw.tween_property(_stage, "position",
			Vector2(randf_range(-amp, amp) * decay, randf_range(-amp, amp) * decay), 0.04)
	tw.tween_property(_stage, "position", Vector2.ZERO, 0.04)

func flash() -> void:
	_flash.color = Color(1, 1, 1, 1)
	var tw := create_tween()
	tw.tween_property(_flash, "color:a", 0.0, 0.3)

func set_speaker(name: String) -> void:
	speaker_name = name
	_name_label.text = name

func set_text(name: String, text: String) -> void:
	if name != "": speaker_name = name
	_name_label.text = speaker_name
	full_text = text
	visible_chars = text.length() if text == "" else visible_chars
	if text == "":
		_text_label.text = ""
		if nvl_mode: pass

func reveal_all() -> void:
	visible_chars = full_text.length()

func push_backlog(who: String, line: String, voice: String) -> void:
	backlog.append({"speaker": who, "text": line, "voice": voice})
	while backlog.size() > 400: backlog.pop_front()
	if nvl_mode:
		_nvl_label.text += ("\n\n" if _nvl_label.text != "" else "") + \
			(("[" + who + "] ") if who != "" else "") + line

func show_choices(list: Array) -> void:
	for c in _choice_box.get_children(): c.queue_free()
	for item in list:
		var b := Button.new()
		b.text = item["text"]
		b.custom_minimum_size = Vector2(0, 56)
		b.add_theme_font_size_override("font_size", 22)
		b.pressed.connect(func(): _interp.choose(item["target"]))
		_choice_box.add_child(b)
	_choice_box.visible = true

func hide_choices() -> void:
	_choice_box.visible = false
	for c in _choice_box.get_children(): c.queue_free()

func on_finished() -> void:
	set_text("", "Chapter finished. Two-finger tap to return.")

# ---------------- lip-sync and blinking ----------------

func start_lipsync(voice: String) -> void:
	if not _settings.get("lipsync", true): return
	var abs := Vfs.find_audio("voice", voice)
	if abs == "": return
	# Mouth frames animate for roughly the voice clip's length; the mod sprite
	# naming convention appends _1.._3 for mouth states on the same base.
	_lip_until = Time.get_ticks_msec() / 1000.0 + 2.5

func _process(_d: float) -> void:
	_tick_text()
	_tick_lipsync()
	_tick_blink()

func _tick_text() -> void:
	if nvl_mode:
		_nvl_box.visible = true; _adv_box.visible = false
	else:
		_nvl_box.visible = false
		_adv_box.visible = _choice_box.visible == false and (full_text != "" or speaker_name != "")
	_text_label.text = full_text.substr(0, visible_chars)

func _tick_lipsync() -> void:
	var now := Time.get_ticks_msec() / 1000.0
	if now > _lip_until: return
	var frame := int(now * 9.0) % 3 + 1
	for k in _sprites.keys():
		var e = _sprites[k]
		var base: String = e["base"]
		if base == "": continue
		var rx := RegEx.new(); rx.compile("_[0-9]$")
		var stem := rx.sub(base, "", true)
		var tex := TexCache.get_texture("%s_%d" % [stem, frame])
		if tex: e["node"].texture = tex

func _tick_blink() -> void:
	var now := Time.get_ticks_msec() / 1000.0
	if now < _blink_at: return
	_blink_at = now + randf_range(3.0, 6.5)
	# Mod sprites use a _b suffix for the closed-eye frame where available.
	for k in _sprites.keys():
		var e = _sprites[k]
		var closed := TexCache.get_texture(String(e["base"]) + "_b")
		if closed == null: continue
		var node = e["node"]
		var open = node.texture
		node.texture = closed
		get_tree().create_timer(0.11).timeout.connect(func():
			if is_instance_valid(node): node.texture = open)

# ---------------- virtual PC events from the touch router ----------------

func pc_left_click() -> void:
	if _choice_box.visible: return
	if _interp: _interp.advance()

func pc_escape() -> void:
	if is_instance_valid(_title_layer): return
	_open_pause()

func pc_f10() -> void:
	_open_mod_menu()

func pc_wheel(dir: int) -> void:
	if dir > 0: _open_backlog()
	elif _backlog_win and is_instance_valid(_backlog_win):
		_backlog_win.get_node("S").scroll_vertical += 90

func pc_ctrl(down: bool) -> void:
	if _interp: _interp.hold_ff = down

func pc_ctrl_tap() -> void:
	if _interp: _interp.skip = not _interp.skip

func pc_auto() -> void:
	if _interp:
		_interp.auto = not _interp.auto
		if _interp.auto: _interp.advance()

# ---------------- menus ----------------

var _backlog_win: Window

func _open_backlog() -> void:
	if _backlog_win and is_instance_valid(_backlog_win): return
	_backlog_win = _make_window("Backlog", Vector2i(900, 560))
	var s := ScrollContainer.new(); s.name = "S"
	s.set_anchors_preset(Control.PRESET_FULL_RECT)
	_backlog_win.add_child(s)
	var vb := VBoxContainer.new()
	s.add_child(vb)
	for b in backlog:
		var l := Label.new()
		l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		l.custom_minimum_size = Vector2(860, 0)
		l.text = (("[" + b["speaker"] + "]  ") if b["speaker"] != "" else "") + b["text"]
		vb.add_child(l)
	s.scroll_vertical = 999999

func _open_pause() -> void:
	var w := _make_window("Pause", Vector2i(520, 420))
	var vb := VBoxContainer.new()
	vb.set_anchors_preset(Control.PRESET_FULL_RECT)
	vb.add_theme_constant_override("separation", 10)
	w.add_child(vb)
	for item in ["Save", "Load", "Config (F10)", "Back to title", "Close"]:
		var b := Button.new(); b.text = item
		b.custom_minimum_size = Vector2(0, 48)
		b.pressed.connect(func():
			match item:
				"Save": _quick_save()
				"Load": _quick_load()
				"Config (F10)": w.queue_free(); _open_mod_menu()
				"Back to title": w.queue_free(); _back_to_title()
				_: w.queue_free()
			)
		vb.add_child(b)

func _open_mod_menu() -> void:
	var w := _make_window("07th-Mod Settings", Vector2i(620, 560))
	var vb := VBoxContainer.new()
	vb.set_anchors_preset(Control.PRESET_FULL_RECT)
	vb.add_theme_constant_override("separation", 8)
	w.add_child(vb)

	vb.add_child(_toggle("ADV / NVL mode", nvl_mode, func(v):
		nvl_mode = v; _settings["nvl"] = v))
	vb.add_child(_toggle("English script", _settings["english"], func(v):
		_settings["english"] = v))
	vb.add_child(_toggle("Lip-sync animation", _settings["lipsync"], func(v):
		_settings["lipsync"] = v))
	vb.add_child(_slider("Text speed", _settings["text_speed"], 5, 200, func(v):
		_settings["text_speed"] = int(v)))
	vb.add_child(_slider("Auto delay (ms)", _settings["auto_delay"], 300, 5000, func(v):
		_settings["auto_delay"] = int(v)))
	vb.add_child(_slider("Sprite spread", _settings["sprite_spread"] * 100.0, 40, 160, func(v):
		_settings["sprite_spread"] = v / 100.0))
	vb.add_child(_slider("Music volume", AudioBus.vol["bgm"] * 100.0, 0, 100, func(v):
		AudioBus.vol["bgm"] = v / 100.0))
	vb.add_child(_slider("Voice volume", AudioBus.vol["voice"] * 100.0, 0, 100, func(v):
		AudioBus.vol["voice"] = v / 100.0))
	vb.add_child(_slider("SE volume", AudioBus.vol["se"] * 100.0, 0, 100, func(v):
		AudioBus.vol["se"] = v / 100.0))

	var close := Button.new(); close.text = "Close"
	close.pressed.connect(func(): w.queue_free())
	vb.add_child(close)

func _toggle(label: String, value: bool, cb: Callable) -> Control:
	var hb := HBoxContainer.new()
	var l := Label.new(); l.text = label; l.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	hb.add_child(l)
	var c := CheckButton.new(); c.button_pressed = value
	c.toggled.connect(cb)
	hb.add_child(c)
	return hb

func _slider(label: String, value: float, lo: float, hi: float, cb: Callable) -> Control:
	var vb := VBoxContainer.new()
	var l := Label.new(); l.text = "%s: %d" % [label, int(value)]
	vb.add_child(l)
	var s := HSlider.new()
	s.min_value = lo; s.max_value = hi; s.value = value
	s.custom_minimum_size = Vector2(0, 36)
	s.value_changed.connect(func(v):
		l.text = "%s: %d" % [label, int(v)]
		cb.call(v))
	vb.add_child(s)
	return vb

func _make_window(title: String, size: Vector2i) -> Window:
	var w := Window.new()
	w.title = title
	w.size = size
	w.transient = true
	w.exclusive = false
	w.close_requested.connect(func(): w.queue_free())
	add_child(w)
	w.popup_centered()
	return w

func _back_to_title() -> void:
	if _interp:
		_interp.stop(); _interp.queue_free(); _interp = null
	AudioBus.stop_all()
	clear_visuals()
	_show_title()

# ---------------- saves ----------------

func _quick_save() -> void:
	var f := FileAccess.open(GamePaths.save_root.path_join("quick.json"), FileAccess.WRITE)
	if f == null: return
	f.store_string(JSON.stringify({
		"script": current_script, "speaker": speaker_name,
		"text": full_text, "backlog": backlog.slice(max(0, backlog.size() - 80))}))

func _quick_load() -> void:
	var p := GamePaths.save_root.path_join("quick.json")
	if not FileAccess.file_exists(p): return
	var f := FileAccess.open(p, FileAccess.READ)
	var d = JSON.parse_string(f.get_as_text())
	if typeof(d) != TYPE_DICTIONARY: return
	backlog = d.get("backlog", [])
	if _interp:
		_interp.stop(); _interp.queue_free(); _interp = null
	clear_visuals()
	start_story(String(d.get("script", "")))
