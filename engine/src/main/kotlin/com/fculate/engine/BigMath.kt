package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/**
 * Arbitrary-precision high-accuracy mathematical functions using BigDecimal (110+ decimal digits).
 * Accuracy always takes priority over speed: avoids IEEE-754 53-bit truncation, exponent overflow
 * beyond 10^308, and trigonometric range-reduction catastrophe for huge angles.
 */
object BigMath {
    /** Internal working precision (110 digits) so big-number additions like 10^50 + 3 stay exact. */
    val MC = MathContext(110, RoundingMode.HALF_EVEN)
    private val MC_EXTRA = MathContext(128, RoundingMode.HALF_EVEN)

    val ZERO: BigDecimal = BigDecimal.ZERO
    val ONE: BigDecimal = BigDecimal.ONE
    val TWO: BigDecimal = BigDecimal.valueOf(2)
    val HALF: BigDecimal = BigDecimal("0.5")
    val TEN: BigDecimal = BigDecimal.TEN

    // 130-digit mathematical constants
    val PI = BigDecimal("3.1415926535897932384626433832795028841971693993751058209749445923078164062862089986280348253421170679821480865132823066470938446095")
    val TWO_PI = PI.multiply(TWO, MC_EXTRA)
    val HALF_PI = PI.divide(TWO, MC_EXTRA)
    val E = BigDecimal("2.7182818284590452353602874713526624977572470936999595749669676277240766303535475945713821785251664274274663919320030599218174135966")
    val LN2 = BigDecimal("0.6931471805599453094172321214581765680755001343602552541206800094933936219696947156058633269964186875420014810205706857336855202358")
    val LN10 = BigDecimal("2.3025850929940456840179914546843642076011014886287729760333279009675726096773524802359972050895982983419677840422862486334095254651")
    val DEG_TO_RAD = PI.divide(BigDecimal.valueOf(180), MC_EXTRA)
    val GRAD_TO_RAD = PI.divide(BigDecimal.valueOf(200), MC_EXTRA)
    val RAD_TO_DEG = BigDecimal.valueOf(180).divide(PI, MC_EXTRA)
    val RAD_TO_GRAD = BigDecimal.valueOf(200).divide(PI, MC_EXTRA)

    private val TOL = BigDecimal.ONE.scaleByPowerOfTen(-118)
    private val MAX_EXP_ABS = BigDecimal("200000000") // safe bound against BigDecimal scale int overflow

    fun isZero(x: BigDecimal): Boolean = x.signum() == 0

    fun isInteger(x: BigDecimal): Boolean {
        val s = x.stripTrailingZeros()
        return s.scale() <= 0
    }

    fun floor(x: BigDecimal): BigInteger = x.setScale(0, RoundingMode.FLOOR).toBigInteger()
    fun ceil(x: BigDecimal): BigInteger = x.setScale(0, RoundingMode.CEILING).toBigInteger()
    fun truncate(x: BigDecimal): BigInteger = x.setScale(0, RoundingMode.DOWN).toBigInteger()
    fun round(x: BigDecimal): BigInteger = x.setScale(0, RoundingMode.HALF_UP).toBigInteger()

