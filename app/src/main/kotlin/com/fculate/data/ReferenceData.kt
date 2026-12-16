package com.fculate.data

import android.content.Context
import com.fculate.engine.*
import org.json.JSONArray
import org.json.JSONObject

data class SciConstant(
    val code: String,
    val category: String,
    val symbol: String,
    val name: String,
    val value: Double,
    val unit: String,
)

data class QuickConversion(
    val order: String,
    val symbol: String,
    val desc: String,
    val factorExpr: String,
    val category: String,
)

data class ElementIsotope(val massNumber: Int, val mass: String, val abundance: String)

data class ChemElement(
    val z: Int,
    val symbol: String,
    val name: String,
    val period: Int,
    val group: Int?,
    val column: Int,
    val row: Int,
    val block: String,
    val category: String,
    val atomicWeight: Double,
    val atomicWeightText: String,
    val electronConfig: String,
    val shells: List<Int>,
    val oxidationStates: List<Int>,
    val electronegativity: String?,
    val ionizationEnergy: String?,
    val atomicRadius: String?,
    val standardState: String?,
    val meltingPointK: String?,
    val boilingPointK: String?,
    val densityText: String?,
    val discoveryYear: String?,
    val radioactive: Boolean,
    val isotopes: List<ElementIsotope>,
)

data class FormulaEntry(
    val category: String,
    val title: String,
    val expression: String,
    val notes: String,
    val tryExpr: String? = null,
)

data class UnitDef(
    val name: String,
    val symbol: String,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double,
)

data class UnitCategory(val name: String, val units: List<UnitDef>)

data class HistoryItem(
    val id: Long,
    val displayExpr: String,
    val rawExpr: String,
    val result: String,
    val modeLabel: String,
)

object ReferenceRepository {

    private var cachedConstants: List<SciConstant>? = null
    private var cachedQuickConv: List<QuickConversion>? = null
    private var cachedElements: List<ChemElement>? = null

    fun loadConstants(context: Context): List<SciConstant> {
        cachedConstants?.let { return it }
        val text = context.assets.open("scientific_constants.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("data")
        val out = mutableListOf<SciConstant>()
        var cat = "Universal"
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            if (obj.has("header")) {
                cat = obj.getString("header")
            } else {
                out += SciConstant(
                    code = obj.optString("code"),
                    category = cat,
                    symbol = obj.optString("symbol"),
                    name = obj.optString("name"),
                    value = obj.optDouble("value", 0.0),
                    unit = cleanHtmlSup(obj.optString("unit")),
                )
            }
        }
        cachedConstants = out
        return out
    }

    fun loadQuickConversions(context: Context): List<QuickConversion> {
        cachedQuickConv?.let { return it }
        val text = context.assets.open("metric_conversion.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("data")
        val out = mutableListOf<QuickConversion>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            out += QuickConversion(
                order = obj.optString("order"),
                symbol = obj.optString("symbol"),
                desc = obj.optString("desc"),
                factorExpr = obj.optString("factor"),
                category = obj.optString("category", "General"),
            )
        }
        cachedQuickConv = out
        return out
    }

