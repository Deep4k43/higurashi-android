package dev.sevenmod.higurashi.script

sealed interface Expr {
    data class Num(val v: Int) : Expr
    data class Str(val v: String) : Expr
    data class Id(val name: String) : Expr
    data class Fn(val name: String, val args: List<Expr>) : Expr
    data class Bin(val op: String, val l: Expr, val r: Expr) : Expr
    data class Un(val op: String, val e: Expr) : Expr
}

sealed interface Ins {
    data class Marker(val name: String) : Ins
    data class Call(val name: String, val args: List<Expr>) : Ins
    data class Assign(val name: String, val value: Expr) : Ins
    data class JumpIfFalse(val cond: Expr, var target: Int) : Ins
    data class Goto(var target: Int) : Ins
    data object Ret : Ins
    data object EndBlock : Ins
}

class Program(val ins: List<Ins>, val labels: Map<String, Int>) {
    companion object {
        val EMPTY = Program(emptyList(), emptyMap())
    }

    fun entryPoint(): Int = labels["main"] ?: labels.values.minOrNull() ?: 0
}
