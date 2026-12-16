package com.fculate.engine

import java.math.BigInteger
import kotlin.math.*

/**
 * Symbolic Computer Algebra System (CAS) engine.
 * Supports simplify, expand, factor, symbolic differentiation, symbolic integration,
 * Taylor/Maclaurin series, limits (with L'Hôpital's rule), exact & numeric equation solving,
 * together, and partial fraction decomposition (apart).
 */
object CasEngine {

    sealed class Sym {
        data class Const(val r: Rational) : Sym()
        data class FloatVal(val v: Double) : Sym()
        data class Var(val name: String) : Sym()
        data class Add(val terms: List<Sym>) : Sym()
        data class Mul(val factors: List<Sym>) : Sym()
        data class Pow(val base: Sym, val exp: Sym) : Sym()
        data class Fn(val name: String, val arg: Sym) : Sym()
    }

    private val ZERO = Sym.Const(Rational.ZERO)
    private val ONE = Sym.Const(Rational.ONE)
    private val NEG_ONE = Sym.Const(Rational.of(-1))

    fun toSym(e: Expr): Sym = when (e) {
        is Expr.NumberLit -> Rational.parseDecimal(e.raw)?.let { Sym.Const(it) } ?: Sym.FloatVal(e.raw.toDouble())
        is Expr.Ident -> Sym.Var(if (e.name == "PI") "pi" else e.name)
        is Expr.Unary -> if (e.op == "-") Sym.Mul(listOf(NEG_ONE, toSym(e.inner))) else toSym(e.inner)
        is Expr.Postfix -> when (e.op) {
            "%" -> Sym.Mul(listOf(Sym.Const(Rational.of(1, 100)), toSym(e.inner)))
            else -> Sym.Fn("fact", toSym(e.inner))
        }
        is Expr.Binary -> when (e.op) {
            "+" -> Sym.Add(listOf(toSym(e.left), toSym(e.right)))
            "-" -> Sym.Add(listOf(toSym(e.left), Sym.Mul(listOf(NEG_ONE, toSym(e.right)))))
            "*" -> Sym.Mul(listOf(toSym(e.left), toSym(e.right)))
            "/" -> Sym.Mul(listOf(toSym(e.left), Sym.Pow(toSym(e.right), NEG_ONE)))
            "^" -> Sym.Pow(toSym(e.left), toSym(e.right))
            "E10" -> Sym.Mul(listOf(toSym(e.left), Sym.Pow(Sym.Const(Rational.of(10)), toSym(e.right))))
            else -> throw CalcException(CalcError.SYNTAX)
        }
        is Expr.Call -> {
            val a0 = e.args.firstOrNull()?.let { toSym(it) } ?: throw CalcException(CalcError.ARGUMENT)
            when (e.name) {
                "sqrt" -> Sym.Pow(a0, Sym.Const(Rational.of(1, 2)))
                "cbrt" -> Sym.Pow(a0, Sym.Const(Rational.of(1, 3)))
                "exp" -> Sym.Pow(Sym.Var("e"), a0)
                "log", "log10" -> Sym.Mul(listOf(Sym.Fn("ln", a0), Sym.Pow(Sym.Fn("ln", Sym.Const(Rational.of(10))), NEG_ONE)))
                "logBase" -> {
                    val b = toSym(e.args[0]); val x = toSym(e.args[1])
                    Sym.Mul(listOf(Sym.Fn("ln", x), Sym.Pow(Sym.Fn("ln", b), NEG_ONE)))
                }
                else -> Sym.Fn(e.name, a0)
            }
        }
        is Expr.Dms -> throw CalcException(CalcError.ARGUMENT)
    }

    fun parseSym(s: String): Sym = toSym(ExprParser.parse(s))

    // ---------- Simplification ----------

    fun simplify(exprStr: String): String = pretty(simplifySym(parseSym(exprStr)))

    fun simplifySym(s: Sym): Sym {
        var cur = s
        repeat(4) {
            val next = simplifyOnce(cur)
            if (next == cur) return cur
            cur = next
        }
        return cur
    }

    private fun simplifyOnce(s: Sym): Sym = when (s) {
        is Sym.Const, is Sym.FloatVal, is Sym.Var -> s
        is Sym.Add -> simplifyAdd(s.terms.map { simplifyOnce(it) })
        is Sym.Mul -> simplifyMul(s.factors.map { simplifyOnce(it) })
        is Sym.Pow -> simplifyPow(simplifyOnce(s.base), simplifyOnce(s.exp))
        is Sym.Fn -> simplifyFn(s.name, simplifyOnce(s.arg))
    }

    private fun simplifyAdd(rawTerms: List<Sym>): Sym {
        val flat = mutableListOf<Sym>()
        for (t in rawTerms) {
            if (t is Sym.Add) flat += t.terms else flat += t
        }
        var constSum = Rational.ZERO
        var floatSum = 0.0
        var hasFloat = false
        val bucket = LinkedHashMap<Sym, Rational>()
        val other = mutableListOf<Sym>()

        for (t in flat) {
            when (t) {
                is Sym.Const -> constSum += t.r
                is Sym.FloatVal -> { floatSum += t.v; hasFloat = true }
                else -> {
                    val (coeff, base) = splitNumericCoeff(t)
                    if (coeff != null) {
                        bucket[base] = (bucket[base] ?: Rational.ZERO) + coeff
                    } else {
                        other += t
                    }
                }
            }
        }
        val out = mutableListOf<Sym>()
        // Sort polynomial-like terms in decreasing exponent order (traditional form)
        val sortedEntries = bucket.entries.filter { it.value.signum != 0 }
            .sortedByDescending { termSortKey(it.key) }
        for ((base, c) in sortedEntries) {
            out += when {
                c == Rational.ONE -> base
                else -> simplifyMul(listOf(Sym.Const(c), base))
            }
        }
        out += other
        if (hasFloat) {
            val total = floatSum + constSum.toDouble()
            if (abs(total) > 1e-13) out += Sym.FloatVal(total)
        } else if (constSum.signum != 0) {
            out += Sym.Const(constSum)
        }
        return when (out.size) {
            0 -> ZERO
            1 -> out[0]
            else -> Sym.Add(out)
        }
    }

    private fun termSortKey(s: Sym): Double = when (s) {
        is Sym.Pow -> when (val e = s.exp) {
            is Sym.Const -> e.r.toDouble() * 100.0 + (if (s.base is Sym.Var) 10.0 else 5.0)
            else -> 50.0
        }
        is Sym.Var -> 110.0 - (s.name.firstOrNull()?.code?.toDouble() ?: 0.0) / 1000.0
        is Sym.Mul -> s.factors.sumOf { termSortKey(it) }
        is Sym.Fn -> 40.0
        else -> 0.0
    }