    fun loadElements(context: Context): List<ChemElement> {
        cachedElements?.let { return it }
        val text = context.assets.open("elements.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("elements")
        val out = mutableListOf<ChemElement>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val awObj = o.optJSONObject("atomicWeight")
            val awStr = awObj?.optString("conventional")?.takeIf { it.isNotEmpty() }
                ?: awObj?.optString("abridged")?.takeIf { it.isNotEmpty() }
                ?: awObj?.optString("value")?.takeIf { it.isNotEmpty() }
                ?: awObj?.optString("massNumber")?.takeIf { it.isNotEmpty() }
                ?: (o.optInt("z") * 2).toString()
            val awVal = awStr.replace("[", "").replace("]", "").toDoubleOrNull() ?: (o.optInt("z") * 2.0)

            val shells = mutableListOf<Int>()
            o.optJSONArray("shells")?.let { sa -> for (k in 0 until sa.length()) shells += sa.optInt(k) }

            val ox = mutableListOf<Int>()
            o.optJSONArray("oxidationStates")?.let { oa -> for (k in 0 until oa.length()) ox += oa.optInt(k) }

            val iso = mutableListOf<ElementIsotope>()
            o.optJSONArray("isotopes")?.let { ia ->
                for (k in 0 until ia.length().coerceAtMost(8)) {
                    val io = ia.getJSONObject(k)
                    iso += ElementIsotope(
                        massNumber = io.optInt("a"),
                        mass = io.optString("mass"),
                        abundance = io.optString("abundance", "trace"),
                    )
                }
            }
            val densObj = o.optJSONObject("density")
            val densText = if (densObj != null && densObj.has("value")) {
                "${densObj.optString("value")} ${densObj.optString("unit")}"
            } else null

            val discObj = o.optJSONObject("discovery")
            val discYear = discObj?.let {
                if (it.has("year")) it.opt("year")?.toString() else it.optString("label").takeIf { s -> s.isNotEmpty() }
            }

            out += ChemElement(
                z = o.optInt("z"),
                symbol = o.optString("symbol"),
                name = o.optString("name"),
                period = o.optInt("period"),
                group = if (o.isNull("group")) null else o.optInt("group"),
                column = o.optInt("column"),
                row = o.optInt("row"),
                block = o.optString("block"),
                category = o.optString("category"),
                atomicWeight = awVal,
                atomicWeightText = awStr,
                electronConfig = o.optString("electronConfiguration"),
                shells = shells,
                oxidationStates = ox,
                electronegativity = o.optString("electronegativityPauling").takeIf { it.isNotEmpty() && it != "null" },
                ionizationEnergy = o.optString("ionizationEnergyKjMol").takeIf { it.isNotEmpty() && it != "null" },
                atomicRadius = o.optString("atomicRadiusPm").takeIf { it.isNotEmpty() && it != "null" },
                standardState = o.optString("standardState").takeIf { it.isNotEmpty() && it != "null" },
                meltingPointK = o.optString("meltingPointK").takeIf { it.isNotEmpty() && it != "null" },
                boilingPointK = o.optString("boilingPointK").takeIf { it.isNotEmpty() && it != "null" },
                densityText = densText,
                discoveryYear = discYear,
                radioactive = o.optBoolean("radioactive", false),
                isotopes = iso,
            )
        }
        cachedElements = out
        return out
    }

    private fun cleanHtmlSup(raw: String): String {
        val supRegex = Regex("<sup>(?:<small>)?(.*?)(?:</small>)?</sup>")
        return supRegex.replace(raw) { m -> Formatter.toSuperscript(m.groupValues[1]) }
            .replace(Regex("<[^>]+>"), "")
    }

    private fun linear(name: String, sym: String, factor: Double) =
        UnitDef(name, sym, { it * factor }, { it / factor })

