package com.fculate.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

data class PropertyItem(
    val name: String,
    val category: String,
    val value: Boolean,
    val detail: String = "",
)

data class NumberPropertiesReport(
    val input: String,
    val displayValue: String,
    val primeFactorization: String?,
    val divisorCount: String?,
    val properDivisorSum: String?,
    val binary: String?,
    val hex: String?,
    val properties: List<PropertyItem>,
)

/**
 * Number property analyzer covering 69 mathematical, prime, divisor, sequence,
 * base-10/binary, and floating-point predicates.
 * Uses BigInteger arithmetic, deterministic Miller-Rabin, Pollard's rho factorization,
 * Korselt's criterion, Stewart's practical-number theorem, and AST algebraic analysis.
 */
object NumberPropertiesEngine {

    private val TWO = BigInteger.valueOf(2)
    private val THREE = BigInteger.valueOf(3)
    private val FOUR = BigInteger.valueOf(4)
    private val FIVE = BigInteger.valueOf(5)
    private val SIX = BigInteger.valueOf(6)
    private val EIGHT = BigInteger.valueOf(8)
    private val TWENTY = BigInteger.valueOf(20)
    private val TWENTY_FOUR = BigInteger.valueOf(24)
    private val MAX_SAFE_INT = BigInteger.valueOf(9007199254740991L) // 2^53 - 1
    private val FACT_DIGITS = LongArray(10) { d -> (1..d).fold(1L) { a, b -> a * b } }

