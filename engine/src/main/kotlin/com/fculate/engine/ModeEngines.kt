package com.fculate.engine

import java.math.BigInteger
import kotlin.math.*

// ==================== BASE-N ENGINE ====================

object BaseNEngine {

    fun mask(value: Long, bitWidth: Int, signed: Boolean): Long {
        if (bitWidth >= 64) return value
        val m = (1L shl bitWidth) - 1L
        val masked = value and m
        if (!signed) return masked
        val signBit = 1L shl (bitWidth - 1)
        return if ((masked and signBit) != 0L) masked or m.inv() else masked
    }

    fun format(value: Long, radix: BaseNRadix, bitWidth: Int, signed: Boolean): String {
        val masked = mask(value, bitWidth, signed)
        if (radix == BaseNRadix.DEC) {
            return if (signed) masked.toString() else masked.toULong().toString()
        }
        val unsigned = if (bitWidth >= 64) masked else masked and ((1L shl bitWidth) - 1L)
        val raw = unsigned.toULong().toString(radix.radix).uppercase()
        return when (radix) {
            BaseNRadix.BIN -> raw.padStart(((raw.length + 3) / 4) * 4, '0').chunked(4).joinToString(" ")
            BaseNRadix.HEX -> raw.chunked(4).joinToString(" ")
            BaseNRadix.OCT -> raw.chunked(3).joinToString(" ")
            else -> raw
        }
    }

    /** Evaluates integer Base-N expressions with +, -, *, /, AND, OR, XOR, XNOR, NOT, NEG, <<, >>. */
    fun evaluate(expr: String, defaultRadix: BaseNRadix, bitWidth: Int, signed: Boolean): Long {
        val tokens = tokenizeBaseN(expr)
        val p = BaseNParser(tokens, defaultRadix, bitWidth, signed)
        val res = p.parseOr()
        return mask(res, bitWidth, signed)
    }

    private fun tokenizeBaseN(s: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        val u = s.uppercase().replace("×", "*").replace("÷", "/").replace("−", "-")
        while (i < u.length) {
            val c = u[i]
            if (c.isWhitespace()) { i++; continue }
            val kw = listOf("XNOR", "XOR", "AND", "NOT", "NEG", "OR", "<<", ">>").firstOrNull { u.startsWith(it, i) }
            if (kw != null && (kw.first() in "<>" || i + kw.length >= u.length || !u[i + kw.length].isLetterOrDigit())) {
                out += kw; i += kw.length; continue
            }
            if (c in "+-*/()") { out += c.toString(); i++; continue }
            val start = i
            while (i < u.length && (u[i].isLetterOrDigit() || u[i] == '_')) i++
            out += u.substring(start, i)
        }
        return out
    }

    private class BaseNParser(val toks: List<String>, val radix: BaseNRadix, val bits: Int, val signed: Boolean) {
        var i = 0
        fun peek() = toks.getOrNull(i)
        fun next() = toks[i++]
        fun m(v: Long) = mask(v, bits, signed)