    private fun splitNumericCoeff(s: Sym): Pair<Rational?, Sym> {
        return when (s) {
            is Sym.Mul -> {
                var num = Rational.ONE
                val rest = mutableListOf<Sym>()
                for (f in s.factors) {
                    if (f is Sym.Const) num *= f.r
                    else if (f is Sym.FloatVal) return null to s
                    else rest += f
                }
                val base = when (rest.size) {
                    0 -> ONE
                    1 -> rest[0]
                    else -> Sym.Mul(rest)
                }
                num to base
            }
            else -> Rational.ONE to s
        }
    }

    private fun simplifyMul(rawFactors: List<Sym>): Sym {
        val flat = mutableListOf<Sym>()
        for (f in rawFactors) {
            if (f is Sym.Mul) flat += f.factors else flat += f
        }
        var constProd = Rational.ONE
        var floatProd = 1.0
        var hasFloat = false
        val powers = LinkedHashMap<Sym, Sym>()

        for (f in flat) {
            when (f) {
                is Sym.Const -> {
                    if (f.r.signum == 0) return ZERO
                    constProd *= f.r
                }
                is Sym.FloatVal -> {
                    if (f.v == 0.0) return ZERO
                    floatProd *= f.v
                    hasFloat = true
                }
                is Sym.Pow -> {
                    val prev = powers[f.base]
                    powers[f.base] = if (prev == null) f.exp else simplifyAdd(listOf(prev, f.exp))
                }
                else -> {
                    val prev = powers[f]
                    powers[f] = if (prev == null) ONE else simplifyAdd(listOf(prev, ONE))
                }
            }
        }
        val out = mutableListOf<Sym>()
        if (hasFloat) {
            val total = floatProd * constProd.toDouble()
            if (abs(total - 1.0) > 1e-13) out += Sym.FloatVal(total)
        } else if (constProd != Rational.ONE) {
            out += Sym.Const(constProd)
        }
        // Order: constants, variables, functions, powers
        val ordered = powers.entries.sortedWith(compareBy({ factorOrder(it.key) }, { pretty(it.key) }))
        for ((b, e) in ordered) {
            val p = simplifyPow(b, e)
            if (p != ONE) out += p
        }
        return when (out.size) {
            0 -> ONE
            1 -> out[0]
            else -> Sym.Mul(out)
        }
    }

    private fun factorOrder(s: Sym): Int = when (s) {
        is Sym.Const, is Sym.FloatVal -> 0
        is Sym.Var -> 1
        is Sym.Fn -> 2
        else -> 3
    }

    private fun simplifyPow(base: Sym, exp: Sym): Sym {
        if (exp == ZERO) return ONE
        if (exp == ONE) return base
        if (base == ZERO) return ZERO
        if (base == ONE) return ONE
        if (base is Sym.Const && exp is Sym.Const && exp.r.isInteger) {
            val e = exp.r.num.toInt()
            if (exp.r.num == BigInteger.valueOf(e.toLong()) && abs(e) <= 128) {
                return Sym.Const(base.r.pow(e))
            }
        }
        if (base is Sym.Pow) {
            return simplifyPow(base.base, simplifyMul(listOf(base.exp, exp)))
        }
        // (a*b)^n = a^n * b^n for integer n
        if (base is Sym.Mul && exp is Sym.Const && exp.r.isInteger) {
            return simplifyMul(base.factors.map { simplifyPow(it, exp) })
        }
        return Sym.Pow(base, exp)
    }

    private fun simplifyFn(name: String, arg: Sym): Sym {
        if (name == "ln") {
            if (arg == ONE) return ZERO
            if (arg == Sym.Var("e")) return ONE
            if (arg is Sym.Pow && arg.base == Sym.Var("e")) return arg.exp
        }
        if (name == "sin" && arg == ZERO) return ZERO
        if (name == "cos" && arg == ZERO) return ONE
        if (name == "tan" && arg == ZERO) return ZERO
        return Sym.Fn(name, arg)
    }

    // ---------- Expand ----------

    fun expand(exprStr: String): String = pretty(expandSym(simplifySym(parseSym(exprStr))))

    fun expandSym(s: Sym): Sym {
        val cur = when (s) {
            is Sym.Add -> Sym.Add(s.terms.map { expandSym(it) })
            is Sym.Mul -> {
                val expanded = s.factors.map { expandSym(it) }
                var acc: Sym = ONE
                for (f in expanded) acc = distributeMul(acc, f)
                acc
            }
            is Sym.Pow -> {
                val b = expandSym(s.base)
                val e = expandSym(s.exp)
                if (e is Sym.Const && e.r.isInteger && e.r.num.toInt() in 2..12 && b is Sym.Add) {
                    var acc: Sym = ONE
                    repeat(e.r.num.toInt()) { acc = distributeMul(acc, b) }
                    acc
                } else {
                    Sym.Pow(b, e)
                }
            }
            is Sym.Fn -> Sym.Fn(s.name, expandSym(s.arg))
            else -> s
        }
        return simplifySym(cur)
    }

    private fun distributeMul(a: Sym, b: Sym): Sym {
        val aTerms = if (a is Sym.Add) a.terms else listOf(a)
        val bTerms = if (b is Sym.Add) b.terms else listOf(b)
        if (aTerms.size == 1 && bTerms.size == 1) return simplifyMul(listOf(a, b))
        val out = mutableListOf<Sym>()
        for (x in aTerms) for (y in bTerms) out += simplifyMul(listOf(x, y))
        return simplifyAdd(out)
    }

    // ---------- Symbolic Differentiation ----------

    fun differentiate(exprStr: String, varName: String = "x"): String =
        pretty(simplifySym(diffSym(simplifySym(parseSym(exprStr)), varName)))

