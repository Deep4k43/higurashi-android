extends Control
## Shows the launcher, then swaps in the Game node for the chosen chapter.

const CHAPTERS := [
	{"id":1,"title":"Onikakushi","jp":"鬼隠し編","kw":["onikakushi"],"accent":Color("c2303b")},
	{"id":2,"title":"Watanagashi","jp":"綿流し編","kw":["watanagashi"],"accent":Color("2f7bc2")},
	{"id":3,"title":"Tatarigoroshi","jp":"祟殺し編","kw":["tatarigoroshi"],"accent":Color("3f9d62")},
	{"id":4,"title":"Himatsubushi","jp":"暇潰し編","kw":["himatsubushi"],"accent":Color("b07a2a")},
	{"id":5,"title":"Meakashi","jp":"目明し編","kw":["meakashi"],"accent":Color("8b3fb0")},
	{"id":6,"title":"Tsumihoroboshi","jp":"罪滅し編","kw":["tsumihoroboshi"],"accent":Color("c25b2f")},
	{"id":7,"title":"Minagoroshi","jp":"皆殺し編","kw":["minagoroshi"],"accent":Color("2f9fb0")},
	{"id":8,"title":"Matsuribayashi","jp":"祭囃し編","kw":["matsuribayashi"],"accent":Color("b0962f")},
	{"id":9,"title":"Console Arcs","jp":"Rei / Hou+","kw":["rei","saikoroshi","hou"],"accent":Color("6a6f7a")},
]

var _launcher: Control

func _notification(what: int) -> void:
	if what == NOTIFICATION_APPLICATION_RESUMED and is_inside_tree():
		_show_launcher()

func _ready() -> void:
	_show_launcher()

func _show_launcher() -> void:
	for c in get_children(): c.queue_free()
	_launcher = _build_launcher()
	add_child(_launcher)

func _build_launcher() -> Control:
	var root := PanelContainer.new()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	var sb := StyleBoxFlat.new(); sb.bg_color = Color("0e0b10")
	root.add_theme_stylebox_override("panel", sb)
	var scroll := ScrollContainer.new()
	scroll.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.add_child(scroll)
	var vb := VBoxContainer.new()
	vb.add_theme_constant_override("separation", 10)
	vb.custom_minimum_size = Vector2(0, 0)
	scroll.add_child(vb)

	var title := Label.new()
	title.text = "  Higurashi  —  pick a chapter"
	title.add_theme_font_size_override("font_size", 28)
	title.add_theme_color_override("font_color", Color("ede6e8"))
	vb.add_child(title)

	var found := GamePaths.scan_roots()
	var hint := Label.new()
	hint.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	hint.add_theme_font_size_override("font_size", 14)
	hint.add_theme_color_override("font_color", Color("cfc4cc"))
	if found.is_empty():
		hint.text = "  No game folders added yet. Tap Add game folder and choose a *_Data folder or its StreamingAssets folder.\n  If the browser is empty, enable All files access in Android Settings for Higurashi."
	else:
		hint.text = "  Found %d game folder(s). Choose a chapter below." % found.size()
	if GamePaths.status_message != "":
		hint.text += "\n  " + GamePaths.status_message
	vb.add_child(hint)

	var add_game := Button.new()
	add_game.text = "Add game folder"
	add_game.custom_minimum_size = Vector2(0, 54)
	add_game.pressed.connect(_choose_game_folder)
	vb.add_child(add_game)

	var path_row := HBoxContainer.new()
	var path_edit := LineEdit.new()
	path_edit.placeholder_text = "Or paste a folder path, e.g. /storage/emulated/0/Higurashi"
	path_edit.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	path_row.add_child(path_edit)
	var use_path := Button.new()
	use_path.text = "Use path"
	use_path.pressed.connect(func(): _add_game_folder(path_edit.text))
	path_row.add_child(use_path)
	vb.add_child(path_row)

	var grid := GridContainer.new()
	grid.columns = 2
	grid.add_theme_constant_override("h_separation", 10)
	grid.add_theme_constant_override("v_separation", 10)
	vb.add_child(grid)

	for ch in CHAPTERS:
		var entry = _match_root(found, ch)
		grid.add_child(_chapter_card(ch, entry))

	var rescan := Button.new()
	rescan.text = "Rescan storage"
	rescan.pressed.connect(_show_launcher)
	vb.add_child(rescan)
	return root

func _choose_game_folder() -> void:
	if OS.get_name() == "Android":
		OS.request_permissions()
	var picker := FileDialog.new()
	picker.title = "Choose a Higurashi game folder"
	picker.file_mode = FileDialog.FILE_MODE_OPEN_DIR
	picker.access = FileDialog.ACCESS_FILESYSTEM
	picker.current_dir = "/storage/emulated/0"
	picker.dir_selected.connect(func(path: String):
		_add_game_folder(path)
		picker.queue_free())
	picker.canceled.connect(func(): picker.queue_free())
	add_child(picker)
	picker.popup_centered_ratio(0.9)

func _add_game_folder(path: String) -> void:
	GamePaths.add_game_folder(path)
	_show_launcher()

func _match_root(found: Array, ch: Dictionary):
	for f in found:
		var low: String = String(f["label"]).to_lower()
		for k in ch["kw"]:
			if low.find(k) != -1: return f
		var rx := RegEx.new(); rx.compile("ep0*(\\d+)")
		var r := rx.search(low)
		if r and int(r.get_string(1)) == ch["id"]: return f
	return null

func _chapter_card(ch: Dictionary, entry) -> Control:
	var panel := PanelContainer.new()
	panel.custom_minimum_size = Vector2(300, 140)
	var sb := StyleBoxFlat.new()
	sb.bg_color = Color("17131a")
	sb.border_color = ch["accent"]
	sb.set_border_width_all(1)
	sb.set_corner_radius_all(10)
	sb.content_margin_left = 12; sb.content_margin_right = 12
	sb.content_margin_top = 10; sb.content_margin_bottom = 10
	panel.add_theme_stylebox_override("panel", sb)

	var vb := VBoxContainer.new()
	panel.add_child(vb)

	var t := Label.new()
	t.text = "%02d  %s" % [ch["id"], ch["title"]] if ch["id"] <= 8 else ch["title"]
	t.add_theme_font_size_override("font_size", 19)
	t.add_theme_color_override("font_color", ch["accent"])
	vb.add_child(t)

	var jp := Label.new()
	jp.text = ch["jp"]
	jp.add_theme_font_size_override("font_size", 13)
	jp.add_theme_color_override("font_color", Color("cfc4cc"))
	vb.add_child(jp)

	vb.add_child(Control.new())

	var btn := Button.new()
	if entry == null:
		btn.text = "Not found in storage"
		btn.disabled = true
	else:
		btn.text = "Play"
		btn.pressed.connect(func(): _launch(ch, String(entry["root"])))
	vb.add_child(btn)
	return panel

func _launch(ch: Dictionary, root: String) -> void:
	GamePaths.set_root(root)
	Vfs.build(GamePaths.game_root)
	TexCache.clear()
	for c in get_children(): c.queue_free()
	var game = preload("res://scripts/Game.gd").new()
	game.chapter = ch
	add_child(game)