        fun parseOr(): Long {
            var v = parseXor()
            while (peek() == "OR") { next(); v = m(v or parseXor()) }
            return v
        }
        fun parseXor(): Long {
            var v = parseAnd()
            while (peek() in setOf("XOR", "XNOR")) {
                val op = next()
                val r = parseAnd()
                v = if (op == "XOR") m(v xor r) else m((v xor r).inv())
            }
            return v
        }
        fun parseAnd(): Long {
            var v = parseShift()
            while (peek() == "AND") { next(); v = m(v and parseShift()) }
            return v
        }
        fun parseShift(): Long {
            var v = parseAdd()
            while (peek() in setOf("<<", ">>")) {
                val op = next()
                val r = parseAdd().toInt().coerceIn(0, 63)
                v = if (op == "<<") m(v shl r) else if (signed) m(v shr r) else m(v ushr r)
            }
            return v
        }
        fun parseAdd(): Long {
            var v = parseMul()
            while (peek() in setOf("+", "-")) {
                val op = next(); val r = parseMul()
                v = if (op == "+") m(v + r) else m(v - r)
            }
            return v
        }
        fun parseMul(): Long {
            var v = parseUnary()
            while (peek() in setOf("*", "/")) {
                val op = next(); val r = parseUnary()
                v = if (op == "*") m(v * r) else {
                    if (r == 0L) throw CalcException(CalcError.MATH)
                    if (signed) m(v / r) else m((v.toULong() / r.toULong()).toLong())
                }
            }
            return v
        }
        fun parseUnary(): Long = when (peek()) {
            "-" -> { next(); m(-parseUnary()) }
            "+" -> { next(); parseUnary() }
            "NEG" -> { next(); m(-parseUnary()) }
            "NOT" -> { next(); m(parseUnary().inv()) }
            else -> parsePrimary()
        }
        fun parsePrimary(): Long {
            val t = peek() ?: throw CalcException(CalcError.SYNTAX)
            if (t == "(") {
                next()
                val v = parseOr()
                if (peek() == ")") next()
                return v
            }
            next()
            val (numStr, r) = when {
                t.startsWith("0X") -> t.drop(2) to 16
                t.startsWith("0B") -> t.drop(2) to 2
                t.startsWith("0O") -> t.drop(2) to 8
                else -> t to radix.radix
            }
            return try {
                m(numStr.replace("_", "").toULong(r).toLong())
            } catch (_: Exception) { throw CalcException(CalcError.SYNTAX) }
        }
    }
}

// ==================== EQUATION & INEQUALITY SOLVER ====================

data class PolyResult(
    val roots: List<Num>,
    val discriminant: Double? = null,
    val vertex: Pair<Double, Double>? = null,
)

enum class IneqOp(val symbol: String) {
    GT(">"), GE("≥"), LT("<"), LE("≤")
}

object EquationEngine {

    fun solveLinear(matrix: List<List<Double>>, rhs: List<Double>): List<Double> =
        LinAlg.solve(matrix, rhs)

    /** Solves a_n*x^n + ... + a_0 = 0 (descending coefficients) for degree 1..4 using exact quadratic + Aberth-Ehrlich. */
    fun solvePolynomial(descCoeffs: List<Double>): PolyResult {
        val c = descCoeffs.dropWhile { abs(it) < 1e-14 }
        val deg = c.size - 1
        if (deg <= 0) throw CalcException(if (c.isEmpty() || abs(c[0]) < 1e-14) CalcError.INFINITE else CalcError.NO_SOLUTION)
        if (deg == 1) {
            return PolyResult(listOf(Num.real(-c[1] / c[0]).cleaned()))
        }
        if (deg == 2) {
            val a = c[0]; val b = c[1]; val d0 = c[2]
            val disc = b * b - 4 * a * d0
            val vx = -b / (2 * a)
            val vy = a * vx * vx + b * vx + d0
            val roots = if (disc >= -1e-13) {
                val s = sqrt(max(0.0, disc))
                listOf(Num.real((-b + s) / (2 * a)).cleaned(), Num.real((-b - s) / (2 * a)).cleaned())
            } else {
                val s = sqrt(-disc) / (2 * a)
                val re = -b / (2 * a)
                listOf(Num(re, abs(s)).cleaned(), Num(re, -abs(s)).cleaned())
            }
            return PolyResult(roots, discriminant = disc, vertex = vx to vy)
        }
        // Normalize to monic polynomial and solve with Aberth-Ehrlich iteration
        val lead = c[0]
        val m = c.map { it / lead }
        val radius = 1.0 + m.drop(1).maxOf { abs(it) }
        val roots = Array(deg) { k ->
            val ang = 2.0 * Math.PI * k / deg + 0.12345
            Num.polar(radius * (0.5 + 0.1 * k), ang)
        }
        fun evalP(z: Num): Num {
            var acc = Num.ONE
            for (k in 1..deg) acc = acc * z + Num.real(m[k])
            return acc
        }
        fun evalDP(z: Num): Num {
            var acc = Num.real(deg.toDouble())
            for (k in 1 until deg) acc = acc * z + Num.real(m[k] * (deg - k))
            return acc
        }
        repeat(200) {
            var maxDelta = 0.0
            for (k in 0 until deg) {
                val zk = roots[k]
                val p = evalP(zk)
                if (p.abs < 1e-14) continue
                val dp = evalDP(zk)
                if (dp.abs < 1e-30) continue
                val w = p / dp
                var sum = Num.ZERO
                for (j in 0 until deg) {
                    if (j != k) {
                        val diff = zk - roots[j]
                        if (diff.abs > 1e-30) sum += Num.ONE / diff
                    }
                }
                val denom = Num.ONE - w * sum
                val delta = if (denom.abs > 1e-30) w / denom else w
                roots[k] = zk - delta
                maxDelta = max(maxDelta, delta.abs)
            }
            if (maxDelta < 1e-13) return@repeat
        }
        val cleaned = roots.map { r ->
            val cr = if (abs(r.im) < 1e-7) Num.real(r.re).cleaned() else r.cleaned()
            cr
        }.sortedWith(compareBy({ abs(it.im) > 1e-7 }, { -it.re }, { -it.im }))
        return PolyResult(cleaned)
    }

