package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.*

/** Structured 2D mathematical output tree so rational, mixed, surd, π, and scientific results render in true math form. */
sealed class ResultNode {
    data class Text(val text: String, val italic: Boolean = false) : ResultNode()
    data class Row(val items: List<ResultNode>) : ResultNode()
    data class Frac(val num: ResultNode, val den: ResultNode) : ResultNode()
    data class MixedFrac(val whole: ResultNode, val num: ResultNode, val den: ResultNode) : ResultNode()
    data class Sqrt(val body: ResultNode) : ResultNode()
    data class Pow(val base: ResultNode, val exp: ResultNode) : ResultNode()
    data class SciTen(val mantissa: String, val exponent: String) : ResultNode()
    data class MatrixGrid(val rows: List<List<ResultNode>>) : ResultNode()

    /** Exports any 2D result node to clean LaTeX markup. */
    fun toLatex(): String = when (this) {
        is Text -> text.replace("−", "-").replace("π", "\\pi").replace("×", "\\times ").replace("∠", "\\angle ").replace("∞", "\\infty")
        is Row -> items.joinToString("") { it.toLatex() }
        is Frac -> "\\frac{${num.toLatex()}}{${den.toLatex()}}"
        is MixedFrac -> "${whole.toLatex()}\\frac{${num.toLatex()}}{${den.toLatex()}}"
        is Sqrt -> "\\sqrt{${body.toLatex()}}"
        is Pow -> "${base.toLatex()}^{${exp.toLatex()}}"
        is SciTen -> "${mantissa.replace("−", "-")}\\times 10^{${exponent.replace("−", "-")}}"
        is MatrixGrid -> "\\begin{bmatrix}" + rows.joinToString(" \\\\ ") { r -> r.joinToString(" & ") { it.toLatex() } } + "\\end{bmatrix}"
    }
}

data class FormattedOutput(val plain: String, val node: ResultNode)

/**
 * High-precision exact & decimal formatter:
 * - Formats directly from BigInteger / BigDecimal (NEVER truncates big numbers through Double!)
 * - Outputs BOTH plain text (for copy/history/tests) AND structured [ResultNode] for 2D math fraction rendering.
 */
object Formatter {

    fun formatExact(v: Value, settings: CalcSettings): String = formatExactStructured(v, settings).plain

    fun formatDecimal(v: Value, settings: CalcSettings, engShift: Int = 0): String =
        formatDecimalStructured(v, settings, engShift).plain

    fun formatExactStructured(v: Value, settings: CalcSettings): FormattedOutput = when (v) {
        is Value.Scalar -> formatScalarExact(v.n, settings)
        is Value.Matrix -> formatMatrix(v, settings, exact = true)
        is Value.Vector -> formatVector(v, settings, exact = true)
        is Value.Tuple -> formatTuple(v, settings, exact = true)
    }

    fun formatDecimalStructured(v: Value, settings: CalcSettings, engShift: Int = 0): FormattedOutput = when (v) {
        is Value.Scalar -> formatScalarDecimal(v.n, settings, engShift)
        is Value.Matrix -> formatMatrix(v, settings, exact = false)
        is Value.Vector -> formatVector(v, settings, exact = false)
        is Value.Tuple -> formatTuple(v, settings, exact = false)
    }

    private fun formatMatrix(m: Value.Matrix, settings: CalcSettings, exact: Boolean): FormattedOutput {
        val grid = (0 until m.rows).map { r ->
            (0 until m.cols).map { c ->
                if (exact) formatScalarExact(m[r, c], settings) else formatScalarDecimal(m[r, c], settings, 0)
            }
        }
        val plain = grid.joinToString("\n") { row -> "[" + row.joinToString(", ") { it.plain } + "]" }
        return FormattedOutput(plain, ResultNode.MatrixGrid(grid.map { row -> row.map { it.node } }))
    }