    val unitCategories: List<UnitCategory> = listOf(
        UnitCategory("Length", listOf(
            linear("Meter", "m", 1.0),
            linear("Kilometer", "km", 1000.0),
            linear("Centimeter", "cm", 0.01),
            linear("Millimeter", "mm", 0.001),
            linear("Micrometer", "μm", 1e-6),
            linear("Nanometer", "nm", 1e-9),
            linear("Inch", "in", 0.0254),
            linear("Foot", "ft", 0.3048),
            linear("Yard", "yd", 0.9144),
            linear("Mile", "mi", 1609.344),
            linear("Nautical Mile", "nmi", 1852.0),
            linear("Astronomical Unit", "AU", 1.495978707e11),
            linear("Light Year", "ly", 9.4607304725808e15),
        )),
        UnitCategory("Mass", listOf(
            linear("Kilogram", "kg", 1.0),
            linear("Gram", "g", 0.001),
            linear("Milligram", "mg", 1e-6),
            linear("Metric Ton", "t", 1000.0),
            linear("Pound", "lb", 0.45359237),
            linear("Ounce", "oz", 0.028349523125),
            linear("Stone", "st", 6.35029318),
            linear("Atomic Mass Unit", "u", 1.6605390666e-27),
        )),
        UnitCategory("Temperature", listOf(
            UnitDef("Celsius", "°C", { it }, { it }),
            UnitDef("Fahrenheit", "°F", { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
            UnitDef("Kelvin", "K", { it - 273.15 }, { it + 273.15 }),
            UnitDef("Rankine", "°R", { (it - 491.67) * 5.0 / 9.0 }, { (it + 273.15) * 9.0 / 5.0 }),
        )),
        UnitCategory("Area", listOf(
            linear("Square Meter", "m²", 1.0),
            linear("Square Kilometer", "km²", 1e6),
            linear("Square Centimeter", "cm²", 1e-4),
            linear("Hectare", "ha", 1e4),
            linear("Acre", "ac", 4046.8564224),
            linear("Square Foot", "ft²", 0.09290304),
            linear("Square Inch", "in²", 0.00064516),
            linear("Square Mile", "mi²", 2589988.110336),
        )),
        UnitCategory("Volume", listOf(
            linear("Liter", "L", 1.0),
            linear("Milliliter", "mL", 0.001),
            linear("Cubic Meter", "m³", 1000.0),
            linear("Cubic Centimeter", "cm³", 0.001),
            linear("US Gallon", "gal (US)", 3.785411784),
            linear("UK Gallon", "gal (UK)", 4.54609),
            linear("US Fluid Ounce", "fl oz", 0.0295735295625),
            linear("US Cup", "cup", 0.2365882365),
            linear("Cubic Foot", "ft³", 28.316846592),
        )),
        UnitCategory("Speed", listOf(
            linear("Meter / Second", "m/s", 1.0),
            linear("Kilometer / Hour", "km/h", 1.0 / 3.6),
            linear("Mile / Hour", "mph", 0.44704),
            linear("Knot", "kn", 1852.0 / 3600.0),
            linear("Foot / Second", "ft/s", 0.3048),
            linear("Mach (sea level)", "Ma", 340.29),
            linear("Speed of Light", "c", 299792458.0),
        )),
        UnitCategory("Time", listOf(
            linear("Second", "s", 1.0),
            linear("Millisecond", "ms", 1e-3),
            linear("Microsecond", "μs", 1e-6),
            linear("Nanosecond", "ns", 1e-9),
            linear("Minute", "min", 60.0),
            linear("Hour", "h", 3600.0),
            linear("Day", "d", 86400.0),
            linear("Week", "wk", 604800.0),
            linear("Year (365.25d)", "yr", 31557600.0),
        )),
        UnitCategory("Pressure", listOf(
            linear("Pascal", "Pa", 1.0),
            linear("Kilopascal", "kPa", 1000.0),
            linear("Megapascal", "MPa", 1e6),
            linear("Bar", "bar", 1e5),
            linear("Atmosphere", "atm", 101325.0),
            linear("Torr / mmHg", "mmHg", 133.322368421),
            linear("PSI", "psi", 6894.757293168),
        )),
        UnitCategory("Energy", listOf(
            linear("Joule", "J", 1.0),
            linear("Kilojoule", "kJ", 1000.0),
            linear("Calorie (th)", "cal", 4.184),
            linear("Kilocalorie", "kcal", 4184.0),
            linear("Watt-hour", "Wh", 3600.0),
            linear("Kilowatt-hour", "kWh", 3.6e6),
            linear("Electronvolt", "eV", 1.602176634e-19),
            linear("BTU", "BTU", 1055.05585),
        )),
        UnitCategory("Power", listOf(
            linear("Watt", "W", 1.0),
            linear("Kilowatt", "kW", 1000.0),
            linear("Megawatt", "MW", 1e6),
            linear("Horsepower (mech)", "hp", 745.699871582),
            linear("BTU / hour", "BTU/h", 0.29307107),
        )),
        UnitCategory("Data", listOf(
            linear("Byte", "B", 1.0),
            linear("Bit", "b", 0.125),
            linear("Kilobyte (10³)", "KB", 1e3),
            linear("Kibibyte (2¹⁰)", "KiB", 1024.0),
            linear("Megabyte (10⁶)", "MB", 1e6),
            linear("Mebibyte (2²⁰)", "MiB", 1048576.0),
            linear("Gigabyte (10⁹)", "GB", 1e9),
            linear("Gibibyte (2³⁰)", "GiB", 1073741824.0),
            linear("Terabyte (10¹²)", "TB", 1e12),
        )),
        UnitCategory("Angle", listOf(
            linear("Degree", "°", 1.0),
            linear("Radian", "rad", 180.0 / Math.PI),
            linear("Gradian", "gon", 0.9),
            linear("Arcminute", "′", 1.0 / 60.0),
            linear("Arcsecond", "″", 1.0 / 3600.0),
            linear("Revolution", "rev", 360.0),
        )),
    )

    val formulas: List<FormulaEntry> = listOf(
        // Algebra
        FormulaEntry("Algebra", "Quadratic Formula", "x = (−b ± √(b² − 4ac)) / (2a)", "Discriminant Δ = b² − 4ac determines real/complex roots", "solve(x^2-5*x+6=0,x)"),
        FormulaEntry("Algebra", "Binomial Expansion", "(a + b)ⁿ = Σ C(n, k) aⁿ⁻ᵏ bᵏ", "Use expand((x+1)^4) in CAS mode", "expand((x+1)^4)"),
        FormulaEntry("Algebra", "Difference of Squares / Cubes", "a² − b² = (a−b)(a+b),  a³ ± b³ = (a±b)(a² ∓ ab + b²)", "Factor polynomials with factor(...)", "factor(x^3-8)"),
        FormulaEntry("Algebra", "Logarithm Change of Base", "log_b(x) = ln(x) / ln(b)", "Also log(xy) = log(x) + log(y), log(xⁿ) = n·log(x)", "logBase(2,32)"),
        FormulaEntry("Algebra", "Geometric Series Sum", "Sₙ = a(1 − rⁿ)/(1 − r),   S_∞ = a/(1 − r) for |r| < 1", "Evaluate finite sums with Σ", "sum(0.5^x,x,0,10)"),
        // Trigonometry
        FormulaEntry("Trigonometry", "Pythagorean Identities", "sin²θ + cos²θ = 1,   1 + tan²θ = sec²θ", "Fundamental unit circle identities", "sin(30)^2+cos(30)^2"),
        FormulaEntry("Trigonometry", "Double-Angle Formulas", "sin(2θ) = 2sinθcosθ,  cos(2θ) = cos²θ − sin²θ", "Also cos(2θ) = 1 − 2sin²θ = 2cos²θ − 1", "sin(60)"),
        FormulaEntry("Trigonometry", "Law of Sines & Cosines", "a/sinA = b/sinB = c/sinC,   c² = a² + b² − 2ab·cosC", "Applies to any triangle", null),
        FormulaEntry("Trigonometry", "Euler's Formula", "e^(iθ) = cosθ + i·sinθ,   e^(iπ) + 1 = 0", "Connects complex exponentials and trigonometry", "e^(i*π)+1"),
        // Calculus
        FormulaEntry("Calculus", "Power, Product & Chain Rules", "(xⁿ)' = n·xⁿ⁻¹,  (uv)' = u'v + uv',  (f(g(x)))' = f'(g(x))·g'(x)", "Symbolic diff(expr, x) available on CAS page", "diff(x^3*sin(x),x)"),
        FormulaEntry("Calculus", "Standard Derivatives", "(sin x)' = cos x,  (cos x)' = −sin x,  (eˣ)' = eˣ,  (ln x)' = 1/x", "Inverse: (atan x)' = 1/(1+x²)", "diff(ln(x^2+1),x)"),
        FormulaEntry("Calculus", "Fundamental Theorem of Calculus", "∫_a^b f(x) dx = F(b) − F(a)", "Numeric Gauss-Kronrod quadrature & symbolic integrate", "integrate(x^2,x,0,1)"),
        FormulaEntry("Calculus", "Taylor / Maclaurin Series", "f(x) = Σ f⁽ᵏ⁾(a)/k! · (x − a)ᵏ", "Compute expansions up to order 10 with taylor()", "taylor(sin(x),x,0,7)"),
        FormulaEntry("Calculus", "Integration by Parts", "∫ u dv = uv − ∫ v du", "Choose u via LIATE (Log, Inv-trig, Alg, Trig, Exp)", null),
        // Geometry
        FormulaEntry("Geometry", "Circle & Sphere", "A = πr²,  C = 2πr,  V_sphere = (4/3)πr³,  S = 4πr²", "Exact π multiples kept automatically", "4/3*π*3^3"),
        FormulaEntry("Geometry", "Cylinder & Cone", "V_cyl = πr²h,  V_cone = (1/3)πr²h,  S_cone = πr(r + √(r²+h²))", "Right circular solids", null),
        FormulaEntry("Geometry", "Distance & Midpoint", "d = √((x₂−x₁)² + (y₂−y₁)²),  M = ((x₁+x₂)/2, (y₁+y₂)/2)", "Use Pol(dx, dy) for distance & angle", "Pol(3,4)"),
        // Statistics & Probability
        FormulaEntry("Probability", "Permutations & Combinations", "nPr = n!/(n−r)!,   nCr = n!/(r!(n−r)!)", "Available via SHIFT × and SHIFT ÷", "10 nCr 3"),
        FormulaEntry("Probability", "Normal Distribution PDF", "f(x) = (1 / (σ√(2π))) · exp(−(x−μ)² / (2σ²))", "Use MODE → DIST for Normal CD & InvNorm", null),
        FormulaEntry("Probability", "Variance & Std Dev", "σ² = (1/N)Σ(xᵢ − μ)²,   s² = (1/(n−1))Σ(xᵢ − x̄)²", "Population (σ) vs sample (s) standard deviation", null),
        // Physics
        FormulaEntry("Physics", "Kinematics (Constant Accel)", "v = v₀ + at,   Δx = v₀t + ½at²,   v² = v₀² + 2aΔx", "1D uniformly accelerated motion", null),
        FormulaEntry("Physics", "Newton's Gravitation", "F = G·m₁m₂ / r²,   g = GM / R²", "G = 6.6743×10⁻¹¹ m³/(kg·s²)", null),
        FormulaEntry("Physics", "Ohm's Law & Power", "V = IR,   P = VI = I²R = V²/R,   R_par = (1/R₁ + 1/R₂)⁻¹", "DC resistive circuits", null),
        FormulaEntry("Physics", "Relativistic Energy & Photon", "E = mc² / √(1 − v²/c²),   E_photon = hf = hc/λ", "h = 6.626×10⁻³⁴ J·s, c = 2.998×10⁸ m/s", null),
        FormulaEntry("Physics", "Ideal Gas Law & Thermo", "PV = nRT,   ΔU = Q − W", "R = 8.314462618 J/(mol·K)", null),
        // Chemistry
        FormulaEntry("Chemistry", "pH & Equilibrium", "pH = −log₁₀[H⁺],   pH + pOH = 14 (at 25°C),   K_w = 10⁻¹⁴", "Henderson-Hasselbalch: pH = pKa + log([A⁻]/[HA])", "-log(0.0025)"),
        FormulaEntry("Chemistry", "Molarity & Dilution", "M = n / V,   M₁V₁ = M₂V₂,   n = m / M_molar", "Use Periodic Table → Molar Mass & Balancer", null),
        FormulaEntry("Chemistry", "Arrhenius Equation", "k = A · exp(−Eₐ / (RT))", "Reaction rate temperature dependence", null),
        // CAS & Function Syntax Guide
        FormulaEntry("CAS Guide", "simplify(expr)", "simplify(2*x + 3*x - x + 4)", "Combines like terms & reduces fractions/identities", "simplify(2*x+3*x-x+4)"),
        FormulaEntry("CAS Guide", "expand(expr)", "expand((x + 2)^3)", "Multiplies out products and integer binomial powers", "expand((x+2)^3)"),
        FormulaEntry("CAS Guide", "factor(expr)", "factor(x^2 - 5*x + 6)", "Factors univariate polynomials or integers into primes", "factor(x^2-5*x+6)"),
        FormulaEntry("CAS Guide", "diff(expr, var)", "diff(sin(x^2), x)", "Exact symbolic differentiation with chain/product rules", "diff(sin(x^2),x)"),
        FormulaEntry("CAS Guide", "integrate(expr, var)", "integrate(3*x^2 + cos(x), x)", "Symbolic antiderivative (+ C) or 4-arg definite integral", "integrate(3*x^2+cos(x),x)"),
        FormulaEntry("CAS Guide", "taylor(expr, var, a, n)", "taylor(cos(x), x, 0, 6)", "Taylor / Maclaurin polynomial around x = a up to degree n", "taylor(cos(x),x,0,6)"),
        FormulaEntry("CAS Guide", "limit(expr, var, a)", "limit(sin(x)/x, x, 0)", "Two-sided & infinite limits (use inf for ∞)", "limit(sin(x)/x,x,0)"),
        FormulaEntry("CAS Guide", "apart(expr, var)", "apart(1/(x^2 - 1), x)", "Partial fraction decomposition over linear roots", "apart(1/(x^2-1),x)"),
        FormulaEntry("CAS Guide", "together(expr)", "together(1/x + 1/(x+1))", "Combines rational expressions over a common denominator", "together(1/x+1/(x+1))"),
    )
}

/** Lightweight SharedPreferences store for Settings and History (zero dependencies). */
class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("fculate_store", Context.MODE_PRIVATE)

    fun loadSettings(): CalcSettings {
        val raw = prefs.getString("settings_json", null) ?: return CalcSettings()
        return try {
            val o = JSONObject(raw)
            CalcSettings(
                angleUnit = AngleUnit.entries.getOrElse(o.optInt("angleUnit", 0)) { AngleUnit.DEG },
                defaultExact = o.optBoolean("defaultExact", true),
                displayFormat = DisplayFormat.entries.getOrElse(o.optInt("displayFormat", 0)) { DisplayFormat.NORM1 },
                formatDigits = o.optInt("formatDigits", 4),
                fractionStyle = FractionStyle.entries.getOrElse(o.optInt("fractionStyle", 0)) { FractionStyle.IMPROPER },
                complexFormat = ComplexFormat.entries.getOrElse(o.optInt("complexFormat", 0)) { ComplexFormat.RECTANGULAR },
                impliedMul = ImpliedMulMode.entries.getOrElse(o.optInt("impliedMul", 0)) { ImpliedMulMode.HIGH },
                percentMode = PercentMode.entries.getOrElse(o.optInt("percentMode", 1)) { PercentMode.ADDITIVE },
                sciStyle = SciNotationStyle.entries.getOrElse(o.optInt("sciStyle", 0)) { SciNotationStyle.TIMES_TEN },
                decimalSeparator = DecimalSeparator.entries.getOrElse(o.optInt("decimalSeparator", 0)) { DecimalSeparator.DOT },
                digitGrouping = DigitGrouping.entries.getOrElse(o.optInt("digitGrouping", 0)) { DigitGrouping.NONE },
                divisionSign = o.optString("divisionSign", "÷"),
                multiplicationSign = o.optString("multiplicationSign", "×"),
                autoCloseBracket = o.optBoolean("autoCloseBracket", false),
                baseNBitWidth = o.optInt("baseNBitWidth", 32),
                baseNSigned = o.optBoolean("baseNSigned", true),
                showCalcInfo = o.optBoolean("showCalcInfo", true),
                hapticFeedback = o.optBoolean("hapticFeedback", true),
                keepScreenOn = o.optBoolean("keepScreenOn", false),
                displayFontSizeSp = o.optDouble("displayFontSizeSp", 26.0).toFloat().coerceIn(16f, 42f),
                skinId = o.optString("skinId", "classwiz_dark"),
            )
        } catch (_: Exception) { CalcSettings() }
    }

    fun saveSettings(s: CalcSettings) {
        val o = JSONObject().apply {
            put("angleUnit", s.angleUnit.ordinal)
            put("defaultExact", s.defaultExact)
            put("displayFormat", s.displayFormat.ordinal)
            put("formatDigits", s.formatDigits)
            put("fractionStyle", s.fractionStyle.ordinal)
            put("complexFormat", s.complexFormat.ordinal)
            put("impliedMul", s.impliedMul.ordinal)
            put("percentMode", s.percentMode.ordinal)
            put("sciStyle", s.sciStyle.ordinal)
            put("decimalSeparator", s.decimalSeparator.ordinal)
            put("digitGrouping", s.digitGrouping.ordinal)
            put("divisionSign", s.divisionSign)
            put("multiplicationSign", s.multiplicationSign)
            put("autoCloseBracket", s.autoCloseBracket)
            put("baseNBitWidth", s.baseNBitWidth)
            put("baseNSigned", s.baseNSigned)
            put("showCalcInfo", s.showCalcInfo)
            put("hapticFeedback", s.hapticFeedback)
            put("keepScreenOn", s.keepScreenOn)
            put("displayFontSizeSp", s.displayFontSizeSp.toDouble())
            put("skinId", s.skinId)
        }
        prefs.edit().putString("settings_json", o.toString()).apply()
    }

    fun loadHistory(): List<HistoryItem> {
        val raw = prefs.getString("history_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    id = o.optLong("id", i.toLong()),
                    displayExpr = o.optString("displayExpr"),
                    rawExpr = o.optString("rawExpr"),
                    result = o.optString("result"),
                    modeLabel = o.optString("modeLabel", "COMP"),
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveHistory(items: List<HistoryItem>) {
        val arr = JSONArray()
        items.take(150).forEach { h ->
            arr.put(JSONObject().apply {
                put("id", h.id)
                put("displayExpr", h.displayExpr)
                put("rawExpr", h.rawExpr)
                put("result", h.result)
                put("modeLabel", h.modeLabel)
            })
        }
        prefs.edit().putString("history_json", arr.toString()).apply()
    }
}