    /** Solves polynomial inequality P(x) op 0 and returns interval notation (e.g. (-∞, 1) ∪ (3, ∞)). */
    fun solveInequality(descCoeffs: List<Double>, op: IneqOp, settings: CalcSettings = CalcSettings()): String {
        val c = descCoeffs.dropWhile { abs(it) < 1e-14 }
        if (c.size <= 1) {
            val v = c.firstOrNull() ?: 0.0
            return if (holds(v, op)) "All Real Numbers (−∞, ∞)" else "No Solution (∅)"
        }
        fun evalP(x: Double): Double {
            var acc = 0.0
            for (k in c) acc = acc * x + k
            return acc
        }
        val solved = solvePolynomial(c)
        val realRoots = solved.roots.filter { abs(it.im) < 1e-6 }.map { it.re }.sorted()
            .fold(mutableListOf<Double>()) { acc, x ->
                if (acc.isEmpty() || abs(acc.last() - x) > 1e-6) acc += x
                acc
            }
        val inclusive = op == IneqOp.GE || op == IneqOp.LE
        val points = listOf(Double.NEGATIVE_INFINITY) + realRoots + listOf(Double.POSITIVE_INFINITY)
        val intervals = mutableListOf<Pair<Double, Double>>()
        for (i in 0 until points.lastIndex) {
            val lo = points[i]; val hi = points[i + 1]
            val testX = when {
                lo.isInfinite() && hi.isInfinite() -> 0.0
                lo.isInfinite() -> hi - 1.0
                hi.isInfinite() -> lo + 1.0
                else -> 0.5 * (lo + hi)
            }
            if (holds(evalP(testX), op)) intervals += lo to hi
        }
        // Merge adjacent intervals if inclusive and root holds
        val merged = mutableListOf<Pair<Double, Double>>()
        for (iv in intervals) {
            if (inclusive && merged.isNotEmpty() && abs(merged.last().second - iv.first) < 1e-6) {
                merged[merged.lastIndex] = merged.last().first to iv.second
            } else {
                merged += iv
            }
        }
        val isolated = if (inclusive) realRoots.filter { r ->
            merged.none { r >= it.first - 1e-6 && r <= it.second + 1e-6 }
        } else emptyList()

        if (merged.isEmpty() && isolated.isEmpty()) return "No Solution (∅)"
        if (merged.size == 1 && merged[0].first.isInfinite() && merged[0].second.isInfinite()) {
            return "All Real Numbers (−∞, ∞)"
        }
        fun fmt(x: Double) = Formatter.recognizeExactReal(x, null, settings) ?: Formatter.formatDouble(x, settings)
        val parts = merged.map { (lo, hi) ->
            val lb = if (lo.isInfinite()) "(−∞" else "${if (inclusive) "[" else "("}${fmt(lo)}"
            val rb = if (hi.isInfinite()) "∞)" else "${fmt(hi)}${if (inclusive) "]" else ")"}"
            "$lb, $rb"
        } + isolated.map { "{${fmt(it)}}" }
        return parts.joinToString(" ∪ ")
    }

