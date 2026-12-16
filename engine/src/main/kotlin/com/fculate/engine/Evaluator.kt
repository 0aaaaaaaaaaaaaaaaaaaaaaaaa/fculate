package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import kotlin.math.*
import kotlin.random.Random

/** Mutable calculator memory context: variables A-F, X, Y, M, Ans, PreAns, Matrices, Vectors. */
class CalcContext(var settings: CalcSettings = CalcSettings()) {
    val vars = mutableMapOf<String, Value>(
        "A" to Num.ZERO.v(), "B" to Num.ZERO.v(), "C" to Num.ZERO.v(),
        "D" to Num.ZERO.v(), "E" to Num.ZERO.v(), "F" to Num.ZERO.v(),
        "X" to Num.ZERO.v(), "Y" to Num.ZERO.v(), "M" to Num.ZERO.v(),
        "x" to Num.ZERO.v(), "y" to Num.ZERO.v(),
        "Ans" to Num.ZERO.v(), "PreAns" to Num.ZERO.v(),
    )
    val matrices = mutableMapOf<String, Value.Matrix>(
        "MatA" to Value.Matrix.build(2, 2) { r, c -> if (r == c) Num.ONE else Num.ZERO },
        "MatB" to Value.Matrix.build(2, 2) { r, c -> Num.of((r * 2 + c + 1).toLong()) },
        "MatC" to Value.Matrix.build(3, 3) { r, c -> if (r == c) Num.ONE else Num.ZERO },
        "MatD" to Value.Matrix.build(3, 3) { _, _ -> Num.ZERO },
        "MatAns" to Value.Matrix.identity(2),
    )
    val vectors = mutableMapOf<String, Value.Vector>(
        "VctA" to Value.Vector(listOf(Num.of(1), Num.of(0), Num.of(0))),
        "VctB" to Value.Vector(listOf(Num.of(0), Num.of(1), Num.of(0))),
        "VctC" to Value.Vector(listOf(Num.of(0), Num.of(0), Num.of(1))),
        "VctD" to Value.Vector(listOf(Num.of(1), Num.of(2), Num.of(3))),
        "VctAns" to Value.Vector(listOf(Num.ZERO, Num.ZERO, Num.ZERO)),
    )

    /** Names of variables explicitly assigned a value by the user (STO, CALC, Pol/Rec, Variables screen). */
    val assignedVars = mutableSetOf<String>()

    fun getVar(name: String): Value {
        if (name in matrices) return matrices[name]!!
        if (name in vectors) return vectors[name]!!
        return vars[name] ?: vars[name.uppercase()] ?: Num.ZERO.v()
    }

    fun isAssigned(name: String): Boolean =
        name in assignedVars || name.uppercase() in assignedVars

    fun setVar(name: String, v: Value) {
        if (name == "x" || name == "X") { vars["X"] = v; vars["x"] = v; assignedVars += "X"; assignedVars += "x"; return }
        if (name == "y" || name == "Y") { vars["Y"] = v; vars["y"] = v; assignedVars += "Y"; assignedVars += "y"; return }
        if (v is Value.Matrix && name.startsWith("Mat")) { matrices[name] = v; return }
        if (v is Value.Vector && name.startsWith("Vct")) { vectors[name] = v; return }
        vars[name] = v
        if (name != "Ans" && name != "PreAns") assignedVars += name
    }

    fun recordAns(v: Value) {
        vars["PreAns"] = vars["Ans"] ?: Num.ZERO.v()
        vars["Ans"] = v
        if (v is Value.Matrix) matrices["MatAns"] = v
        if (v is Value.Vector) vectors["VctAns"] = v
    }
}

sealed class Expr {
    data class NumberLit(val raw: String) : Expr()
    data class Ident(val name: String) : Expr()
    data class Unary(val op: String, val inner: Expr) : Expr()
    data class Postfix(val op: String, val inner: Expr) : Expr()
    data class Binary(val op: String, val left: Expr, val right: Expr, val implicit: Boolean = false) : Expr()
    data class Call(val name: String, val args: List<Expr>) : Expr()
    data class Dms(val deg: Expr, val min: Expr?, val sec: Expr?) : Expr()
}

private enum class TokType { NUM, IDENT, OP, LPAREN, RPAREN, COMMA, EOF }
private data class Tok(val type: TokType, val text: String, val pos: Int)

object ExprParser {
    private val unicodeAliases = mapOf(
        '−' to "-", '–' to "-", '—' to "-",
        '×' to "*", '·' to "*", '∙' to "*",
        '÷' to "/", 'π' to "pi", '√' to "sqrt",
        '∞' to "inf", '≠' to "!=", '≤' to "<=", '≥' to ">=",
    )

    private fun normalize(src: String): String {
        val sb = StringBuilder(src.length + 16)
        var i = 0
        while (i < src.length) {
            when {
                src.startsWith("×10^", i) -> { sb.append("×10^"); i += 4 }
                src.startsWith("÷R", i) -> { sb.append("÷R"); i += 2 }
                src.startsWith("sin⁻¹", i) -> { sb.append("asin"); i += 5 }
                src.startsWith("cos⁻¹", i) -> { sb.append("acos"); i += 5 }
                src.startsWith("tan⁻¹", i) -> { sb.append("atan"); i += 5 }
                src.startsWith("sinh⁻¹", i) -> { sb.append("asinh"); i += 6 }
                src.startsWith("cosh⁻¹", i) -> { sb.append("acosh"); i += 6 }
                src.startsWith("tanh⁻¹", i) -> { sb.append("atanh"); i += 6 }
                src.startsWith("³√", i) -> { sb.append("cbrt"); i += 2 }
                src.startsWith("⁻¹", i) -> { sb.append("^(-1)"); i += 2 }
                src[i] == '²' -> { sb.append("^(2)"); i++ }
                src[i] == '³' -> { sb.append("^(3)"); i++ }
                src[i] == '⁴' -> { sb.append("^(4)"); i++ }
                src[i] == '′' || src[i] == '’' -> { sb.append("'"); i++ }
                src[i] == '″' || src[i] == '”' -> { sb.append("\""); i++ }
                src[i] in unicodeAliases -> { sb.append(unicodeAliases[src[i]]); i++ }
                else -> { sb.append(src[i]); i++ }
            }
        }
        return sb.toString()
    }

