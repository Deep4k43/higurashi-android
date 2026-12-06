package dev.sevenmod.higurashi.script

/**
 * Parses the C-like Higurashi / 07th-Mod script dialect into a flat instruction list.
 * Unknown syntax is skipped rather than throwing, because mod scripts vary between chapters.
 */
class Parser(private val toks: List<Lexer.Tok>) {

    private var p = 0
    private val out = ArrayList<Ins>()
    private val labels = LinkedHashMap<String, Int>()

    private fun peek(off: Int = 0): Lexer.Tok = toks[minOf(p + off, toks.size - 1)]
    private fun take(): Lexer.Tok { val t = toks[minOf(p, toks.size - 1)]; p++; return t }
    private fun at(text: String): Boolean = peek().kind != Lexer.END && peek().text == text
    private fun accept(text: String): Boolean { if (at(text)) { p++; return true }; return false }
    private fun expect(text: String) { accept(text) }
    private fun done(): Boolean = peek().kind == Lexer.END

    fun parse(): Program {
        var guard = 0
        while (!done() && guard++ < 4_000_000) {
            val t = peek()
            val isFn = t.kind == Lexer.ID &&
                (t.text == "void" || t.text == "int" || t.text == "bool" || t.text == "string") &&
                peek(1).kind == Lexer.ID && peek(2).text == "("
            if (isFn) {
                p++
                val name = take().text
                var depth = 0
                while (!done()) {
                    val x = take().text
                    if (x == "(") depth++ else if (x == ")") { depth--; if (depth <= 0) break }
                }
                labels[name.lowercase()] = out.size
                out.add(Ins.Marker(name))
                if (at("{")) block() else stmt()
                out.add(Ins.Ret)
            } else {
                p++
            }
        }
        return Program(out, labels)
    }

    private fun block() {
        expect("{")
        var guard = 0
        while (!done() && !at("}") && guard++ < 2_000_000) stmt()
        accept("}")
    }

    private fun stmt() {
        val t = peek()
        if (t.kind == Lexer.END) return
        when {
            t.text == "{" -> block()
            t.text == ";" -> p++
            t.text == "}" -> p++
            t.kind == Lexer.ID && t.text == "if" -> ifStmt()
            t.kind == Lexer.ID && t.text == "while" -> whileStmt()
            t.kind == Lexer.ID && t.text == "return" -> { p++; accept(";"); out.add(Ins.Ret) }
            t.kind == Lexer.ID && (t.text == "break" || t.text == "continue") -> { p++; accept(";") }
            t.kind == Lexer.ID -> {
                when {
                    peek(1).text == "(" -> {
                        val name = take().text
                        val args = argList()
                        accept(";")
                        out.add(Ins.Call(name, args))
                    }
                    peek(1).text == "=" -> {
                        val name = take().text
                        p++
                        val e = expr()
                        accept(";")
                        out.add(Ins.Assign(name, e))
                    }
                    peek(1).text == "+=" || peek(1).text == "-=" -> {
                        val name = take().text
                        val op = take().text.substring(0, 1)
                        val e = expr()
                        accept(";")
                        out.add(Ins.Assign(name, Expr.Bin(op, Expr.Id(name), e)))
                    }
                    peek(1).text == "++" || peek(1).text == "--" -> {
                        val name = take().text
                        val op = take().text.substring(0, 1)
                        accept(";")
                        out.add(Ins.Assign(name, Expr.Bin(op, Expr.Id(name), Expr.Num(1))))
                    }
                    peek(1).kind == Lexer.ID -> { p++; stmt() }
                    else -> { p++; accept(";") }
                }
            }
            else -> p++
        }
    }

    private fun ifStmt() {
        p++
        expect("(")
        val cond = expr()
        expect(")")
        val jz = Ins.JumpIfFalse(cond, -1)
        out.add(jz)
        if (at("{")) block() else stmt()
        if (peek().kind == Lexer.ID && peek().text == "else") {
            p++
            val go = Ins.Goto(-1)
            out.add(go)
            jz.target = out.size
            if (peek().kind == Lexer.ID && peek().text == "if") ifStmt()
            else if (at("{")) block() else stmt()
            go.target = out.size
        } else {
            jz.target = out.size
        }
    }

    private fun whileStmt() {
        p++
        val start = out.size
        expect("(")
        val cond = expr()
        expect(")")
        val jz = Ins.JumpIfFalse(cond, -1)
        out.add(jz)
        if (at("{")) block() else stmt()
        out.add(Ins.Goto(start))
        jz.target = out.size
    }

    private fun argList(): List<Expr> {
        val args = ArrayList<Expr>()
        expect("(")
        if (accept(")")) return args
        var guard = 0
        while (!done() && guard++ < 100_000) {
            args.add(expr())
            if (accept(",")) continue
            accept(")")
            break
        }
        return args
    }

    // ---- expressions -----------------------------------------------------

    private fun expr(): Expr = orExpr()

    private fun orExpr(): Expr {
        var l = andExpr()
        while (at("||")) { p++; l = Expr.Bin("||", l, andExpr()) }
        return l
    }

    private fun andExpr(): Expr {
        var l = cmpExpr()
        while (at("&&")) { p++; l = Expr.Bin("&&", l, cmpExpr()) }
        return l
    }

    private fun cmpExpr(): Expr {
        var l = addExpr()
        while (at("==") || at("!=") || at("<") || at(">") || at("<=") || at(">=")) {
            val op = take().text
            l = Expr.Bin(op, l, addExpr())
        }
        return l
    }

    private fun addExpr(): Expr {
        var l = mulExpr()
        while (at("+") || at("-")) {
            val op = take().text
            l = Expr.Bin(op, l, mulExpr())
        }
        return l
    }

    private fun mulExpr(): Expr {
        var l = unary()
        while (at("*") || at("/") || at("%")) {
            val op = take().text
            l = Expr.Bin(op, l, unary())
        }
        return l
    }

    private fun unary(): Expr {
        if (at("-")) { p++; return Expr.Un("-", unary()) }
        if (at("!")) { p++; return Expr.Un("!", unary()) }
        if (at("+")) { p++; return unary() }
        return primary()
    }

    private fun primary(): Expr {
        val t = peek()
        return when {
            t.kind == Lexer.NUM -> { p++; Expr.Num(t.text.substringBefore('.').toIntOrNull() ?: 0) }
            t.kind == Lexer.STR -> { p++; Expr.Str(t.text) }
            t.kind == Lexer.ID -> {
                p++
                if (at("(")) Expr.Fn(t.text, argList()) else Expr.Id(t.text)
            }
            t.text == "(" -> { p++; val e = expr(); expect(")"); e }
            else -> { p++; Expr.Num(0) }
        }
    }

    companion object {
        fun compile(source: String): Program = Parser(Lexer.lex(source)).parse()
    }
}