    private fun holds(v: Double, op: IneqOp): Boolean = when (op) {
        IneqOp.GT -> v > 1e-12
        IneqOp.GE -> v >= -1e-12
        IneqOp.LT -> v < -1e-12
        IneqOp.LE -> v <= 1e-12
    }
}

// ==================== STATISTICS & DISTRIBUTIONS ENGINE ====================

enum class RegressionModel(val label: String, val formula: String) {
    LINEAR("Linear", "y = a + bx"),
    QUADRATIC("Quadratic", "y = a + bx + cx²"),
    LOG("Logarithmic", "y = a + b·ln(x)"),
    EXP_E("Exponential (e)", "y = a·e^(bx)"),
    EXP_AB("Exponential (ab)", "y = a·bˣ"),
    POWER("Power", "y = a·xᵇ"),
    INVERSE("Inverse", "y = a + b/x"),
}

data class Stat1VarResult(
    val n: Double,
    val sumX: Double,
    val sumX2: Double,
    val mean: Double,
    val popStd: Double,
    val sampleStd: Double,
    val minX: Double,
    val q1: Double,
    val median: Double,
    val q3: Double,
    val maxX: Double,
    val iqr: Double,
)

data class RegressionResult(
    val model: RegressionModel,
    val a: Double,
    val b: Double,
    val c: Double? = null,
    val r: Double,
    val r2: Double,
) {
    fun predictY(x: Double): Double = when (model) {
        RegressionModel.LINEAR -> a + b * x
        RegressionModel.QUADRATIC -> a + b * x + (c ?: 0.0) * x * x
        RegressionModel.LOG -> a + b * ln(x)
        RegressionModel.EXP_E -> a * exp(b * x)
        RegressionModel.EXP_AB -> a * b.pow(x)
        RegressionModel.POWER -> a * x.pow(b)
        RegressionModel.INVERSE -> a + b / x
    }
}

object StatEngine {

    fun compute1Var(values: List<Pair<Double, Double>>): Stat1VarResult {
        val valid = values.filter { it.first.isFinite() && it.second > 0 }
        if (valid.isEmpty()) throw CalcException(CalcError.DATA)
        val n = valid.sumOf { it.second }
        if (n <= 0) throw CalcException(CalcError.DATA)
        val sumX = valid.sumOf { it.first * it.second }
        val sumX2 = valid.sumOf { it.first * it.first * it.second }
        val mean = sumX / n
        val popVar = max(0.0, sumX2 / n - mean * mean)
        val popStd = sqrt(popVar)
        val sampleStd = if (n > 1.0) sqrt(max(0.0, (sumX2 - n * mean * mean) / (n - 1.0))) else Double.NaN

        // Expand if integer frequencies are reasonable for exact quartiles
        val expanded = mutableListOf<Double>()
        val totalInt = valid.sumOf { it.second.roundToInt().coerceAtLeast(1) }
        if (totalInt <= 50_000) {
            for ((x, f) in valid) repeat(f.roundToInt().coerceAtLeast(1)) { expanded += x }
        } else {
            expanded += valid.map { it.first }
        }
        expanded.sort()
        fun medianOf(list: List<Double>): Double {
            val m = list.size
            return if (m % 2 == 1) list[m / 2] else 0.5 * (list[m / 2 - 1] + list[m / 2])
        }
        val med = medianOf(expanded)
        val half = expanded.size / 2
        val q1 = if (expanded.size >= 2) medianOf(expanded.subList(0, half)) else expanded[0]
        val q3 = if (expanded.size >= 2) medianOf(expanded.subList(if (expanded.size % 2 == 0) half else half + 1, expanded.size)) else expanded[0]
        return Stat1VarResult(n, sumX, sumX2, mean, popStd, sampleStd, expanded.first(), q1, med, q3, expanded.last(), q3 - q1)
    }

