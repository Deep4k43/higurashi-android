extends Node
class_name Interpreter
## Executes the parsed 07th-Mod instruction stream and drives the stage.

signal advance_requested
signal line_shown(speaker, text)
signal choices_shown(list)

var stage: Node          # Game node (provides draw helpers)
var settings: Dictionary

var _programs := {}
var _stack := []         # [{name, ins, labels, ip}]
var _globals := {}
var _last_voice := ""
var _running := false
var _waiting := false
var _choice_target := ""
var _choosing := false
var skip := false
var auto := false
var hold_ff := false

const LINE_MODE := {"Line_Normal":0,"Line_Continue":1,"Line_ContinueAfterTyping":2,"Line_WaitForInput":3}
const PRELOAD_WINDOW := 20
var _last_preload_ip := -1

func program_for(name: String):
	var key := name.to_lower().trim_suffix(".txt")
	if _programs.has(key): return _programs[key]
	var abs := Vfs.find_script(key)
	if abs == "": return null
	var f := FileAccess.open(abs, FileAccess.READ)
	if f == null: return null
	var sp: Variant = ScriptParser.compile(f.get_as_text())
	if _programs.size() > 6: _programs.clear()
	_programs[key] = sp
	return sp

func entry_script(keywords: Array) -> String:
	var scripts := Vfs.list_scripts()
	if scripts.is_empty(): return ""
	var pool := scripts.filter(func(s):
		for k in keywords:
			if s.to_lower().begins_with(k): return true
		return false)
	if pool.is_empty(): pool = scripts
	var numbered := []
	for s in pool:
		var m := RegEx.new(); m.compile("(\\d+)$")
		var r := m.search(s)
		if r: numbered.append({"n": int(r.get_string(1)), "s": s})
	numbered.sort_custom(func(a, b): return a["n"] < b["n"])
	return numbered[0]["s"] if numbered.size() > 0 else pool[0]

func start(name: String) -> void:
	_stack.clear()
	var sp: Variant = program_for(name)
	if sp == null: return
	stage.current_script = name
	_stack.append({"name": name, "sp": sp, "ip": _entry(sp)})

func _entry(sp) -> int:
	if sp.labels.has("main"): return sp.labels["main"]
	var vals: Array = sp.labels.values()
	return vals.min() if vals.size() > 0 else 0

func jump_to_script(name: String) -> void:
	var sp: Variant = program_for(name)
	if sp == null: return
	_stack.clear(); stage.clear_visuals()
	stage.current_script = name
	_stack.append({"name": name, "sp": sp, "ip": _entry(sp)})
	advance_requested.emit()

func advance() -> void:
	if stage.visible_chars < stage.full_text.length():
		stage.reveal_all(); return
	if _waiting:
		advance_requested.emit()

func choose(target: String) -> void:
	if _choosing:
		_choice_target = target; _choosing = false
		advance_requested.emit()

func run() -> void:
	_running = true
	var guard := 0
	while _running and _stack.size() > 0:
		var fr = _stack[-1]
		if fr["ip"] < 0 or fr["ip"] >= fr["sp"].ins.size():
			_stack.pop_back(); continue
		var i = fr["sp"].ins[fr["ip"]]
		fr["ip"] += 1
		await _exec(i, fr)
		guard += 1
		if guard % 2000 == 0: await get_tree().process_frame
	_running = false
	stage.on_finished()

func stop() -> void:
	_running = false

func _exec(i: Dictionary, fr: Dictionary) -> void:
	match i["op"]:
		"ret": _stack.pop_back()
		"goto": fr["ip"] = i["target"]
		"jz": if _eval(i["cond"]) == 0: fr["ip"] = i["target"]
		"set": _set_flag(i["name"], _eval(i["val"]))
		"call": await _cmd(i["name"], i["args"])

# -------- flags / expressions --------

func _set_flag(name, v): _globals[name] = v
func _flag(name):
	if LINE_MODE.has(name): return LINE_MODE[name]
	if name == "TRUE": return 1
	if name == "FALSE" or name == "NULL": return 0
	return _globals.get(name, 0)

func _eval(e):
	match e[0]:
		"num": return e[1]
		"str": return 0 if e[1] == "" else 1
		"id": return _flag(e[1])
		"un":
			if e[1] == "-": return -_eval(e[2])
			if e[1] == "!": return 0 if _eval(e[2]) != 0 else 1
			return _eval(e[2])
		"bin":
			var l = _eval(e[2])
			if e[1] == "&&": return 1 if l != 0 and _eval(e[3]) != 0 else 0
			if e[1] == "||": return 1 if l != 0 or _eval(e[3]) != 0 else 0
			var r = _eval(e[3])
			match e[1]:
				"+": return l + r
				"-": return l - r
				"*": return l * r
				"/": return 0 if r == 0 else int(l / r)
				"%": return 0 if r == 0 else l % r
				"==": return 1 if l == r else 0
				"!=": return 1 if l != r else 0
				"<": return 1 if l < r else 0
				">": return 1 if l > r else 0
				"<=": return 1 if l <= r else 0
				">=": return 1 if l >= r else 0
		"fn":
			match e[1]:
				"GetGlobalFlag","GetLocalFlag","GetFlag": return _flag(_s(e[2][0]) if e[2].size() > 0 else "")
				"IsLanguageEnglish": return 1 if settings.get("english", true) else 0
				"GetRandomNumber","Random":
					var m = _eval(e[2][0]) if e[2].size() > 0 else 1
					return 0 if m <= 0 else (randi() % m)
	return 0