    fun diffSym(s: Sym, v: String): Sym = when (s) {
        is Sym.Const, is Sym.FloatVal -> ZERO
        is Sym.Var -> if (s.name == v) ONE else ZERO
        is Sym.Add -> simplifyAdd(s.terms.map { diffSym(it, v) })
        is Sym.Mul -> {
            // Product rule: sum_i (f_i' * prod_{j!=i} f_j)
            val terms = s.factors.indices.map { i ->
                val list = s.factors.toMutableList()
                list[i] = diffSym(list[i], v)
                simplifyMul(list)
            }
            simplifyAdd(terms)
        }
        is Sym.Pow -> {
            val u = s.base; val w = s.exp
            val du = diffSym(u, v); val dw = diffSym(w, v)
            if (dw == ZERO) {
                // Power rule: w * u^(w-1) * u'
                simplifyMul(listOf(w, simplifyPow(u, simplifyAdd(listOf(w, NEG_ONE))), du))
            } else if (du == ZERO) {
                // Exponential rule: u^w * ln(u) * w'
                val lnBase = if (u == Sym.Var("e")) ONE else Sym.Fn("ln", u)
                simplifyMul(listOf(s, lnBase, dw))
            } else {
                // Generalized: u^w * (w' * ln(u) + w * u'/u)
                val inner = simplifyAdd(listOf(
                    simplifyMul(listOf(dw, Sym.Fn("ln", u))),
                    simplifyMul(listOf(w, du, simplifyPow(u, NEG_ONE)))
                ))
                simplifyMul(listOf(s, inner))
            }
        }
        is Sym.Fn -> {
            val u = s.arg
            val du = diffSym(u, v)
            val outer: Sym = when (s.name) {
                "sin" -> Sym.Fn("cos", u)
                "cos" -> Sym.Mul(listOf(NEG_ONE, Sym.Fn("sin", u)))
                "tan" -> Sym.Pow(Sym.Fn("cos", u), Sym.Const(Rational.of(-2)))
                "cot" -> Sym.Mul(listOf(NEG_ONE, Sym.Pow(Sym.Fn("sin", u), Sym.Const(Rational.of(-2)))))
                "sec" -> Sym.Mul(listOf(Sym.Fn("sec", u), Sym.Fn("tan", u)))
                "csc" -> Sym.Mul(listOf(NEG_ONE, Sym.Fn("csc", u), Sym.Fn("cot", u)))
                "asin" -> Sym.Pow(Sym.Add(listOf(ONE, Sym.Mul(listOf(NEG_ONE, Sym.Pow(u, Sym.Const(Rational.of(2))))))), Sym.Const(Rational.of(-1, 2)))
                "acos" -> Sym.Mul(listOf(NEG_ONE, Sym.Pow(Sym.Add(listOf(ONE, Sym.Mul(listOf(NEG_ONE, Sym.Pow(u, Sym.Const(Rational.of(2))))))), Sym.Const(Rational.of(-1, 2)))))
                "atan" -> Sym.Pow(Sym.Add(listOf(ONE, Sym.Pow(u, Sym.Const(Rational.of(2))))), NEG_ONE)
                "sinh" -> Sym.Fn("cosh", u)
                "cosh" -> Sym.Fn("sinh", u)
                "tanh" -> Sym.Pow(Sym.Fn("cosh", u), Sym.Const(Rational.of(-2)))
                "ln" -> Sym.Pow(u, NEG_ONE)
                "abs", "Abs" -> Sym.Mul(listOf(u, Sym.Pow(Sym.Fn("abs", u), NEG_ONE)))
                else -> throw CalcException(CalcError.ARGUMENT, message = "Cannot differentiate ${s.name}")
            }
            simplifyMul(listOf(outer, du))
        }
    }

    // ---------- Symbolic Indefinite Integration ----------

    fun integrate(exprStr: String, varName: String = "x"): String {
        val sym = expandSym(parseSym(exprStr))
        val res = integrateSym(sym, varName) ?: return "∫($exprStr) d$varName"
        return "${pretty(simplifySym(res))} + C"
    }

    private fun dependsOn(s: Sym, v: String): Boolean = when (s) {
        is Sym.Const, is Sym.FloatVal -> false
        is Sym.Var -> s.name == v
        is Sym.Add -> s.terms.any { dependsOn(it, v) }
        is Sym.Mul -> s.factors.any { dependsOn(it, v) }
        is Sym.Pow -> dependsOn(s.base, v) || dependsOn(s.exp, v)
        is Sym.Fn -> dependsOn(s.arg, v)
    }

    private fun linearParts(s: Sym, v: String): Pair<Sym, Sym>? {
        // Returns (a, b) if s = a*v + b where a, b don't depend on v and a != 0
        val d = simplifySym(diffSym(s, v))
        if (d == ZERO || dependsOn(d, v)) return null
        val b = simplifySym(substitute(s, v, ZERO))
        return d to b
    }

    private fun integrateSym(s: Sym, v: String): Sym? {
        if (!dependsOn(s, v)) return simplifyMul(listOf(s, Sym.Var(v)))
        return when (s) {
            is Sym.Var -> Sym.Mul(listOf(Sym.Const(Rational.of(1, 2)), Sym.Pow(Sym.Var(v), Sym.Const(Rational.of(2)))))
            is Sym.Add -> {
                val parts = s.terms.map { integrateSym(it, v) ?: return null }
                simplifyAdd(parts)
            }
            is Sym.Mul -> {
                val consts = s.factors.filter { !dependsOn(it, v) }
                val vars = s.factors.filter { dependsOn(it, v) }
                if (consts.isNotEmpty()) {
                    val sub = if (vars.size == 1) vars[0] else Sym.Mul(vars)
                    val intSub = integrateSym(sub, v) ?: return null
                    return simplifyMul(consts + intSub)
                }
                null
            }
            is Sym.Pow -> {
                // (a*x+b)^n
                if (!dependsOn(s.exp, v)) {
                    linearParts(s.base, v)?.let { (a, _) ->
                        if (s.exp == NEG_ONE) {
                            return simplifyMul(listOf(simplifyPow(a, NEG_ONE), Sym.Fn("ln", Sym.Fn("abs", s.base))))
                        }
                        val n1 = simplifyAdd(listOf(s.exp, ONE))
                        return simplifyMul(listOf(simplifyPow(simplifyMul(listOf(a, n1)), NEG_ONE), Sym.Pow(s.base, n1)))
                    }
                }
                // c^(a*x+b)
                if (!dependsOn(s.base, v)) {
                    linearParts(s.exp, v)?.let { (a, _) ->
                        val lnBase = if (s.base == Sym.Var("e")) ONE else Sym.Fn("ln", s.base)
                        return simplifyMul(listOf(s, simplifyPow(simplifyMul(listOf(a, lnBase)), NEG_ONE)))
                    }
                }
                null
            }
            is Sym.Fn -> {
                val (a, _) = linearParts(s.arg, v) ?: return null
                val invA = simplifyPow(a, NEG_ONE)
                val core: Sym = when (s.name) {
                    "sin" -> Sym.Mul(listOf(NEG_ONE, Sym.Fn("cos", s.arg)))
                    "cos" -> Sym.Fn("sin", s.arg)
                    "tan" -> Sym.Mul(listOf(NEG_ONE, Sym.Fn("ln", Sym.Fn("abs", Sym.Fn("cos", s.arg)))))
                    "sinh" -> Sym.Fn("cosh", s.arg)
                    "cosh" -> Sym.Fn("sinh", s.arg)
                    "ln" -> Sym.Add(listOf(Sym.Mul(listOf(s.arg, Sym.Fn("ln", s.arg))), Sym.Mul(listOf(NEG_ONE, s.arg))))
                    else -> return null
                }
                simplifyMul(listOf(invA, core))
            }
            else -> null
        }
    }

    // ---------- Taylor / Maclaurin Series ----------