    fun computeRegression(points: List<Pair<Double, Double>>, model: RegressionModel): RegressionResult {
        if (points.size < if (model == RegressionModel.QUADRATIC) 3 else 2) throw CalcException(CalcError.DATA)
        if (model == RegressionModel.QUADRATIC) {
            var s0 = 0.0; var s1 = 0.0; var s2 = 0.0; var s3 = 0.0; var s4 = 0.0
            var sy = 0.0; var sxy = 0.0; var sx2y = 0.0
            for ((x, y) in points) {
                val x2 = x * x
                s0 += 1; s1 += x; s2 += x2; s3 += x2 * x; s4 += x2 * x2
                sy += y; sxy += x * y; sx2y += x2 * y
            }
            val sol = LinAlg.solve(
                listOf(listOf(s0, s1, s2), listOf(s1, s2, s3), listOf(s2, s3, s4)),
                listOf(sy, sxy, sx2y)
            )
            val meanY = sy / s0
            var ssTot = 0.0; var ssRes = 0.0
            for ((x, y) in points) {
                val yhat = sol[0] + sol[1] * x + sol[2] * x * x
                ssTot += (y - meanY).pow(2)
                ssRes += (y - yhat).pow(2)
            }
            val r2 = if (ssTot == 0.0) 1.0 else (1.0 - ssRes / ssTot).coerceIn(0.0, 1.0)
            return RegressionResult(model, sol[0], sol[1], sol[2], sqrt(r2), r2)
        }
        val transformed = points.map { (x, y) ->
            when (model) {
                RegressionModel.LINEAR -> x to y
                RegressionModel.LOG -> { if (x <= 0) throw CalcException(CalcError.MATH); ln(x) to y }
                RegressionModel.EXP_E -> { if (y <= 0) throw CalcException(CalcError.MATH); x to ln(y) }
                RegressionModel.EXP_AB -> { if (y <= 0) throw CalcException(CalcError.MATH); x to ln(y) }
                RegressionModel.POWER -> { if (x <= 0 || y <= 0) throw CalcException(CalcError.MATH); ln(x) to ln(y) }
                RegressionModel.INVERSE -> { if (x == 0.0) throw CalcException(CalcError.MATH); (1.0 / x) to y }
                RegressionModel.QUADRATIC -> x to y
            }
        }
        val n = transformed.size.toDouble()
        val sx = transformed.sumOf { it.first }
        val sy = transformed.sumOf { it.second }
        val sxx = transformed.sumOf { it.first * it.first }
        val syy = transformed.sumOf { it.second * it.second }
        val sxy = transformed.sumOf { it.first * it.second }
        val denom = n * sxx - sx * sx
        if (abs(denom) < 1e-14) throw CalcException(CalcError.MATH)
        val bLin = (n * sxy - sx * sy) / denom
        val aLin = (sy - bLin * sx) / n
        val rDen = sqrt(max(0.0, (n * sxx - sx * sx) * (n * syy - sy * sy)))
        val r = if (rDen < 1e-14) 0.0 else ((n * sxy - sx * sy) / rDen).coerceIn(-1.0, 1.0)
        val (aOut, bOut) = when (model) {
            RegressionModel.EXP_E, RegressionModel.POWER -> exp(aLin) to bLin
            RegressionModel.EXP_AB -> exp(aLin) to exp(bLin)
            else -> aLin to bLin
        }
        return RegressionResult(model, aOut, bOut, null, r, r * r)
    }

