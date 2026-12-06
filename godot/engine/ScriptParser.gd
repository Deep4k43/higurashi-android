extends RefCounted
class_name ScriptParser
## Tokenises and parses the C-like Higurashi / 07th-Mod dialect into a flat
## instruction list. Unknown syntax is skipped, never fatal.

# token kinds
enum { ID, NUM, STR, PUN, END }

var _t := []   # tokens: {k, s}
var _p := 0
var ins := []  # instructions
var labels := {}

static func compile(src: String) -> ScriptParser:
	var sp := ScriptParser.new()
	sp._t = ScriptParser._lex(src)
	sp._parse()
	return sp

static func _lex(src: String) -> Array:
	var out := []
	var i := 0
	var n := src.length()
	var multi := ["==","!=","<=",">=","&&","||","+=","-=","++","--"]
	while i < n:
		var c := src[i]
		if c == " " or c == "\t" or c == "\r" or c == "\n":
			i += 1; continue
		if c == "/" and i + 1 < n and src[i+1] == "/":
			while i < n and src[i] != "\n": i += 1
			continue
		if c == "/" and i + 1 < n and src[i+1] == "*":
			i += 2
			while i + 1 < n and not (src[i] == "*" and src[i+1] == "/"): i += 1
			i = min(i + 2, n); continue
		if c == "\"":
			var sb := ""
			i += 1
			while i < n and src[i] != "\"":
				if src[i] == "\\" and i + 1 < n:
					i += 1
					match src[i]:
						"n": sb += "\n"
						"t": sb += "\t"
						_: sb += src[i]
				else:
					sb += src[i]
				i += 1
			i += 1
			out.append({"k": STR, "s": sb}); continue
		if c.is_valid_int() or (c >= "0" and c <= "9"):
			var s := i
			while i < n and (src[i] >= "0" and src[i] <= "9" or src[i] == "."): i += 1
			out.append({"k": NUM, "s": src.substr(s, i - s)}); continue
		if _isword(c):
			var s := i
			while i < n and _isword(src[i]): i += 1
			out.append({"k": ID, "s": src.substr(s, i - s)}); continue
		var matched := false
		for m in multi:
			if src.substr(i, m.length()) == m:
				out.append({"k": PUN, "s": m}); i += m.length(); matched = true; break
		if matched: continue
		out.append({"k": PUN, "s": c}); i += 1
	out.append({"k": END, "s": ""})
	return out

static func _isword(c: String) -> bool:
	return c == "_" or c == "@" or (c >= "a" and c <= "z") or (c >= "A" and c <= "Z") or (c >= "0" and c <= "9")

func _peek(o := 0): return _t[min(_p + o, _t.size() - 1)]
func _take(): var x = _t[min(_p, _t.size() - 1)]; _p += 1; return x
func _at(s): return _peek()["k"] != END and _peek()["s"] == s
func _acc(s): if _at(s): _p += 1; return true; return false
func _done(): return _peek()["k"] == END

func _parse() -> void:
	var guard := 0
	while not _done() and guard < 4000000:
		guard += 1
		var t = _peek()
		var is_fn: bool = t["k"] == ID and (t["s"] in ["void","int","bool","string"]) \
			and _peek(1)["k"] == ID and _peek(2)["s"] == "("
		if is_fn:
			_p += 1
			var name = _take()["s"]
			var depth := 0
			while not _done():
				var x = _take()["s"]
				if x == "(": depth += 1
				elif x == ")": depth -= 1; if depth <= 0: break
			labels[name.to_lower()] = ins.size()
			if _at("{"):
				_block()
			else:
				_stmt()
			ins.append({"op": "ret"})
		else:
			_p += 1

func _block() -> void:
	_acc("{")
	var g := 0
	while not _done() and not _at("}") and g < 2000000:
		g += 1; _stmt()
	_acc("}")