    /** Evaluates a symbolic CAS command returning both plain text and a 2D [ResultNode] tree. */
    fun evaluateSymbolic(cmd: String, args: List<String>, ctx: CalcContext): FormattedOutput = when (cmd) {
        "simplify" -> {
            val sym = simplifySym(parseSym(args.getOrElse(0) { "" }))
            FormattedOutput(pretty(sym), toResultNode(sym))
        }
        "expand" -> {
            val sym = expandSym(simplifySym(parseSym(args.getOrElse(0) { "" })))
            FormattedOutput(pretty(sym), toResultNode(sym))
        }
        "factor" -> {
            val s = factor(args.getOrElse(0) { "" })
            FormattedOutput(s, ResultNode.Text(s))
        }
        "diff" -> {
            val exprSym = simplifySym(parseSym(args.getOrElse(0) { "" }))
            val v = args.getOrNull(1)?.takeIf { it.isNotBlank() } ?: findPrimaryVar(exprSym) ?: "x"
            var dSym = simplifySym(diffSym(exprSym, v))
            val evalAt = args.getOrNull(2)?.takeIf { it.isNotBlank() }
            if (evalAt != null && evalAt != v) {
                dSym = simplifySym(substitute(dSym, v, simplifySym(parseSym(evalAt))))
            }
            FormattedOutput(pretty(dSym), toResultNode(dSym))
        }
        "integrate" -> {
            val exprStr = args.getOrElse(0) { "" }
            val parsed = parseSym(exprStr)
            val v = args.getOrNull(1)?.takeIf { it.isNotBlank() } ?: findPrimaryVar(parsed) ?: "x"
            val sym = expandSym(parsed)
            val res = integrateSym(sym, v)
            val lowerStr = args.getOrNull(2)?.takeIf { it.isNotBlank() }
            val upperStr = args.getOrNull(3)?.takeIf { it.isNotBlank() }
            if (lowerStr != null && upperStr != null) {
                if (res == null) {
                    val txt = "∫[$lowerStr,$upperStr]($exprStr) d$v"
                    FormattedOutput(txt, ResultNode.Text(txt))
                } else {
                    val fUpper = substitute(res, v, simplifySym(parseSym(upperStr)))
                    val fLower = substitute(res, v, simplifySym(parseSym(lowerStr)))
                    val defSym = simplifySym(Sym.Add(listOf(fUpper, Sym.Mul(listOf(NEG_ONE, fLower)))))
                    FormattedOutput(pretty(defSym), toResultNode(defSym))
                }
            } else if (res == null) {
                val txt = "∫($exprStr) d$v"
                FormattedOutput(txt, ResultNode.Text(txt))
            } else {
                val simp = simplifySym(res)
                val node = ResultNode.Row(listOf(toResultNode(simp), ResultNode.Text(" + "), ResultNode.Text("C", italic = true)))
                FormattedOutput("${pretty(simp)} + C", node)
            }
        }
        "solve" -> solveStructured(args.getOrElse(0) { "" }, args.getOrElse(1) { "x" })
        "taylor" -> {
            val sym = taylorSym(
                args.getOrElse(0) { "" },
                args.getOrElse(1) { "x" },
                args.getOrElse(2) { "0" }.toDoubleOrNull() ?: 0.0,
                args.getOrElse(3) { "5" }.toIntOrNull() ?: 5
            )
            FormattedOutput(pretty(sym), toResultNode(sym))
        }
        "limit" -> {
            val s = limit(args.getOrElse(0) { "" }, args.getOrElse(1) { "x" }, args.getOrElse(2) { "0" }, ctx)
            val parsedNode = try {
                val sym = simplifySym(parseSym(s))
                toResultNode(sym)
            } catch (_: Exception) { ResultNode.Text(s) }
            FormattedOutput(s, parsedNode)
        }
        "together" -> {
            val s = simplifySym(parseSym(args.getOrElse(0) { "" }))
            val (num, den) = asFraction(s)
            val sn = expandSym(num); val sd = expandSym(den)
            if (sd == ONE) FormattedOutput(pretty(sn), toResultNode(sn))
            else FormattedOutput("(${pretty(sn)}) / (${pretty(sd)})", ResultNode.Frac(toResultNode(sn), toResultNode(sd)))
        }
        "apart" -> apartStructured(args.getOrElse(0) { "" }, args.getOrElse(1) { "x" })
        else -> {
            val s = args.getOrElse(0) { "" }
            FormattedOutput(s, ResultNode.Text(s))
        }
    }

    fun taylor(exprStr: String, varName: String = "x", center: Double = 0.0, order: Int = 5): String =
        pretty(taylorSym(exprStr, varName, center, order))

    private fun taylorSym(exprStr: String, varName: String = "x", center: Double = 0.0, order: Int = 5): Sym {
        val nMax = order.coerceIn(1, 10)
        var cur = simplifySym(parseSym(exprStr))
        val cSym = Rational.fromDouble(center)?.let { Sym.Const(it) } ?: Sym.FloatVal(center)
        val xMinusC = if (center == 0.0) Sym.Var(varName) else simplifyAdd(listOf(Sym.Var(varName), Sym.Mul(listOf(NEG_ONE, cSym))))
        val terms = mutableListOf<Sym>()
        var fact = BigInteger.ONE
        for (k in 0..nMax) {
            if (k > 1) fact *= BigInteger.valueOf(k.toLong())
            val valAtC = evalSymNumeric(cur, varName, center)
            if (valAtC != null && abs(valAtC) > 1e-12) {
                val coeffDouble = valAtC / fact.toDouble()
                val coeffSym = Formatter.bestRational(coeffDouble, maxDen = 10000)?.let { (p, q) -> Sym.Const(Rational.of(p, q)) }
                    ?: Sym.FloatVal(coeffDouble)
                val term = when (k) {
                    0 -> coeffSym
                    1 -> simplifyMul(listOf(coeffSym, xMinusC))
                    else -> simplifyMul(listOf(coeffSym, Sym.Pow(xMinusC, Sym.Const(Rational.of(k.toLong())))))
                }
                terms += term
            }
            if (k < nMax) cur = simplifySym(diffSym(cur, varName))
        }
        return if (terms.isEmpty()) ZERO else simplifyAdd(terms)
    }

    private fun evalSymNumeric(s: Sym, v: String, x: Double): Double? = try {
        val ctx = CalcContext(CalcSettings(angleUnit = AngleUnit.RAD))
        Evaluator.evalReal(prettyForEval(s), v, x, ctx)
    } catch (_: Exception) { null }

    // ---------- Polynomial Utilities, Factoring, Solving, Apart, Together ----------

    /** Extracts univariate rational polynomial coefficients [c0, c1, ..., cn] if [s] is a polynomial in [v]. */
    private fun extractPoly(s: Sym, v: String): List<Rational>? {
        val exp = expandSym(s)
        val terms = if (exp is Sym.Add) exp.terms else listOf(exp)
        val map = mutableMapOf<Int, Rational>()
        for (t in terms) {
            val (c, deg) = polyTerm(t, v) ?: return null
            map[deg] = (map[deg] ?: Rational.ZERO) + c
        }
        val maxDeg = map.keys.maxOrNull() ?: 0
        val out = MutableList(maxDeg + 1) { map[it] ?: Rational.ZERO }
        while (out.size > 1 && out.last().signum == 0) out.removeAt(out.lastIndex)
        return out
    }