    // ---- Probability Distributions ----

    fun normalPdf(x: Double, mu: Double, sigma: Double): Double {
        if (sigma <= 0) throw CalcException(CalcError.ARGUMENT)
        val z = (x - mu) / sigma
        return exp(-0.5 * z * z) / (sigma * sqrt(2.0 * Math.PI))
    }

    fun normalCdf(x: Double, mu: Double, sigma: Double): Double {
        if (sigma <= 0) throw CalcException(CalcError.ARGUMENT)
        return 0.5 * (1.0 + erf((x - mu) / (sigma * sqrt(2.0))))
    }

    fun normalCd(lower: Double, upper: Double, mu: Double, sigma: Double): Double =
        normalCdf(upper, mu, sigma) - normalCdf(lower, mu, sigma)

    /** Rational approximation (Acklam) for Inverse Normal CDF. */
    fun invNormal(p: Double, mu: Double, sigma: Double): Double {
        if (p <= 0.0 || p >= 1.0 || sigma <= 0) throw CalcException(CalcError.ARGUMENT)
        val a = doubleArrayOf(-3.969683028665376e1, 2.209460984245205e2, -2.759285104469687e2, 1.383577518672690e2, -3.066479806614716e1, 2.506628277459239)
        val b = doubleArrayOf(-5.447609879822406e1, 1.615858368580409e2, -1.556989798598866e2, 6.680131188771972e1, -1.328068155288572e1)
        val c = doubleArrayOf(-7.784894002430293e-3, -3.223964580411365e-1, -2.400758277161838, -2.549732539343734, 4.374664141464968, 2.938163982698783)
        val d = doubleArrayOf(7.784695709041462e-3, 3.224671290700398e-1, 2.445134137142996, 3.754408661907416)
        val pLow = 0.02425; val pHigh = 1.0 - pLow
        val z = when {
            p < pLow -> {
                val q = sqrt(-2.0 * ln(p))
                (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                    ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0)
            }
            p <= pHigh -> {
                val q = p - 0.5; val r = q * q
                (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q /
                    (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1.0)
            }
            else -> {
                val q = sqrt(-2.0 * ln(1.0 - p))
                -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5]) /
                    ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0)
            }
        }
        return mu + z * sigma
    }

    fun binomialPd(k: Int, n: Int, p: Double): Double {
        if (n < 0 || k < 0 || k > n || p < 0 || p > 1) throw CalcException(CalcError.ARGUMENT)
        val logC = lgamma(n + 1.0) - lgamma(k + 1.0) - lgamma(n - k + 1.0)
        return exp(logC + k * ln(max(p, 1e-300)) + (n - k) * ln(max(1.0 - p, 1e-300)))
    }

    fun binomialCd(k: Int, n: Int, p: Double): Double = (0..k.coerceAtMost(n)).sumOf { binomialPd(it, n, p) }

    fun poissonPd(k: Int, lambda: Double): Double {
        if (k < 0 || lambda <= 0) throw CalcException(CalcError.ARGUMENT)
        return exp(k * ln(lambda) - lambda - lgamma(k + 1.0))
    }

    fun poissonCd(k: Int, lambda: Double): Double = (0..k).sumOf { poissonPd(it, lambda) }

    /** Abramowitz-Stegun 7.1.26 erf approximation (max error 1.5e-7). */
    private fun erf(x: Double): Double {
        val sign = if (x < 0) -1.0 else 1.0
        val ax = abs(x)
        val t = 1.0 / (1.0 + 0.3275911 * ax)
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-ax * ax)
        return sign * y
    }

    private fun lgamma(x: Double): Double {
        val c = doubleArrayOf(76.18009172947146, -86.50532032941677, 24.01409824083091, -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5)
        var y = x; var tmp = x + 5.5
        tmp -= (x + 0.5) * ln(tmp)
        var ser = 1.000000000190015
        for (v in c) { y += 1.0; ser += v / y }
        return -tmp + ln(2.5066282746310005 * ser / x)
    }
}