    fun analyze(rawInput: String, ctx: CalcContext = CalcContext()): NumberPropertiesReport {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase()

        // Special IEEE non-finite literals
        if (lower == "nan") return nonFiniteReport(trimmed, isNaN = true, isInf = false, sign = 0)
        if (lower in setOf("inf", "+inf", "infinity", "+infinity", "∞", "+∞")) {
            return nonFiniteReport(trimmed, isNaN = false, isInf = true, sign = 1)
        }
        if (lower in setOf("-inf", "-infinity", "−inf", "−infinity", "-∞", "−∞")) {
            return nonFiniteReport(trimmed, isNaN = false, isInf = true, sign = -1)
        }

        val ast = ExprParser.parse(trimmed, ctx.settings.impliedMul == ImpliedMulMode.HIGH)
        val num = Evaluator.eval(ast, ctx, emptyMap(), 0).scalar().cleaned()
        val displayVal = Formatter.formatExact(num.v(), ctx.settings)

        // Core classification
        val isReal = num.isReal
        val isZero = num.isZero
        val isPositive = isReal && num.reBig.signum() > 0
        val isNegative = isReal && num.reBig.signum() < 0
        val isNonNegative = isReal && num.reBig.signum() >= 0
        val isNonPositive = isReal && num.reBig.signum() <= 0
        val isImaginary = !isReal && num.reBig.abs() < BigDecimal.ONE.scaleByPowerOfTen(-40)
        val isComplex = true

        val intVal: BigInteger? = if (isReal) extractExactInteger(num) else null
        val isInteger = intVal != null
        val isWhole = intVal != null && intVal.signum() >= 0
        val isNatural = intVal != null && intVal.signum() > 0
        val isEven = intVal != null && !intVal.testBit(0)
        val isOdd = intVal != null && intVal.testBit(0)
        val isSafeInt = intVal != null && intVal.abs() <= MAX_SAFE_INT

        // Rational / Irrational / Algebraic / Transcendental provenance analysis
        val (isRational, isAlgebraic) = classifyAlgebraic(ast, num, intVal)
        val isIrrational = isReal && !isRational
        val isTranscendental = !isAlgebraic

        // Positive integer factorization (exact via trial + Pollard's rho up to ~18+ digits, plus primality for arbitrary size)
        val posInt = if (intVal != null && intVal.signum() > 0) intVal else null
        val factors: Map<BigInteger, Int>? = posInt?.let { factorize(it) }

        // Primes & Factorization
        val isPrime = posInt != null && isPrimeBig(posInt)
        val isComposite = posInt != null && posInt >= FOUR && !isPrime
        val totalOmega = factors?.values?.sum() ?: 0
        val distinctOmega = factors?.size ?: 0
        val isSemiprime = factors != null && posInt != null && posInt >= FOUR && totalOmega == 2
        val isSphenic = factors != null && totalOmega == 3 && distinctOmega == 3
        val isSquareFree = posInt != null && (posInt == BigInteger.ONE || (factors != null && factors.values.all { it == 1 }))
        val isPowerful = posInt != null && (posInt == BigInteger.ONE || (factors != null && factors.values.all { it >= 2 }))
        val isPerfectPower = isPerfectPowerInt(posInt, factors)
        val isAchilles = isPowerful && posInt != null && posInt > BigInteger.ONE && !isPerfectPower
        val isTwinPrime = isPrime && posInt != null && (isPrimeBig(posInt.subtract(TWO)) || isPrimeBig(posInt.add(TWO)))
        val isMersennePrime = isPrime && posInt != null && isPowerOfTwoBig(posInt.add(BigInteger.ONE))
        val isFermatPrime = isPrime && posInt != null && isFermatPrimeBig(posInt)
        val isSophieGermain = isPrime && posInt != null && isPrimeBig(posInt.multiply(TWO).add(BigInteger.ONE))
        val isSafePrime = isPrime && posInt != null && posInt >= FIVE && isPrimeBig(posInt.subtract(BigInteger.ONE).shiftRight(1))
        val isCarmichael = isComposite && posInt != null && factors != null && isSquareFree && distinctOmega >= 3 &&
            factors.keys.all { p -> posInt.subtract(BigInteger.ONE).mod(p.subtract(BigInteger.ONE)) == BigInteger.ZERO }

        // Divisor-sum properties
        val sigmaN: BigInteger? = if (posInt != null && factors != null) divisorSum(factors) else null
        val properSum: BigInteger? = if (posInt != null && sigmaN != null) sigmaN.subtract(posInt) else null
        val divCount: BigInteger? = factors?.values?.fold(BigInteger.ONE) { acc, e -> acc.multiply(BigInteger.valueOf((e + 1).toLong())) }
        val isPerfect = posInt != null && properSum != null && posInt > BigInteger.ONE && properSum == posInt
        val isAbundant = posInt != null && properSum != null && properSum > posInt
        val isDeficient = posInt != null && properSum != null && properSum < posInt
        val isWeird = isAbundant && posInt != null && factors != null && !isSemiperfect(posInt, factors)
        val isPractical = posInt != null && factors != null && isPracticalInt(posInt, factors)

        // Powers, figurate & sequences
        val isSquare = intVal != null && intVal.signum() >= 0 && exactIntSqrt(intVal) != null
        val isCube = intVal != null && exactIntCbrt(intVal.abs()) != null
        val isPowerOfTwo = posInt != null && isPowerOfTwoBig(posInt)
        val isTriangular = intVal != null && intVal.signum() >= 0 && exactIntSqrt(intVal.multiply(EIGHT).add(BigInteger.ONE)) != null
        val isPentagonal = intVal != null && intVal.signum() >= 0 && isPentagonalInt(intVal)
        val isHexagonal = intVal != null && intVal.signum() >= 0 && isHexagonalInt(intVal)
        val isTetrahedral = intVal != null && intVal.signum() >= 0 && isTetrahedralInt(intVal)
        val isFibonacci = intVal != null && intVal.signum() >= 0 && isFibonacciInt(intVal)
        val isLucas = posInt != null && isLucasInt(posInt)
        val isCatalan = posInt != null && isCatalanInt(posInt)
        val isFactorial = posInt != null && isFactorialInt(posInt)
        val isPronic = intVal != null && intVal.signum() >= 0 && exactIntSqrt(intVal.multiply(FOUR).add(BigInteger.ONE)) != null

        // Base-10 digit & binary recreational properties
        val nonNeg = if (intVal != null && intVal.signum() >= 0) intVal else null
        val digitsStr = nonNeg?.toString()
        val isPalindrome = digitsStr != null && digitsStr == digitsStr.reversed()
        val isRepdigit = digitsStr != null && digitsStr.all { it == digitsStr[0] }
        val isArmstrong = nonNeg != null && digitsStr != null && isArmstrongInt(nonNeg, digitsStr)
        val isHarshad = posInt != null && digitsStr != null && posInt.mod(BigInteger.valueOf(digitsStr.sumOf { (it - '0').toLong() })) == BigInteger.ZERO
        val isHappy = posInt != null && isHappyInt(posInt)
        val isStrong = posInt != null && digitsStr != null && isStrongInt(posInt, digitsStr)
        val isAutomorphic = nonNeg != null && digitsStr != null && nonNeg.multiply(nonNeg).toString().endsWith(digitsStr)
        val isKaprekar = posInt != null && isKaprekarInt(posInt)
        val isEmirp = isPrime && digitsStr != null && digitsStr != digitsStr.reversed() && isPrimeBig(BigInteger(digitsStr.reversed()))
        val isSmith = isComposite && posInt != null && digitsStr != null && factors != null && isSmithInt(digitsStr, factors)
        val isDisarium = nonNeg != null && digitsStr != null && isDisariumInt(nonNeg, digitsStr)
        val isNeon = nonNeg != null && nonNeg <= BigInteger.valueOf(9) && nonNeg.multiply(nonNeg).toString().sumOf { it - '0' }.toLong() == nonNeg.toLong()
        val isDuck = posInt != null && digitsStr != null && digitsStr.drop(1).contains('0')
        val isSpy = posInt != null && digitsStr != null && isSpyInt(digitsStr)
        val isUgly = posInt != null && isUglyInt(posInt)
        val isEvil = nonNeg != null && nonNeg.bitCount() % 2 == 0
        val isOdious = nonNeg != null && nonNeg.bitCount() % 2 == 1

        val factorStr = when {
            posInt == null -> null
            posInt == BigInteger.ONE -> "1 (unit)"
            factors == null -> if (isPrime) "$posInt (prime)" else "Composite (large)"
            else -> factors.entries.sortedBy { it.key }.joinToString(" × ") { (p, e) ->
                if (e == 1) p.toString() else "$p${Formatter.toSuperscript(e.toString())}"
            }
        }

        val props = listOf(
            // Group 1: Sign & Parity
            PropertyItem("isPositive", "Sign & Parity", isPositive, if (isPositive) "x > 0" else ""),
            PropertyItem("isNegative", "Sign & Parity", isNegative, if (isNegative) "x < 0" else ""),
            PropertyItem("isZero", "Sign & Parity", isZero),
            PropertyItem("isNonNegative", "Sign & Parity", isNonNegative, if (isNonNegative) "x ≥ 0" else ""),
            PropertyItem("isNonPositive", "Sign & Parity", isNonPositive, if (isNonPositive) "x ≤ 0" else ""),
            PropertyItem("isEven", "Sign & Parity", isEven, if (isEven) "2k" else ""),
            PropertyItem("isOdd", "Sign & Parity", isOdd, if (isOdd) "2k + 1" else ""),

            // Group 2: Number Sets
            PropertyItem("isNatural", "Number Sets", isNatural, "ℕ = {1, 2, 3, …}"),
            PropertyItem("isWhole", "Number Sets", isWhole, "ℕ₀ = {0, 1, 2, …}"),
            PropertyItem("isInteger", "Number Sets", isInteger, "ℤ"),
            PropertyItem("isRational", "Number Sets", isRational, "ℚ (p/q)"),
            PropertyItem("isIrrational", "Number Sets", isIrrational, "ℝ \\ ℚ"),
            PropertyItem("isReal", "Number Sets", isReal, "ℝ"),
            PropertyItem("isImaginary", "Number Sets", isImaginary, "bi, b ≠ 0"),
            PropertyItem("isComplex", "Number Sets", isComplex, "ℂ"),
            PropertyItem("isAlgebraic", "Number Sets", isAlgebraic, "Root of poly ∈ ℤ[x]"),
            PropertyItem("isTranscendental", "Number Sets", isTranscendental, "Not algebraic"),

            // Group 3: Primes & Factors
            PropertyItem("isPrime", "Primes & Factors", isPrime, if (isPrime) "Divisors: 1 and $posInt" else ""),
            PropertyItem("isComposite", "Primes & Factors", isComposite, if (isComposite && factorStr != null) factorStr else ""),
            PropertyItem("isSemiprime", "Primes & Factors", isSemiprime, "Product of 2 primes"),
            PropertyItem("isSphenic", "Primes & Factors", isSphenic, "Product of 3 distinct primes"),
            PropertyItem("isSquareFree", "Primes & Factors", isSquareFree, "No squared prime factor"),
            PropertyItem("isPowerful", "Primes & Factors", isPowerful, "Every prime p has p² | n"),
            PropertyItem("isAchilles", "Primes & Factors", isAchilles, "Powerful, not a perfect power"),
            PropertyItem("isTwinPrime", "Primes & Factors", isTwinPrime, "p and p±2 both prime"),
            PropertyItem("isMersennePrime", "Primes & Factors", isMersennePrime, "Prime of form 2ᵖ − 1"),
            PropertyItem("isFermatPrime", "Primes & Factors", isFermatPrime, "Prime of form 2^(2ᵏ) + 1"),
            PropertyItem("isSophieGermainPrime", "Primes & Factors", isSophieGermain, "p and 2p + 1 both prime"),
            PropertyItem("isSafePrime", "Primes & Factors", isSafePrime, "p and (p − 1)/2 both prime"),
            PropertyItem("isCarmichael", "Primes & Factors", isCarmichael, "Korselt: composite, square-free, (p−1)|(n−1)"),

            // Group 4: Divisor Sums
            PropertyItem("isPerfect", "Divisor Sums", isPerfect, if (properSum != null) "s(n) = $properSum" else ""),
            PropertyItem("isAbundant", "Divisor Sums", isAbundant, if (properSum != null) "s(n) = $properSum > $posInt" else ""),
            PropertyItem("isDeficient", "Divisor Sums", isDeficient, if (properSum != null) "s(n) = $properSum < $posInt" else ""),
            PropertyItem("isWeird", "Divisor Sums", isWeird, "Abundant & not semiperfect"),
            PropertyItem("isPractical", "Divisor Sums", isPractical, "Every m ≤ n is a sum of distinct divisors"),

            // Group 5: Powers & Sequences
            PropertyItem("isSquare", "Powers & Sequences", isSquare, if (isSquare && intVal != null) "${exactIntSqrt(intVal)}²" else ""),
            PropertyItem("isCube", "Powers & Sequences", isCube, if (isCube && intVal != null) "${if (intVal.signum() < 0) "−" else ""}${exactIntCbrt(intVal.abs())}³" else ""),
            PropertyItem("isPerfectPower", "Powers & Sequences", isPerfectPower, "mᵏ with k ≥ 2"),
            PropertyItem("isPowerOfTwo", "Powers & Sequences", isPowerOfTwo, if (isPowerOfTwo && posInt != null) "2^${posInt.bitLength() - 1}" else ""),
            PropertyItem("isTriangular", "Powers & Sequences", isTriangular, "k(k+1)/2"),
            PropertyItem("isPentagonal", "Powers & Sequences", isPentagonal, "k(3k−1)/2"),
            PropertyItem("isHexagonal", "Powers & Sequences", isHexagonal, "k(2k−1)"),
            PropertyItem("isTetrahedral", "Powers & Sequences", isTetrahedral, "k(k+1)(k+2)/6"),
            PropertyItem("isFibonacci", "Powers & Sequences", isFibonacci, "Fₙ sequence"),
            PropertyItem("isLucas", "Powers & Sequences", isLucas, "Lₙ sequence (2, 1, 3, 4, 7…)"),
            PropertyItem("isCatalan", "Powers & Sequences", isCatalan, "Cₙ = (2n)!/(n!(n+1)!)"),
            PropertyItem("isFactorial", "Powers & Sequences", isFactorial, "k!"),
            PropertyItem("isPronic", "Powers & Sequences", isPronic, "k(k+1)"),

            // Group 6: Digit & Binary
            PropertyItem("isPalindrome", "Digit & Binary", isPalindrome, "Reads same forwards & backwards"),
            PropertyItem("isRepdigit", "Digit & Binary", isRepdigit, "All base-10 digits identical"),
            PropertyItem("isArmstrong", "Digit & Binary", isArmstrong, "Sum of d^len = n"),
            PropertyItem("isHarshad", "Digit & Binary", isHarshad, "Divisible by sum of digits"),
            PropertyItem("isHappy", "Digit & Binary", isHappy, "Iterated sum of digit² reaches 1"),
            PropertyItem("isStrong", "Digit & Binary", isStrong, "Sum of digit factorials = n"),
            PropertyItem("isAutomorphic", "Digit & Binary", isAutomorphic, "n² ends with n"),
            PropertyItem("isKaprekar", "Digit & Binary", isKaprekar, "n² splits into parts summing to n"),
            PropertyItem("isEmirp", "Digit & Binary", isEmirp, "Non-palindromic prime whose reverse is prime"),
            PropertyItem("isSmith", "Digit & Binary", isSmith, "Composite: digit sum = prime-factor digit sum"),
            PropertyItem("isDisarium", "Digit & Binary", isDisarium, "Sum of dᵢ^i = n"),
            PropertyItem("isNeon", "Digit & Binary", isNeon, "Digit sum of n² equals n"),
            PropertyItem("isDuck", "Digit & Binary", isDuck, "Contains non-leading zero"),
            PropertyItem("isSpy", "Digit & Binary", isSpy, "Sum of digits = product of digits"),
            PropertyItem("isUgly", "Digit & Binary", isUgly, "Only prime factors 2, 3, 5"),
            PropertyItem("isEvil", "Digit & Binary", isEvil, if (nonNeg != null) "Binary popcount = ${nonNeg.bitCount()} (even)" else ""),
            PropertyItem("isOdious", "Digit & Binary", isOdious, if (nonNeg != null) "Binary popcount = ${nonNeg.bitCount()} (odd)" else ""),

            // Group 7: Floating & Bounds
            PropertyItem("isFinite", "Floating & Bounds", true),
            PropertyItem("isInfinite", "Floating & Bounds", false),
            PropertyItem("isNaN", "Floating & Bounds", false),
            PropertyItem("isSafeInteger", "Floating & Bounds", isSafeInt, "|n| ≤ 2⁵³ − 1"),
        )

        return NumberPropertiesReport(
            input = trimmed,
            displayValue = displayVal,
            primeFactorization = factorStr,
            divisorCount = divCount?.toString(),
            properDivisorSum = properSum?.toString(),
            binary = if (nonNeg != null && nonNeg.bitLength() <= 64) nonNeg.toString(2) else null,
            hex = if (nonNeg != null && nonNeg.bitLength() <= 64) "0x" + nonNeg.toString(16).uppercase() else null,
            properties = props,
        )
    }