    private fun polyTerm(t: Sym, v: String): Pair<Rational, Int>? = when (t) {
        is Sym.Const -> t.r to 0
        is Sym.Var -> if (t.name == v) Rational.ONE to 1 else null
        is Sym.Pow -> {
            if (t.base == Sym.Var(v) && t.exp is Sym.Const && t.exp.r.isInteger && t.exp.r.signum >= 0 && t.exp.r.num.toInt() <= 12) {
                Rational.ONE to t.exp.r.num.toInt()
            } else null
        }
        is Sym.Mul -> {
            var c = Rational.ONE
            var d = 0
            for (f in t.factors) {
                val (fc, fd) = polyTerm(f, v) ?: return null
                c *= fc; d += fd
            }
            c to d
        }
        else -> null
    }

    private fun polyToSym(coeffs: List<Rational>, v: String): Sym {
        val terms = mutableListOf<Sym>()
        for (d in coeffs.lastIndex downTo 0) {
            val c = coeffs[d]
            if (c.signum == 0) continue
            terms += when (d) {
                0 -> Sym.Const(c)
                1 -> simplifyMul(listOf(Sym.Const(c), Sym.Var(v)))
                else -> simplifyMul(listOf(Sym.Const(c), Sym.Pow(Sym.Var(v), Sym.Const(Rational.of(d.toLong())))))
            }
        }
        return if (terms.isEmpty()) ZERO else simplifyAdd(terms)
    }

    fun factor(exprStr: String): String {
        val s = simplifySym(parseSym(exprStr))
        // If pure integer, return prime factorization
        if (s is Sym.Const && s.r.isInteger) return Formatter.formatPrimeFactorization(s.r.toDouble())
        val v = findPrimaryVar(s) ?: return pretty(s)
        val poly = extractPoly(s, v) ?: return pretty(s)
        if (poly.size <= 1) return pretty(s)

        // Clear denominators to get integer polynomial
        var lcmDen = BigInteger.ONE
        for (c in poly) lcmDen = (lcmDen * c.den) / lcmDen.gcd(c.den)
        var intPoly = poly.map { (it * Rational.of(lcmDen)).num }.toMutableList()

        // Factor out content (GCD of coefficients) and leading sign
        var content = intPoly.fold(BigInteger.ZERO) { acc, x -> acc.gcd(x.abs()) }
        if (content.signum() == 0) return "0"
        if (intPoly.last().signum() < 0) content = content.negate()
        intPoly = intPoly.map { it / content }.toMutableList()
        val leadScale = Rational.of(content, lcmDen)

        // Factor out powers of v
        var vPow = 0
        while (intPoly.size > 1 && intPoly[0].signum() == 0) {
            intPoly.removeAt(0); vPow++
        }

        // Rational Root Theorem to extract all linear factors (q*v - p)
        val linearFactors = mutableListOf<Pair<BigInteger, BigInteger>>() // (q, -p) representing q*v + (-p)
        var changed = true
        while (changed && intPoly.size > 2) {
            changed = false
            val a0 = intPoly.first().abs()
            val an = intPoly.last().abs()
            val pDivs = smallDivisors(a0)
            val qDivs = smallDivisors(an)
            outer@ for (p in pDivs) {
                for (q in qDivs) {
                    if (p.gcd(q) != BigInteger.ONE) continue
                    for (sign in listOf(1, -1)) {
                        val root = Rational.of(if (sign > 0) p else p.negate(), q)
                        if (evalIntPoly(intPoly, root).signum == 0) {
                            // Divide intPoly by (q*v - sign*p)
                            val negP = if (sign > 0) p.negate() else p
                            intPoly = divideIntPolyByLinear(intPoly, q, negP)
                            linearFactors += q to negP
                            changed = true
                            break@outer
                        }
                    }
                }
            }
        }

        // Group identical linear factors
        val parts = mutableListOf<String>()
        if (leadScale != Rational.ONE) {
            parts += if (leadScale == Rational.of(-1)) "−" else leadScale.toString()
        }
        if (vPow == 1) parts += v else if (vPow > 1) parts += "$v${Formatter.toSuperscript(vPow.toString())}"

        val grouped = LinkedHashMap<Pair<BigInteger, BigInteger>, Int>()
        for (lf in linearFactors) grouped[lf] = (grouped[lf] ?: 0) + 1
        for ((lf, mult) in grouped) {
            val fStr = formatLinear(lf.first, lf.second, v)
            parts += if (mult == 1) "($fStr)" else "($fStr)${Formatter.toSuperscript(mult.toString())}"
        }
        if (intPoly.size > 1) {
            val remSym = polyToSym(intPoly.map { Rational.of(it) }, v)
            val remStr = pretty(remSym)
            parts += if (parts.isEmpty() || (parts.size == 1 && parts[0] == "−")) remStr else "($remStr)"
        }
        if (parts.isEmpty()) return "1"
        return if (parts[0] == "−") "−" + parts.drop(1).joinToString("") else parts.joinToString("")
    }

    private fun formatLinear(a: BigInteger, b: BigInteger, v: String): String {
        val aStr = if (a == BigInteger.ONE) v else "${a}$v"
        return when {
            b.signum() == 0 -> aStr
            b.signum() > 0 -> "$aStr + $b"
            else -> "$aStr − ${b.abs()}"
        }
    }

    private fun smallDivisors(n: BigInteger): List<BigInteger> {
        val v = n.abs().toLong().coerceAtMost(100_000L)
        if (v == 0L) return listOf(BigInteger.ONE)
        val out = mutableListOf<BigInteger>()
        var d = 1L
        while (d * d <= v) {
            if (v % d == 0L) {
                out += BigInteger.valueOf(d)
                if (d * d != v) out += BigInteger.valueOf(v / d)
            }
            d++
        }
        return out.sorted()
    }

    private fun evalIntPoly(p: List<BigInteger>, r: Rational): Rational {
        var acc = Rational.ZERO
        for (i in p.lastIndex downTo 0) acc = acc * r + Rational.of(p[i])
        return acc
    }

    private fun divideIntPolyByLinear(p: List<BigInteger>, q: BigInteger, b: BigInteger): MutableList<BigInteger> {
        // Divide p(v) by (q*v + b)
        val n = p.size - 1
        val out = MutableList(n) { BigInteger.ZERO }
        var rem = p[n]
        for (i in n - 1 downTo 0) {
            val coeff = rem / q
            out[i] = coeff
            rem = p[i] - coeff * b
        }
        return out
    }

    fun solve(exprStr: String, varName: String = "x"): String = solveStructured(exprStr, varName).plain

