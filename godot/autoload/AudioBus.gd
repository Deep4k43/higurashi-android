extends Node
## BGM / SE / voice channels loaded straight from external files.

var master := 1.0
var vol := {"bgm": 0.65, "se": 0.8, "voice": 1.0}
var _players := {}  # "bgm:0" -> AudioStreamPlayer

func _ready() -> void:
	pass

func play(kind: String, channel: int, name: String, volume: int, loop: bool) -> void:
	var abs := Vfs.find_audio(kind, name)
	if abs == "": return
	var stream: AudioStream = _load(abs, loop)
	if stream == null: return
	stop(kind, channel)
	var p := AudioStreamPlayer.new()
	add_child(p)
	p.stream = stream
	p.volume_db = linear_to_db(clampf((volume / 256.0) * vol.get(kind, 1.0) * master, 0.0001, 1.0))
	p.finished.connect(func():
		if not loop:
			p.queue_free()
			_players.erase("%s:%d" % [kind, channel]))
	p.play()
	_players["%s:%d" % [kind, channel]] = p

func _load(abs: String, loop: bool) -> AudioStream:
	var ext := abs.get_extension().to_lower()
	if ext == "ogg":
		var s := AudioStreamOggVorbis.load_from_file(abs)
		if s: s.loop = loop
		return s
	if ext == "mp3":
		var f := FileAccess.open(abs, FileAccess.READ)
		if f == null: return null
		var s := AudioStreamMP3.new()
		s.data = f.get_buffer(f.get_length())
		s.loop = loop
		return s
	return null

func stop(kind: String, channel: int) -> void:
	var key := "%s:%d" % [kind, channel]
	if _players.has(key):
		var p = _players[key]
		if is_instance_valid(p): p.queue_free()
		_players.erase(key)

func fade_out(kind: String, channel: int, ms: int) -> void:
	var key := "%s:%d" % [kind, channel]
	if not _players.has(key): return
	var p = _players[key]
	if not is_instance_valid(p): return
	var tw := create_tween()
	tw.tween_property(p, "volume_db", -60.0, ms / 1000.0)
	tw.tween_callback(func(): stop(kind, channel))

func stop_all() -> void:
	for k in _players.keys():
		var p = _players[k]
		if is_instance_valid(p): p.queue_free()
	_players.clear()