    private fun formatVector(v: Value.Vector, settings: CalcSettings, exact: Boolean): FormattedOutput {
        val items = v.data.map { if (exact) formatScalarExact(it, settings) else formatScalarDecimal(it, settings, 0) }
        val plain = "[" + items.joinToString(", ") { it.plain } + "]"
        val nodes = mutableListOf<ResultNode>(ResultNode.Text("["))
        items.forEachIndexed { idx, it ->
            if (idx > 0) nodes += ResultNode.Text(", ")
            nodes += it.node
        }
        nodes += ResultNode.Text("]")
        return FormattedOutput(plain, ResultNode.Row(nodes))
    }

    private fun formatTuple(t: Value.Tuple, settings: CalcSettings, exact: Boolean): FormattedOutput {
        val parts = t.labels.zip(t.values).map { (lbl, n) ->
            val f = if (exact) formatScalarExact(n, settings) else formatScalarDecimal(n, settings, 0)
            lbl to f
        }
        val plain = parts.joinToString(", ") { (lbl, f) -> "$lbl = ${f.plain}" }
        val nodes = mutableListOf<ResultNode>()
        parts.forEachIndexed { idx, (lbl, f) ->
            if (idx > 0) nodes += ResultNode.Text(",  ")
            nodes += ResultNode.Text("$lbl = ")
            nodes += f.node
        }
        return FormattedOutput(plain, ResultNode.Row(nodes))
    }