    fun solveStructured(exprStr: String, varName: String = "x"): FormattedOutput {
        val parts = exprStr.split("=")
        val target = if (parts.size == 2) "(${parts[0]}) - (${parts[1]})" else exprStr
        val sym = simplifySym(parseSym(target))
        val poly = extractPoly(sym, varName)
        if (poly != null) {
            val deg = poly.size - 1
            if (deg == 1) {
                val root = -(poly[0] / poly[1])
                val fmt = Formatter.formatRationalStructured(root, CalcSettings())
                val node = ResultNode.Row(listOf(ResultNode.Text(varName, italic = true), ResultNode.Text(" = "), fmt.node))
                return FormattedOutput("$varName = ${fmt.plain}", node)
            }
            if (deg in 2..4) {
                val desc = poly.reversed().map { it.toDouble() }
                val roots = EquationEngine.solvePolynomial(desc)
                val formatted = roots.roots.mapIndexed { idx, n ->
                    val lbl = "$varName${sub(idx + 1)}"
                    val f = Formatter.formatExactStructured(n.v(), CalcSettings())
                    lbl to f
                }
                val plain = formatted.joinToString(", ") { (lbl, f) -> "$lbl = ${f.plain}" }
                val nodes = mutableListOf<ResultNode>()
                formatted.forEachIndexed { idx, (lbl, f) ->
                    if (idx > 0) nodes += ResultNode.Text(",  ")
                    nodes += ResultNode.Text("$lbl = ")
                    nodes += f.node
                }
                return FormattedOutput(plain, ResultNode.Row(nodes))
            }
        }
        val root = Evaluator.solveNumeric(exprStr, varName, 0.0, CalcContext(CalcSettings(angleUnit = AngleUnit.RAD)))
        val fmt = Formatter.formatBigDecimalStructured(java.math.BigDecimal.valueOf(root), CalcSettings())
        val node = ResultNode.Row(listOf(ResultNode.Text(varName, italic = true), ResultNode.Text(" ≈ "), fmt.node))
        return FormattedOutput("$varName ≈ ${fmt.plain}", node)
    }

    private fun sub(i: Int) = when (i) { 1 -> "₁"; 2 -> "₂"; 3 -> "₃"; 4 -> "₄"; else -> "$i" }

    fun limit(exprStr: String, varName: String = "x", targetStr: String = "0", ctx: CalcContext = CalcContext()): String {
        val radCtx = CalcContext(ctx.settings.copy(angleUnit = AngleUnit.RAD))
        if (targetStr == "inf" || targetStr == "∞" || targetStr == "+inf") {
            val v1 = Evaluator.evalReal(exprStr, varName, 1e5, radCtx)
            val v2 = Evaluator.evalReal(exprStr, varName, 1e7, radCtx)
            if (!v2.isFinite() || abs(v2) > 1e12) return if (v2 > 0) "∞" else "−∞"
            if (abs(v2 - v1) < 1e-4 * max(1.0, abs(v2))) return Formatter.formatExact(Num.real(v2).v(), ctx.settings)
            return Formatter.formatDouble(v2, ctx.settings)
        }
        val a = Evaluator.evaluate(targetStr, radCtx).value?.scalar()?.reBig ?: java.math.BigDecimal.ZERO
        // 1. Try direct substitution + up to 3 rounds of symbolic L'Hôpital's rule for 0/0 forms
        try {
            val s = simplifySym(parseSym(exprStr))
            var (numS, denS) = asFraction(s)
            repeat(4) {
                val nVal = evalSymBig(numS, varName, a, radCtx)
                val dVal = evalSymBig(denS, varName, a, radCtx)
                if (nVal != null && dVal != null) {
                    val eps = java.math.BigDecimal.ONE.scaleByPowerOfTen(-35)
                    if (dVal.abs() > eps) {
                        val q = nVal.divide(dVal, BigMath.MC)
                        return Formatter.formatExact(Num.ofBig(q).v(), ctx.settings)
                    } else if (nVal.abs() <= eps) {
                        // 0/0 indeterminate -> L'Hôpital's rule!
                        numS = simplifySym(diffSym(numS, varName))
                        denS = simplifySym(diffSym(denS, varName))
                    } else {
                        return "∞"
                    }
                }
            }
        } catch (_: Exception) {}

        // 2. Fallback: high-precision two-sided numerical approach at h = 1e-18
        val ast = ExprParser.parse(exprStr)
        val h = java.math.BigDecimal.ONE.scaleByPowerOfTen(-18)
        val lv = try { Evaluator.eval(ast, radCtx, mapOf(varName to Num.ofBig(a.subtract(h)).v()), 0).scalar().reBig } catch (_: Exception) { null }
        val rv = try { Evaluator.eval(ast, radCtx, mapOf(varName to Num.ofBig(a.add(h)).v()), 0).scalar().reBig } catch (_: Exception) { null }
        if (lv != null && rv != null) {
            val diff = lv.subtract(rv).abs()
            val scale = lv.abs().max(java.math.BigDecimal.ONE)
            if (diff < scale.multiply(java.math.BigDecimal.ONE.scaleByPowerOfTen(-8))) {
                val avg = lv.add(rv, BigMath.MC).multiply(BigMath.HALF, BigMath.MC)
                return Formatter.formatExact(Num.ofBig(avg).v(), ctx.settings)
            }
            return "DNE (L=${Formatter.formatBigDecimal(lv, ctx.settings)}, R=${Formatter.formatBigDecimal(rv, ctx.settings)})"
        }
        return "Undefined"
    }

    private fun evalSymBig(s: Sym, v: String, x: java.math.BigDecimal, ctx: CalcContext): java.math.BigDecimal? = try {
        val ast = ExprParser.parse(prettyForEval(s))
        val res = Evaluator.eval(ast, ctx, mapOf(v to Num.ofBig(x).v(), v.uppercase() to Num.ofBig(x).v()), 0).scalar()
        if (res.isReal) res.reBig else null
    } catch (_: Exception) { null }

    fun together(exprStr: String): String {
        val s = simplifySym(parseSym(exprStr))
        val (num, den) = asFraction(s)
        val sn = expandSym(num); val sd = expandSym(den)
        return if (sd == ONE) pretty(sn) else "(${pretty(sn)}) / (${pretty(sd)})"
    }

    private fun asFraction(s: Sym): Pair<Sym, Sym> = when (s) {
        is Sym.Pow -> if (s.exp is Sym.Const && s.exp.r.signum < 0) ONE to Sym.Pow(s.base, Sym.Const(-s.exp.r)) else s to ONE
        is Sym.Mul -> {
            val nums = mutableListOf<Sym>(); val dens = mutableListOf<Sym>()
            for (f in s.factors) {
                val (n, d) = asFraction(f)
                if (n != ONE) nums += n
                if (d != ONE) dens += d
            }
            (if (nums.isEmpty()) ONE else simplifyMul(nums)) to (if (dens.isEmpty()) ONE else simplifyMul(dens))
        }
        is Sym.Add -> {
            var accN: Sym = ZERO; var accD: Sym = ONE
            for (t in s.terms) {
                val (tn, td) = asFraction(t)
                accN = simplifyAdd(listOf(simplifyMul(listOf(accN, td)), simplifyMul(listOf(tn, accD))))
                accD = simplifyMul(listOf(accD, td))
            }
            accN to accD
        }
        else -> s to ONE
    }