    private fun tokenize(input: String): List<Tok> {
        val s = normalize(input)
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c.isWhitespace()) { i++; continue }
            if (s.startsWith("×10^", i)) { out += Tok(TokType.OP, "E10", i); i += 4; continue }
            if (s.startsWith("÷R", i)) { out += Tok(TokType.OP, "÷R", i); i += 2; continue }
            if (c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit())) {
                val start = i
                while (i < s.length && s[i].isDigit()) i++
                if (i < s.length && s[i] == '.') {
                    i++
                    while (i < s.length && s[i].isDigit()) i++
                }
                if (i < s.length && (s[i] == 'E' || s[i] == 'e')) {
                    val next = i + 1
                    val hasExp = (next < s.length && s[next].isDigit()) ||
                        (next + 1 < s.length && (s[next] == '+' || s[next] == '-') && s[next + 1].isDigit())
                    if (hasExp) {
                        i++
                        if (s[i] == '+' || s[i] == '-') i++
                        while (i < s.length && s[i].isDigit()) i++
                    }
                }
                out += Tok(TokType.NUM, s.substring(start, i), start)
                continue
            }
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_' || s[i] == '#')) i++
                val word = s.substring(start, i)
                if (word == "nPr" || word == "nCr") out += Tok(TokType.OP, word, start)
                else out += Tok(TokType.IDENT, word, start)
                continue
            }
            val two = if (i + 1 < s.length) s.substring(i, i + 2) else ""
            if (two in setOf("!=", "<=", ">=", "==")) {
                out += Tok(TokType.OP, two, i); i += 2; continue
            }
            when (c) {
                '(' -> out += Tok(TokType.LPAREN, "(", i)
                ')' -> out += Tok(TokType.RPAREN, ")", i)
                ',' -> out += Tok(TokType.COMMA, ",", i)
                '+', '-', '*', '/', '^', '!', '%', '∠', '°', '\'', '"', '=', '<', '>', '→' ->
                    out += Tok(TokType.OP, c.toString(), i)
                else -> throw CalcException(CalcError.SYNTAX, i, "Unexpected '$c'")
            }
            i++
        }
        out += Tok(TokType.EOF, "", s.length)
        return out
    }

    private val knownFunctions = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "acos", "atan", "acot", "asinh", "acosh", "atanh",
        "sinh", "cosh", "tanh",
        "ln", "log", "log10", "log2", "logBase", "exp", "sqrt", "cbrt", "nthRoot",
        "abs", "Abs", "arg", "conj", "re", "im", "Conjg", "Arg", "ReP", "ImP",
        "floor", "ceil", "round", "Int", "Intg", "Rnd", "sgn",
        "gcd", "GCD", "lcm", "LCM", "mod", "fact", "gamma", "Gamma",
        "Pol", "Rec", "dms", "RanInt", "nPr", "nCr",
        "deriv", "diff", "integrate", "sum", "prod", "limit",
        "simplify", "expand", "factor", "solve", "taylor", "apart", "together",
        "det", "Trn", "Inv", "Ref", "Rref", "Ident", "Dot", "Cross", "Unit", "Angle",
        "NormPD", "NormCD", "InvNorm", "BinomPD", "BinomCD", "PoissonPD", "PoissonCD"
    )

    fun parse(input: String, impliedMulHigh: Boolean = true): Expr {
        val tokens = tokenize(input)
        val p = ParserImpl(tokens, impliedMulHigh)
        val e = p.parseComparison()
        if (p.peek().type != TokType.EOF) throw CalcException(CalcError.SYNTAX, p.peek().pos)
        return e
    }

    private class ParserImpl(val toks: List<Tok>, val impliedMulHigh: Boolean) {
        var idx = 0
        fun peek(offset: Int = 0) = toks[(idx + offset).coerceAtMost(toks.lastIndex)]
        fun next() = toks[idx++]
        fun matchOp(vararg ops: String): String? {
            val t = peek()
            if (t.type == TokType.OP && t.text in ops) { idx++; return t.text }
            return null
        }

        fun parseComparison(): Expr {
            var left = parseAddSub()
            while (true) {
                val op = matchOp("=", "==", "!=", "<", "<=", ">", ">=") ?: break
                left = Expr.Binary(if (op == "==") "=" else op, left, parseAddSub())
            }
            return left
        }

        fun parseAddSub(): Expr {
            var left = parseMulDiv()
            while (true) {
                val op = matchOp("+", "-") ?: break
                left = Expr.Binary(op, left, parseMulDiv())
            }
            return left
        }

        fun parseMulDiv(): Expr {
            var left = if (impliedMulHigh) parseImpliedMul() else parseUnary()
            while (true) {
                val op = matchOp("*", "/", "÷R")
                if (op != null) {
                    val right = if (impliedMulHigh) parseImpliedMul() else parseUnary()
                    left = Expr.Binary(op, left, right)
                } else if (!impliedMulHigh && startsImplicitMul()) {
                    left = Expr.Binary("*", left, parseUnary(), implicit = true)
                } else {
                    break
                }
            }
            return left
        }

        private fun startsImplicitMul(): Boolean {
            val t = peek()
            return t.type == TokType.LPAREN || t.type == TokType.IDENT || t.type == TokType.NUM
        }

        private fun parseImpliedMul(): Expr {
            var left = parseUnary()
            while (startsImplicitMul()) {
                left = Expr.Binary("*", left, parsePower(), implicit = true)
            }
            return left
        }

        fun parseUnary(): Expr {
            val op = matchOp("+", "-")
            if (op != null) {
                val inner = parseUnary()
                return if (op == "-") Expr.Unary("-", inner) else inner
            }
            return parsePolar()
        }

        fun parsePolar(): Expr {
            var left = parseCombPerm()
            while (matchOp("∠") != null) {
                left = Expr.Binary("∠", left, parseUnary())
            }
            return left
        }

        fun parseCombPerm(): Expr {
            var left = parseSciTen()
            while (true) {
                val op = matchOp("nPr", "nCr") ?: break
                left = Expr.Binary(op, left, parseSciTen())
            }
            return left
        }

        fun parseSciTen(): Expr {
            var left = parsePower()
            while (matchOp("E10") != null) {
                left = Expr.Binary("E10", left, parseUnary())
            }
            return left
        }

        fun parsePower(): Expr {
            var base = parsePostfix()
            if (matchOp("^") != null) {
                base = Expr.Binary("^", base, parseUnary())
            }
            return base
        }

        fun parsePostfix(): Expr {
            var e = parsePrimary()
            while (true) {
                when {
                    matchOp("!") != null -> e = Expr.Postfix("!", e)
                    matchOp("%") != null -> e = Expr.Postfix("%", e)
                    matchOp("°") != null -> {
                        var min: Expr? = null
                        var sec: Expr? = null
                        if (peek().type == TokType.NUM) {
                            min = parsePrimary()
                            if (matchOp("'", "°") != null) {
                                if (peek().type == TokType.NUM) {
                                    sec = parsePrimary()
                                    matchOp("\"", "'", "°")
                                }
                            }
                        }
                        e = Expr.Dms(e, min, sec)
                    }
                    else -> break
                }
            }
            return e
        }

        fun parsePrimary(): Expr {
            val t = peek()
            return when (t.type) {
                TokType.NUM -> { next(); Expr.NumberLit(t.text) }
                TokType.LPAREN -> {
                    next()
                    val inner = parseComparison()
                    if (peek().type == TokType.RPAREN) next()
                    inner
                }
                TokType.IDENT -> {
                    next()
                    val name = t.text
                    if (peek().type == TokType.LPAREN) {
                        next()
                        val args = mutableListOf<Expr>()
                        if (peek().type != TokType.RPAREN && peek().type != TokType.EOF) {
                            args += parseComparison()
                            while (peek().type == TokType.COMMA) {
                                next()
                                args += parseComparison()
                            }
                        }
                        if (peek().type == TokType.RPAREN) next()
                        Expr.Call(name, args)
                    } else if (name in knownFunctions && peek().type in setOf(TokType.NUM, TokType.IDENT, TokType.OP)) {
                        Expr.Call(name, listOf(parsePower()))
                    } else {
                        Expr.Ident(name)
                    }
                }
                else -> throw CalcException(CalcError.SYNTAX, t.pos)
            }
        }
    }
}

/** Result of evaluating an expression, carrying both plain text and structured 2D math output nodes. */
data class EvalOutput(
    val value: Value? = null,
    val symbolicText: String? = null,
    val exactText: String = "",
    val decimalText: String = "",
    val exactNode: ResultNode = ResultNode.Text(""),
    val decimalNode: ResultNode = ResultNode.Text(""),
    val infoHint: String? = null,
)

object Evaluator {
    private const val MAX_DEPTH = 96

    fun evaluate(expression: String, ctx: CalcContext): EvalOutput {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return EvalOutput(Num.ZERO.v(), null, "0", "0", ResultNode.Text("0"), ResultNode.Text("0"))

        trySymbolicCommand(trimmed, ctx)?.let { return it }

        val ast = ExprParser.parse(trimmed, ctx.settings.impliedMul == ImpliedMulMode.HIGH)
        val value = eval(ast, ctx, emptyMap(), 0)
        val exactFmt = Formatter.formatExactStructured(value, ctx.settings)
        val decFmt = Formatter.formatDecimalStructured(value, ctx.settings, 0)
        val hint = buildInfoHint(value, exactFmt.plain, decFmt.plain, ctx.settings)
        return EvalOutput(
            value = value,
            exactText = exactFmt.plain,
            decimalText = decFmt.plain,
            exactNode = exactFmt.node,
            decimalNode = decFmt.node,
            infoHint = hint,
        )
    }