func _s(e) -> String:
	match e[0]:
		"str": return e[1]
		"id": return "" if e[1] == "NULL" else e[1]
		"num": return str(e[1])
	return ""

func _n(args: Array, idx: int, dv := 0) -> int:
	return _eval(args[idx]) if idx < args.size() else dv

func _last_time(args: Array, dv: int) -> int:
	for k in range(args.size() - 1, -1, -1):
		if args[k][0] == "num" and args[k][1] >= 1 and args[k][1] <= 20000:
			return args[k][1]
	return dv

var _ff: bool:
	get: return skip or hold_ff

# -------- command dispatch --------

func _cmd(raw: String, args: Array) -> void:
	var name := raw.trim_prefix("Mod")
	match name:
		"OutputLine":
			var jpn := _s(args[0]) if args.size() > 0 else ""
			var jpt := _s(args[1]) if args.size() > 1 else ""
			var enn := _s(args[2]) if args.size() > 2 else ""
			var ent := _s(args[3]) if args.size() > 3 else ""
			var mode := _mode(args, 4)
			var en: bool = settings.get("english", true) and (ent != "" or enn != "")
			await _output(_name(enn if en else jpn), _clean(ent if en else jpt), mode)
		"OutputLineAll":
			await _output("", _clean(_s(args[1]) if args.size() > 1 else _s(args[0])), _mode(args, 2))
		"ClearMessage","ClearText":
			stage.set_text("", "");
		"Wait","WaitForTime":
			if not _ff: await _sleep(_n(args, 0, 0))
		"WaitForInput","ClickWait":
			await _wait_click()
		"DrawScene","DrawBG","ChangeScene","DrawSceneWithMask","DrawSceneWithMaskSpecify":
			var ms := _last_time(args, 400)
			stage.set_background(_s(args[0]), ms)
			if not _ff: await _sleep(min(ms, 500))
		"FadeOutScene","FadeOutBG":
			stage.set_background("", _last_time(args, 400)); stage.clear_sprites()
		"DrawCharacter","DrawCharacterWithFiltering":
			stage.set_sprite(_n(args, 0, 1), _s(args[2]) if args.size() > 2 else "", _n(args, 1, 0), _last_time(args, 200))
		"DrawBustshot","DrawBustshotWithFiltering","DrawSprite","DrawSpriteWithFiltering":
			stage.set_sprite(_n(args, 0, 1), _s(args[1]) if args.size() > 1 else "", _n(args, 2, 0), _last_time(args, 200))
		"FadeBustshot","FadeBustshotWithFiltering","FadeSprite","FadeCharacter":
			stage.fade_sprite(_n(args, 0, 1), _last_time(args, 200))
		"FadeAllBustshots","ClearAllBustshots","FadeAllSprites":
			stage.fade_all(_last_time(args, 200))
		"MoveBustshot","MoveSprite":
			stage.move_sprite(_n(args, 0, 1), _n(args, 2, 0))
		"ShakeScreen","ShakeScreenWithValues","Shake":
			stage.shake(_n(args, 1, 12), _n(args, 0, 400))
		"DrawScreenFlash","ScreenFlash":
			stage.flash()
		"PlayBGM": AudioBus.play("bgm", _n(args,0,0), _s(args[1]) if args.size()>1 else "", _n(args,2,128), true)
		"StopBGM": AudioBus.stop("bgm", _n(args,0,0))
		"FadeOutBGM","FadeBGM": AudioBus.fade_out("bgm", _n(args,0,0), _n(args,1,500))
		"PlaySE","PlaySe": AudioBus.play("se", _n(args,0,0), _s(args[1]) if args.size()>1 else "", _n(args,2,128), false)
		"FadeOutSE","StopSE": AudioBus.fade_out("se", _n(args,0,0), _n(args,1,200))
		"PlayVoice":
			_last_voice = _s(args[1]) if args.size() > 1 else ""
			AudioBus.play("voice", _n(args,0,0), _last_voice, _n(args,2,256), false)
			stage.start_lipsync(_last_voice)
		"PlayVoiceLS","PlayVoiceLSC":
			_last_voice = _s(args[2]) if args.size() > 2 else ""
			AudioBus.play("voice", _n(args,1,0), _last_voice, _n(args,3,256), false)
			stage.start_lipsync(_last_voice)
		"StopVoice": AudioBus.stop("voice", _n(args,0,0))
		"SetGlobalFlag","SetLocalFlag","SetFlag": _set_flag(_s(args[0]), _n(args,1,0))
		"AddChoice","SetChoice": stage.pending_choices.append({"text": _s(args[0]), "target": _s(args[1]) if args.size()>1 else ""})
		"ShowChoices","DisplayChoices","ChoiceSelection": await _show_choices()
		"CallScript","LoadScript": _call_script(_s(args[0]))
		"JumpScript","NextScript","GotoScript","ChangeScript":
			var tgt := _s(args[0])
			if tgt != "": jump_to_script(tgt)
		"JumpSection","Goto","JumpBlock":
			var fr = _stack[-1]
			var lbl := _s(args[0]).to_lower()
			if fr["sp"].labels.has(lbl): fr["ip"] = fr["sp"].labels[lbl]
		"EndScenario","GameEnd","ReturnToTitle": _stack.clear(); _running = false
		_: pass