    private fun nonFiniteReport(raw: String, isNaN: Boolean, isInf: Boolean, sign: Int): NumberPropertiesReport {
        val label = when {
            isNaN -> "NaN"
            sign > 0 -> "+∞"
            else -> "−∞"
        }
        val names = listOf(
            "isPositive" to ("Sign & Parity" to (isInf && sign > 0)),
            "isNegative" to ("Sign & Parity" to (isInf && sign < 0)),
            "isZero" to ("Sign & Parity" to false),
            "isNonNegative" to ("Sign & Parity" to (isInf && sign > 0)),
            "isNonPositive" to ("Sign & Parity" to (isInf && sign < 0)),
            "isEven" to ("Sign & Parity" to false),
            "isOdd" to ("Sign & Parity" to false),
            "isNatural" to ("Number Sets" to false),
            "isWhole" to ("Number Sets" to false),
            "isInteger" to ("Number Sets" to false),
            "isRational" to ("Number Sets" to false),
            "isIrrational" to ("Number Sets" to false),
            "isReal" to ("Number Sets" to false),
            "isImaginary" to ("Number Sets" to false),
            "isComplex" to ("Number Sets" to false),
            "isAlgebraic" to ("Number Sets" to false),
            "isTranscendental" to ("Number Sets" to false),
            "isPrime" to ("Primes & Factors" to false),
            "isComposite" to ("Primes & Factors" to false),
            "isSemiprime" to ("Primes & Factors" to false),
            "isSphenic" to ("Primes & Factors" to false),
            "isSquareFree" to ("Primes & Factors" to false),
            "isPowerful" to ("Primes & Factors" to false),
            "isAchilles" to ("Primes & Factors" to false),
            "isTwinPrime" to ("Primes & Factors" to false),
            "isMersennePrime" to ("Primes & Factors" to false),
            "isFermatPrime" to ("Primes & Factors" to false),
            "isSophieGermainPrime" to ("Primes & Factors" to false),
            "isSafePrime" to ("Primes & Factors" to false),
            "isCarmichael" to ("Primes & Factors" to false),
            "isPerfect" to ("Divisor Sums" to false),
            "isAbundant" to ("Divisor Sums" to false),
            "isDeficient" to ("Divisor Sums" to false),
            "isWeird" to ("Divisor Sums" to false),
            "isPractical" to ("Divisor Sums" to false),
            "isSquare" to ("Powers & Sequences" to false),
            "isCube" to ("Powers & Sequences" to false),
            "isPerfectPower" to ("Powers & Sequences" to false),
            "isPowerOfTwo" to ("Powers & Sequences" to false),
            "isTriangular" to ("Powers & Sequences" to false),
            "isPentagonal" to ("Powers & Sequences" to false),
            "isHexagonal" to ("Powers & Sequences" to false),
            "isTetrahedral" to ("Powers & Sequences" to false),
            "isFibonacci" to ("Powers & Sequences" to false),
            "isLucas" to ("Powers & Sequences" to false),
            "isCatalan" to ("Powers & Sequences" to false),
            "isFactorial" to ("Powers & Sequences" to false),
            "isPronic" to ("Powers & Sequences" to false),
            "isPalindrome" to ("Digit & Binary" to false),
            "isRepdigit" to ("Digit & Binary" to false),
            "isArmstrong" to ("Digit & Binary" to false),
            "isHarshad" to ("Digit & Binary" to false),
            "isHappy" to ("Digit & Binary" to false),
            "isStrong" to ("Digit & Binary" to false),
            "isAutomorphic" to ("Digit & Binary" to false),
            "isKaprekar" to ("Digit & Binary" to false),
            "isEmirp" to ("Digit & Binary" to false),
            "isSmith" to ("Digit & Binary" to false),
            "isDisarium" to ("Digit & Binary" to false),
            "isNeon" to ("Digit & Binary" to false),
            "isDuck" to ("Digit & Binary" to false),
            "isSpy" to ("Digit & Binary" to false),
            "isUgly" to ("Digit & Binary" to false),
            "isEvil" to ("Digit & Binary" to false),
            "isOdious" to ("Digit & Binary" to false),
            "isFinite" to ("Floating & Bounds" to false),
            "isInfinite" to ("Floating & Bounds" to isInf),
            "isNaN" to ("Floating & Bounds" to isNaN),
            "isSafeInteger" to ("Floating & Bounds" to false),
        )
        return NumberPropertiesReport(
            input = raw,
            displayValue = label,
            primeFactorization = null,
            divisorCount = null,
            properDivisorSum = null,
            binary = null,
            hex = null,
            properties = names.map { (n, p) -> PropertyItem(n, p.first, p.second) },
        )
    }