    fun evalReal(expression: String, varName: String, xVal: Double, ctx: CalcContext): Double {
        val ast = ExprParser.parse(expression, ctx.settings.impliedMul == ImpliedMulMode.HIGH)
        val v = eval(ast, ctx, mapOf(varName to Num.real(xVal).v(), varName.uppercase() to Num.real(xVal).v()), 0)
        val n = v.scalar()
        return if (abs(n.im) > 1e-9) Double.NaN else n.re
    }

    fun compile(expression: String, impliedMulHigh: Boolean = true): Expr =
        ExprParser.parse(expression, impliedMulHigh)

    fun evalCompiled(ast: Expr, bindings: Map<String, Double>, ctx: CalcContext): Double {
        val map = HashMap<String, Value>(bindings.size * 2)
        for ((k, v) in bindings) {
            val sv = Num.real(v).v()
            map[k] = sv
            map[k.uppercase()] = sv
            map[k.lowercase()] = sv
        }
        val n = eval(ast, ctx, map, 0).scalar()
        return if (abs(n.im) > 1e-9) Double.NaN else n.re
    }

    fun solveNumeric(expression: String, varName: String, initialGuess: Double, ctx: CalcContext): Double {
        val parts = splitTopLevelEquals(expression)
        val targetExpr = if (parts != null) "(${parts.first})-(${parts.second})" else expression
        val ast = ExprParser.parse(targetExpr, ctx.settings.impliedMul == ImpliedMulMode.HIGH)
        fun f(x: Double): Double = try {
            evalCompiled(ast, mapOf(varName to x), ctx)
        } catch (_: Exception) { Double.NaN }

        val seeds = listOf(initialGuess, 0.0, 1.0, -1.0, 2.0, -2.0, 5.0, -5.0, 10.0, 0.5)
        for (seed in seeds) {
            var x = seed
            for (iter in 0 until 80) {
                val fx = f(x)
                if (!fx.isFinite()) break
                if (abs(fx) < 1e-12) return cleanZero(x)
                val h = max(1e-7, abs(x) * 1e-7)
                val df = (f(x + h) - f(x - h)) / (2 * h)
                if (!df.isFinite() || abs(df) < 1e-14) break
                val step = (fx / df).coerceIn(-1e6, 1e6)
                x -= step
                if (abs(step) < 1e-12 * max(1.0, abs(x)) && abs(f(x)) < 1e-8) return cleanZero(x)
            }
        }
        val grid = (-200..200).map { initialGuess + it * 0.5 }
        for (i in 0 until grid.lastIndex) {
            val a = grid[i]; val b = grid[i + 1]
            val fa = f(a); val fb = f(b)
            if (fa.isFinite() && fb.isFinite() && fa * fb <= 0.0) {
                var lo = a; var hi = b; var flo = fa
                repeat(80) {
                    val mid = 0.5 * (lo + hi)
                    val fm = f(mid)
                    if (!fm.isFinite()) return@repeat
                    if (abs(fm) < 1e-12 || abs(hi - lo) < 1e-13) return cleanZero(mid)
                    if (flo * fm <= 0.0) hi = mid else { lo = mid; flo = fm }
                }
                return cleanZero(0.5 * (lo + hi))
            }
        }
        throw CalcException(CalcError.CANT_SOLVE)
    }

    private fun cleanZero(x: Double) = if (abs(x) < 1e-12) 0.0 else x