func _stmt() -> void:
	var t = _peek()
	if t["k"] == END: return
	var s = t["s"]
	if s == "{": _block(); return
	if s == ";" or s == "}": _p += 1; return
	if t["k"] == ID and s == "if": _if(); return
	if t["k"] == ID and s == "while": _while(); return
	if t["k"] == ID and s == "return": _p += 1; _acc(";"); ins.append({"op": "ret"}); return
	if t["k"] == ID and (s == "break" or s == "continue"): _p += 1; _acc(";"); return
	if t["k"] == ID:
		var nx = _peek(1)["s"]
		if nx == "(":
			var name = _take()["s"]
			var args := _args()
			_acc(";")
			ins.append({"op": "call", "name": name, "args": args}); return
		if nx == "=":
			var name2 = _take()["s"]; _p += 1
			var e = _expr(); _acc(";")
			ins.append({"op": "set", "name": name2, "val": e}); return
		if nx == "+=" or nx == "-=":
			var name3 = _take()["s"]; var op = _take()["s"].substr(0,1)
			var e2 = _expr(); _acc(";")
			ins.append({"op": "set", "name": name3, "val": ["bin", op, ["id", name3], e2]}); return
		if nx == "++" or nx == "--":
			var name4 = _take()["s"]; var op2 = _take()["s"].substr(0,1); _acc(";")
			ins.append({"op": "set", "name": name4, "val": ["bin", op2, ["id", name4], ["num", 1]]}); return
		_p += 1; _acc(";"); return
	_p += 1

func _if() -> void:
	_p += 1; _acc("(")
	var cond = _expr(); _acc(")")
	var jz := {"op": "jz", "cond": cond, "target": -1}
	ins.append(jz)
	if _at("{"):
		_block()
	else:
		_stmt()
	if _peek()["k"] == ID and _peek()["s"] == "else":
		_p += 1
		var go := {"op": "goto", "target": -1}
		ins.append(go)
		jz["target"] = ins.size()
		if _peek()["k"] == ID and _peek()["s"] == "if": _if()
		elif _at("{"):
			_block()
		else:
			_stmt()
		go["target"] = ins.size()
	else:
		jz["target"] = ins.size()

func _while() -> void:
	_p += 1
	var start := ins.size()
	_acc("(")
	var cond = _expr(); _acc(")")
	var jz := {"op": "jz", "cond": cond, "target": -1}
	ins.append(jz)
	if _at("{"):
		_block()
	else:
		_stmt()
	ins.append({"op": "goto", "target": start})
	jz["target"] = ins.size()

func _args() -> Array:
	var a := []
	_acc("(")
	if _acc(")"): return a
	var g := 0
	while not _done() and g < 100000:
		g += 1
		a.append(_expr())
		if _acc(","): continue
		_acc(")"); break
	return a

func _expr(): return _or()
func _or():
	var l = _and()
	while _at("||"): _p += 1; l = ["bin", "||", l, _and()]
	return l
func _and():
	var l = _cmp()
	while _at("&&"): _p += 1; l = ["bin", "&&", l, _cmp()]
	return l
func _cmp():
	var l = _add()
	while _at("==") or _at("!=") or _at("<") or _at(">") or _at("<=") or _at(">="):
		var op = _take()["s"]; l = ["bin", op, l, _add()]
	return l
func _add():
	var l = _mul()
	while _at("+") or _at("-"):
		var op = _take()["s"]; l = ["bin", op, l, _mul()]
	return l
func _mul():
	var l = _un()
	while _at("*") or _at("/") or _at("%"):
		var op = _take()["s"]; l = ["bin", op, l, _un()]
	return l
func _un():
	if _at("-"): _p += 1; return ["un", "-", _un()]
	if _at("!"): _p += 1; return ["un", "!", _un()]
	if _at("+"): _p += 1; return _un()
	return _prim()
func _prim():
	var t = _peek()
	if t["k"] == NUM: _p += 1; return ["num", int(t["s"].split(".")[0])]
	if t["k"] == STR: _p += 1; return ["str", t["s"]]
	if t["k"] == ID:
		_p += 1
		if _at("("): return ["fn", t["s"], _args()]
		return ["id", t["s"]]
	if t["s"] == "(": _p += 1; var e = _expr(); _acc(")"); return e
	_p += 1; return ["num", 0]