    private fun extractExactInteger(n: Num): BigInteger? {
        if (!n.isReal) return null
        if (n.exact != null) return if (n.exact.isInteger) n.exact.num else null
        val rounded = n.reBig.setScale(0, RoundingMode.HALF_EVEN)
        val tol = n.reBig.abs().max(BigDecimal.ONE).multiply(BigDecimal.ONE.scaleByPowerOfTen(-40), BigMath.MC)
        return if (n.reBig.subtract(rounded).abs() <= tol) rounded.toBigIntegerExact() else null
    }

    /** Returns Pair(isRational, isAlgebraic) using exact Rational shadow + AST transcendental/algebraic detection. */
    private fun classifyAlgebraic(ast: Expr, num: Num, intVal: BigInteger?): Pair<Boolean, Boolean> {
        if (intVal != null) return true to true
        if (num.isReal && num.exact != null) return true to true
        // If real and equals a tiny rational via exact trig (like sin(30)=1/2), exact is already set!
        val hasTransc = containsTranscendental(ast)
        val hasRadical = containsAlgebraicIrrational(ast)
        if (!num.isReal) {
            return false to !hasTransc
        }
        if (hasTransc) return false to false
        if (hasRadical) {
            // Could still simplify to rational (e.g. sqrt(4)), which exact != null already handled!
            return false to true
        }
        // Pure arithmetic expression without transcendentals or irrational roots is rational & algebraic
        return true to true
    }