    private fun splitTopLevelEquals(s: String): Pair<String, String>? {
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> depth--
                '=' -> if (depth == 0 && (i == 0 || s[i - 1] !in "<>!=") && (i + 1 >= s.length || s[i + 1] != '=')) {
                    return s.substring(0, i) to s.substring(i + 1)
                }
            }
        }
        return null
    }

    private fun trySymbolicCommand(s: String, ctx: CalcContext): EvalOutput? {
        val cmds = listOf("simplify", "expand", "factor", "diff", "deriv", "integrate", "solve", "taylor", "limit", "apart", "together")
        val cmd = cmds.firstOrNull { s.startsWith("$it(") } ?: return null
        val openIdx = cmd.length
        var depth = 0
        var closeIdx = -1
        for (i in openIdx until s.length) {
            when (s[i]) {
                '(' -> depth++
                ')' -> { depth--; if (depth == 0) { closeIdx = i; break } }
            }
        }
        if (closeIdx != -1 && closeIdx < s.lastIndex) return null
        val inner = if (closeIdx == -1) s.substring(openIdx + 1) else s.substring(openIdx + 1, closeIdx)
        val args = splitTopLevelArgs(inner)
        if (cmd == "integrate" && args.size >= 4) {
            val vName = args.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "x"
            val symbolic = hasUnassignedSymbol(args[0], vName, ctx) ||
                hasUnassignedSymbol(args[2], null, ctx) ||
                hasUnassignedSymbol(args[3], null, ctx)
            if (!symbolic) return null
        }
        if (cmd == "deriv" && args.size >= 3) {
            val vName = args.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "x"
            val evalAt = args[2].trim()
            val symbolic = evalAt == vName ||
                hasUnassignedSymbol(args[0], vName, ctx) ||
                hasUnassignedSymbol(evalAt, null, ctx)
            if (!symbolic) return null
        }
        val effCmd = if (cmd == "deriv") "diff" else cmd
        val formatted = CasEngine.evaluateSymbolic(effCmd, args, ctx)
        return EvalOutput(
            symbolicText = formatted.plain,
            exactText = formatted.plain,
            decimalText = formatted.plain,
            exactNode = formatted.node,
            decimalNode = formatted.node,
            infoHint = "CAS: $effCmd",
        )
    }

    private val builtinSymbols = setOf(
        "pi", "PI", "e", "i", "inf", "Ran#", "Ans", "PreAns",
        "MatA", "MatB", "MatC", "MatD", "MatAns",
        "VctA", "VctB", "VctC", "VctD", "VctAns",
    )

    private fun hasUnassignedSymbol(exprStr: String, boundVar: String?, ctx: CalcContext): Boolean {
        val ast = try { ExprParser.parse(exprStr, ctx.settings.impliedMul == ImpliedMulMode.HIGH) } catch (_: Exception) { return false }
        return astHasUnassignedSymbol(ast, boundVar, ctx)
    }

    private fun astHasUnassignedSymbol(e: Expr, boundVar: String?, ctx: CalcContext): Boolean = when (e) {
        is Expr.NumberLit -> false
        is Expr.Ident -> e.name != boundVar && e.name !in builtinSymbols && !ctx.isAssigned(e.name)
        is Expr.Unary -> astHasUnassignedSymbol(e.inner, boundVar, ctx)
        is Expr.Postfix -> astHasUnassignedSymbol(e.inner, boundVar, ctx)
        is Expr.Binary -> astHasUnassignedSymbol(e.left, boundVar, ctx) || astHasUnassignedSymbol(e.right, boundVar, ctx)
        is Expr.Call -> e.args.any { astHasUnassignedSymbol(it, boundVar, ctx) }
        is Expr.Dms -> astHasUnassignedSymbol(e.deg, boundVar, ctx) ||
            (e.min != null && astHasUnassignedSymbol(e.min, boundVar, ctx)) ||
            (e.sec != null && astHasUnassignedSymbol(e.sec, boundVar, ctx))
    }

    private fun splitTopLevelArgs(s: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) {
                    out += s.substring(start, i).trim()
                    start = i + 1
                }
            }
        }
        val tail = s.substring(start).trim()
        if (tail.isNotEmpty()) out += tail
        return out
    }

    private fun buildInfoHint(value: Value, ex: String, dec: String, settings: CalcSettings): String? {
        if (!settings.showCalcInfo) return null
        if (value is Value.Scalar && value.n.isReal) {
            val rat = value.n.exact
            if (rat != null && rat.isInteger) {
                val digits = rat.num.abs().toString()
                if (digits.length >= 16) {
                    // Compact readable hint for huge exact integers (e.g. 10^50 + 3 -> "= 10⁵⁰ + 3 (51 digits)")
                    val compact = Formatter.compactPowerOfTen(rat.num)
                    if (compact != null) {
                        return if (ex == compact.plain) "${digits.length} digits (exact)"
                        else "= ${compact.plain} (${digits.length} digits)"
                    }
                    val approxSci = Formatter.formatBigDecimal(
                        BigDecimal(rat.num).round(java.math.MathContext(10, RoundingMode.HALF_UP)),
                        settings.copy(displayFormat = DisplayFormat.SCI, formatDigits = 10)
                    )
                    return "${digits.length} digits · ≈ $approxSci"
                }
            }
            if (ex != dec) return "≈ $dec"
        }
        if (value is Value.Scalar && !value.n.isReal) {
            val r = Formatter.formatBigDecimal(value.n.absBig, settings)
            val ang = Formatter.formatBigDecimal(BigMath.fromRadians(value.n.argBig, settings.angleUnit), settings)
            val sym = when (settings.angleUnit) { AngleUnit.DEG -> "°"; AngleUnit.RAD -> " rad"; AngleUnit.GRAD -> "ᵍ" }
            return if (settings.complexFormat == ComplexFormat.RECTANGULAR) "Polar: $r∠$ang$sym"
            else "Rect: ${Formatter.formatExact(value, settings.copy(complexFormat = ComplexFormat.RECTANGULAR))}"
        }
        return null
    }

    fun eval(e: Expr, ctx: CalcContext, local: Map<String, Value>, depth: Int): Value {
        if (depth > MAX_DEPTH) throw CalcException(CalcError.STACK)
        return when (e) {
            is Expr.NumberLit -> {
                val bd = try { BigDecimal(e.raw) } catch (_: Exception) { throw CalcException(CalcError.SYNTAX) }
                val r = Rational.parseDecimal(e.raw)
                Num.ofBig(bd, BigDecimal.ZERO, r).v()
            }
            is Expr.Ident -> evalIdent(e.name, ctx, local)
            is Expr.Unary -> {
                val inner = eval(e.inner, ctx, local, depth + 1)
                when (e.op) {
                    "-" -> when (inner) {
                        is Value.Scalar -> (-inner.n).v()
                        is Value.Matrix -> LinAlg.scale(inner, Num.of(-1))
                        is Value.Vector -> Value.Vector(inner.data.map { -it })
                        else -> throw CalcException(CalcError.ARGUMENT)
                    }
                    else -> inner
                }
            }
            is Expr.Postfix -> {
                val n = eval(e.inner, ctx, local, depth + 1).scalar()
                when (e.op) {
                    "!" -> factorial(n).v()
                    "%" -> (n / Num.of(100)).v()
                    else -> throw CalcException(CalcError.SYNTAX)
                }
            }
            is Expr.Dms -> {
                val d = eval(e.deg, ctx, local, depth + 1).scalar()
                val m = e.min?.let { eval(it, ctx, local, depth + 1).scalar() } ?: Num.ZERO
                val s = e.sec?.let { eval(it, ctx, local, depth + 1).scalar() } ?: Num.ZERO
                val sign = if (d.reBig.signum() < 0) Num.of(-1) else Num.ONE
                (d + sign * (m / Num.of(60) + s / Num.of(3600))).v()
            }
            is Expr.Binary -> evalBinary(e, ctx, local, depth + 1)
            is Expr.Call -> evalCall(e, ctx, local, depth + 1)
        }
    }

    private fun evalIdent(name: String, ctx: CalcContext, local: Map<String, Value>): Value {
        local[name]?.let { return it }
        return when (name) {
            "pi", "PI" -> Num.ofBig(BigMath.PI).v()
            "e" -> Num.ofBig(BigMath.E).v()
            "i" -> Num.I.v()
            "Ran#" -> Num.real(Random.nextDouble()).v()
            else -> ctx.getVar(name)
        }
    }

    private fun evalBinary(e: Expr.Binary, ctx: CalcContext, local: Map<String, Value>, depth: Int): Value {
        if ((e.op == "+" || e.op == "-") && e.right is Expr.Postfix && e.right.op == "%" && ctx.settings.percentMode == PercentMode.ADDITIVE) {
            val l = eval(e.left, ctx, local, depth).scalar()
            val p = eval(e.right.inner, ctx, local, depth).scalar()
            val delta = l * p / Num.of(100)
            return (if (e.op == "+") l + delta else l - delta).v()
        }

        val l = eval(e.left, ctx, local, depth)
        val r = eval(e.right, ctx, local, depth)

        if (l is Value.Matrix || r is Value.Matrix) return evalMatrixBinary(e.op, l, r)
        if (l is Value.Vector || r is Value.Vector) return evalVectorBinary(e.op, l, r)

        val a = l.scalar()
        val b = r.scalar()
        return when (e.op) {
            "+" -> (a + b).v()
            "-" -> (a - b).v()
            "*" -> (a * b).v()
            "/" -> (a / b).v()
            "^" -> pow(a, b).v()
            "E10" -> (a * pow(Num.of(10), b)).v()
            "∠" -> {
                if (!a.isReal || !b.isReal) throw CalcException(CalcError.ARGUMENT)
                val rad = BigMath.toRadians(b.reBig, ctx.settings.angleUnit)
                Num.polarBig(a.reBig, rad).v()
            }
            "nPr" -> perm(a, b).v()
            "nCr" -> comb(a, b).v()
            "÷R" -> {
                if (!a.isReal || !b.isReal || b.isZero) throw CalcException(CalcError.MATH)
                val ai = requireExactBigInt(a)
                val bi = requireExactBigInt(b)
                if (bi.signum() == 0) throw CalcException(CalcError.MATH)
                val qr = ai.divideAndRemainder(bi)
                Value.Tuple(listOf("Q", "R"), listOf(Num.of(qr[0]), Num.of(qr[1])))
            }
            "=" -> {
                val eq = (a - b).absBig < BigDecimal.ONE.scaleByPowerOfTen(-30)
                Num.of(if (eq) 1L else 0L).v()
            }
            "!=" -> {
                val eq = (a - b).absBig < BigDecimal.ONE.scaleByPowerOfTen(-30)
                Num.of(if (!eq) 1L else 0L).v()
            }
            "<" -> Num.of(if (a.reBig < b.reBig) 1L else 0L).v()
            "<=" -> Num.of(if (a.reBig <= b.reBig) 1L else 0L).v()
            ">" -> Num.of(if (a.reBig > b.reBig) 1L else 0L).v()
            ">=" -> Num.of(if (a.reBig >= b.reBig) 1L else 0L).v()
            else -> throw CalcException(CalcError.SYNTAX)
        }
    }

    private fun evalMatrixBinary(op: String, l: Value, r: Value): Value = when (op) {
        "+" -> if (l is Value.Matrix && r is Value.Matrix) LinAlg.add(l, r, 1) else throw CalcException(CalcError.DIMENSION)
        "-" -> if (l is Value.Matrix && r is Value.Matrix) LinAlg.add(l, r, -1) else throw CalcException(CalcError.DIMENSION)
        "*" -> when {
            l is Value.Matrix && r is Value.Matrix -> LinAlg.mul(l, r)
            l is Value.Matrix && r is Value.Scalar -> LinAlg.scale(l, r.n)
            l is Value.Scalar && r is Value.Matrix -> LinAlg.scale(r, l.n)
            else -> throw CalcException(CalcError.DIMENSION)
        }
        "/" -> if (l is Value.Matrix && r is Value.Scalar) LinAlg.scale(l, Num.ONE / r.n) else throw CalcException(CalcError.DIMENSION)
        "^" -> {
            if (l is Value.Matrix && r is Value.Scalar && r.n.isReal) {
                val bi = requireExactBigInt(r.n)
                LinAlg.power(l, bi.intValueExact())
            } else throw CalcException(CalcError.ARGUMENT)
        }
        else -> throw CalcException(CalcError.ARGUMENT)
    }

    private fun evalVectorBinary(op: String, l: Value, r: Value): Value = when (op) {
        "+" -> if (l is Value.Vector && r is Value.Vector && l.dim == r.dim) Value.Vector(l.data.indices.map { l.data[it] + r.data[it] }) else throw CalcException(CalcError.DIMENSION)
        "-" -> if (l is Value.Vector && r is Value.Vector && l.dim == r.dim) Value.Vector(l.data.indices.map { l.data[it] - r.data[it] }) else throw CalcException(CalcError.DIMENSION)
        "*" -> when {
            l is Value.Vector && r is Value.Vector -> LinAlg.cross(l, r)
            l is Value.Vector && r is Value.Scalar -> Value.Vector(l.data.map { it * r.n })
            l is Value.Scalar && r is Value.Vector -> Value.Vector(r.data.map { it * l.n })
            else -> throw CalcException(CalcError.DIMENSION)
        }
        "/" -> if (l is Value.Vector && r is Value.Scalar) Value.Vector(l.data.map { it / r.n }) else throw CalcException(CalcError.DIMENSION)
        else -> throw CalcException(CalcError.ARGUMENT)
    }

    private fun evalCall(e: Expr.Call, ctx: CalcContext, local: Map<String, Value>, depth: Int): Value {
        val name = e.name
        when (name) {
            "deriv" -> {
                if (e.args.size < 3) throw CalcException(CalcError.ARGUMENT)
                val vName = (e.args[1] as? Expr.Ident)?.name ?: "x"
                val x0 = eval(e.args[2], ctx, local, depth).scalar().reBig
                return Num.ofBig(numDerivBig(e.args[0], vName, x0, ctx, local, depth)).cleaned().v()
            }
            "integrate" -> {
                if (e.args.size < 4) throw CalcException(CalcError.ARGUMENT)
                val vName = (e.args[1] as? Expr.Ident)?.name ?: "x"
                val a = eval(e.args[2], ctx, local, depth).scalar().re
                val b = eval(e.args[3], ctx, local, depth).scalar().re
                return Num.real(numIntegrate(e.args[0], vName, a, b, ctx, local, depth)).cleaned().v()
            }
            "sum", "prod" -> {
                if (e.args.size < 4) throw CalcException(CalcError.ARGUMENT)
                val vName = (e.args[1] as? Expr.Ident)?.name ?: "x"
                val lo = requireExactBigInt(eval(e.args[2], ctx, local, depth).scalar()).intValueExact()
                val hi = requireExactBigInt(eval(e.args[3], ctx, local, depth).scalar()).intValueExact()
                if (hi - lo > 50_000) throw CalcException(CalcError.RANGE)
                var acc = if (name == "sum") Num.ZERO else Num.ONE
                for (k in lo..hi) {
                    val kv = Num.of(k.toLong()).v()
                    val m = local + (vName to kv) + (vName.uppercase() to kv)
                    val term = eval(e.args[0], ctx, m, depth).scalar()
                    acc = if (name == "sum") acc + term else acc * term
                }
                return acc.cleaned().v()
            }
        }

        val vals = e.args.map { eval(it, ctx, local, depth) }
        fun arg1(): Num = vals.getOrNull(0)?.scalar() ?: throw CalcException(CalcError.ARGUMENT)
        fun arg2(): Pair<Num, Num> {
            if (vals.size < 2) throw CalcException(CalcError.ARGUMENT)
            return vals[0].scalar() to vals[1].scalar()
        }

        val unit = ctx.settings.angleUnit
        return when (name) {
            "sin" -> cSin(arg1(), unit).v()
            "cos" -> cCos(arg1(), unit).v()
            "tan" -> cTan(arg1(), unit).v()
            "csc" -> (Num.ONE / cSin(arg1(), unit)).cleaned().v()
            "sec" -> (Num.ONE / cCos(arg1(), unit)).cleaned().v()
            "cot" -> (Num.ONE / cTan(arg1(), unit)).cleaned().v()
            "asin" -> cAsin(arg1(), unit).v()
            "acos" -> cAcos(arg1(), unit).v()
            "atan" -> cAtan(arg1(), unit).v()
            "acot" -> {
                val a = arg1()
                if (a.isZero) Num.ofBig(BigMath.fromRadians(BigMath.HALF_PI, unit)).v()
                else cAtan(Num.ONE / a, unit).v()
            }
            "sinh" -> cSinh(arg1()).v()
            "cosh" -> cCosh(arg1()).v()
            "tanh" -> {
                val a = arg1()
                if (a.isReal) Num.ofBig(BigMath.tanh(a.reBig)).v()
                else (cSinh(a) / cCosh(a)).cleaned().v()
            }
            "asinh" -> cLn(arg1() + cSqrt(arg1() * arg1() + Num.ONE)).cleaned().v()
            "acosh" -> cLn(arg1() + cSqrt(arg1() * arg1() - Num.ONE)).cleaned().v()
            "atanh" -> (cLn((Num.ONE + arg1()) / (Num.ONE - arg1())) / Num.of(2)).cleaned().v()
            "ln" -> cLn(arg1()).v()
            "log", "log10" -> {
                val a = arg1()
                if (a.isReal && a.reBig.signum() > 0) Num.ofBig(BigMath.log10(a.reBig)).v()
                else (cLn(a) / Num.ofBig(BigMath.LN10)).cleaned().v()
            }
            "log2" -> (cLn(arg1()) / Num.ofBig(BigMath.LN2)).cleaned().v()
            "logBase" -> {
                val (b, x) = arg2()
                (cLn(x) / cLn(b)).cleaned().v()
            }
            "exp" -> cExp(arg1()).v()
            "sqrt" -> cSqrt(arg1()).v()
            "cbrt" -> {
                val a = arg1()
                if (a.isReal) Num.ofBig(BigMath.intRoot(a.reBig, 3)).v()
                else pow(a, Num.of(Rational.of(1, 3))).v()
            }
            "nthRoot" -> {
                val (n, x) = arg2()
                if (n.isZero) throw CalcException(CalcError.MATH)
                if (x.isReal && n.isReal && BigMath.isInteger(n.reBig)) {
                    val ni = try { n.reBig.stripTrailingZeros().intValueExact() } catch (_: Exception) { 0 }
                    if (ni >= 2) return Num.ofBig(BigMath.intRoot(x.reBig, ni)).v()
                }
                pow(x, Num.ONE / n).v()
            }
            "abs", "Abs" -> {
                when (val v0 = vals.getOrNull(0) ?: throw CalcException(CalcError.ARGUMENT)) {
                    is Value.Scalar -> if (v0.n.exact != null) Num.of(v0.n.exact.abs()).v() else Num.ofBig(v0.n.absBig).v()
                    is Value.Vector -> LinAlg.norm(v0).v()
                    is Value.Matrix -> LinAlg.det(v0).v()
                    else -> throw CalcException(CalcError.ARGUMENT)
                }
            }
            "arg", "Arg" -> Num.ofBig(BigMath.fromRadians(arg1().argBig, unit)).cleaned().v()
            "conj", "Conjg" -> arg1().conj().v()
            "re", "ReP" -> Num.ofBig(arg1().reBig).v()
            "im", "ImP" -> Num.ofBig(arg1().imBig).v()
            "floor", "Intg" -> {
                val a = arg1()
                if (!a.isReal) throw CalcException(CalcError.ARGUMENT)
                if (a.exact != null) Num.of(a.exact.floor()).v() else Num.of(BigMath.floor(a.reBig)).v()
            }
            "Int" -> {
                val a = arg1()
                if (!a.isReal) throw CalcException(CalcError.ARGUMENT)
                Num.of(BigMath.truncate(a.reBig)).v()
            }
            "ceil" -> {
                val a = arg1()
                if (!a.isReal) throw CalcException(CalcError.ARGUMENT)
                Num.of(BigMath.ceil(a.reBig)).v()
            }
            "round", "Rnd" -> {
                val a = arg1()
                if (!a.isReal) throw CalcException(CalcError.ARGUMENT)
                Num.of(BigMath.round(a.reBig)).v()
            }
            "sgn" -> Num.of(arg1().reBig.signum().toLong()).v()
            "fact" -> factorial(arg1()).v()
            "gamma", "Gamma" -> gamma(arg1()).v()
            "nPr" -> { val (a, b) = arg2(); perm(a, b).v() }
            "nCr" -> { val (a, b) = arg2(); comb(a, b).v() }
            "gcd", "GCD" -> {
                val (a, b) = arg2()
                val ai = requireExactBigInt(a).abs()
                val bi = requireExactBigInt(b).abs()
                Num.of(ai.gcd(bi)).v()
            }
            "lcm", "LCM" -> {
                val (a, b) = arg2()
                val ai = requireExactBigInt(a).abs()
                val bi = requireExactBigInt(b).abs()
                val l = if (ai.signum() == 0 || bi.signum() == 0) BigInteger.ZERO else (ai * bi) / ai.gcd(bi)
                Num.of(l).v()
            }
            "mod" -> {
                val (a, b) = arg2()
                if (!a.isReal || !b.isReal || b.isZero) throw CalcException(CalcError.MATH)
                val q = BigMath.floor(a.reBig.divide(b.reBig, BigMath.MC))
                val rem = a.reBig.subtract(BigDecimal(q).multiply(b.reBig, BigMath.MC), BigMath.MC)
                val ex = if (a.exact != null && b.exact != null) {
                    val fq = (a.exact / b.exact).floor()
                    a.exact - Rational.of(fq) * b.exact
                } else null
                Num.ofBig(rem, BigDecimal.ZERO, ex).v()
            }
            "RanInt" -> {
                val (a, b) = arg2()
                val lo = BigMath.round(a.reBig).toLong(); val hi = BigMath.round(b.reBig).toLong()
                if (lo > hi) throw CalcException(CalcError.ARGUMENT)
                Num.of(Random.nextLong(lo, hi + 1)).v()
            }
            "Pol" -> {
                val (x, y) = arg2()
                val r = Num.ofBig(x.reBig, y.reBig).absBig
                val theta = BigMath.fromRadians(BigMath.atan2Rad(y.reBig, x.reBig, BigMath.MC), unit)
                ctx.setVar("X", Num.ofBig(r).v())
                ctx.setVar("Y", Num.ofBig(theta).v())
                Value.Tuple(listOf("r", "θ"), listOf(Num.ofBig(r), Num.ofBig(theta)))
            }
            "Rec" -> {
                val (r, theta) = arg2()
                val rad = BigMath.toRadians(theta.reBig, unit)
                val x = Num.ofBig(r.reBig.multiply(BigMath.cosRad(rad, BigMath.MC), BigMath.MC)).cleaned()
                val y = Num.ofBig(r.reBig.multiply(BigMath.sinRad(rad, BigMath.MC), BigMath.MC)).cleaned()
                ctx.setVar("X", x.v())
                ctx.setVar("Y", y.v())
                Value.Tuple(listOf("X", "Y"), listOf(x, y))
            }
            "dms" -> {
                val d = vals.getOrNull(0)?.scalar() ?: Num.ZERO
                val m = vals.getOrNull(1)?.scalar() ?: Num.ZERO
                val s = vals.getOrNull(2)?.scalar() ?: Num.ZERO
                (d + m / Num.of(60) + s / Num.of(3600)).v()
            }
            "det" -> LinAlg.det(vals.getOrNull(0) as? Value.Matrix ?: throw CalcException(CalcError.ARGUMENT)).v()
            "Trn" -> LinAlg.transpose(vals.getOrNull(0) as? Value.Matrix ?: throw CalcException(CalcError.ARGUMENT))
            "Inv" -> LinAlg.inverse(vals.getOrNull(0) as? Value.Matrix ?: throw CalcException(CalcError.ARGUMENT))
            "Ref" -> LinAlg.echelon(vals.getOrNull(0) as? Value.Matrix ?: throw CalcException(CalcError.ARGUMENT), false)
            "Rref" -> LinAlg.echelon(vals.getOrNull(0) as? Value.Matrix ?: throw CalcException(CalcError.ARGUMENT), true)
            "Ident" -> {
                val n = requireExactBigInt(arg1()).intValueExact()
                if (n !in 1..8) throw CalcException(CalcError.DIMENSION)
                Value.Matrix.identity(n)
            }
            "Dot" -> LinAlg.dot(vals.getOrNull(0) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT), vals.getOrNull(1) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT)).v()
            "Cross" -> LinAlg.cross(vals.getOrNull(0) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT), vals.getOrNull(1) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT))
            "Unit" -> {
                val a = vals.getOrNull(0) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT)
                val n = LinAlg.norm(a)
                if (n.isZero) throw CalcException(CalcError.MATH)
                Value.Vector(a.data.map { it / n })
            }
            "Angle" -> {
                val a = vals.getOrNull(0) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT)
                val b = vals.getOrNull(1) as? Value.Vector ?: throw CalcException(CalcError.ARGUMENT)
                val denom = LinAlg.norm(a).reBig.multiply(LinAlg.norm(b).reBig, BigMath.MC)
                if (denom.signum() == 0) throw CalcException(CalcError.MATH)
                val cosT = LinAlg.dot(a, b).reBig.divide(denom, BigMath.MC).max(BigDecimal.ONE.negate()).min(BigDecimal.ONE)
                Num.ofBig(BigMath.fromRadians(BigMath.acosRad(cosT, BigMath.MC), unit)).v()
            }
            else -> throw CalcException(CalcError.SYNTAX, message = "Unknown function: $name")
        }
    }

    private fun requireExactBigInt(n: Num): BigInteger {
        if (!n.isReal) throw CalcException(CalcError.ARGUMENT)
        if (n.exact != null && n.exact.isInteger) return n.exact.num
        val s = n.reBig.stripTrailingZeros()
        if (s.scale() <= 0) return s.toBigIntegerExact()
        throw CalcException(CalcError.ARGUMENT)
    }

    // ---------- 56-Digit High-Precision Complex & Real Functions ----------

    private fun cExp(z: Num): Num {
        if (z.isReal) return Num.ofBig(BigMath.exp(z.reBig, BigMath.MC))
        val er = BigMath.exp(z.reBig, BigMath.MC)
        return Num.polarBig(er, z.imBig)
    }

    private fun cLn(z: Num): Num {
        if (z.isZero) throw CalcException(CalcError.MATH)
        if (z.isReal && z.reBig.signum() > 0) return Num.ofBig(BigMath.ln(z.reBig, BigMath.MC))
        return Num.ofBig(BigMath.ln(z.absBig, BigMath.MC), z.argBig).cleaned()
    }

    private fun cSqrt(z: Num): Num {
        if (z.isReal && z.reBig.signum() >= 0) {
            if (z.exact != null) {
                val sn = exactIntSqrt(z.exact.num)
                val sd = exactIntSqrt(z.exact.den)
                if (sn != null && sd != null) return Num.of(Rational.of(sn, sd))
            }
            return Num.ofBig(BigMath.sqrt(z.reBig, BigMath.MC))
        }
        val r = BigMath.sqrt(z.absBig, BigMath.MC)
        val half = z.argBig.multiply(BigMath.HALF, BigMath.MC)
        return Num.polarBig(r, half)
    }

    /** API-21 compatible exact integer square root. */
    private fun exactIntSqrt(n: BigInteger): BigInteger? {
        if (n.signum() < 0) return null
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 1) / 2)
        while (true) {
            val y = x.add(n.divide(x)).shiftRight(1)
            if (y >= x) break
            x = y
        }
        return if (x.multiply(x) == n) x else null
    }

    private fun pow(a: Num, b: Num): Num {
        if (b.isZero) return Num.ONE
        if (a.isZero) {
            if (b.isReal && b.reBig.signum() < 0) throw CalcException(CalcError.MATH)
            return Num.ZERO
        }
        // Exact integer exponent on exact rational (keeps exactness up to 1000 digits)
        if (a.exact != null && b.exact != null && b.exact.isInteger) {
            val ei = try { b.exact.num.intValueExact() } catch (_: Exception) { null }
            if (ei != null && abs(ei) <= 4096) {
                val estBits = max(a.exact.num.abs().bitLength(), a.exact.den.bitLength()).toLong() * abs(ei)
                if (estBits <= 3400L) {
                    return Num.of(a.exact.pow(ei))
                }
            }
        }
        if (a.isReal && b.isReal) {
            if (a.reBig.signum() > 0 || BigMath.isInteger(b.reBig)) {
                return Num.ofBig(BigMath.pow(a.reBig, b.reBig, BigMath.MC))
            }
        }
        return cExp(b * cLn(a))
    }

    private fun cSin(z: Num, unit: AngleUnit): Num {
        if (z.isReal) {
            exactTrigDeg(toDegBig(z.reBig, unit))?.let { return it.first }
            return Num.ofBig(BigMath.sinRad(BigMath.toRadians(z.reBig, unit), BigMath.MC))
        }
        val rr = BigMath.toRadians(z.reBig, unit)
        val ri = BigMath.toRadians(z.imBig, unit)
        return Num.ofBig(
            BigMath.sinRad(rr, BigMath.MC).multiply(BigMath.cosh(ri, BigMath.MC), BigMath.MC),
            BigMath.cosRad(rr, BigMath.MC).multiply(BigMath.sinh(ri, BigMath.MC), BigMath.MC)
        ).cleaned()
    }

    private fun cCos(z: Num, unit: AngleUnit): Num {
        if (z.isReal) {
            exactTrigDeg(toDegBig(z.reBig, unit))?.let { return it.second }
            return Num.ofBig(BigMath.cosRad(BigMath.toRadians(z.reBig, unit), BigMath.MC))
        }
        val rr = BigMath.toRadians(z.reBig, unit)
        val ri = BigMath.toRadians(z.imBig, unit)
        return Num.ofBig(
            BigMath.cosRad(rr, BigMath.MC).multiply(BigMath.cosh(ri, BigMath.MC), BigMath.MC),
            BigMath.sinRad(rr, BigMath.MC).multiply(BigMath.sinh(ri, BigMath.MC), BigMath.MC).negate()
        ).cleaned()
    }

    private fun cTan(z: Num, unit: AngleUnit): Num {
        val s = cSin(z, unit)
        val c = cCos(z, unit)
        if (c.absBig < BigDecimal.ONE.scaleByPowerOfTen(-44)) throw CalcException(CalcError.MATH)
        return (s / c).cleaned()
    }

    private fun toDegBig(x: BigDecimal, unit: AngleUnit): BigDecimal = when (unit) {
        AngleUnit.DEG -> x
        AngleUnit.RAD -> x.multiply(BigMath.RAD_TO_DEG, BigMath.MC)
        AngleUnit.GRAD -> x.multiply(BigDecimal("0.9"), BigMath.MC)
    }

    /** Exact (sin, cos) for multiples of 15°/30°/45°/90° using exact BigDecimal modulo 360 (works for 10^30°!). */
    private fun exactTrigDeg(deg: BigDecimal): Pair<Num, Num>? {
        val d360 = BigDecimal.valueOf(360)
        var norm = deg.remainder(d360, BigMath.MC)
        if (norm.signum() < 0) norm = norm.add(d360, BigMath.MC)
        val q15 = norm.divide(BigDecimal.valueOf(15), BigMath.MC).setScale(0, RoundingMode.HALF_EVEN)
        val nearest = q15.multiply(BigDecimal.valueOf(15))
        if (norm.subtract(nearest).abs() > BigDecimal.ONE.scaleByPowerOfTen(-40)) return null
        val angle = (q15.toInt() * 15) % 360
        val h = Num.of(Rational.of(1, 2))
        val nh = Num.of(Rational.of(-1, 2))
        val s2 = Num.ofBig(BigMath.sqrt(BigMath.TWO, BigMath.MC).multiply(BigMath.HALF, BigMath.MC))
        val s3 = Num.ofBig(BigMath.sqrt(BigDecimal.valueOf(3), BigMath.MC).multiply(BigMath.HALF, BigMath.MC))
        return when (angle) {
            0 -> Num.ZERO to Num.ONE
            30 -> h to s3
            45 -> s2 to s2
            60 -> s3 to h
            90 -> Num.ONE to Num.ZERO
            120 -> s3 to nh
            135 -> s2 to -s2
            150 -> h to -s3
            180 -> Num.ZERO to Num.of(-1)
            210 -> nh to -s3
            225 -> -s2 to -s2
            240 -> -s3 to nh
            270 -> Num.of(-1) to Num.ZERO
            300 -> -s3 to h
            315 -> -s2 to s2
            330 -> nh to s3
            else -> null
        }
    }

    private fun cAsin(z: Num, unit: AngleUnit): Num {
        val rad = if (z.isReal && z.reBig.abs() <= BigDecimal.ONE) Num.ofBig(BigMath.asinRad(z.reBig, BigMath.MC))
        else (-Num.I) * cLn(Num.I * z + cSqrt(Num.ONE - z * z))
        return Num.ofBig(BigMath.fromRadians(rad.reBig, unit), BigMath.fromRadians(rad.imBig, unit)).cleaned()
    }

    private fun cAcos(z: Num, unit: AngleUnit): Num {
        val rad = if (z.isReal && z.reBig.abs() <= BigDecimal.ONE) Num.ofBig(BigMath.acosRad(z.reBig, BigMath.MC))
        else (-Num.I) * cLn(z + Num.I * cSqrt(Num.ONE - z * z))
        return Num.ofBig(BigMath.fromRadians(rad.reBig, unit), BigMath.fromRadians(rad.imBig, unit)).cleaned()
    }

    private fun cAtan(z: Num, unit: AngleUnit): Num {
        val rad = if (z.isReal) Num.ofBig(BigMath.atanRad(z.reBig, BigMath.MC))
        else (Num.I / Num.of(2)) * cLn((Num.I + z) / (Num.I - z))
        return Num.ofBig(BigMath.fromRadians(rad.reBig, unit), BigMath.fromRadians(rad.imBig, unit)).cleaned()
    }

    private fun cSinh(z: Num): Num = if (z.isReal) Num.ofBig(BigMath.sinh(z.reBig, BigMath.MC)) else ((cExp(z) - cExp(-z)) / Num.of(2)).cleaned()
    private fun cCosh(z: Num): Num = if (z.isReal) Num.ofBig(BigMath.cosh(z.reBig, BigMath.MC)) else ((cExp(z) + cExp(-z)) / Num.of(2)).cleaned()

    private fun factorial(z: Num): Num {
        if (!z.isReal) return gamma(z + Num.ONE)
        if (BigMath.isInteger(z.reBig)) {
            val bi = z.reBig.stripTrailingZeros().toBigIntegerExact()
            if (bi.signum() < 0) throw CalcException(CalcError.MATH)
            val nInt = try { bi.intValueExact() } catch (_: Exception) { throw CalcException(CalcError.MATH) }
            if (nInt > 100_000) throw CalcException(CalcError.MATH)
            val res = BigMath.factorialInt(nInt)
            // Keep exact Rational up to 440! (<= 1000 digits), 110-digit BigDecimal above
            if (nInt <= 440) {
                return Num.of(Rational.of(res.toBigIntegerExact()))
            }
            return Num.ofBig(res.round(BigMath.MC))
        }
        return gamma(z + Num.ONE)
    }

    private fun gamma(z: Num): Num {
        val p = doubleArrayOf(
            676.5203681218851, -1259.1392167224028, 771.32342877765313,
            -176.61502916214059, 12.507343278686905, -0.13857109526572012,
            9.9843695780195716e-6, 1.5056327351493116e-7
        )
        if (z.reBig < BigMath.HALF) {
            val pi = Num.ofBig(BigMath.PI)
            return pi / (cSin(pi * z, AngleUnit.RAD) * gamma(Num.ONE - z))
        }
        val z1 = z - Num.ONE
        var x = Num.ofBig(BigDecimal("0.99999999999980993"))
        for (i in p.indices) x += Num.ofBig(BigDecimal.valueOf(p[i])) / (z1 + Num.of((i + 1).toLong()))
        val t = z1 + Num.ofBig(BigDecimal.valueOf(p.size.toLong()).subtract(BigMath.HALF))
        return (Num.ofBig(BigMath.sqrt(BigMath.TWO_PI, BigMath.MC)) * pow(t, z1 + Num.ofBig(BigMath.HALF)) * cExp(-t) * x).cleaned()
    }

    private fun perm(nVal: Num, rVal: Num): Num {
        val n = requireExactBigInt(nVal).intValueExact()
        val r = requireExactBigInt(rVal).intValueExact()
        if (n < 0 || r < 0 || r > n || n > 100_000) throw CalcException(CalcError.MATH)
        var acc = BigInteger.ONE
        for (k in 0 until r) acc *= BigInteger.valueOf((n - k).toLong())
        val rat = Rational.of(acc)
        return if (rat.isReasonable) Num.of(rat) else Num.ofBig(BigDecimal(acc, BigMath.MC))
    }

    private fun comb(nVal: Num, rVal: Num): Num {
        val n = requireExactBigInt(nVal).intValueExact()
        val r = requireExactBigInt(rVal).intValueExact()
        if (n < 0 || r < 0 || r > n || n > 100_000) throw CalcException(CalcError.MATH)
        val kk = min(r, n - r)
        var acc = BigInteger.ONE
        for (i in 1..kk) {
            acc = acc * BigInteger.valueOf((n - kk + i).toLong()) / BigInteger.valueOf(i.toLong())
        }
        val rat = Rational.of(acc)
        return if (rat.isReasonable) Num.of(rat) else Num.ofBig(BigDecimal(acc, BigMath.MC))
    }

    // ---------- Numerical Calculus ----------

    /** 5-point Richardson-extrapolated central derivative using high-precision BigDecimal! */
    private fun numDerivBig(body: Expr, v: String, x0: BigDecimal, ctx: CalcContext, local: Map<String, Value>, depth: Int): BigDecimal {
        fun f(x: BigDecimal): BigDecimal {
            val xv = Num.ofBig(x).v()
            return eval(body, ctx, local + (v to xv) + (v.uppercase() to xv), depth + 1).scalar().reBig
        }
        val h = x0.abs().multiply(BigDecimal.ONE.scaleByPowerOfTen(-9), BigMath.MC).max(BigDecimal.ONE.scaleByPowerOfTen(-9))
        val h2 = h.multiply(BigMath.TWO, BigMath.MC)
        val c8 = BigDecimal.valueOf(8)
        val c12 = BigDecimal.valueOf(12)
        val d1 = f(x0.add(h2)).negate()
            .add(c8.multiply(f(x0.add(h)), BigMath.MC), BigMath.MC)
            .subtract(c8.multiply(f(x0.subtract(h)), BigMath.MC), BigMath.MC)
            .add(f(x0.subtract(h2)), BigMath.MC)
            .divide(c12.multiply(h, BigMath.MC), BigMath.MC)
        val hh = h.multiply(BigMath.HALF, BigMath.MC)
        val d2 = f(x0.add(h)).negate()
            .add(c8.multiply(f(x0.add(hh)), BigMath.MC), BigMath.MC)
            .subtract(c8.multiply(f(x0.subtract(hh)), BigMath.MC), BigMath.MC)
            .add(f(x0.subtract(h)), BigMath.MC)
            .divide(c12.multiply(hh, BigMath.MC), BigMath.MC)
        return BigDecimal.valueOf(16).multiply(d2, BigMath.MC).subtract(d1, BigMath.MC).divide(BigDecimal.valueOf(15), BigMath.MC)
    }

    private fun numIntegrate(body: Expr, v: String, a: Double, b: Double, ctx: CalcContext, local: Map<String, Value>, depth: Int): Double {
        if (!a.isFinite() || !b.isFinite()) throw CalcException(CalcError.MATH)
        if (a == b) return 0.0
        val sign = if (a > b) -1.0 else 1.0
        val lo = min(a, b); val hi = max(a, b)
        fun f(x: Double): Double = eval(body, ctx, local + (v to Num.real(x).v()) + (v.uppercase() to Num.real(x).v()), depth + 1).scalar().re

        val nodes = doubleArrayOf(
            -0.9914553711208126, -0.9491079123427585, -0.8648644233597691, -0.7415311855993944,
            -0.5860872354676911, -0.4058451513773972, -0.2077849550078985, 0.0,
            0.2077849550078985, 0.4058451513773972, 0.5860872354676911, 0.7415311855993944,
            0.8648644233597691, 0.9491079123427585, 0.9914553711208126
        )
        val wk = doubleArrayOf(
            0.02293532201052922, 0.06309209262997855, 0.1047900103222502, 0.1406532597155259,
            0.1690047266392679, 0.1903505780647854, 0.2044329400752989, 0.2094821410847278,
            0.2044329400752989, 0.1903505780647854, 0.1690047266392679, 0.1406532597155259,
            0.1047900103222502, 0.06309209262997855, 0.02293532201052922
        )
        val wg = doubleArrayOf(
            0.1294849661688697, 0.2797053914892767, 0.3818300505051189, 0.4179591836734694,
            0.3818300505051189, 0.2797053914892767, 0.1294849661688697
        )

        fun gk(x0: Double, x1: Double): Pair<Double, Double> {
            val mid = 0.5 * (x0 + x1)
            val half = 0.5 * (x1 - x0)
            var sumK = 0.0; var sumG = 0.0
            for (i in nodes.indices) {
                val fx = f(mid + half * nodes[i])
                if (!fx.isFinite()) throw CalcException(CalcError.MATH)
                sumK += wk[i] * fx
                if (i % 2 == 1) sumG += wg[i / 2] * fx
            }
            val ik = sumK * half
            val ig = sumG * half
            return ik to abs(ik - ig)
        }

        fun adapt(x0: Double, x1: Double, tol: Double, level: Int): Double {
            val (est, err) = gk(x0, x1)
            if (err <= tol || level >= 12) return est
            val mid = 0.5 * (x0 + x1)
            return adapt(x0, mid, tol / 2, level + 1) + adapt(mid, x1, tol / 2, level + 1)
        }

        return sign * adapt(lo, hi, 1e-11, 0)
    }
}
