extends Node
## Case-insensitive lookup over one StreamingAssets folder.
## Update/ and CGAlt/ win over Scripts/ and CG/, matching mod load order.

var _by_key := {}   # "scripts/onikakushi1.txt" -> absolute path
var _by_base := {}  # "onikakushi1" -> {path, prio}

const IMG := ["png", "jpg", "jpeg", "webp", "bmp"]
const SND := ["ogg", "mp3", "wav"]

func build(root: String) -> void:
	_by_key.clear(); _by_base.clear()
	_scan(root, "")

func _scan(dir_abs: String, rel: String) -> void:
	var d := DirAccess.open(dir_abs)
	if d == null: return
	d.list_dir_begin()
	while true:
		var name := d.get_next()
		if name == "": break
		if name.begins_with("."): continue
		var child_abs := dir_abs.path_join(name)
		var child_rel := name if rel == "" else rel + "/" + name
		if d.current_is_dir():
			_scan(child_abs, child_rel)
		else:
			var key := child_rel.to_lower()
			_by_key[key] = child_abs
			var base := name.get_basename().to_lower()
			var prio := _prio(key)
			if not _by_base.has(base) or prio >= _by_base[base]["prio"]:
				_by_base[base] = {"path": child_abs, "prio": prio}
	d.list_dir_end()

func _prio(key: String) -> int:
	if key.begins_with("cgalt/") or key.begins_with("update/"): return 3
	if key.begins_with("cg/"): return 2
	return 1

func _base(name: String) -> String:
	return name.replace("\\", "/").get_file().get_basename().to_lower()

func find_script(name: String) -> String:
	var n := name.to_lower().trim_suffix(".txt")
	for k in ["update/%s.txt" % n, "scripts/%s.txt" % n, "%s.txt" % n]:
		if _by_key.has(k): return _by_key[k]
	var b: Variant = _by_base.get(n, null)
	return b["path"] if b else ""

func list_scripts() -> Array:
	var out := []
	for k in _by_key.keys():
		if (k.begins_with("scripts/") or k.begins_with("update/")) and k.ends_with(".txt"):
			out.append(k.get_file().get_basename())
	out = out.filter(func(x): return true)
	var uniq := {}
	for s in out: uniq[s] = true
	var arr := uniq.keys(); arr.sort()
	return arr

func find_image(name: String) -> String:
	var n := name.to_lower().replace("\\", "/").lstrip("/")
	for root in ["cgalt/", "cg/", ""]:
		for e in IMG:
			var k := "%s%s.%s" % [root, n, e]
			if _by_key.has(k): return _by_key[k]
	var b: Variant = _by_base.get(_base(name), null)
	return b["path"] if b else ""

func find_audio(kind: String, name: String) -> String:
	var n := name.to_lower().replace("\\", "/").lstrip("/")
	var roots := []
	match kind:
		"bgm": roots = ["bgm/", "update/bgm/", ""]
		"se":  roots = ["se/", "sound/", "update/se/", ""]
		_:     roots = ["voice/", "voices/", "update/voice/", ""]
	for root in roots:
		for e in SND:
			var k := "%s%s.%s" % [root, n, e]
			if _by_key.has(k): return _by_key[k]
	var b: Variant = _by_base.get(_base(name), null)
	return b["path"] if b else ""

func cover_key() -> String:
	for want in ["title", "logo", "menu"]:
		for k in _by_key.keys():
			if k.find(want) != -1 and (k.begins_with("cgalt/") or k.begins_with("cg/")):
				for e in IMG:
					if k.ends_with("." + e): return _by_key[k]
	for k in _by_key.keys():
		if k.begins_with("cg"):
			for e in IMG:
				if k.ends_with("." + e): return _by_key[k]
	return ""
