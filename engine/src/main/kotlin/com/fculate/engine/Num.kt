package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Calculator error categories, mirroring the classic hardware messages. */
enum class CalcError(val title: String, val hint: String) {
    MATH("Math ERROR", "The result is out of range, or the operation is undefined (e.g. ÷0)."),
    SYNTAX("Syntax ERROR", "The expression is malformed. Check brackets and operators."),
    STACK("Stack ERROR", "The expression is too complex."),
    ARGUMENT("Argument ERROR", "A function was given an invalid argument."),
    DIMENSION("Dimension ERROR", "Matrix or vector dimensions do not match."),
    VARIABLE("Variable ERROR", "A required variable is missing or invalid."),
    CANT_SOLVE("Can't Solve", "No solution was found. Try another initial value."),
    TIME_OUT("Time Out", "The calculation did not converge in time."),
    NO_SOLUTION("No Solution", "The equation has no solution."),
    INFINITE("Infinite Sol", "The equation has infinitely many solutions."),
    RANGE("Range ERROR", "The table/graph range is invalid."),
    DATA("Data ERROR", "Not enough or invalid statistics data."),
}

class CalcException(val error: CalcError, val position: Int = -1, message: String? = null) :
    RuntimeException(message ?: error.title)

/**
 * High-precision scalar number:
 * - Real and imaginary parts stored as 110-digit [BigDecimal] (no 15-digit Double truncation or 10^308 overflow!)
 * - Exact arbitrary-precision [Rational] shadow preserved for purely real rational computations up to 1000 digits!
 */