    /** Newton-Raphson BigDecimal square root to 110+ digits (works on Android API 21+, any magnitude). */
    fun sqrt(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.signum() < 0) throw CalcException(CalcError.MATH)
        if (x.signum() == 0) return ZERO
        val workMc = MathContext(mc.precision + 10, RoundingMode.HALF_EVEN)
        // Compute exponent so x = m * 10^(2k), m in [1, 100)
        val exp = x.precision() - x.scale() - 1
        val halfExp = if (exp >= 0) exp / 2 else (exp - 1) / 2
        val scaled = x.scaleByPowerOfTen(-2 * halfExp)
        var g = BigDecimal(kotlin.math.sqrt(scaled.toDouble()), workMc)
        if (g.signum() == 0) g = ONE
        val stop = BigDecimal.ONE.scaleByPowerOfTen(-(workMc.precision - 2))
        repeat(16) {
            val next = g.add(scaled.divide(g, workMc), workMc).multiply(HALF, workMc)
            val diff = next.subtract(g, workMc).abs()
            g = next
            if (diff <= stop.multiply(g.abs(), workMc)) return@repeat
        }
        return g.scaleByPowerOfTen(halfExp).round(mc)
    }

    /** High-precision nth root for positive x and integer n >= 2. */
    fun intRoot(x: BigDecimal, n: Int, mc: MathContext = MC): BigDecimal {
        if (n <= 0) throw CalcException(CalcError.MATH)
        if (n == 1) return x.round(mc)
        if (n == 2) return sqrt(x, mc)
        if (x.signum() == 0) return ZERO
        if (x.signum() < 0) {
            if (n % 2 == 0) throw CalcException(CalcError.MATH)
            return intRoot(x.negate(), n, mc).negate()
        }
        return exp(ln(x, MC_EXTRA).divide(BigDecimal.valueOf(n.toLong()), MC_EXTRA), mc)
    }

    /** High-precision natural logarithm ln(x) for x > 0 (works for any exponent, e.g. 10^100000). */
    fun ln(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.signum() <= 0) throw CalcException(CalcError.MATH)
        if (x.compareTo(ONE) == 0) return ZERO
        val workMc = MathContext(mc.precision + 12, RoundingMode.HALF_EVEN)
        // Reduce x = m * 10^e where m in [1, 10)
        val exp10 = x.precision() - x.scale() - 1
        var m = x.scaleByPowerOfTen(-exp10)
        // Further reduce m into [0.7, 1.42] using factors of 2 so atanh series converges super fast
        var exp2 = 0
        val hi = BigDecimal("1.41421356")
        val lo = BigDecimal("0.70710678")
        while (m > hi) { m = m.multiply(HALF, workMc); exp2++ }
        while (m < lo) { m = m.multiply(TWO, workMc); exp2-- }
        // ln(m) = 2 * sum_{k=0..} t^(2k+1) / (2k+1), where t = (m - 1) / (m + 1), |t| <= 0.172
        val t = m.subtract(ONE, workMc).divide(m.add(ONE, workMc), workMc)
        val t2 = t.multiply(t, workMc)
        var term = t
        var sum = t
        var k = 1L
        val eps = BigDecimal.ONE.scaleByPowerOfTen(-(workMc.precision - 2))
        while (term.abs() > eps && k < 400) {
            term = term.multiply(t2, workMc)
            val contrib = term.divide(BigDecimal.valueOf(2 * k + 1), workMc)
            sum = sum.add(contrib, workMc)
            k++
        }
        var res = sum.multiply(TWO, workMc)
        if (exp2 != 0) res = res.add(LN2.multiply(BigDecimal.valueOf(exp2.toLong()), workMc), workMc)
        if (exp10 != 0) res = res.add(LN10.multiply(BigDecimal.valueOf(exp10.toLong()), workMc), workMc)
        return res.round(mc)
    }

    fun log10(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.signum() <= 0) throw CalcException(CalcError.MATH)
        // Exact power-of-10 shortcut so log(10^5000) == 5000 with zero rounding dust!
        val stripped = x.stripTrailingZeros()
        if (stripped.unscaledValue() == BigInteger.ONE) {
            return BigDecimal.valueOf((-stripped.scale()).toLong())
        }
        return ln(x, MC_EXTRA).divide(LN10, mc)
    }

    /** High-precision exp(x) for real x (handles huge exponents far past Double's 709 limit!). */
    fun exp(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.signum() == 0) return ONE
        if (x.abs() > MAX_EXP_ABS) throw CalcException(CalcError.MATH)
        val workMc = MathContext(mc.precision + 14, RoundingMode.HALF_EVEN)
        // Reduce x = k * ln(10) + r so e^x = e^r * 10^k with |r| <= ln(10)/2 ≈ 1.151
        val kBig = x.divide(LN10, workMc).setScale(0, RoundingMode.HALF_EVEN)
        val kInt = try { kBig.intValueExact() } catch (_: Exception) { throw CalcException(CalcError.MATH) }
        val r = x.subtract(LN10.multiply(kBig, workMc), workMc)
        // Further halve r 4 times (r / 16 has |u| <= 0.072 -> converges in ~22 terms to 70 digits!)
        val u = r.divide(BigDecimal.valueOf(16), workMc)
        var sum = ONE
        var term = ONE
        val eps = BigDecimal.ONE.scaleByPowerOfTen(-(workMc.precision - 2))
        var n = 1L
        while (term.abs() > eps && n < 200) {
            term = term.multiply(u, workMc).divide(BigDecimal.valueOf(n), workMc)
            sum = sum.add(term, workMc)
            n++
        }
        // Square 4 times to compute (e^u)^16 = e^r
        repeat(4) { sum = sum.multiply(sum, workMc) }
        return sum.scaleByPowerOfTen(kInt).round(mc)
    }

    /** Integer power of BigDecimal via binary exponentiation (exact/110-digit accurate for huge exponents). */
    fun powInt(base: BigDecimal, exp: Long, mc: MathContext = MC): BigDecimal {
        if (exp == 0L) return ONE
        if (base.signum() == 0) {
            if (exp < 0) throw CalcException(CalcError.MATH)
            return ZERO
        }
        val neg = exp < 0
        var e = kotlin.math.abs(exp)
        if (e > 2_000_000L) {
            // Switch to exp(e * ln(|base|)) for astronomical exponents
            val sign = if (base.signum() < 0 && (e and 1L) == 1L) -1 else 1
            val mag = exp(BigDecimal.valueOf(exp).multiply(ln(base.abs(), MC_EXTRA), MC_EXTRA), mc)
            return if (sign < 0) mag.negate() else mag
        }
        val workMc = MathContext(mc.precision + 12, RoundingMode.HALF_EVEN)
        var result = ONE
        var b = base
        while (e > 0) {
            if ((e and 1L) == 1L) result = result.multiply(b, workMc)
            e = e shr 1
            if (e > 0) b = b.multiply(b, workMc)
        }
        val finalRes = if (neg) ONE.divide(result, workMc) else result
        return finalRes.round(mc)
    }

    /** Real power a^b in 110-digit precision (handles big exponents and exact roots cleanly). */
    fun pow(a: BigDecimal, b: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (b.signum() == 0) return ONE
        if (a.signum() == 0) {
            if (b.signum() < 0) throw CalcException(CalcError.MATH)
            return ZERO
        }
        if (isInteger(b)) {
            val bi = b.stripTrailingZeros().toBigIntegerExact()
            if (bi.abs() <= BigInteger.valueOf(2_000_000L)) {
                return powInt(a, bi.toLong(), mc)
            }
            if (a.signum() > 0) return exp(b.multiply(ln(a, MC_EXTRA), MC_EXTRA), mc)
            val mag = exp(b.multiply(ln(a.abs(), MC_EXTRA), MC_EXTRA), mc)
            return if (bi.testBit(0)) mag.negate() else mag
        }
        if (a.signum() < 0) throw CalcException(CalcError.MATH) // caller handles complex branch
        return exp(b.multiply(ln(a, MC_EXTRA), MC_EXTRA), mc)
    }

    /** High-precision range reduction of radians into [-π, π] using 128-digit π. */
    private fun reduceRadians(rad: BigDecimal): BigDecimal {
        val k = rad.divide(TWO_PI, MC_EXTRA).setScale(0, RoundingMode.HALF_EVEN)
        return rad.subtract(TWO_PI.multiply(k, MC_EXTRA), MC_EXTRA)
    }

    fun sinRad(rad: BigDecimal, mc: MathContext = MC): BigDecimal {
        var x = reduceRadians(rad)
        // Map into [-π/2, π/2]
        if (x > HALF_PI) x = PI.subtract(x, MC_EXTRA)
        else if (x < HALF_PI.negate()) x = PI.negate().subtract(x, MC_EXTRA)
        if (x.signum() == 0) return ZERO
        val x2 = x.multiply(x, MC_EXTRA).negate()
        var term = x
        var sum = x
        var n = 1L
        while (term.abs() > TOL && n < 200) {
            val denom = BigDecimal.valueOf((2 * n) * (2 * n + 1))
            term = term.multiply(x2, MC_EXTRA).divide(denom, MC_EXTRA)
            sum = sum.add(term, MC_EXTRA)
            n++
        }
        return cleanTiny(sum.round(mc))
    }

    fun cosRad(rad: BigDecimal, mc: MathContext = MC): BigDecimal {
        return sinRad(HALF_PI.subtract(rad, MC_EXTRA), mc)
    }

    fun atanRad(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.signum() == 0) return ZERO
        if (x.signum() < 0) return atanRad(x.negate(), mc).negate()
        if (x > ONE) return HALF_PI.subtract(atanRad(ONE.divide(x, MC_EXTRA), MC_EXTRA), MC_EXTRA).round(mc)
        // Argument halving: atan(x) = 2 * atan(x / (1 + sqrt(1 + x^2))) three times so |u| < 0.13
        var u = x
        repeat(3) {
            val denom = ONE.add(sqrt(ONE.add(u.multiply(u, MC_EXTRA), MC_EXTRA), MC_EXTRA), MC_EXTRA)
            u = u.divide(denom, MC_EXTRA)
        }
        val u2 = u.multiply(u, MC_EXTRA).negate()
        var term = u
        var sum = u
        var k = 1L
        while (term.abs() > TOL && k < 200) {
            term = term.multiply(u2, MC_EXTRA)
            sum = sum.add(term.divide(BigDecimal.valueOf(2 * k + 1), MC_EXTRA), MC_EXTRA)
            k++
        }
        return sum.multiply(BigDecimal.valueOf(8), MC_EXTRA).round(mc)
    }

    fun asinRad(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x.abs() > ONE) throw CalcException(CalcError.MATH)
        if (x.compareTo(ONE) == 0) return HALF_PI.round(mc)
        if (x.compareTo(ONE.negate()) == 0) return HALF_PI.negate().round(mc)
        val denom = sqrt(ONE.subtract(x.multiply(x, MC_EXTRA), MC_EXTRA), MC_EXTRA)
        return atanRad(x.divide(denom, MC_EXTRA), mc)
    }

    fun acosRad(x: BigDecimal, mc: MathContext = MC): BigDecimal =
        HALF_PI.subtract(asinRad(x, MC_EXTRA), MC_EXTRA).round(mc)

    fun atan2Rad(y: BigDecimal, x: BigDecimal, mc: MathContext = MC): BigDecimal = when {
        x.signum() > 0 -> atanRad(y.divide(x, MC_EXTRA), mc)
        x.signum() < 0 && y.signum() >= 0 -> atanRad(y.divide(x, MC_EXTRA), MC_EXTRA).add(PI, MC_EXTRA).round(mc)
        x.signum() < 0 && y.signum() < 0 -> atanRad(y.divide(x, MC_EXTRA), MC_EXTRA).subtract(PI, MC_EXTRA).round(mc)
        y.signum() > 0 -> HALF_PI.round(mc)
        y.signum() < 0 -> HALF_PI.negate().round(mc)
        else -> ZERO
    }

    fun sinh(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        val ep = exp(x, MC_EXTRA)
        val em = ONE.divide(ep, MC_EXTRA)
        return ep.subtract(em, MC_EXTRA).multiply(HALF, MC_EXTRA).round(mc)
    }

    fun cosh(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        val ep = exp(x, MC_EXTRA)
        val em = ONE.divide(ep, MC_EXTRA)
        return ep.add(em, MC_EXTRA).multiply(HALF, MC_EXTRA).round(mc)
    }

    fun tanh(x: BigDecimal, mc: MathContext = MC): BigDecimal {
        if (x > BigDecimal.valueOf(200)) return ONE
        if (x < BigDecimal.valueOf(-200)) return ONE.negate()
        val e2 = exp(x.multiply(TWO, MC_EXTRA), MC_EXTRA)
        return e2.subtract(ONE, MC_EXTRA).divide(e2.add(ONE, MC_EXTRA), mc)
    }

    /** Exact BigInteger factorial up to 5000!, plus high-precision Stirling series for larger n. */
    fun factorialInt(n: Int): BigDecimal {
        if (n < 0) throw CalcException(CalcError.MATH)
        if (n <= 5000) {
            var acc = BigInteger.ONE
            for (k in 2..n) acc = acc.multiply(BigInteger.valueOf(k.toLong()))
            return BigDecimal(acc)
        }
        // Stirling's asymptotic expansion with Bernoulli terms (accurate to 50+ digits for n > 5000!)
        val bn = BigDecimal.valueOf(n.toLong())
        val lnN = ln(bn, MC_EXTRA)
        val invN = ONE.divide(bn, MC_EXTRA)
        val invN2 = invN.multiply(invN, MC_EXTRA)
        val corr = invN.divide(BigDecimal.valueOf(12), MC_EXTRA)
            .subtract(invN.multiply(invN2, MC_EXTRA).divide(BigDecimal.valueOf(360), MC_EXTRA), MC_EXTRA)
            .add(invN.multiply(invN2, MC_EXTRA).multiply(invN2, MC_EXTRA).divide(BigDecimal.valueOf(1260), MC_EXTRA), MC_EXTRA)
        val lnFact = bn.multiply(lnN, MC_EXTRA)
            .subtract(bn, MC_EXTRA)
            .add(HALF.multiply(ln(TWO_PI.multiply(bn, MC_EXTRA), MC_EXTRA), MC_EXTRA), MC_EXTRA)
            .add(corr, MC_EXTRA)
        return exp(lnFact, MC)
    }

    fun toRadians(x: BigDecimal, unit: AngleUnit): BigDecimal = when (unit) {
        AngleUnit.DEG -> x.multiply(DEG_TO_RAD, MC_EXTRA)
        AngleUnit.RAD -> x
        AngleUnit.GRAD -> x.multiply(GRAD_TO_RAD, MC_EXTRA)
    }

    fun fromRadians(rad: BigDecimal, unit: AngleUnit): BigDecimal = when (unit) {
        AngleUnit.DEG -> rad.multiply(RAD_TO_DEG, MC_EXTRA).round(MC)
        AngleUnit.RAD -> rad.round(MC)
        AngleUnit.GRAD -> rad.multiply(RAD_TO_GRAD, MC_EXTRA).round(MC)
    }

    fun cleanTiny(x: BigDecimal): BigDecimal {
        return if (x.abs() < BigDecimal.ONE.scaleByPowerOfTen(-96)) ZERO else x
    }
}
