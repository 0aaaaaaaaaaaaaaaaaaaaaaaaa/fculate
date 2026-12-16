package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** Exact rational number with arbitrary-precision BigInteger numerator/denominator (denominator > 0, reduced). */
class Rational private constructor(val num: BigInteger, val den: BigInteger) : Comparable<Rational> {

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        // Support exact integers & fractions up to 1000 digits
        private val LIMIT = BigInteger.TEN.pow(1000)

        fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
            if (d.signum() == 0) throw CalcException(CalcError.MATH)
            var nn = n
            var dd = d
            if (dd.signum() < 0) { nn = nn.negate(); dd = dd.negate() }
            val g = nn.gcd(dd)
            if (g.signum() != 0 && g != BigInteger.ONE) { nn /= g; dd /= g }
            return Rational(nn, dd)
        }

        fun of(n: Long, d: Long = 1): Rational = of(BigInteger.valueOf(n), BigInteger.valueOf(d))

        /** Parses any decimal or scientific literal such as "12.345" or "1.5e20" exactly into a Rational. */
        fun parseDecimal(s: String): Rational? = try {
            val bd = BigDecimal(s).stripTrailingZeros()
            val scale = bd.scale()
            when {
                scale > 1000 || scale < -1000 -> null
                scale > 0 -> of(bd.unscaledValue(), BigInteger.TEN.pow(scale))
                scale < 0 -> of(bd.unscaledValue().multiply(BigInteger.TEN.pow(-scale)), BigInteger.ONE)
                else -> of(bd.unscaledValue(), BigInteger.ONE)
            }
        } catch (_: Exception) { null }

        fun fromDouble(x: Double): Rational? {
            if (x.isNaN() || x.isInfinite()) return null
            return parseDecimal(BigDecimal(x).round(MathContext(15)).stripTrailingZeros().toPlainString())
        }
    }

    val isInteger get() = den == BigInteger.ONE
    val signum get() = num.signum()

    /** Keep exact rational representation up to 1000-digit numerators/denominators. */
    val isReasonable get() = num.abs() < LIMIT && den < LIMIT

    operator fun plus(o: Rational) = of(num * o.den + o.num * den, den * o.den)
    operator fun minus(o: Rational) = of(num * o.den - o.num * den, den * o.den)
    operator fun times(o: Rational) = of(num * o.num, den * o.den)
    operator fun div(o: Rational): Rational {
        if (o.num.signum() == 0) throw CalcException(CalcError.MATH)
        return of(num * o.den, den * o.num)
    }
    operator fun unaryMinus() = Rational(num.negate(), den)
    fun abs() = if (num.signum() < 0) -this else this
    fun inverse() = ONE / this

    fun pow(e: Int): Rational {
        if (e == 0) return ONE
        val ae = kotlin.math.abs(e)
        if (ae > 50_000) throw CalcException(CalcError.MATH)
        val p = of(num.pow(ae), den.pow(ae))
        return if (e < 0) p.inverse() else p
    }

    /** High-precision BigDecimal conversion (110+ significant digits, never overflows Double!). */
    fun toBigDecimal(mc: MathContext = BigMath.MC): BigDecimal {
        if (isInteger) return BigDecimal(num)
        return BigDecimal(num).divide(BigDecimal(den), mc)
    }

    fun toDouble(): Double {
        return toBigDecimal(MathContext.DECIMAL64).toDouble()
    }

    fun floor(): BigInteger {
        val qr = num.divideAndRemainder(den)
        return if (qr[1].signum() < 0) qr[0] - BigInteger.ONE else qr[0]
    }

    override fun compareTo(other: Rational) = (num * other.den).compareTo(other.num * den)
    override fun equals(other: Any?) = other is Rational && num == other.num && den == other.den
    override fun hashCode() = num.hashCode() * 31 + den.hashCode()
    override fun toString() = if (isInteger) num.toString() else "$num/$den"
}
