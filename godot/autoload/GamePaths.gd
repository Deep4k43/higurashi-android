extends Node
## Resolves the user-selected StreamingAssets folder, the extracted _AndroidUI
## folder and the save folder. No game data ships in the APK.

var game_root := ""
var ui_root := ""
var save_root := "user://saves"
var custom_roots: Array = []
var status_message := ""

func _ready() -> void:
	DirAccess.make_dir_recursive_absolute(save_root)
	if OS.get_name() == "Android":
		OS.request_permissions()
	_load_last()

func set_root(path: String) -> void:
	game_root = _normalize(path)
	ui_root = game_root.get_base_dir().path_join("_AndroidUI")
	var cfg := ConfigFile.new()
	cfg.load("user://last_game.cfg")
	cfg.set_value("game", "root", game_root)
	cfg.save("user://last_game.cfg")

## Register a selected game install or a parent folder containing several installs.
func add_game_folder(path: String) -> bool:
	var selected := _normalize(path.strip_edges().trim_suffix("/"))
	if not DirAccess.dir_exists_absolute(selected):
		status_message = "That folder could not be opened. Choose the game Data folder or its StreamingAssets folder."
		return false
	var roots: Array = []
	_collect_streaming_roots(selected, 0, roots)
	if roots.is_empty() and _is_streaming_root(selected):
		roots.append(selected)
	if roots.is_empty():
		status_message = "No StreamingAssets/Scripts folder found. Choose a Higurashi *_Data folder or its StreamingAssets folder."
		return false
	var cfg := ConfigFile.new()
	cfg.load("user://last_game.cfg")
	var saved: Array = cfg.get_value("game", "roots", [])
	for root in roots:
		var label: String = root.get_base_dir().get_file()
		var entry := {"label": label, "root": root}
		var exists := false
		for old in saved:
			if String(old.get("root", "")) == root:
				exists = true
				break
		if not exists:
			saved.append(entry)
	cfg.set_value("game", "roots", saved)
	cfg.save("user://last_game.cfg")
	custom_roots = saved.duplicate(true)
	status_message = "Added %d game folder(s). Tap a chapter's Play button." % roots.size()
	return true

func _is_streaming_root(path: String) -> bool:
	return DirAccess.dir_exists_absolute(path.path_join("Scripts")) \
		or DirAccess.dir_exists_absolute(path.path_join("Update"))

func _collect_streaming_roots(path: String, depth: int, roots: Array) -> void:
	if _is_streaming_root(path):
		if not roots.has(path):
			roots.append(path)
		return
	if depth >= 4:
		return
	var dir := DirAccess.open(path)
	if dir == null:
		return
	dir.list_dir_begin()
	while true:
		var name := dir.get_next()
		if name == "":
			break
		if name.begins_with(".") or not dir.current_is_dir():
			continue
		_collect_streaming_roots(path.path_join(name), depth + 1, roots)
	dir.list_dir_end()

func _load_last() -> void:
	var cfg := ConfigFile.new()
	if cfg.load("user://last_game.cfg") == OK:
		game_root = cfg.get_value("game", "root", "")
		custom_roots = cfg.get_value("game", "roots", [])
		if game_root != "":
			ui_root = game_root.get_base_dir().path_join("_AndroidUI")

func _normalize(path: String) -> String:
	path = path.trim_suffix("/")
	if path.get_file().to_lower() != "streamingassets":
		var sa := path.path_join("StreamingAssets")
		if DirAccess.dir_exists_absolute(sa):
			return sa
	return path

## Common places to auto-discover chapter folders on device.
func scan_roots() -> Array:
	var bases := [
		"/storage/emulated/0/Higurashi",
		"/storage/emulated/0/Download/Higurashi",
		"/sdcard/Higurashi",
		OS.get_user_data_dir(),
	]
	var found: Array = custom_roots.duplicate(true)
	var known := {}
	for item in found:
		known[String(item.get("root", ""))] = true
	for b in bases:
		if not DirAccess.dir_exists_absolute(b):
			continue
		var d := DirAccess.open(b)
		if d == null: continue
		d.list_dir_begin()
		while true:
			var name := d.get_next()
			if name == "": break
			if not d.current_is_dir(): continue
			var sa: String = b.path_join(name).path_join("StreamingAssets")
			if DirAccess.dir_exists_absolute(sa) and not known.has(sa):
				found.append({"label": name, "root": sa})
				known[sa] = true
			elif name.to_lower() == "streamingassets":
				var direct: String = b.path_join(name)
				if not known.has(direct):
					found.append({"label": b.get_file(), "root": direct})
					known[direct] = true
		d.list_dir_end()
	return found