func _mode(args: Array, idx: int) -> int:
	if idx < args.size():
		var a = args[idx]
		if a[0] == "id" and LINE_MODE.has(a[1]): return LINE_MODE[a[1]]
		return _eval(a)
	return 0

func _output(speaker: String, body: String, mode: int) -> void:
	if body == "" and speaker == "": return
	if speaker != "": stage.set_speaker(speaker)
	var cont := mode == 1 or mode == 2
	var line: String = (stage.full_text + body) if (cont and stage.full_text != "") else body
	stage.push_backlog(stage.speaker_name, body, _last_voice)
	_last_voice = ""
	await _type(line)
	if mode == 0 or mode == 3: await _wait_click()

func _type(line: String) -> void:
	stage.set_text(stage.speaker_name, line)
	stage.full_text = line
	stage.visible_chars = 0
	if _ff: stage.reveal_all(); return
	var cps: int = clampi(int(settings.get("text_speed", 45)), 5, 400)
	var step := 1.0 / float(cps)
	while stage.visible_chars < line.length():
		if _ff or stage.visible_chars >= line.length(): stage.reveal_all(); return
		stage.visible_chars += 1
		await get_tree().create_timer(step).timeout

func _wait_click() -> void:
	_preload_ahead()
	if _ff: await get_tree().process_frame; return
	_waiting = true
	if auto:
		var sec: float = float(settings.get("auto_delay", 1400)) / 1000.0 + stage.full_text.length() * 0.012
		get_tree().create_timer(sec).timeout.connect(func():
			if auto and _waiting: advance_requested.emit())
	await advance_requested
	_waiting = false

func _sleep(ms: int) -> void:
	await get_tree().create_timer(clampf(ms / 1000.0, 0.0, 10.0)).timeout

func _show_choices() -> void:
	if stage.pending_choices.is_empty(): return
	var list: Array = stage.pending_choices.duplicate()
	stage.pending_choices.clear()
	choices_shown.emit(list)
	stage.show_choices(list)
	_choosing = true
	await advance_requested
	stage.hide_choices()
	if _choice_target != "":
		var fr = _stack[-1]
		if fr["sp"].labels.has(_choice_target.to_lower()):
			fr["ip"] = fr["sp"].labels[_choice_target.to_lower()]
		else:
			_call_script(_choice_target)
	_choice_target = ""

func _call_script(name: String) -> void:
	if name == "": return
	var sp: Variant = program_for(name)
	if sp == null: return
	stage.current_script = name
	if _stack.size() > 24: _stack.pop_front()
	_stack.append({"name": name, "sp": sp, "ip": _entry(sp)})

func _preload_ahead() -> void:
	var fr = _stack[-1]
	if fr["ip"] == _last_preload_ip: return
	_last_preload_ip = fr["ip"]
	var code = fr["sp"].ins
	var end = min(code.size(), fr["ip"] + PRELOAD_WINDOW)
	for k in range(fr["ip"], end):
		var i = code[k]
		if i["op"] != "call": continue
		var nm := String(i["name"]).trim_prefix("Mod")
		var a: Array = i["args"]
		if nm in ["DrawScene","DrawBG","ChangeScene","DrawSceneWithMask"]:
			if a.size() > 0 and a[0][0] == "str": TexCache.preload_name(a[0][1])
		elif nm in ["DrawCharacter","DrawCharacterWithFiltering"]:
			if a.size() > 2 and a[2][0] == "str": TexCache.preload_name(a[2][1])
		elif nm in ["DrawBustshot","DrawBustshotWithFiltering","DrawSprite"]:
			if a.size() > 1 and a[1][0] == "str": TexCache.preload_name(a[1][1])

func _name(s: String) -> String:
	return s.replace("\\n", " ").replace("　", " ").strip_edges().trim_suffix(":").strip_edges()

func _clean(s: String) -> String:
	var r := s.replace("\\n", "\n").replace("<br>", "\n")
	var rx := RegEx.new(); rx.compile("<[^>]{1,24}>")
	r = rx.sub(r, "", true)
	return r.replace("　", " ").strip_edges()