    /** Partial fraction decomposition for rational functions P(x)/Q(x) with distinct linear roots in Q(x). */
    fun apart(exprStr: String, varName: String = "x"): String = apartStructured(exprStr, varName).plain

    fun apartStructured(exprStr: String, varName: String = "x"): FormattedOutput {
        val s = simplifySym(parseSym(exprStr))
        val (numS, denS) = asFraction(s)
        val p = extractPoly(numS, varName) ?: return FormattedOutput(pretty(s), toResultNode(s))
        val q = extractPoly(denS, varName) ?: return FormattedOutput(pretty(s), toResultNode(s))
        if (q.size <= 2) return evaluateSymbolic("together", listOf(exprStr), CalcContext())

        val qDesc = q.reversed().map { it.toDouble() }
        val solved = EquationEngine.solvePolynomial(qDesc)
        val realRoots = solved.roots.filter { abs(it.im) < 1e-7 }.map { it.re }
        if (realRoots.size != q.size - 1) return evaluateSymbolic("together", listOf(exprStr), CalcContext())
        for (i in realRoots.indices) for (j in i + 1 until realRoots.size) {
            if (abs(realRoots[i] - realRoots[j]) < 1e-5) return evaluateSymbolic("together", listOf(exprStr), CalcContext())
        }
        val plainTerms = mutableListOf<String>()
        val rowNodes = mutableListOf<ResultNode>()
        fun evalP(poly: List<Rational>, x: Double): Double {
            var acc = 0.0
            for (i in poly.lastIndex downTo 0) acc = acc * x + poly[i].toDouble()
            return acc
        }
        fun evalDeriv(poly: List<Rational>, x: Double): Double {
            var acc = 0.0
            for (i in poly.lastIndex downTo 1) acc = acc * x + i * poly[i].toDouble()
            return acc
        }
        for (r in realRoots) {
            val res = evalP(p, r) / evalDeriv(q, r)
            if (abs(res) < 1e-10) continue
            val neg = res < 0
            val absResFmt = Formatter.recognizeExactBig(java.math.BigDecimal.valueOf(abs(res)), null, CalcSettings())
                ?: Formatter.formatBigDecimalStructured(java.math.BigDecimal.valueOf(abs(res)), CalcSettings())
            val resPlain = (if (neg) "−" else "") + absResFmt.plain
            val rStr = Formatter.recognizeExactReal(abs(r), null, CalcSettings()) ?: Formatter.formatDouble(abs(r), CalcSettings())
            val factorPlain = when {
                abs(r) < 1e-10 -> varName
                r > 0 -> "($varName − $rStr)"
                else -> "($varName + $rStr)"
            }
            val factorDenText = when {
                abs(r) < 1e-10 -> varName
                r > 0 -> "$varName − $rStr"
                else -> "$varName + $rStr"
            }
            plainTerms += "$resPlain/$factorPlain"
            if (rowNodes.isEmpty()) {
                if (neg) rowNodes += ResultNode.Text("−")
            } else {
                rowNodes += ResultNode.Text(if (neg) " − " else " + ")
            }
            rowNodes += ResultNode.Frac(absResFmt.node, ResultNode.Text(factorDenText))
        }
        if (plainTerms.isEmpty()) return FormattedOutput("0", ResultNode.Text("0"))
        val plain = plainTerms.joinToString(" + ").replace("+ −", "− ")
        val node = if (rowNodes.size == 1) rowNodes[0] else ResultNode.Row(rowNodes)
        return FormattedOutput(plain, node)
    }

    private fun substitute(s: Sym, v: String, rep: Sym): Sym = when (s) {
        is Sym.Var -> if (s.name == v) rep else s
        is Sym.Add -> Sym.Add(s.terms.map { substitute(it, v, rep) })
        is Sym.Mul -> Sym.Mul(s.factors.map { substitute(it, v, rep) })
        is Sym.Pow -> Sym.Pow(substitute(s.base, v, rep), substitute(s.exp, v, rep))
        is Sym.Fn -> Sym.Fn(s.name, substitute(s.arg, v, rep))
        else -> s
    }

    private fun findPrimaryVar(s: Sym): String? = when (s) {
        is Sym.Var -> if (s.name !in setOf("pi", "e", "i")) s.name else null
        is Sym.Add -> s.terms.firstNotNullOfOrNull { findPrimaryVar(it) }
        is Sym.Mul -> s.factors.firstNotNullOfOrNull { findPrimaryVar(it) }
        is Sym.Pow -> findPrimaryVar(s.base) ?: findPrimaryVar(s.exp)
        is Sym.Fn -> findPrimaryVar(s.arg)
        else -> null
    }

    // ---------- 2D Mathematical ResultNode Converter (No flat x/5!) ----------