    private fun containsTranscendental(e: Expr): Boolean = when (e) {
        is Expr.Ident -> e.name in setOf("pi", "PI", "e")
        is Expr.Call -> e.name in setOf("sin", "cos", "tan", "csc", "sec", "cot", "asin", "acos", "atan", "acot", "sinh", "cosh", "tanh", "asinh", "acosh", "atanh", "ln", "log", "log10", "log2", "logBase", "exp", "gamma", "Gamma") ||
            e.args.any { containsTranscendental(it) }
        is Expr.Unary -> containsTranscendental(e.inner)
        is Expr.Postfix -> containsTranscendental(e.inner)
        is Expr.Binary -> containsTranscendental(e.left) || containsTranscendental(e.right)
        else -> false
    }

    private fun containsAlgebraicIrrational(e: Expr): Boolean = when (e) {
        is Expr.Call -> e.name in setOf("sqrt", "cbrt", "nthRoot") || e.args.any { containsAlgebraicIrrational(it) }
        is Expr.Binary -> e.op == "^" || containsAlgebraicIrrational(e.left) || containsAlgebraicIrrational(e.right)
        is Expr.Unary -> containsAlgebraicIrrational(e.inner)
        is Expr.Postfix -> containsAlgebraicIrrational(e.inner)
        else -> false
    }

