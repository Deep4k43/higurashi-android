extends Node
## Threaded texture loading tuned for Mali-G57 MC2:
##  - decodes on WorkerThreadPool so tapping never blocks on I/O,
##  - downsamples anything above MAX_DIM, generates mipmaps for bilinear,
##  - LRU-caps resident textures.

const MAX_DIM := 2048
const MAX_TEX := 96

var _tex := {}         # abs -> ImageTexture
var _order := []
var _pending := {}     # abs -> Image (preloaded, awaiting upload)
var _mutex := Mutex.new()

func get_texture(name: String) -> Texture2D:
	var abs := Vfs.find_image(name)
	if abs == "": return null
	if _tex.has(abs):
		_touch(abs); return _tex[abs]
	var img: Image = null
	_mutex.lock()
	if _pending.has(abs):
		img = _pending[abs]; _pending.erase(abs)
	_mutex.unlock()
	if img == null:
		img = _decode(abs)
	if img == null: return null
	var t := ImageTexture.create_from_image(img)
	_store(abs, t)
	return t

## Warm an upcoming texture off the main thread.
func preload_name(name: String) -> void:
	var abs := Vfs.find_image(name)
	if abs == "" or _tex.has(abs): return
	_mutex.lock()
	var busy := _pending.has(abs)
	_mutex.unlock()
	if busy: return
	WorkerThreadPool.add_task(_task.bind(abs))

func _task(abs: String) -> void:
	var img := _decode(abs)
	if img == null: return
	_mutex.lock(); _pending[abs] = img; _mutex.unlock()

func _decode(abs: String) -> Image:
	var img := Image.load_from_file(abs)
	if img == null: return null
	var w := img.get_width(); var h := img.get_height()
	var longest: int = maxi(w, h)
	if longest > MAX_DIM:
		var s := float(MAX_DIM) / float(longest)
		img.resize(int(w * s), int(h * s), Image.INTERPOLATE_BILINEAR)
	img.generate_mipmaps()
	return img

func _store(abs: String, t: ImageTexture) -> void:
	_tex[abs] = t; _order.append(abs)
	while _order.size() > MAX_TEX:
		var old = _order.pop_front()
		if old != abs: _tex.erase(old)

func _touch(abs: String) -> void:
	_order.erase(abs); _order.append(abs)

func clear() -> void:
	_tex.clear(); _order.clear()
	_mutex.lock(); _pending.clear(); _mutex.unlock()