class Num private constructor(
    val reBig: BigDecimal,
    val imBig: BigDecimal,
    val exact: Rational?,
) {
    /** Convenience Double projections for plotting / matrix pivots / legacy callers. */
    val re: Double get() = reBig.toDouble()
    val im: Double get() = imBig.toDouble()

    companion object {
        val ZERO = Num(BigDecimal.ZERO, BigDecimal.ZERO, Rational.ZERO)
        val ONE = Num(BigDecimal.ONE, BigDecimal.ZERO, Rational.ONE)
        val I = Num(BigDecimal.ZERO, BigDecimal.ONE, null)

        fun of(r: Rational): Num {
            val ex = if (r.isReasonable) r else null
            return Num(r.toBigDecimal(BigMath.MC), BigDecimal.ZERO, ex)
        }

        fun of(i: Long) = of(Rational.of(i))
        fun of(bi: BigInteger) = of(Rational.of(bi))

        fun ofBig(r: BigDecimal, i: BigDecimal = BigDecimal.ZERO, exact: Rational? = null): Num {
            val ex = if (exact != null && exact.isReasonable && i.signum() == 0) exact else null
            return Num(r, i, ex)
        }

        /** Creates a real Num from a Double (throws Math ERROR on NaN/Infinity). */
        fun real(d: Double): Num {
            if (!d.isFinite()) throw CalcException(CalcError.MATH)
            val bd = if (d == 0.0) BigDecimal.ZERO else BigDecimal.valueOf(d)
            return Num(bd, BigDecimal.ZERO, null)
        }

        /** Creates a complex Num from Doubles (throws Math ERROR on NaN/Infinity). */
        operator fun invoke(r: Double, i: Double = 0.0, exact: Rational? = null): Num {
            if (!r.isFinite() || !i.isFinite()) throw CalcException(CalcError.MATH)
            val rb = if (r == 0.0) BigDecimal.ZERO else BigDecimal.valueOf(r)
            val ib = if (i == 0.0) BigDecimal.ZERO else BigDecimal.valueOf(i)
            return ofBig(rb, ib, exact)
        }

        fun polar(r: Double, theta: Double): Num {
            if (!r.isFinite() || !theta.isFinite()) throw CalcException(CalcError.MATH)
            val rb = BigDecimal.valueOf(r)
            val tb = BigDecimal.valueOf(theta)
            return polarBig(rb, tb)
        }

        fun polarBig(r: BigDecimal, thetaRad: BigDecimal): Num {
            val re = r.multiply(BigMath.cosRad(thetaRad, BigMath.MC), BigMath.MC)
            val im = r.multiply(BigMath.sinRad(thetaRad, BigMath.MC), BigMath.MC)
            return ofBig(re, im).cleaned()
        }
    }

    val isReal get() = imBig.signum() == 0
    val isZero get() = reBig.signum() == 0 && imBig.signum() == 0
    val isFinite get() = true

    val absBig: BigDecimal get() = when {
        imBig.signum() == 0 -> reBig.abs()
        reBig.signum() == 0 -> imBig.abs()
        else -> {
            // Scale by max(|re|, |im|) to prevent intermediate overflow/underflow
            val m = reBig.abs().max(imBig.abs())
            val sr = reBig.divide(m, BigMath.MC)
            val si = imBig.divide(m, BigMath.MC)
            m.multiply(BigMath.sqrt(sr.multiply(sr, BigMath.MC).add(si.multiply(si, BigMath.MC), BigMath.MC), BigMath.MC), BigMath.MC)
        }
    }

    val abs: Double get() = absBig.toDouble()
    val argBig: BigDecimal get() = BigMath.atan2Rad(imBig, reBig, BigMath.MC)
    val arg: Double get() = argBig.toDouble()

    fun conj() = Num(reBig, imBig.negate(), exact)

    operator fun plus(o: Num): Num {
        if (exact != null && o.exact != null) {
            val sum = exact + o.exact
            if (sum.isReasonable) return of(sum)
        }
        return ofBig(reBig.add(o.reBig, BigMath.MC), imBig.add(o.imBig, BigMath.MC))
    }

    operator fun minus(o: Num): Num {
        if (exact != null && o.exact != null) {
            val diff = exact - o.exact
            if (diff.isReasonable) return of(diff)
        }
        return ofBig(reBig.subtract(o.reBig, BigMath.MC), imBig.subtract(o.imBig, BigMath.MC))
    }

    operator fun times(o: Num): Num {
        if (exact != null && o.exact != null) {
            val prod = exact * o.exact
            if (prod.isReasonable) return of(prod)
        }
        if (isReal && o.isReal) {
            return ofBig(reBig.multiply(o.reBig, BigMath.MC))
        }
        val r = reBig.multiply(o.reBig, BigMath.MC).subtract(imBig.multiply(o.imBig, BigMath.MC), BigMath.MC)
        val i = reBig.multiply(o.imBig, BigMath.MC).add(imBig.multiply(o.reBig, BigMath.MC), BigMath.MC)
        return ofBig(r, i)
    }

    operator fun div(o: Num): Num {
        if (o.isZero) throw CalcException(CalcError.MATH)
        if (exact != null && o.exact != null) {
            val q = exact / o.exact
            if (q.isReasonable) return of(q)
        }
        if (isReal && o.isReal) {
            return ofBig(reBig.divide(o.reBig, BigMath.MC))
        }
        // Scaled complex division to prevent overflow on huge components
        val s = o.reBig.abs().max(o.imBig.abs())
        val or = o.reBig.divide(s, BigMath.MC)
        val oi = o.imBig.divide(s, BigMath.MC)
        val d = or.multiply(or, BigMath.MC).add(oi.multiply(oi, BigMath.MC), BigMath.MC)
        val nr = reBig.multiply(or, BigMath.MC).add(imBig.multiply(oi, BigMath.MC), BigMath.MC)
        val ni = imBig.multiply(or, BigMath.MC).subtract(reBig.multiply(oi, BigMath.MC), BigMath.MC)
        return ofBig(nr.divide(d, BigMath.MC).divide(s, BigMath.MC), ni.divide(d, BigMath.MC).divide(s, BigMath.MC))
    }

    operator fun unaryMinus() = Num(reBig.negate(), imBig.negate(), exact?.let { -it })

    /** Removes tiny 1e-90 rounding dust relative to dominant component while preserving true precision. */
    fun cleaned(): Num {
        if (exact != null) return this
        val eps = BigDecimal.ONE.scaleByPowerOfTen(-90)
        var r = reBig
        var i = imBig
        val m = r.abs().max(i.abs())
        if (m.signum() > 0) {
            val thresh = m.multiply(eps, BigMath.MC)
            if (r.abs() < thresh) r = BigDecimal.ZERO
            if (i.abs() < thresh) i = BigDecimal.ZERO
        }
        return Num(r, i, null)
    }

    override fun equals(other: Any?): Boolean =
        other is Num && reBig.compareTo(other.reBig) == 0 && imBig.compareTo(other.imBig) == 0

    override fun hashCode(): Int = reBig.stripTrailingZeros().hashCode() * 31 + imBig.stripTrailingZeros().hashCode()
    override fun toString() = if (isReal) reBig.toPlainString() else "${reBig.toPlainString()}+${imBig.toPlainString()}i"
}