    // ---------- Exact BigInteger Primality & Factorization ----------

    fun isPrimeBig(n: BigInteger): Boolean {
        if (n < TWO) return false
        if (n == TWO || n == THREE) return true
        if (!n.testBit(0)) return false
        // Small trial division
        val small = intArrayOf(3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43, 47, 53)
        for (p in small) {
            val bp = BigInteger.valueOf(p.toLong())
            if (n == bp) return true
            if (n.mod(bp) == BigInteger.ZERO) return false
        }
        // Deterministic Miller-Rabin for all n < 3.3e24 using first 12 primes, + probabilistic fallback above
        val witnesses = intArrayOf(2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37)
        val nMinus1 = n.subtract(BigInteger.ONE)
        val s = nMinus1.lowestSetBit
        val d = nMinus1.shiftRight(s)
        for (w in witnesses) {
            val a = BigInteger.valueOf(w.toLong())
            if (a >= n) break
            var x = a.modPow(d, n)
            if (x == BigInteger.ONE || x == nMinus1) continue
            var composite = true
            for (r in 1 until s) {
                x = x.multiply(x).mod(n)
                if (x == nMinus1) { composite = false; break }
            }
            if (composite) return false
        }
        return if (n.bitLength() <= 64) true else n.isProbablePrime(40)
    }

    /** Returns full prime factorization map (p -> exponent), or null if n is too large to factor cleanly. */
    fun factorize(n0: BigInteger): Map<BigInteger, Int>? {
        if (n0 <= BigInteger.ONE) return emptyMap()
        if (n0.bitLength() > 96) {
            // Still factor out small primes & check if remaining is prime
            return if (isPrimeBig(n0)) mapOf(n0 to 1) else null
        }
        val map = sortedMapOf<BigInteger, Int>()
        var n = n0
        // Trial division up to 1000
        var d = 2L
        while (d <= 1000L && BigInteger.valueOf(d * d) <= n) {
            val bd = BigInteger.valueOf(d)
            while (n.mod(bd) == BigInteger.ZERO) {
                map[bd] = (map[bd] ?: 0) + 1
                n = n.divide(bd)
            }
            d += if (d == 2L) 1L else 2L
        }
        if (n > BigInteger.ONE) {
            val queue = ArrayDeque<BigInteger>()
            queue.addLast(n)
            var guard = 0
            while (queue.isNotEmpty() && guard++ < 256) {
                val cur = queue.removeFirst()
                if (cur == BigInteger.ONE) continue
                if (isPrimeBig(cur)) {
                    map[cur] = (map[cur] ?: 0) + 1
                } else {
                    val f = pollardRho(cur) ?: return null
                    queue.addLast(f)
                    queue.addLast(cur.divide(f))
                }
            }
            if (queue.isNotEmpty()) return null
        }
        return map
    }

