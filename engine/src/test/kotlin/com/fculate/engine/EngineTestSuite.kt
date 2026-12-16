package com.fculate.engine

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class EngineTestSuite {

    private fun eval(expr: String, settings: CalcSettings = CalcSettings()): EvalOutput =
        Evaluator.evaluate(expr, CalcContext(settings))

    private fun evalNum(expr: String, settings: CalcSettings = CalcSettings()): Double =
        eval(expr, settings).value!!.scalar().re

    @Test
    fun exactRationalArithmetic() {
        assertEquals("1/2", eval("1/3 + 1/6").exactText)
        assertEquals("8/27", eval("(2/3)^3").exactText)
        assertEquals("3/10", eval("0.1 + 0.2").exactText)
        assertEquals("0.3", eval("0.1 + 0.2").decimalText)
        assertEquals("1 1/2", eval("3/2", CalcSettings(fractionStyle = FractionStyle.MIXED)).exactText)
        assertEquals("3628800", eval("10!").exactText)
        assertEquals("120", eval("10 nCr 3").exactText)
        assertEquals("60", eval("5 nPr 3").exactText)
    }

    @Test
    fun trigAndExactSurdsAndPi() {
        assertEquals("1/2", eval("sin(30)").exactText)
        assertEquals("√3/2", eval("cos(30)").exactText)
        assertEquals("√2/2", eval("sin(45)").exactText)
        assertEquals("1", eval("tan(45)").exactText)
        assertEquals("1/2", eval("sin(π/6)", CalcSettings(angleUnit = AngleUnit.RAD)).exactText)
        assertEquals("π/6", eval("asin(1/2)", CalcSettings(angleUnit = AngleUnit.RAD)).exactText)
        assertEquals("30", eval("asin(1/2)", CalcSettings(angleUnit = AngleUnit.DEG)).exactText)
        assertEquals("45", eval("acot(1)", CalcSettings(angleUnit = AngleUnit.DEG)).exactText)
        assertEquals("√2", eval("sqrt(2)").exactText)
        assertEquals("2√3", eval("sqrt(12)").exactText)
    }

    @Test
    fun impliedMulAndPercentModes() {
        // High precedence: 1/2π = 1/(2π)
        val high = evalNum("1/2π", CalcSettings(impliedMul = ImpliedMulMode.HIGH))
        assertEquals(1.0 / (2.0 * Math.PI), high, 1e-12)
        // Equal precedence: 1/2π = (1/2)π
        val eq = evalNum("1/2π", CalcSettings(impliedMul = ImpliedMulMode.EQUAL))
        assertEquals(0.5 * Math.PI, eq, 1e-12)

        assertEquals(120.0, evalNum("100 + 20%", CalcSettings(percentMode = PercentMode.ADDITIVE)), 1e-12)
        assertEquals(100.2, evalNum("100 + 20%", CalcSettings(percentMode = PercentMode.FRACTIONAL)), 1e-12)
    }

    @Test
    fun complexAndPolarAndDms() {
        val c1 = eval("(1+i)^2").value!!.scalar()
        assertEquals(0.0, c1.re, 1e-12)
        assertEquals(2.0, c1.im, 1e-12)
        assertEquals("2i", eval("(1+i)^2").exactText)

        val euler = eval("e^(i*π)").value!!.scalar()
        assertEquals(-1.0, euler.re, 1e-12)
        assertEquals(0.0, euler.im, 1e-12)

        val p = eval("5∠90", CalcSettings(angleUnit = AngleUnit.DEG)).value!!.scalar()
        assertEquals(0.0, p.re, 1e-12)
        assertEquals(5.0, p.im, 1e-12)

        assertEquals(1.5, evalNum("1°30'0\""), 1e-12)
        assertEquals("45°30′15″", Formatter.formatDms(45.0 + 30.0 / 60.0 + 15.0 / 3600.0))
        assertEquals("2³×3²×5", Formatter.formatPrimeFactorization(360.0))
    }

    @Test
    fun numericalCalculusAndSolver() {
        // ∫_0^1 x^2 dx = 1/3
        assertEquals("1/3", eval("integrate(x^2, x, 0, 1)").exactText)
        // ∫_0^π sin(x) dx = 2 (in radians)
        assertEquals(2.0, evalNum("integrate(sin(x), x, 0, π)", CalcSettings(angleUnit = AngleUnit.RAD)), 1e-9)
        // d/dx(x^3)|x=2 = 12
        assertEquals(12.0, evalNum("deriv(x^3, x, 2)"), 1e-7)
        // Σ_{x=1}^{10} x = 55
        assertEquals("55", eval("sum(x, x, 1, 10)").exactText)
        // Π_{x=1}^{5} x = 120
        assertEquals("120", eval("prod(x, x, 1, 5)").exactText)
        // Solve x^2 - 2 = 0 near 1
        assertEquals(kotlin.math.sqrt(2.0), Evaluator.solveNumeric("x^2 = 2", "x", 1.0, CalcContext()), 1e-9)
    }

    @Test
    fun symbolicCasOperations() {
        assertEquals("x² + 2x + 1", CasEngine.expand("(x + 1)^2"))
        assertEquals("x³ + 3x² + 3x + 1", CasEngine.expand("(x + 1)^3"))
        assertEquals("(x − 2)(x + 2)", CasEngine.factor("x^2 - 4"))
        assertEquals("(x − 1)(x − 2)(x − 3)", CasEngine.factor("x^3 - 6*x^2 + 11*x - 6"))
        assertEquals("3x² + 2x", CasEngine.differentiate("x^3 + x^2 + 5", "x"))
        assertEquals("cos(x)", CasEngine.differentiate("sin(x)", "x"))
        assertTrue(CasEngine.integrate("3*x^2 + 2*x", "x").contains("x³"))
        assertEquals("1", CasEngine.limit("sin(x)/x", "x", "0"))
        val taylorSin = CasEngine.taylor("sin(x)", "x", 0.0, 5)
        assertTrue("Expected x^3/6 term in $taylorSin", taylorSin.contains("x³") && taylorSin.contains("x⁵"))
        assertEquals("x₁ = 3, x₂ = 2", CasEngine.solve("x^2 - 5*x + 6 = 0", "x"))
    }

    @Test
    fun matrixVectorAndLinearSystems() {
        val m = Value.Matrix.build(2, 2) { r, c -> Num.of((r * 2 + c + 1).toLong()) } // [[1,2],[3,4]]
        assertEquals(-2.0, LinAlg.det(m).re, 1e-12)
        val inv = LinAlg.inverse(m)
        val prod = LinAlg.mul(m, inv)
        assertEquals(1.0, prod[0, 0].re, 1e-11)
        assertEquals(0.0, prod[0, 1].re, 1e-11)
        assertEquals(1.0, prod[1, 1].re, 1e-11)

        val sol = EquationEngine.solveLinear(listOf(listOf(2.0, 1.0), listOf(1.0, -1.0)), listOf(5.0, 1.0))
        assertEquals(2.0, sol[0], 1e-11)
        assertEquals(1.0, sol[1], 1e-11)

        val v1 = Value.Vector(listOf(Num.of(1), Num.of(0), Num.of(0)))
        val v2 = Value.Vector(listOf(Num.of(0), Num.of(1), Num.of(0)))
        val cross = LinAlg.cross(v1, v2)
        assertEquals(1.0, cross.data[2].re, 1e-12)
    }

    @Test
    fun baseNStatInequalityAndChemistry() {
        // Base-N
        assertEquals(0xFFL, BaseNEngine.evaluate("0xF0 OR 0x0F", BaseNRadix.HEX, 32, true))
        assertEquals(0xA0L, BaseNEngine.evaluate("FF AND A0", BaseNRadix.HEX, 32, true))
        assertEquals(-1L, BaseNEngine.evaluate("NOT 0", BaseNRadix.DEC, 32, true))
        assertEquals(255L, BaseNEngine.evaluate("NOT 0", BaseNRadix.DEC, 8, false))

        // Polynomial & Inequality
        val cubic = EquationEngine.solvePolynomial(listOf(1.0, -6.0, 11.0, -6.0))
        val reals = cubic.roots.map { it.re }.sorted()
        assertEquals(1.0, reals[0], 1e-8)
        assertEquals(2.0, reals[1], 1e-8)
        assertEquals(3.0, reals[2], 1e-8)
        assertEquals("(−∞, 1) ∪ (3, ∞)", EquationEngine.solveInequality(listOf(1.0, -4.0, 3.0), IneqOp.GT))
        assertEquals("[1, 3]", EquationEngine.solveInequality(listOf(1.0, -4.0, 3.0), IneqOp.LE))

        // Statistics & Distributions
        val st1 = StatEngine.compute1Var(listOf(2.0 to 1.0, 4.0 to 1.0, 4.0 to 1.0, 4.0 to 1.0, 5.0 to 1.0, 5.0 to 1.0, 7.0 to 1.0, 9.0 to 1.0))
        assertEquals(5.0, st1.mean, 1e-12)
        assertEquals(2.0, st1.popStd, 1e-12)
        val reg = StatEngine.computeRegression(listOf(1.0 to 3.0, 2.0 to 5.0, 3.0 to 7.0), RegressionModel.LINEAR)
        assertEquals(1.0, reg.a, 1e-10)
        assertEquals(2.0, reg.b, 1e-10)
        assertEquals(1.0, reg.r2, 1e-10)
        assertEquals(0.5, StatEngine.normalCdf(0.0, 0.0, 1.0), 1e-6)
        assertEquals(1.95996, StatEngine.invNormal(0.975, 0.0, 1.0), 1e-4)

        // Chemistry
        assertEquals("4Fe + 3O2 → 2Fe2O3", ChemistryEngine.balanceEquation("Fe + O2 -> Fe2O3"))
        assertEquals("2KMnO4 + 16HCl → 2KCl + 2MnCl2 + 5Cl2 + 8H2O", ChemistryEngine.balanceEquation("KMnO4 + HCl -> KCl + MnCl2 + Cl2 + H2O"))
        val mm = ChemistryEngine.molarMass("H2O", mapOf("H" to 1.008, "O" to 15.999))
        assertEquals(18.015, mm.totalMass, 1e-6)
    }

    @Test
    fun mathDocument2DEditing() {
        var doc = MathDocument.EMPTY
        doc = doc.insertAtom("1").insertAtom("2")
        // Pressing fraction key captures "12" into numerator and focuses denominator!
        doc = doc.insertTemplate(MathItem.Frac(), capturePreceding = true)
        doc = doc.insertAtom("4")
        assertEquals("((12)/(4))", doc.toExpression())
        assertEquals("3", eval(doc.toExpression()).exactText)
        // Move right from end of denominator exits the fraction, then add + 1
        doc = doc.moveRight().insertAtom("+").insertAtom("1")
        assertEquals("((12)/(4))+1", doc.toExpression())
        assertEquals("4", eval(doc.toExpression()).exactText)
        // Up/Down navigation inside fraction
        doc = doc.moveLeft().moveLeft().moveLeft() // back into denominator
        doc = doc.moveUp()!!.insertAtom("0")
        assertEquals("((120)/(4))+1", doc.toExpression())
    }

    @Test
    fun extraEdgeCasesAndCasAndErrors() {
        // Quotient / remainder
        assertEquals("Q = 3, R = 2", eval("17÷R5").exactText)
        // Pol / Rec
        val pol = eval("Pol(3,4)").value as Value.Tuple
        assertEquals(5.0, pol.values[0].re, 1e-12)
        // Partial fractions & together
        assertTrue(CasEngine.apart("1/(x^2 - 1)", "x").contains("1/2"))
        assertTrue(CasEngine.together("1/x + 1/(x+1)").contains("2x + 1"))
        // Division by zero & tan(90°) throw Math ERROR
        try {
            eval("1/0")
            fail("Expected Math ERROR")
        } catch (e: CalcException) {
            assertEquals(CalcError.MATH, e.error)
        }
        try {
            eval("tan(90)", CalcSettings(angleUnit = AngleUnit.DEG))
            fail("Expected Math ERROR")
        } catch (e: CalcException) {
            assertEquals(CalcError.MATH, e.error)
        }
        // Quadratic complex roots
        val qComplex = EquationEngine.solvePolynomial(listOf(1.0, 0.0, 4.0))
        assertEquals(2.0, abs(qComplex.roots[0].im), 1e-12)
        // Quadratic regression
        val qReg = StatEngine.computeRegression(
            listOf(0.0 to 1.0, 1.0 to 4.0, 2.0 to 9.0, 3.0 to 16.0),
            RegressionModel.QUADRATIC
        )
        assertEquals(1.0, qReg.a, 1e-9)
        assertEquals(2.0, qReg.b, 1e-9)
        assertEquals(1.0, qReg.c!!, 1e-9)
        assertEquals(1.0, qReg.r2, 1e-9)
    }

    @Test
    fun bigNumberArbitraryPrecisionAccuracy() {
        // Exact 36-digit multiplication (Double would corrupt bottom 20 digits!)
        assertEquals(
            "999999999999999998000000000000000001",
            eval("999999999999999999 * 999999999999999999").exactText
        )
        // Exact catastrophic cancellation immunity: 10^30 + 1 - 10^30 = 1
        assertEquals("1", eval("10^30 + 1 - 10^30").exactText)
        // Exact 2^100 (31 digits)
        assertEquals("1267650600228229401496703205376", eval("2^100").exactText)
        // Beyond Double max (10^308): 10^500 / 10^498 = 100
        assertEquals("100", eval("10^500 / 10^498").exactText)
        // Large factorials far beyond Double 170! limit
        val f100 = eval("100!")
        assertEquals(158, f100.exactText.length)
        assertTrue("Expected exact 158-digit 100!, got ${f100.exactText}", f100.exactText.startsWith("9332621544394415") && f100.exactText.endsWith("000000000000000000000000"))
        assertTrue("Expected 9.3326215443944×10¹⁵⁷ in decimalText, got ${f100.decimalText}", f100.decimalText.startsWith("9.3326215443944") && f100.decimalText.endsWith("¹⁵⁷"))
        val f500 = eval("500!").exactText
        assertTrue("Expected 1.2201368259911×10¹¹³⁴, got $f500", f500.startsWith("1.2201368259911") && f500.endsWith("¹¹³⁴"))
        // Ultra-high-precision big numbers: 10^50 + 3 preserves exact +3 (NEVER truncated to 10^50!)
        val pow50Plus3 = eval("10^50 + 3")
        assertEquals("1" + "0".repeat(49) + "3", pow50Plus3.exactText)
        assertEquals("= 10⁵⁰ + 3 (51 digits)", pow50Plus3.infoHint)
        assertEquals("1." + "0".repeat(49) + "3×10⁵⁰", pow50Plus3.decimalText)
        // 10^50 - 3 and -(10^50 + 3) preserve exact signs and digits
        val pow50Minus3 = eval("10^50 - 3")
        assertEquals("9".repeat(49) + "7", pow50Minus3.exactText)
        assertEquals("= 10⁵⁰ − 3 (50 digits)", pow50Minus3.infoHint)
        val negPow50Plus3 = eval("-(10^50 + 3)")
        assertEquals("= −10⁵⁰ − 3 (51 digits)", negPow50Plus3.infoHint)
        // 10^100 + 7 exact 101-digit integer, and 10^500 + 3 exact symbolic power form & cancellation
        assertEquals("1" + "0".repeat(99) + "7", eval("10^100 + 7").exactText)
        assertEquals("10⁵⁰⁰ + 3", eval("10^500 + 3").exactText)
        assertEquals("3", eval("(10^500 + 3) - 10^500").exactText)
        // 10^50 + 1/3 preserves exact fraction instead of losing +1/3
        assertEquals("10⁵⁰ + 1/3", eval("10^50 + 1/3").exactText)
        assertEquals("1/3", eval("(10^50 + 1/3) - 10^50").exactText)
        // Huge angle range reduction: sin(10^20 * 360 + 30) = 1/2 in DEG mode
        assertEquals("1/2", eval("sin(10^20 * 360 + 30)", CalcSettings(angleUnit = AngleUnit.DEG)).exactText)
        // Huge power log10: log(10^5000) = 5000 exactly
        assertEquals("5000", eval("log(10^5000)").exactText)
        // Exact huge square root: sqrt((10^15 + 1)^2) = 1000000000000001
        assertEquals("1000000000000001", eval("sqrt(1000000000000002000000000000001)").exactText)
        // Large decimal is NEVER falsely snapped to a bogus fraction
        assertEquals("12345678.0001", eval("12345678.0001").exactText)
        // Big GCD and quotient/remainder beyond Long.MAX_VALUE
        assertEquals("100000000000000000000", eval("gcd(300000000000000000000, 200000000000000000000)").exactText)
    }

    @Test
    fun structured2DMathOutputNodes() {
        // 1/3 + 1/6 produces stacked 2D fraction node, not flat "1/2"
        val half = eval("1/3 + 1/6")
        assertEquals(ResultNode.Frac(ResultNode.Text("1"), ResultNode.Text("2")), half.exactNode)

        // cos(30°) produces stacked 2D radical fraction √3 over 2
        val cos30 = eval("cos(30)", CalcSettings(angleUnit = AngleUnit.DEG))
        assertEquals(ResultNode.Frac(ResultNode.Sqrt(ResultNode.Text("3")), ResultNode.Text("2")), cos30.exactNode)

        // asin(1/2) in RAD produces stacked 2D fraction π over 6
        val pi6 = eval("asin(1/2)", CalcSettings(angleUnit = AngleUnit.RAD))
        assertEquals(ResultNode.Frac(ResultNode.Text("π"), ResultNode.Text("6")), pi6.exactNode)

        // Mixed fraction 3/2 produces MixedFrac(1, 1, 2)
        val mixed = eval("3/2", CalcSettings(fractionStyle = FractionStyle.MIXED))
        assertEquals(
            ResultNode.MixedFrac(ResultNode.Text("1"), ResultNode.Text("1"), ResultNode.Text("2")),
            mixed.exactNode
        )
        // LaTeX export
        assertEquals("\\frac{1}{2}", half.exactNode.toLatex())
        assertEquals("\\frac{\\sqrt{3}}{2}", cos30.exactNode.toLatex())
        assertEquals("\\frac{\\pi}{6}", pi6.exactNode.toLatex())

        // Symbolic integral & derivative render as stacked 2D fractions (not flat x/5 or x/6)
        val intX4 = eval("integrate(x^4, x)")
        val expectedIntX4 = ResultNode.Row(
            listOf(
                ResultNode.Frac(
                    ResultNode.Pow(ResultNode.Text("x", italic = true), ResultNode.Text("5")),
                    ResultNode.Text("5")
                ),
                ResultNode.Text(" + "),
                ResultNode.Text("C", italic = true)
            )
        )
        assertEquals(expectedIntX4, intX4.exactNode)
        assertEquals("\\frac{x^{5}}{5} + C", intX4.exactNode.toLatex())

        val diffX6 = eval("diff(x^2/12, x)")
        assertEquals(ResultNode.Frac(ResultNode.Text("x", italic = true), ResultNode.Text("6")), diffX6.exactNode)
        assertEquals("\\frac{x}{6}", diffX6.exactNode.toLatex())

        // 2D Integral & Derivative templates with empty bounds / unassigned variables produce 2D fractions!
        val intDoc = MathDocument.EMPTY
            .insertTemplate(MathItem.Integral(), 0)
            .insertAtom("x").insertFilledPower("4")
        assertEquals("integrate(x^(4),x)", intDoc.toExpression())
        assertEquals(expectedIntX4, eval(intDoc.toExpression()).exactNode)

        val derivDoc = MathDocument.EMPTY
            .insertTemplate(MathItem.Derivative(), 0)
            .insertAtom("x").insertFilledPower("2")
            .insertTemplate(MathItem.Frac(), capturePreceding = true)
            .insertAtom("1").insertAtom("0")
        assertEquals("diff(((x^(2))/(10)),x)", derivDoc.toExpression())
        assertEquals(ResultNode.Frac(ResultNode.Text("x", italic = true), ResultNode.Text("5")), eval(derivDoc.toExpression()).exactNode)

        // Symbolic definite integral & derivative with unassigned variables
        val defSym = eval("integrate(x^4, x, 0, y)")
        assertEquals(
            ResultNode.Frac(ResultNode.Pow(ResultNode.Text("y", italic = true), ResultNode.Text("5")), ResultNode.Text("5")),
            defSym.exactNode
        )
        val derivAtX = eval("deriv(x^2/12, x, x)")
        assertEquals(ResultNode.Frac(ResultNode.Text("x", italic = true), ResultNode.Text("6")), derivAtX.exactNode)
        val derivAtY = eval("deriv(x^2/12, x, y)")
        assertEquals(ResultNode.Frac(ResultNode.Text("y", italic = true), ResultNode.Text("6")), derivAtY.exactNode)
    }

    @Test
    fun all67NumberPropertiesVerified() {
        fun props(s: String): Map<String, Boolean> =
            NumberPropertiesEngine.analyze(s).properties.associate { it.name to it.value }

        // Exact count: 69 number properties
        val p28 = props("28")
        assertEquals(69, p28.size)
        assertTrue(p28["isPositive"]!! && p28["isEven"]!! && p28["isNatural"]!! && p28["isWhole"]!! && p28["isInteger"]!!)
        assertTrue(p28["isPerfect"]!! && p28["isPractical"]!! && p28["isTriangular"]!! && p28["isHexagonal"]!! && p28["isHappy"]!! && p28["isOdious"]!!)
        assertFalse(p28["isPrime"]!! || p28["isAbundant"]!! || p28["isDeficient"]!!)

        // 70: weird, abundant, sphenic, square-free, duck
        val p70 = props("70")
        assertTrue(p70["isWeird"]!! && p70["isAbundant"]!! && p70["isSphenic"]!! && p70["isSquareFree"]!! && p70["isDuck"]!!)

        // 72: Achilles (powerful, not perfect power), Harshad, ugly, evil
        val p72 = props("72")
        assertTrue(p72["isPowerful"]!! && p72["isAchilles"]!! && !p72["isPerfectPower"]!! && p72["isHarshad"]!! && p72["isUgly"]!! && p72["isEvil"]!!)

        // 561: Carmichael, composite, square-free, sphenic
        val p561 = props("561")
        assertTrue(p561["isCarmichael"]!! && p561["isComposite"]!! && p561["isSquareFree"]!! && p561["isSphenic"]!!)

        // 153: Armstrong, triangular, Harshad
        val p153 = props("153")
        assertTrue(p153["isArmstrong"]!! && p153["isTriangular"]!! && p153["isHarshad"]!!)

        // 145: Strong (factorion)
        assertTrue(props("145")["isStrong"]!!)

        // 89: Fibonacci, Disarium, prime, Sophie Germain? (2*89+1=179 prime -> YES!)
        val p89 = props("89")
        assertTrue(p89["isFibonacci"]!! && p89["isDisarium"]!! && p89["isPrime"]!! && p89["isSophieGermainPrime"]!!)

        // 23: Safe prime ((23-1)/2 = 11) & Sophie Germain (47)
        val p23 = props("23")
        assertTrue(p23["isSafePrime"]!! && p23["isSophieGermainPrime"]!!)

        // 65537: Fermat prime; 2^31-1: Mersenne prime
        assertTrue(props("65537")["isFermatPrime"]!!)
        assertTrue(props("2^31 - 1")["isMersennePrime"]!!)

        // 13: Emirp, Twin Prime, Fibonacci, Happy
        val p13 = props("13")
        assertTrue(p13["isEmirp"]!! && p13["isTwinPrime"]!! && p13["isFibonacci"]!! && p13["isHappy"]!!)

        // 22: Smith, Palindrome, Repdigit, Spy, Semiprime, Pentagonal
        val p22 = props("22")
        assertTrue(p22["isSmith"]!! && p22["isPalindrome"]!! && p22["isRepdigit"]!! && p22["isSpy"]!! && p22["isSemiprime"]!! && p22["isPentagonal"]!!)

        // 76: Automorphic, Lucas; 45: Kaprekar, Triangular, Hexagonal; 9: Neon, Square; 42: Catalan, Pronic, Sphenic
        assertTrue(props("76")["isAutomorphic"]!! && props("76")["isLucas"]!!)
        assertTrue(props("45")["isKaprekar"]!!)
        assertTrue(props("9")["isNeon"]!! && props("9")["isSquare"]!!)
        assertTrue(props("42")["isCatalan"]!! && props("42")["isPronic"]!! && props("42")["isSphenic"]!!)
        assertTrue(props("120")["isFactorial"]!! && props("20")["isTetrahedral"]!! && props("64")["isPowerOfTwo"]!! && props("64")["isPerfectPower"]!! && props("64")["isCube"]!!)
        assertTrue(props("-8")["isNegative"]!! && props("-8")["isCube"]!! && props("-8")["isEven"]!!)

        // Transcendental, Irrational, Imaginary, Non-finite, SafeInteger
        val pPi = props("π")
        assertTrue(pPi["isReal"]!! && pPi["isIrrational"]!! && pPi["isTranscendental"]!! && !pPi["isRational"]!! && !pPi["isAlgebraic"]!!)
        val pSqrt2 = props("sqrt(2)")
        assertTrue(pSqrt2["isReal"]!! && pSqrt2["isIrrational"]!! && pSqrt2["isAlgebraic"]!! && !pSqrt2["isTranscendental"]!!)
        val p3i = props("3*i")
        assertTrue(p3i["isImaginary"]!! && p3i["isComplex"]!! && !p3i["isReal"]!! && p3i["isAlgebraic"]!!)
        val pNan = props("NaN")
        assertTrue(pNan["isNaN"]!! && !pNan["isFinite"]!! && !pNan["isInfinite"]!!)
        val pInf = props("Infinity")
        assertTrue(pInf["isInfinite"]!! && pInf["isPositive"]!! && !pInf["isFinite"]!!)
        assertFalse(props("2^53")["isSafeInteger"]!!)
        assertTrue(props("2^53 - 1")["isSafeInteger"]!!)
    }
}