// ==================== TABLE ENGINE ====================

data class TableRow(val x: Double, val fx: Double?, val gx: Double?)

object TableEngine {
    fun generate(fExpr: String, gExpr: String?, start: Double, end: Double, step: Double, ctx: CalcContext): List<TableRow> {
        if (step <= 0 || end < start) throw CalcException(CalcError.RANGE)
        val count = floor((end - start) / step + 1e-9).toInt() + 1
        if (count > 200) throw CalcException(CalcError.RANGE)
        val fAst = Evaluator.compile(fExpr, ctx.settings.impliedMul == ImpliedMulMode.HIGH)
        val gAst = gExpr?.takeIf { it.isNotBlank() }?.let { Evaluator.compile(it, ctx.settings.impliedMul == ImpliedMulMode.HIGH) }
        return (0 until count).map { i ->
            val x = start + i * step
            val fx = try { Evaluator.evalCompiled(fAst, mapOf("x" to x), ctx).takeIf { it.isFinite() } } catch (_: Exception) { null }
            val gx = gAst?.let { try { Evaluator.evalCompiled(it, mapOf("x" to x), ctx).takeIf { v -> v.isFinite() } } catch (_: Exception) { null } }
            TableRow(x, fx, gx)
        }
    }
}

// ==================== CHEMISTRY ENGINE ====================

data class MolarMassResult(
    val formula: String,
    val totalMass: Double,
    val composition: List<Triple<String, Int, Double>>, // (symbol, count, massPercent)
)