    private fun pollardRho(n: BigInteger): BigInteger? {
        if (!n.testBit(0)) return TWO
        for (cVal in 1L..25L) {
            val c = BigInteger.valueOf(cVal)
            var x = TWO
            var y = TWO
            var d = BigInteger.ONE
            var steps = 0
            while (d == BigInteger.ONE && steps++ < 40_000) {
                x = x.multiply(x).add(c).mod(n)
                y = y.multiply(y).add(c).mod(n)
                y = y.multiply(y).add(c).mod(n)
                d = x.subtract(y).abs().gcd(n)
            }
            if (d > BigInteger.ONE && d < n) return d
        }
        return null
    }

    private fun divisorSum(factors: Map<BigInteger, Int>): BigInteger {
        var acc = BigInteger.ONE
        for ((p, e) in factors) {
            val num = p.pow(e + 1).subtract(BigInteger.ONE)
            val den = p.subtract(BigInteger.ONE)
            acc = acc.multiply(num.divide(den))
        }
        return acc
    }

    /** Exact subset-sum check for semiperfect numbers (used by isWeird). */
    private fun isSemiperfect(n: BigInteger, factors: Map<BigInteger, Int>): Boolean {
        if (n > BigInteger.valueOf(1_000_000L)) return false
        val target = n.toInt()
        val divs = mutableListOf(1)
        for ((pBig, e) in factors) {
            val p = pBig.toInt()
            val cur = divs.toList()
            var mult = 1
            repeat(e) {
                mult *= p
                for (x in cur) divs += x * mult
            }
        }
        val proper = divs.filter { it < target }.sortedDescending()
        val dp = BooleanArray(target + 1)
        dp[0] = true
        for (d in proper) {
            for (s in target downTo d) {
                if (dp[s - d]) dp[s] = true
            }
            if (dp[target]) return true
        }
        return dp[target]
    }

    /** Stewart's theorem: n is practical iff n=1 or every prime factor p_i <= 1 + sigma(prod_{j<i} p_j^e_j). */
    private fun isPracticalInt(n: BigInteger, factors: Map<BigInteger, Int>): Boolean {
        if (n == BigInteger.ONE) return true
        if (n.testBit(0)) return false // all practical numbers > 1 are even
        var runningSigma = BigInteger.ONE
        for ((p, e) in factors.entries.sortedBy { it.key }) {
            if (p > runningSigma.add(BigInteger.ONE)) return false
            val factorSum = p.pow(e + 1).subtract(BigInteger.ONE).divide(p.subtract(BigInteger.ONE))
            runningSigma = runningSigma.multiply(factorSum)
        }
        return true
    }

    private fun isPowerOfTwoBig(n: BigInteger): Boolean = n.signum() > 0 && n.and(n.subtract(BigInteger.ONE)) == BigInteger.ZERO

    private fun isFermatPrimeBig(p: BigInteger): Boolean {
        val m = p.subtract(BigInteger.ONE)
        if (!isPowerOfTwoBig(m)) return false
        val exp = m.bitLength() - 1
        return exp > 0 && (exp and (exp - 1)) == 0
    }

    private fun isPerfectPowerInt(n: BigInteger?, factors: Map<BigInteger, Int>?): Boolean {
        if (n == null) return false
        if (n == BigInteger.ONE) return true
        if (factors != null && factors.isNotEmpty()) {
            val g = factors.values.reduce { a, b -> gcdInt(a, b) }
            return g >= 2
        }
        return false
    }

    private fun gcdInt(a: Int, b: Int): Int {
        var x = a; var y = b
        while (y != 0) { val t = x % y; x = y; y = t }
        return x
    }