    private fun formatScalarExact(n: Num, settings: CalcSettings): FormattedOutput {
        val c = n.cleaned()
        if (!c.isReal) {
            if (settings.complexFormat == ComplexFormat.POLAR) {
                val rFmt = recognizeExactBig(c.absBig, null, settings) ?: formatBigDecimalStructured(c.absBig, settings)
                val angBig = BigMath.fromRadians(c.argBig, settings.angleUnit)
                val angFmt = recognizeExactBig(angBig, null, settings) ?: formatBigDecimalStructured(angBig, settings)
                val unitSym = when (settings.angleUnit) { AngleUnit.DEG -> "°"; AngleUnit.RAD -> ""; AngleUnit.GRAD -> "ᵍ" }
                val plain = "${rFmt.plain}∠${angFmt.plain}$unitSym"
                val node = ResultNode.Row(listOf(rFmt.node, ResultNode.Text("∠"), angFmt.node) + if (unitSym.isNotEmpty()) listOf(ResultNode.Text(unitSym)) else emptyList())
                return FormattedOutput(plain, node)
            }
            val zeroRe = c.reBig.abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)
            val reFmt = if (zeroRe) null else formatRealExact(c.reBig, null, settings)
            val imAbs = c.imBig.abs()
            val imIsOne = imAbs.subtract(BigDecimal.ONE).abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)
            val imFmt = if (imIsOne) FormattedOutput("i", ResultNode.Text("i", italic = true))
            else {
                val mag = formatRealExact(imAbs, null, settings)
                FormattedOutput("${mag.plain}i", ResultNode.Row(listOf(mag.node, ResultNode.Text("i", italic = true))))
            }
            return when {
                reFmt == null -> if (c.imBig.signum() < 0) FormattedOutput("−${imFmt.plain}", ResultNode.Row(listOf(ResultNode.Text("−"), imFmt.node))) else imFmt
                c.imBig.signum() < 0 -> FormattedOutput("${reFmt.plain} − ${imFmt.plain}", ResultNode.Row(listOf(reFmt.node, ResultNode.Text(" − "), imFmt.node)))
                else -> FormattedOutput("${reFmt.plain} + ${imFmt.plain}", ResultNode.Row(listOf(reFmt.node, ResultNode.Text(" + "), imFmt.node)))
            }
        }
        return formatRealExact(c.reBig, c.exact, settings)
    }

    private fun formatRealExact(x: BigDecimal, exact: Rational?, settings: CalcSettings): FormattedOutput {
        if (!settings.defaultExact) return formatBigDecimalStructured(x, settings)
        recognizeExactBig(x, exact, settings)?.let { return it }
        return formatBigDecimalStructured(x, settings)
    }

    /** Exact recognition directly in BigDecimal/Rational (NO Double precision loss!). */
    fun recognizeExactBig(x: BigDecimal, exact: Rational?, settings: CalcSettings): FormattedOutput? {
        if (x.signum() == 0) return FormattedOutput("0", ResultNode.Text("0"))
        if (exact != null) {
            return formatRationalStructured(exact, settings)
        }
        // Check exact integer in BigDecimal (within 1e-80 of an integer, up to 200 digits)
        val rounded = x.setScale(0, RoundingMode.HALF_EVEN)
        val intDiff = x.subtract(rounded).abs()
        val scaleTol = x.abs().max(BigDecimal.ONE).multiply(BigDecimal.ONE.scaleByPowerOfTen(-80), BigMath.MC)
        if (intDiff <= scaleTol) {
            val bi = rounded.toBigIntegerExact()
            if (bi.abs().toString().length <= 200) {
                return formatBigIntegerStructured(bi, settings)
            }
            return formatBigDecimalStructured(x, settings)
        }

        // Only attempt transcendental symbolic recognition (π, √k, simple fractions) for moderate magnitudes |x| < 10^6
        if (x.abs() >= BigDecimal("1000000")) return null

        // 1. Exact rational multiple of π: (p/q)π verified to 1e-24!
        val xOverPi = x.divide(BigMath.PI, BigMath.MC)
        bestRationalBig(xOverPi, maxDen = 180, tol = BigDecimal.ONE.scaleByPowerOfTen(-24))?.let { (p, q) ->
            if (p != 0L) {
                val neg = p < 0
                val ap = abs(p)
                val numPlain = if (ap == 1L) "π" else "${ap}π"
                val numNode: ResultNode = if (ap == 1L) ResultNode.Text("π") else ResultNode.Text("${ap}π")
                val plain = (if (neg) "−" else "") + (if (q == 1L) numPlain else "$numPlain/$q")
                val core: ResultNode = if (q == 1L) numNode else ResultNode.Frac(numNode, ResultNode.Text(q.toString()))
                val node: ResultNode = if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), core)) else core
                return FormattedOutput(plain, node)
            }
        }

        // 2. Exact simple rational p/q (for numerical quadrature / transcendentals) — ultra-strict for large x, 1e-11 for |x| < 1e4 & q <= 120
        bestRationalBig(x, maxDen = 120, tol = BigDecimal.ONE.scaleByPowerOfTen(-11))?.let { (p, q) ->
            if (q > 1L && x.abs() < BigDecimal("10000")) {
                return formatRationalStructured(Rational.of(p, q), settings)
            }
        }

        // 3. Exact quadratic surd (a√k)/d verified to 1e-24!
        val sq = x.multiply(x, BigMath.MC)
        bestRationalBig(sq, maxDen = 576, tol = BigDecimal.ONE.scaleByPowerOfTen(-24))?.let { (num, den) ->
            if (num > 0 && den > 0 && num <= 10_000) {
                val prod = num * den
                val (outSq, rad) = extractSquareFactor(prod)
                if (rad > 1L && rad <= 200L) {
                    val g = gcdLong(outSq, den)
                    val a = outSq / g
                    val d = den / g
                    val neg = x.signum() < 0
                    val topPlain = if (a == 1L) "√$rad" else "${a}√$rad"
                    val topNode: ResultNode = if (a == 1L) ResultNode.Sqrt(ResultNode.Text(rad.toString()))
                    else ResultNode.Row(listOf(ResultNode.Text(a.toString()), ResultNode.Sqrt(ResultNode.Text(rad.toString()))))
                    val plain = (if (neg) "−" else "") + (if (d == 1L) topPlain else "$topPlain/$d")
                    val core: ResultNode = if (d == 1L) topNode else ResultNode.Frac(topNode, ResultNode.Text(d.toString()))
                    val node: ResultNode = if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), core)) else core
                    return FormattedOutput(plain, node)
                }
            }
        }
        return null
    }

    /** Convenience Double overload kept for EquationEngine/CasEngine callers. */
    fun recognizeExactReal(x: Double, exact: Rational?, settings: CalcSettings): String? {
        if (!x.isFinite()) return if (x.isNaN()) "NaN" else if (x > 0) "∞" else "−∞"
        return recognizeExactBig(BigDecimal.valueOf(x), exact, settings)?.plain
    }

    private fun extractSquareFactor(n: Long): Pair<Long, Long> {
        var out = 1L
        var rem = n
        var d = 2L
        while (d * d <= rem) {
            while (rem % (d * d) == 0L) {
                out *= d; rem /= (d * d)
            }
            d++
        }
        return out to rem
    }

    private fun gcdLong(a: Long, b: Long): Long {
        var x = abs(a); var y = abs(b)
        while (y != 0L) { val t = x % y; x = y; y = t }
        return if (x == 0L) 1L else x
    }

    /** Continued-fraction rational approximant in 110-digit BigDecimal. */
    fun bestRationalBig(value: BigDecimal, maxDen: Int = 1000, tol: BigDecimal = BigDecimal.ONE.scaleByPowerOfTen(-24)): Pair<Long, Long>? {
        if (value.abs() > BigDecimal("100000000")) return null
        val sign = if (value.signum() < 0) -1L else 1L
        val absVal = value.abs()
        var x = absVal
        var h1 = 1L; var h2 = 0L
        var k1 = 0L; var k2 = 1L
        val thresh = tol.multiply(absVal.max(BigDecimal.ONE), BigMath.MC)
        repeat(36) {
            val a = x.setScale(0, RoundingMode.FLOOR).toLong()
            val h = a * h1 + h2
            val k = a * k1 + k2
            if (k > maxDen || k <= 0) return null
            val approx = BigDecimal.valueOf(h).divide(BigDecimal.valueOf(k), BigMath.MC)
            if (approx.subtract(absVal, BigMath.MC).abs() <= thresh) {
                return (sign * h) to k
            }
            h2 = h1; h1 = h
            k2 = k1; k1 = k
            val frac = x.subtract(BigDecimal.valueOf(a), BigMath.MC)
            if (frac.abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)) return null
            x = BigDecimal.ONE.divide(frac, BigMath.MC)
        }
        return null
    }

    fun bestRational(value: Double, maxDen: Int = 1000, tol: Double = 1e-11): Pair<Long, Long>? {
        if (!value.isFinite() || abs(value) > 1e9) return null
        return bestRationalBig(BigDecimal.valueOf(value), maxDen, BigDecimal.valueOf(tol))
    }

    fun formatRational(r: Rational, settings: CalcSettings): String = formatRationalStructured(r, settings).plain

    fun formatRationalStructured(r: Rational, settings: CalcSettings): FormattedOutput {
        if (r.isInteger) {
            return formatBigIntegerStructured(r.num, settings)
        }
        // Display stacked fraction for compact rationals (like physical 991); keep exact BigDecimal for huge fractions
        val numDigits = r.num.abs().toString().length
        val denDigits = r.den.toString().length
        if (numDigits > 9 || denDigits > 5) {
            if (denDigits <= 5) {
                val qr = r.num.divideAndRemainder(r.den)
                val whole = qr[0]
                val rem = qr[1]
                val compactWhole = compactPowerOfTen(whole)
                if (compactWhole != null && rem.signum() != 0) {
                    val remNeg = rem.signum() < 0
                    val remFrac = ResultNode.Frac(ResultNode.Text(rem.abs().toString()), ResultNode.Text(r.den.toString()))
                    val op = if (remNeg) " − " else " + "
                    val plain = "${compactWhole.plain}$op${rem.abs()}/${r.den}"
                    val node = ResultNode.Row(listOf(compactWhole.node, ResultNode.Text(op), remFrac))
                    return FormattedOutput(plain, node)
                }
            }
            return formatBigDecimalStructured(r.toBigDecimal(BigMath.MC), settings)
        }
        val neg = r.signum < 0
        val an = r.num.abs()
        val ad = r.den
        if (settings.fractionStyle == FractionStyle.MIXED && an > ad) {
            val whole = an / ad
            val rem = an % ad
            val plain = "${if (neg) "−" else ""}$whole $rem/$ad"
            val mf = ResultNode.MixedFrac(ResultNode.Text(whole.toString()), ResultNode.Text(rem.toString()), ResultNode.Text(ad.toString()))
            val node = if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), mf)) else mf
            return FormattedOutput(plain, node)
        }
        val plain = "${if (neg) "−" else ""}$an/$ad"
        val frac = ResultNode.Frac(ResultNode.Text(an.toString()), ResultNode.Text(ad.toString()))
        val node = if (neg) ResultNode.Row(listOf(ResultNode.Text("−"), frac)) else frac
        return FormattedOutput(plain, node)
    }

    private fun formatBigIntegerStructured(bi: BigInteger, settings: CalcSettings): FormattedOutput {
        val absStr = bi.abs().toString()
        // Show all exact digits up to 200 digits so expressions like 10^50 + 3 never lose low digits
        if (absStr.length <= 200) {
            val s = (if (bi.signum() < 0) "−" else "") + groupInteger(absStr, settings.digitGrouping)
            return FormattedOutput(s, ResultNode.Text(s))
        }
        // For huge exact integers (> 200 digits) near a power of 10 (e.g. 10^500 + 3), preserve exact offset!
        compactPowerOfTen(bi)?.let { return it }
        return formatBigDecimalStructured(BigDecimal(bi), settings)
    }

    /**
     * Expresses huge exact integers close to `d × 10^k` (e.g. `10^50 + 3`, `10^50 - 3`, `10^500 + 3`)
     * in exact symbolic power-of-10 form without dropping the low-order offset.
     */
    fun compactPowerOfTen(n: BigInteger): FormattedOutput? {
        val neg = n.signum() < 0
        val a = n.abs()
        val s = a.toString()
        val k = s.length - 1
        if (k < 15) return null
        val threshold = BigInteger.TEN.pow(12)
        val lead = s[0] - '0'
        val base = BigInteger.valueOf(lead.toLong()).multiply(BigInteger.TEN.pow(k))
        val rem = a.subtract(base)
        if (rem <= threshold) {
            return buildCompactPow10(neg, lead, k, rem, isSubtracted = false)
        }
        val nextLead = lead + 1
        val nextExp = if (nextLead == 10) k + 1 else k
        val effLead = if (nextLead == 10) 1 else nextLead
        val nextBase = BigInteger.valueOf(effLead.toLong()).multiply(BigInteger.TEN.pow(nextExp))
        val diff = nextBase.subtract(a)
        if (diff.signum() > 0 && diff <= threshold) {
            return buildCompactPow10(neg, effLead, nextExp, diff, isSubtracted = true)
        }
        return null
    }

    private fun buildCompactPow10(
        neg: Boolean,
        lead: Int,
        exp: Int,
        offset: BigInteger,
        isSubtracted: Boolean,
    ): FormattedOutput {
        val signStr = if (neg) "−" else ""
        val leadStr = if (lead == 1) "" else "${lead}×"
        val powNode: ResultNode = ResultNode.Pow(ResultNode.Text("10"), ResultNode.Text(exp.toString()))
        val coreItems = mutableListOf<ResultNode>()
        if (neg) coreItems += ResultNode.Text("−")
        if (lead != 1) coreItems += ResultNode.Text("${lead}×")
        coreItems += powNode
        val basePlain = "$signStr${leadStr}10${toSuperscript(exp.toString())}"
        if (offset == BigInteger.ZERO) {
            val node = if (coreItems.size == 1) coreItems[0] else ResultNode.Row(coreItems)
            return FormattedOutput(basePlain, node)
        }
        // -(base + offset) = -base - offset; -(base - offset) = -base + offset
        val offsetMinus = neg xor isSubtracted
        val opStr = if (offsetMinus) " − " else " + "
        coreItems += ResultNode.Text(opStr)
        coreItems += ResultNode.Text(offset.toString())
        return FormattedOutput("$basePlain$opStr$offset", ResultNode.Row(coreItems))
    }

    private fun formatScalarDecimal(n: Num, settings: CalcSettings, engShift: Int): FormattedOutput {
        val c = n.cleaned()
        if (!c.isReal) {
            if (settings.complexFormat == ComplexFormat.POLAR) {
                val rFmt = formatBigDecimalStructured(c.absBig, settings, engShift)
                val angFmt = formatBigDecimalStructured(BigMath.fromRadians(c.argBig, settings.angleUnit), settings, 0)
                val unitSym = when (settings.angleUnit) { AngleUnit.DEG -> "°"; AngleUnit.RAD -> ""; AngleUnit.GRAD -> "ᵍ" }
                val plain = "${rFmt.plain}∠${angFmt.plain}$unitSym"
                val node = ResultNode.Row(listOf(rFmt.node, ResultNode.Text("∠"), angFmt.node) + if (unitSym.isNotEmpty()) listOf(ResultNode.Text(unitSym)) else emptyList())
                return FormattedOutput(plain, node)
            }
            val zeroRe = c.reBig.abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)
            val reFmt = if (zeroRe) null else formatBigDecimalStructured(c.reBig, settings, engShift)
            val imAbs = c.imBig.abs()
            val imIsOne = imAbs.subtract(BigDecimal.ONE).abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)
            val imFmt = if (imIsOne) FormattedOutput("i", ResultNode.Text("i", italic = true))
            else {
                val mag = formatBigDecimalStructured(imAbs, settings, engShift)
                FormattedOutput("${mag.plain}i", ResultNode.Row(listOf(mag.node, ResultNode.Text("i", italic = true))))
            }
            return when {
                reFmt == null -> if (c.imBig.signum() < 0) FormattedOutput("−${imFmt.plain}", ResultNode.Row(listOf(ResultNode.Text("−"), imFmt.node))) else imFmt
                c.imBig.signum() < 0 -> FormattedOutput("${reFmt.plain} − ${imFmt.plain}", ResultNode.Row(listOf(reFmt.node, ResultNode.Text(" − "), imFmt.node)))
                else -> FormattedOutput("${reFmt.plain} + ${imFmt.plain}", ResultNode.Row(listOf(reFmt.node, ResultNode.Text(" + "), imFmt.node)))
            }
        }
        return formatBigDecimalStructured(c.reBig, settings, engShift)
    }

    fun formatBigDecimal(x: BigDecimal, settings: CalcSettings, engShift: Int = 0): String =
        formatBigDecimalStructured(x, settings, engShift).plain

    fun formatDouble(x: Double, settings: CalcSettings, engShift: Int = 0): String {
        if (x.isNaN()) return "NaN"
        if (x.isInfinite()) return if (x > 0) "∞" else "−∞"
        return formatBigDecimalStructured(BigDecimal.valueOf(x), settings, engShift).plain
    }

    /** High-accuracy BigDecimal formatter — supports exponents up to ±10^8 with 15-digit display accuracy! */
    fun formatBigDecimalStructured(x: BigDecimal, settings: CalcSettings, engShift: Int = 0): FormattedOutput {
        if (x.signum() == 0) {
            val z = if (settings.displayFormat == DisplayFormat.FIX && settings.formatDigits > 0) {
                "0" + settings.decimalSeparator.ch + "0".repeat(settings.formatDigits)
            } else "0"
            return FormattedOutput(z, ResultNode.Text(z))
        }
        val sign = if (x.signum() < 0) "−" else ""
        val ax = x.abs()
        // Base-10 scientific exponent directly from BigDecimal precision & scale (works for 10^100000!)
        val exp10 = ax.precision() - ax.scale() - 1

        if (engShift != 0 || settings.displayFormat == DisplayFormat.ENG || settings.displayFormat == DisplayFormat.ENG_SI) {
            val baseExp = floorDiv3(exp10) * 3
            val exp = baseExp + engShift * 3
            val mant = ax.scaleByPowerOfTen(-exp)
            val mStr = formatPlainSigBig(mant, 14, settings)
            if (settings.displayFormat == DisplayFormat.ENG_SI && exp in siPrefixes) {
                val p = "$sign$mStr${siPrefixes[exp]}"
                return FormattedOutput(p, ResultNode.Text(p))
            }
            if (exp == 0) return FormattedOutput("$sign$mStr", ResultNode.Text("$sign$mStr"))
            return makeSciOutput("$sign$mStr", exp, settings.sciStyle)
        }

        return when (settings.displayFormat) {
            DisplayFormat.FIX -> {
                if (exp10 > 24 || exp10 < -18) {
                    val mant = ax.scaleByPowerOfTen(-exp10)
                    val mStr = formatPlainSigBig(mant, 14, settings)
                    makeSciOutput("$sign$mStr", exp10, settings.sciStyle)
                } else {
                    val bd = ax.setScale(settings.formatDigits.coerceIn(0, 9), RoundingMode.HALF_UP)
                    val s = sign + applySeparators(bd.toPlainString(), settings)
                    FormattedOutput(s, ResultNode.Text(s))
                }
            }
            DisplayFormat.SCI -> {
                val mant = ax.scaleByPowerOfTen(-exp10)
                val sig = settings.formatDigits.coerceIn(1, 14)
                val bd = mant.setScale((sig - 1).coerceAtLeast(0), RoundingMode.HALF_UP)
                val mStr = applySeparators(bd.toPlainString(), settings)
                makeSciOutput("$sign$mStr", exp10, settings.sciStyle)
            }
            DisplayFormat.NORM1, DisplayFormat.NORM2 -> {
                val lowExp = if (settings.displayFormat == DisplayFormat.NORM1) -2 else -9
                val stripped = ax.stripTrailingZeros()
                val exactSig = stripped.precision()
                if (exp10 >= 15 || exp10 < lowExp) {
                    val mant = ax.scaleByPowerOfTen(-exp10)
                    // Preserve all exact digits for exact terminating big numbers (e.g. 10^50 + 3 -> 1.000...003×10^50)
                    val sigToShow = if (exactSig in 15..95) exactSig else 14
                    val mStr = formatPlainSigBig(mant, sigToShow, settings)
                    makeSciOutput("$sign$mStr", exp10, settings.sciStyle)
                } else {
                    val sigToShow = if (exactSig in 16..95) exactSig else 15
                    val s = sign + formatPlainSigBig(ax, sigToShow, settings)
                    FormattedOutput(s, ResultNode.Text(s))
                }
            }
            else -> {
                val s = sign + formatPlainSigBig(ax, 15, settings)
                FormattedOutput(s, ResultNode.Text(s))
            }
        }
    }

    private fun floorDiv3(n: Int): Int = if (n >= 0) n / 3 else -((-n + 2) / 3)

    private fun makeSciOutput(mantissaWithSign: String, exp: Int, style: SciNotationStyle): FormattedOutput {
        val plain = when (style) {
            SciNotationStyle.E_NOTATION -> "${mantissaWithSign}E$exp"
            SciNotationStyle.TIMES_TEN -> "${mantissaWithSign}×10${toSuperscript(exp.toString())}"
        }
        val node = when (style) {
            SciNotationStyle.E_NOTATION -> ResultNode.Text(plain)
            SciNotationStyle.TIMES_TEN -> ResultNode.SciTen(mantissaWithSign, exp.toString().replace("-", "−"))
        }
        return FormattedOutput(plain, node)
    }

    private fun formatPlainSigBig(ax: BigDecimal, sigDigits: Int, settings: CalcSettings): String {
        val bd = ax.round(MathContext(sigDigits, RoundingMode.HALF_UP)).stripTrailingZeros()
        return applySeparators(bd.toPlainString(), settings)
    }

    private fun applySeparators(plain: String, settings: CalcSettings): String {
        val parts = plain.split('.')
        val intPart = groupInteger(parts[0], settings.digitGrouping)
        return if (parts.size == 2 && parts[1].isNotEmpty()) {
            "$intPart${settings.decimalSeparator.ch}${parts[1]}"
        } else intPart
    }

    private fun groupInteger(digits: String, grouping: DigitGrouping): String {
        if (grouping == DigitGrouping.NONE || digits.length <= 3) return digits
        if (grouping == DigitGrouping.INDIAN) {
            if (digits.length <= 3) return digits
            val last3 = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val chunks = mutableListOf<String>()
            var i = rest.length
            while (i > 0) {
                val start = max(0, i - 2)
                chunks += rest.substring(start, i)
                i = start
            }
            return chunks.reversed().joinToString(",") + "," + last3
        }
        val sb = StringBuilder()
        val n = digits.length
        for (i in digits.indices) {
            if (i > 0 && (n - i) % 3 == 0) sb.append(grouping.sep)
            sb.append(digits[i])
        }
        return sb.toString()
    }

    fun toSuperscript(s: String): String = s.map {
        when (it) {
            '0' -> '⁰'; '1' -> '¹'; '2' -> '²'; '3' -> '³'; '4' -> '⁴'
            '5' -> '⁵'; '6' -> '⁶'; '7' -> '⁷'; '8' -> '⁸'; '9' -> '⁹'
            '-', '−' -> '⁻'; '+' -> '⁺'; else -> it
        }
    }.joinToString("")

    private val siPrefixes = mapOf(
        -15 to " f", -12 to " p", -9 to " n", -6 to " μ", -3 to " m",
        0 to "", 3 to " k", 6 to " M", 9 to " G", 12 to " T", 15 to " P"
    )

    fun formatDms(x: Double): String {
        val sign = if (x < 0) "−" else ""
        val ax = abs(x)
        val d = floor(ax).toLong()
        val remMin = (ax - d) * 60.0
        val m = floor(remMin).toLong()
        val s = (remMin - m) * 60.0
        val sRounded = (s * 100.0).roundToLong() / 100.0
        val sStr = if (sRounded == floor(sRounded)) sRounded.toLong().toString() else sRounded.toString()
        return "$sign${d}°${m}′${sStr}″"
    }

    fun formatPrimeFactorization(x: Double): String {
        if (!x.isFinite() || abs(x) > 1e12 || x != floor(x)) return "Integer ≤ 10¹² required"
        val n0 = x.toLong()
        if (abs(n0) <= 1L) return n0.toString()
        val sign = if (n0 < 0) "−" else ""
        var n = abs(n0)
        val factors = mutableListOf<Pair<Long, Int>>()
        var d = 2L
        while (d * d <= n) {
            var cnt = 0
            while (n % d == 0L) { n /= d; cnt++ }
            if (cnt > 0) factors += d to cnt
            d += if (d == 2L) 1L else 2L
        }
        if (n > 1L) factors += n to 1
        return sign + factors.joinToString("×") { (p, e) ->
            if (e == 1) p.toString() else "$p${toSuperscript(e.toString())}"
        }
    }
}