    fun toResultNode(s: Sym): ResultNode {
        return when (s) {
            is Sym.Const -> {
                if (s.r.isInteger) {
                    ResultNode.Text(s.r.num.toString().replace("-", "−"))
                } else {
                    val neg = s.r.signum < 0
                    val frac = ResultNode.Frac(ResultNode.Text(s.r.num.abs().toString()), ResultNode.Text(s.r.den.toString()))
                    if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), frac)) else frac
                }
            }
            is Sym.FloatVal -> ResultNode.Text(Formatter.formatDouble(s.v, CalcSettings()))
            is Sym.Var -> if (s.name == "pi") ResultNode.Text("π") else ResultNode.Text(s.name, italic = true)
            is Sym.Add -> {
                val out = mutableListOf<ResultNode>()
                s.terms.forEachIndexed { idx, t ->
                    val neg = isNegativeTerm(t)
                    val body = if (neg) toResultNode(negateTerm(t)) else toResultNode(t)
                    if (idx == 0) {
                        if (neg) out += ResultNode.Text("−")
                        out += body
                    } else {
                        out += ResultNode.Text(if (neg) " − " else " + ")
                        out += body
                    }
                }
                if (out.size == 1) out[0] else ResultNode.Row(out)
            }
            is Sym.Mul -> {
                val num = mutableListOf<Sym>()
                val den = mutableListOf<Sym>()
                var neg = false
                for (f in s.factors) {
                    when {
                        f is Sym.Pow && f.exp is Sym.Const && f.exp.r.signum < 0 -> {
                            den += if (f.exp.r == Rational.of(-1)) f.base else Sym.Pow(f.base, Sym.Const(-f.exp.r))
                        }
                        f is Sym.Const -> {
                            var r = f.r
                            if (r.signum < 0) { neg = !neg; r = -r }
                            if (r.num != BigInteger.ONE) num += Sym.Const(Rational.of(r.num))
                            if (!r.isInteger) den += Sym.Const(Rational.of(r.den))
                        }
                        else -> num += f
                    }
                }
                val numNode = productNode(num)
                val core: ResultNode = if (den.isEmpty()) numNode else ResultNode.Frac(numNode, productNode(den))
                if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), core)) else core
            }
            is Sym.Pow -> {
                if (s.exp == Sym.Const(Rational.of(1, 2))) return ResultNode.Sqrt(toResultNode(s.base))
                if (s.exp is Sym.Const && s.exp.r.signum < 0) {
                    val pos = if (s.exp.r == Rational.of(-1)) s.base else Sym.Pow(s.base, Sym.Const(-s.exp.r))
                    return ResultNode.Frac(ResultNode.Text("1"), toResultNode(pos))
                }
                val bNode: ResultNode = if (s.base is Sym.Add || s.base is Sym.Mul || s.base is Sym.Pow) {
                    ResultNode.Row(listOf(ResultNode.Text("("), toResultNode(s.base), ResultNode.Text(")")))
                } else toResultNode(s.base)
                ResultNode.Pow(bNode, toResultNode(s.exp))
            }
            is Sym.Fn -> ResultNode.Row(listOf(ResultNode.Text("${s.name}("), toResultNode(s.arg), ResultNode.Text(")")))
        }
    }

    private fun productNode(list: List<Sym>): ResultNode {
        if (list.isEmpty()) return ResultNode.Text("1")
        if (list.size == 1) return toResultNode(list[0])
        val items = mutableListOf<ResultNode>()
        list.forEachIndexed { idx, f ->
            if (idx > 0) {
                val prev = list[idx - 1]
                val needsDot = (prev is Sym.Const && f is Sym.Const) || (prev is Sym.Fn && f is Sym.Fn)
                if (needsDot) items += ResultNode.Text("·")
            }
            items += if (f is Sym.Add) {
                ResultNode.Row(listOf(ResultNode.Text("("), toResultNode(f), ResultNode.Text(")")))
            } else toResultNode(f)
        }
        return if (items.size == 1) items[0] else ResultNode.Row(items)
    }

    // ---------- Pretty Printer ----------

    fun pretty(s: Sym): String {
        return when (s) {
            is Sym.Const -> if (s.r.isInteger) s.r.num.toString().replace("-", "−") else "(${s.r.num}/${s.r.den})".replace("-", "−")
            is Sym.FloatVal -> Formatter.formatDouble(s.v, CalcSettings())
            is Sym.Var -> if (s.name == "pi") "π" else s.name
            is Sym.Add -> {
                val sb = StringBuilder()
                s.terms.forEachIndexed { idx, t ->
                    val neg = isNegativeTerm(t)
                    val body = if (neg) pretty(negateTerm(t)) else pretty(t)
                    if (idx == 0) {
                        if (neg) sb.append("−").append(body) else sb.append(body)
                    } else {
                        if (neg) sb.append(" − ").append(body) else sb.append(" + ").append(body)
                    }
                }
                sb.toString()
            }
            is Sym.Mul -> {
                val num = mutableListOf<Sym>(); val den = mutableListOf<Sym>()
                for (f in s.factors) {
                    if (f is Sym.Pow && f.exp is Sym.Const && f.exp.r.signum < 0) {
                        den += if (f.exp.r == Rational.of(-1)) f.base else Sym.Pow(f.base, Sym.Const(-f.exp.r))
                    } else if (f is Sym.Const && !f.r.isInteger) {
                        if (f.r.num != BigInteger.ONE) num += Sym.Const(Rational.of(f.r.num))
                        den += Sym.Const(Rational.of(f.r.den))
                    } else {
                        num += f
                    }
                }
                val nStr = formatProduct(num)
                if (den.isEmpty()) nStr
                else {
                    val dStr = formatProduct(den)
                    val dWrapped = if (den.size > 1 || den[0] is Sym.Add) "($dStr)" else dStr
                    "$nStr/$dWrapped"
                }
            }
            is Sym.Pow -> {
                if (s.exp == Sym.Const(Rational.of(1, 2))) return "√(${pretty(s.base)})"
                val bStr = if (s.base is Sym.Add || s.base is Sym.Mul || s.base is Sym.Pow) "(${pretty(s.base)})" else pretty(s.base)
                if (s.exp is Sym.Const && s.exp.r.isInteger) {
                    "$bStr${Formatter.toSuperscript(s.exp.r.num.toString())}"
                } else {
                    val eStr = if (s.exp is Sym.Add || s.exp is Sym.Mul) "(${pretty(s.exp)})" else pretty(s.exp)
                    "$bStr^$eStr"
                }
            }
            is Sym.Fn -> "${s.name}(${pretty(s.arg)})"
        }
    }

    private fun formatProduct(list: List<Sym>): String {
        if (list.isEmpty()) return "1"
        val sb = StringBuilder()
        var neg = false
        val items = list.toMutableList()
        if (items.first() is Sym.Const) {
            val c = (items.first() as Sym.Const).r
            if (c.signum < 0) {
                neg = true
                if (c == Rational.of(-1)) items.removeAt(0)
                else items[0] = Sym.Const(-c)
            }
        }
        if (items.isEmpty()) return if (neg) "−1" else "1"
        items.forEachIndexed { idx, f ->
            val piece = if (f is Sym.Add) "(${pretty(f)})" else pretty(f)
            if (idx > 0) {
                val prev = items[idx - 1]
                val needsDot = (prev is Sym.Const && f is Sym.Const) || (prev is Sym.Fn && f is Sym.Fn)
                if (needsDot) sb.append("·")
            }
            sb.append(piece)
        }
        return if (neg) "−$sb" else sb.toString()
    }

    private fun isNegativeTerm(t: Sym): Boolean = when (t) {
        is Sym.Const -> t.r.signum < 0
        is Sym.FloatVal -> t.v < 0
        is Sym.Mul -> t.factors.firstOrNull()?.let { isNegativeTerm(it) } ?: false
        else -> false
    }

    private fun negateTerm(t: Sym): Sym = when (t) {
        is Sym.Const -> Sym.Const(-t.r)
        is Sym.FloatVal -> Sym.FloatVal(-t.v)
        is Sym.Mul -> simplifyMul(listOf(NEG_ONE) + t.factors)
        else -> Sym.Mul(listOf(NEG_ONE, t))
    }

    private fun prettyForEval(s: Sym): String = when (s) {
        is Sym.Const -> "(${s.r.num}/${s.r.den})"
        is Sym.FloatVal -> s.v.toString()
        is Sym.Var -> s.name
        is Sym.Add -> s.terms.joinToString("+", "(", ")") { prettyForEval(it) }
        is Sym.Mul -> s.factors.joinToString("*", "(", ")") { prettyForEval(it) }
        is Sym.Pow -> "(${prettyForEval(s.base)})^(${prettyForEval(s.exp)})"
        is Sym.Fn -> "${s.name}(${prettyForEval(s.arg)})"
    }
}
