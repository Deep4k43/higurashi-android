extends Node
## Resolves the user-selected StreamingAssets folder, the extracted _AndroidUI
## folder and the save folder. No game data ships in the APK.

var game_root := ""
var ui_root := ""
var save_root := "user://saves"

func _ready() -> void:
	DirAccess.make_dir_recursive_absolute(save_root)
	if OS.get_name() == "Android":
		OS.request_permissions()
	_load_last()

func set_root(path: String) -> void:
	game_root = _normalize(path)
	ui_root = game_root.get_base_dir().path_join("_AndroidUI")
	var cfg := ConfigFile.new()
	cfg.set_value("game", "root", game_root)
	cfg.save("user://last_game.cfg")

func _load_last() -> void:
	var cfg := ConfigFile.new()
	if cfg.load("user://last_game.cfg") == OK:
		game_root = cfg.get_value("game", "root", "")
		if game_root != "":
			ui_root = game_root.get_base_dir().path_join("_AndroidUI")

func _normalize(path: String) -> String:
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
	var found := []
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
			if DirAccess.dir_exists_absolute(sa):
				found.append({"label": name, "root": sa})
			elif name.to_lower() == "streamingassets":
				found.append({"label": b.get_file(), "root": b.path_join(name)})
		d.list_dir_end()
	return found
