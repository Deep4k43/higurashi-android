package dev.sevenmod.higurashi.script

object Lexer {
    const val ID = 0
    const val NUM = 1
    const val STR = 2
    const val PUNCT = 3
    const val END = 4

    class Tok(val kind: Int, val text: String, val line: Int)

    private val MULTI = listOf("==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "++", "--")

    fun lex(src: String): List<Tok> {
        val out = ArrayList<Tok>(src.length / 6 + 16)
        var i = 0
        var line = 1
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '\n') { line++; i++; continue }
            if (c == ' ' || c == '\t' || c == '\r' || c == '\u3000') { i++; continue }
            if (c == '/' && i + 1 < n && src[i + 1] == '/') {
                while (i < n && src[i] != '\n') i++
                continue
            }
            if (c == '/' && i + 1 < n && src[i + 1] == '*') {
                i += 2
                while (i + 1 < n && !(src[i] == '*' && src[i + 1] == '/')) { if (src[i] == '\n') line++; i++ }
                i = minOf(i + 2, n)
                continue
            }
            if (c == '"') {
                val sb = StringBuilder()
                i++
                while (i < n && src[i] != '"') {
                    if (src[i] == '\\' && i + 1 < n) {
                        i++
                        sb.append(
                            when (src[i]) {
                                'n' -> '\n'
                                't' -> '\t'
                                'r' -> '\r'
                                '"' -> '"'
                                '\\' -> '\\'
                                else -> src[i]
                            }
                        )
                    } else {
                        if (src[i] == '\n') line++
                        sb.append(src[i])
                    }
                    i++
                }
                i++
                out.add(Tok(STR, sb.toString(), line))
                continue
            }
            if (c.isDigit()) {
                val s = i
                while (i < n && (src[i].isDigit() || src[i] == '.')) i++
                out.add(Tok(NUM, src.substring(s, i), line))
                continue
            }
            if (c.isLetter() || c == '_' || c == '@') {
                val s = i
                while (i < n && (src[i].isLetterOrDigit() || src[i] == '_' || src[i] == '@')) i++
                out.add(Tok(ID, src.substring(s, i), line))
                continue
            }
            var matched = false
            for (m in MULTI) {
                if (src.startsWith(m, i)) {
                    out.add(Tok(PUNCT, m, line)); i += m.length; matched = true; break
                }
            }
            if (matched) continue
            out.add(Tok(PUNCT, c.toString(), line))
            i++
        }
        out.add(Tok(END, "", line))
        return out
    }
}
