package com.fculate.engine

enum class CalcMode(val code: String, val label: String, val description: String) {
    COMP("1", "COMP", "General scientific & CAS calculations"),
    CMPLX("2", "CMPLX", "Complex numbers (a+bi & r∠θ)"),
    STAT("3", "STAT", "1-Var, 2-Var statistics & 7 regressions"),
    BASE_N("4", "BASE-N", "DEC / HEX / BIN / OCT bitwise logic"),
    EQN("5", "EQN", "Simultaneous linear & polynomial solver"),
    MATRIX("6", "MATRIX", "Matrix algebra (up to 6×6)"),
    VECTOR("7", "VECTOR", "2D / 3D / nD vector algebra"),
    TABLE("8", "TABLE", "Function value table f(x), g(x)"),
    INEQ("9", "INEQ", "Polynomial inequality solver"),
    DIST("0", "DIST", "Normal, Binomial & Poisson distributions"),
}

enum class AngleUnit(val badge: String, val label: String) {
    DEG("D", "Degree"),
    RAD("R", "Radian"),
    GRAD("G", "Gradian");

    fun toRadians(x: Double): Double = when (this) {
        DEG -> x * Math.PI / 180.0
        RAD -> x
        GRAD -> x * Math.PI / 200.0
    }

    fun fromRadians(rad: Double): Double = when (this) {
        DEG -> rad * 180.0 / Math.PI
        RAD -> rad
        GRAD -> rad * 200.0 / Math.PI
    }
}

enum class DisplayFormat(val badge: String, val label: String) {
    NORM1("", "Norm 1"),
    NORM2("", "Norm 2"),
    FIX("FIX", "Fix"),
    SCI("SCI", "Sci"),
    ENG("ENG", "ENG"),
    ENG_SI("ENG", "ENG SI"),
}

enum class FractionStyle(val label: String) {
    IMPROPER("d/c (Improper)"),
    MIXED("a b/c (Mixed)"),
}

enum class ComplexFormat(val label: String) {
    RECTANGULAR("a + bi"),
    POLAR("r∠θ"),
}

enum class ImpliedMulMode(val label: String) {
    HIGH("1/2π = 1/(2π)"),
    EQUAL("1/2π = (1/2)π"),
}

enum class PercentMode(val label: String) {
    FRACTIONAL("100 + 20% = 100.2"),
    ADDITIVE("100 + 20% = 120"),
}

enum class SciNotationStyle(val label: String) {
    TIMES_TEN("1.23×10⁴"),
    E_NOTATION("1.23E4"),
}

enum class DecimalSeparator(val ch: Char, val label: String) {
    DOT('.', "Dot (123.45)"),
    COMMA(',', "Comma (123,45)"),
}

enum class DigitGrouping(val sep: String, val label: String) {
    NONE("", "None"),
    SPACE(" ", "Space (1 234 567)"),
    COMMA(",", "Comma (1,234,567)"),
    DOT(".", "Dot (1.234.567)"),
    APOSTROPHE("'", "Apostrophe (1'234'567)"),
    INDIAN(",", "Indian (12,34,567)"),
}

enum class BaseNRadix(val radix: Int, val label: String, val prefix: String) {
    DEC(10, "DEC", "d"),
    HEX(16, "HEX", "h"),
    BIN(2, "BIN", "b"),
    OCT(8, "OCT", "o"),
}

data class CalcSettings(
    val angleUnit: AngleUnit = AngleUnit.DEG,
    val defaultExact: Boolean = true,
    val displayFormat: DisplayFormat = DisplayFormat.NORM1,
    val formatDigits: Int = 4, // used for FIX (0..9) and SCI (1..10)
    val fractionStyle: FractionStyle = FractionStyle.IMPROPER,
    val complexFormat: ComplexFormat = ComplexFormat.RECTANGULAR,
    val impliedMul: ImpliedMulMode = ImpliedMulMode.HIGH,
    val percentMode: PercentMode = PercentMode.ADDITIVE,
    val sciStyle: SciNotationStyle = SciNotationStyle.TIMES_TEN,
    val decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    val digitGrouping: DigitGrouping = DigitGrouping.NONE,
    val divisionSign: String = "÷",
    val multiplicationSign: String = "×",
    val autoCloseBracket: Boolean = false,
    val baseNBitWidth: Int = 32,
    val baseNSigned: Boolean = true,
    val showCalcInfo: Boolean = true,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = false,
    val displayFontSizeSp: Float = 26f,
    val skinId: String = "classwiz_dark",
)
