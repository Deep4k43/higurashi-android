extends Control
## Rebuilds the exact PC title screen from _AndroidUI/layout.json + PNGs that
## tools/extract_ui.py pulled out of the user's own install. Falls back to a
## clean built-in title if the extraction has not been run yet.

var game: Node
var chapter := {}

func _ready() -> void:
	set_anchors_preset(Control.PRESET_FULL_RECT)
	var layout := GamePaths.ui_root.path_join("layout.json")
	if FileAccess.file_exists(layout) and _build_from(layout):
		return
	_build_fallback()

func _build_from(path: String) -> bool:
	var f := FileAccess.open(path, FileAccess.READ)
	if f == null: return false
	var doc = JSON.parse_string(f.get_as_text())
	if typeof(doc) != TYPE_DICTIONARY: return false
	var nodes: Array = doc.get("nodes", [])
	if nodes.is_empty(): return false

	var ref := Vector2(float(doc.get("refWidth", 1280)), float(doc.get("refHeight", 720)))
	var vp := get_viewport_rect().size
	var scale: float = min(vp.x / ref.x, vp.y / ref.y)
	var origin := (vp - ref * scale) * 0.5

	nodes.sort_custom(func(a, b): return int(a.get("depth", 0)) < int(b.get("depth", 0)))

	for n in nodes:
		var sprite := String(n.get("sprite", ""))
		if sprite == "": continue
		var abs := GamePaths.ui_root.path_join(sprite)
		if not FileAccess.file_exists(abs): continue
		var img := Image.load_from_file(abs)
		if img == null: continue
		img.generate_mipmaps()
		var tex := ImageTexture.create_from_image(img)

		var w := float(n.get("w", tex.get_width()))
		var h := float(n.get("h", tex.get_height()))
		if w <= 0: w = tex.get_width()
		if h <= 0: h = tex.get_height()

		var node := TextureRect.new()
		node.texture = tex
		node.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
		node.stretch_mode = TextureRect.STRETCH_SCALE
		node.size = Vector2(w, h) * scale
		# Unity anchored positions are centre-origin with +Y up.
		node.position = origin + Vector2(
			ref.x * 0.5 + float(n.get("x", 0)) - w * 0.5,
			ref.y * 0.5 - float(n.get("y", 0)) - h * 0.5) * scale
		add_child(node)

		var action := String(n.get("action", ""))
		if action != "":
			var btn := Button.new()
			btn.flat = true
			btn.size = node.size
			btn.position = node.position
			btn.pressed.connect(func(): _do(action))
			add_child(btn)
	return true

func _build_fallback() -> void:
	var bg := TextureRect.new()
	bg.set_anchors_preset(Control.PRESET_FULL_RECT)
	bg.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	bg.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED
	var cover := Vfs.cover_key()
	if cover != "":
		var img := Image.load_from_file(cover)
		if img:
			img.generate_mipmaps()
			bg.texture = ImageTexture.create_from_image(img)
	add_child(bg)

	var shade := ColorRect.new()
	shade.color = Color(0, 0, 0, 0.45)
	shade.set_anchors_preset(Control.PRESET_FULL_RECT)
	add_child(shade)

	var vb := VBoxContainer.new()
	vb.set_anchors_preset(Control.PRESET_CENTER)
	vb.offset_left = -220; vb.offset_right = 220
	vb.offset_top = -200; vb.offset_bottom = 220
	vb.add_theme_constant_override("separation", 14)
	add_child(vb)

	var t := Label.new()
	t.text = String(chapter.get("title", "Higurashi"))
	t.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	t.add_theme_font_size_override("font_size", 46)
	t.add_theme_color_override("font_color", Color("f2ecee"))
	vb.add_child(t)

	var jp := Label.new()
	jp.text = String(chapter.get("jp", ""))
	jp.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	jp.add_theme_font_size_override("font_size", 22)
	jp.add_theme_color_override("font_color", Color("cfc4cc"))
	vb.add_child(jp)

	for item in [["Start", "start"], ["Load", "load"], ["Chapter Jump", "jump"],
				 ["Extra / Tips", "extra"], ["Config", "config"]]:
		var b := Button.new()
		b.text = item[0]
		b.custom_minimum_size = Vector2(0, 52)
		b.add_theme_font_size_override("font_size", 22)
		b.pressed.connect(func(): _do(item[1]))
		vb.add_child(b)

	var note := Label.new()
	note.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	note.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	note.add_theme_font_size_override("font_size", 13)
	note.add_theme_color_override("font_color", Color("9a8f98"))
	note.text = "Run tools/extract_ui.py on this chapter to replace this with the exact PC title screen."
	vb.add_child(note)

func _do(action: String) -> void:
	match action:
		"start": game.start_story()
		"load": game._quick_load()
		"jump": _chapter_jump()
		"config": game.pc_f10()
		"extra": _tips()

func _chapter_jump() -> void:
	var w := Window.new()
	w.title = "Chapter Jump"; w.size = Vector2i(560, 620); w.transient = true
	w.close_requested.connect(func(): w.queue_free())
	add_child(w); w.popup_centered()
	var s := ScrollContainer.new(); s.set_anchors_preset(Control.PRESET_FULL_RECT)
	w.add_child(s)
	var vb := VBoxContainer.new(); s.add_child(vb)
	for name in Vfs.list_scripts():
		var b := Button.new(); b.text = name
		b.pressed.connect(func(): w.queue_free(); game.start_story(name))
		vb.add_child(b)

func _tips() -> void:
	var w := Window.new()
	w.title = "Extra / Tips"; w.size = Vector2i(560, 420); w.transient = true
	w.close_requested.connect(func(): w.queue_free())
	add_child(w); w.popup_centered()
	var l := Label.new()
	l.set_anchors_preset(Control.PRESET_FULL_RECT)
	l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	l.text = "\n  Tips and the Music Room are driven by the chapter's own script files.\n" + \
		"  Use Chapter Jump and pick a tips_* or omake_* script if this\n" + \
		"  chapter provides them."
	w.add_child(l)