    fun exactIntSqrt(n: BigInteger): BigInteger? {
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

    private fun exactIntCbrt(n: BigInteger): BigInteger? {
        if (n.signum() < 0) return null
        if (n == BigInteger.ZERO || n == BigInteger.ONE) return n
        var x = BigInteger.ONE.shiftLeft((n.bitLength() + 2) / 3)
        while (true) {
            val x2 = x.multiply(x)
            val y = x.multiply(TWO).add(n.divide(x2)).divide(THREE)
            if (y >= x) break
            x = y
        }
        return if (x.pow(3) == n) x else null
    }

    private fun isPentagonalInt(n: BigInteger): Boolean {
        val s = exactIntSqrt(n.multiply(TWENTY_FOUR).add(BigInteger.ONE)) ?: return false
        return s.add(BigInteger.ONE).mod(SIX) == BigInteger.ZERO
    }

    private fun isHexagonalInt(n: BigInteger): Boolean {
        val s = exactIntSqrt(n.multiply(EIGHT).add(BigInteger.ONE)) ?: return false
        return s.add(BigInteger.ONE).mod(FOUR) == BigInteger.ZERO
    }

    private fun isTetrahedralInt(n: BigInteger): Boolean {
        if (n == BigInteger.ZERO) return true
        val target = n.multiply(SIX)
        var lo = BigInteger.ONE
        var hi = exactIntCbrt(target) ?: BigInteger.ONE.shiftLeft((target.bitLength() + 2) / 3)
        hi = hi.add(TWO)
        while (lo <= hi) {
            val mid = lo.add(hi).shiftRight(1)
            val prod = mid.multiply(mid.add(BigInteger.ONE)).multiply(mid.add(TWO))
            val cmp = prod.compareTo(target)
            when {
                cmp == 0 -> return true
                cmp < 0 -> lo = mid.add(BigInteger.ONE)
                else -> hi = mid.subtract(BigInteger.ONE)
            }
        }
        return false
    }

    private fun isFibonacciInt(n: BigInteger): Boolean {
        val fiveN2 = n.multiply(n).multiply(FIVE)
        return exactIntSqrt(fiveN2.add(FOUR)) != null || exactIntSqrt(fiveN2.subtract(FOUR)) != null
    }

    private fun isLucasInt(n: BigInteger): Boolean {
        val fiveN2 = n.multiply(n).multiply(FIVE)
        if (exactIntSqrt(fiveN2.add(TWENTY)) == null && exactIntSqrt(fiveN2.subtract(TWENTY)) == null) return false
        // Verify directly via Lucas sequence 2, 1, 3, 4, 7, 11...
        if (n == BigInteger.ONE || n == TWO) return true
        var a = TWO; var b = BigInteger.ONE
        while (b < n) { val t = a.add(b); a = b; b = t }
        return b == n
    }

    private fun isCatalanInt(n: BigInteger): Boolean {
        var c = BigInteger.ONE
        var k = 0L
        while (c < n && k < 2000L) {
            c = c.multiply(BigInteger.valueOf(2 * (2 * k + 1))).divide(BigInteger.valueOf(k + 2))
            k++
        }
        return c == n
    }

    private fun isFactorialInt(n: BigInteger): Boolean {
        var f = BigInteger.ONE
        var k = 1L
        while (f < n && k < 5000L) {
            k++
            f = f.multiply(BigInteger.valueOf(k))
        }
        return f == n
    }

    private fun isArmstrongInt(n: BigInteger, digits: String): Boolean {
        val len = digits.length
        var sum = BigInteger.ZERO
        for (ch in digits) {
            sum = sum.add(BigInteger.valueOf((ch - '0').toLong()).pow(len))
            if (sum > n) return false
        }
        return sum == n
    }

    private fun isHappyInt(n: BigInteger): Boolean {
        var cur = n
        val seen = HashSet<BigInteger>()
        while (cur != BigInteger.ONE && seen.add(cur)) {
            var next = 0L
            for (ch in cur.toString()) { val d = (ch - '0').toLong(); next += d * d }
            cur = BigInteger.valueOf(next)
        }
        return cur == BigInteger.ONE
    }

    private fun isStrongInt(n: BigInteger, digits: String): Boolean {
        if (digits.length > 8) return false // largest factorion is 40585
        var sum = 0L
        for (ch in digits) sum += FACT_DIGITS[ch - '0']
        return BigInteger.valueOf(sum) == n
    }

    private fun isKaprekarInt(n: BigInteger): Boolean {
        if (n == BigInteger.ONE) return true
        val sq = n.multiply(n).toString()
        for (split in 1 until sq.length) {
            val left = BigInteger(sq.substring(0, split))
            val right = BigInteger(sq.substring(split))
            if (right.signum() > 0 && left.add(right) == n) return true
        }
        return false
    }

    private fun isSmithInt(digits: String, factors: Map<BigInteger, Int>): Boolean {
        val dSum = digits.sumOf { (it - '0').toLong() }
        var pSum = 0L
        for ((p, e) in factors) {
            pSum += p.toString().sumOf { (it - '0').toLong() } * e
        }
        return dSum == pSum
    }

    private fun isDisariumInt(n: BigInteger, digits: String): Boolean {
        var sum = BigInteger.ZERO
        for (i in digits.indices) {
            sum = sum.add(BigInteger.valueOf((digits[i] - '0').toLong()).pow(i + 1))
            if (sum > n) return false
        }
        return sum == n
    }

    private fun isSpyInt(digits: String): Boolean {
        var sum = 0L
        var prod = 1L
        for (ch in digits) {
            val d = (ch - '0').toLong()
            sum += d
            prod *= d
            if (prod == 0L && sum > 0L) return false
        }
        return sum == prod
    }

    private fun isUglyInt(n0: BigInteger): Boolean {
        var n = n0
        for (p in listOf(TWO, THREE, FIVE)) {
            while (n.mod(p) == BigInteger.ZERO) n = n.divide(p)
        }
        return n == BigInteger.ONE
    }
}