object ChemistryEngine {
    /** Parses formulas like H2O, Ca(OH)2, Fe2(SO4)3, CuSO4·5H2O into element counts. */
    fun parseFormula(formula: String): Map<String, Int> {
        val parts = formula.trim().split('·', '•', '*')
        val total = LinkedHashMap<String, Int>()
        for (rawPart in parts) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            var i = 0
            while (i < part.length && part[i].isDigit()) i++
            val mult = if (i > 0) part.substring(0, i).toInt() else 1
            val sub = parseGroup(part.substring(i))
            for ((el, cnt) in sub) total[el] = (total[el] ?: 0) + cnt * mult
        }
        if (total.isEmpty()) throw CalcException(CalcError.SYNTAX)
        return total
    }

    private fun parseGroup(s: String): Map<String, Int> {
        val stack = ArrayDeque<MutableMap<String, Int>>()
        stack.addLast(LinkedHashMap())
        var i = 0
        while (i < s.length) {
            when (val c = s[i]) {
                '(', '[' -> { stack.addLast(LinkedHashMap()); i++ }
                ')', ']' -> {
                    if (stack.size <= 1) throw CalcException(CalcError.SYNTAX)
                    val top = stack.removeLast()
                    i++
                    val start = i
                    while (i < s.length && s[i].isDigit()) i++
                    val mult = if (i > start) s.substring(start, i).toInt() else 1
                    val parent = stack.last()
                    for ((k, v) in top) parent[k] = (parent[k] ?: 0) + v * mult
                }
                in 'A'..'Z' -> {
                    val start = i++
                    while (i < s.length && s[i] in 'a'..'z') i++
                    val sym = s.substring(start, i)
                    val nStart = i
                    while (i < s.length && s[i].isDigit()) i++
                    val cnt = if (i > nStart) s.substring(nStart, i).toInt() else 1
                    val cur = stack.last()
                    cur[sym] = (cur[sym] ?: 0) + cnt
                }
                else -> i++
            }
        }
        return stack.first()
    }

    fun molarMass(formula: String, atomicMasses: Map<String, Double>): MolarMassResult {
        val counts = parseFormula(formula)
        var total = 0.0
        val parts = mutableListOf<Triple<String, Int, Double>>()
        for ((sym, cnt) in counts) {
            val m = atomicMasses[sym] ?: throw CalcException(CalcError.ARGUMENT, message = "Unknown element: $sym")
            val contrib = m * cnt
            total += contrib
            parts += Triple(sym, cnt, contrib)
        }
        val withPct = parts.map { Triple(it.first, it.second, if (total > 0) 100.0 * it.third / total else 0.0) }
        return MolarMassResult(formula.trim(), total, withPct)
    }

    /** Balances a chemical equation such as "Fe + O2 -> Fe2O3" via exact rational null-space RREF. */
    fun balanceEquation(equation: String): String {
        val norm = equation.replace("→", "->").replace("=", "->").replace("-->", "->")
        val sides = norm.split("->")
        if (sides.size != 2) throw CalcException(CalcError.SYNTAX, message = "Use '->' or '=' between reactants and products")
        val lhs = sides[0].split("+").map { it.trim() }.filter { it.isNotEmpty() }
        val rhs = sides[1].split("+").map { it.trim() }.filter { it.isNotEmpty() }
        if (lhs.isEmpty() || rhs.isEmpty()) throw CalcException(CalcError.SYNTAX)

        val species = lhs + rhs
        val parsed = species.map { parseFormula(it) }
        val elements = parsed.flatMap { it.keys }.distinct()
        val rows = elements.size
        val cols = species.size

        // Build exact Rational matrix A (rows x cols): reactants positive, products negative
        val m = Array(rows) { r ->
            Array(cols) { c ->
                val cnt = parsed[c][elements[r]] ?: 0
                Rational.of(if (c < lhs.size) cnt.toLong() else -cnt.toLong())
            }
        }
        // RREF over Rational
        var lead = 0
        val pivotCols = mutableListOf<Int>()
        for (r in 0 until rows) {
            if (lead >= cols) break
            var i = r
            while (m[i][lead].signum == 0) {
                i++
                if (i == rows) {
                    i = r; lead++
                    if (lead == cols) break
                }
            }
            if (lead >= cols) break
            val tmp = m[i]; m[i] = m[r]; m[r] = tmp
            val lv = m[r][lead]
            for (c in 0 until cols) m[r][c] = m[r][c] / lv
            for (k in 0 until rows) {
                if (k == r || m[k][lead].signum == 0) continue
                val f = m[k][lead]
                for (c in 0 until cols) m[k][c] = m[k][c] - f * m[r][c]
            }
            pivotCols += lead
            lead++
        }
        val freeCols = (0 until cols).filter { it !in pivotCols }
        if (freeCols.size != 1) throw CalcException(CalcError.CANT_SOLVE, message = "Cannot uniquely balance equation")
        val freeCol = freeCols[0]
        val sol = Array(cols) { Rational.ZERO }
        sol[freeCol] = Rational.ONE
        for (r in pivotCols.indices) {
            sol[pivotCols[r]] = -m[r][freeCol]
        }
        // Clear denominators to smallest positive integers
        var lcm = BigInteger.ONE
        for (x in sol) lcm = (lcm * x.den) / lcm.gcd(x.den)
        var ints = sol.map { (it * Rational.of(lcm)).num }
        if (ints.any { it.signum() <= 0 }) throw CalcException(CalcError.CANT_SOLVE, message = "No positive stoichiometric balance")
        val g = ints.fold(BigInteger.ZERO) { acc, x -> acc.gcd(x) }
        if (g > BigInteger.ONE) ints = ints.map { it / g }

        fun fmtSide(list: List<String>, offset: Int) = list.mapIndexed { idx, sp ->
            val k = ints[offset + idx]
            if (k == BigInteger.ONE) sp else "$k$sp"
        }.joinToString(" + ")

        return "${fmtSide(lhs, 0)} → ${fmtSide(rhs, lhs.size)}"
    }
}
