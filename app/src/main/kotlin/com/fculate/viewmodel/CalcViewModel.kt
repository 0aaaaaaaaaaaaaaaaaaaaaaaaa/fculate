package com.fculate.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.fculate.data.HistoryItem
import com.fculate.data.LocalStore
import com.fculate.engine.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppScreen(val title: String) {
    CALCULATOR("Calculator"),
    NUMBER_PROPERTIES("Number Properties"),
    EQUATION("Equation & Inequality"),
    STAT("Statistics & Dist"),
    MATRIX_VECTOR("Matrix & Vector"),
    TABLE("Function Table"),
    GRAPH_2D("2D Graphing"),
    GRAPH_3D("3D Surface Plot"),
    CONSTANTS("Scientific Constants"),
    UNITS("Unit Converter"),
    PERIODIC_TABLE("Periodic Table & Chem"),
    FORMULAS("Formulas & CAS Guide"),
    HISTORY("Calculation History"),
    VARIABLES("Memory Variables"),
    SETTINGS("Setup & Settings"),
}

data class CalcUiState(
    val screen: AppScreen = AppScreen.CALCULATOR,
    val mode: CalcMode = CalcMode.COMP,
    val doc: MathDocument = MathDocument.EMPTY,
    val resultText: String = "",
    val exactText: String = "",
    val decimalText: String = "",
    val resultNode: ResultNode = ResultNode.Text(""),
    val exactNode: ResultNode = ResultNode.Text(""),
    val decimalNode: ResultNode = ResultNode.Text(""),
    val infoHint: String? = null,
    val errorBanner: String? = null,
    val showingDecimal: Boolean = false,
    val showingDms: Boolean = false,
    val showingFact: Boolean = false,
    val engShift: Int = 0,
    val lastValue: Value? = null,
    val justEvaluated: Boolean = false,
    val shiftActive: Boolean = false,
    val alphaActive: Boolean = false,
    val hypActive: Boolean = false,
    val secondPage: Boolean = false,
    val stoPending: Boolean = false,
    val rclPending: Boolean = false,
    val baseRadix: BaseNRadix = BaseNRadix.DEC,
    val baseValue: Long = 0L,
    val settings: CalcSettings = CalcSettings(),
    val history: List<HistoryItem> = emptyList(),
    val historyIndex: Int = -1,
    val hasMemory: Boolean = false,
    val showModeDialog: Boolean = false,
    val showCalcPrompt: Boolean = false,
    val calcPromptVars: List<String> = emptyList(),
    val showSolveDialog: Boolean = false,
    val showCopySheet: Boolean = false,
    val numberPropertiesSeed: String = "28",
    val graphPresetExpr: String = "sin(x)",
    val statusToast: String? = null,
)

data class CopyFormatOption(val group: String, val label: String, val value: String)

class CalcViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LocalStore(application)
    val context = CalcContext(store.loadSettings())

    private val _state = MutableStateFlow(
        CalcUiState(
            settings = context.settings,
            history = store.loadHistory(),
        )
    )
    val state: StateFlow<CalcUiState> = _state.asStateFlow()

    fun navigate(screen: AppScreen) {
        _state.update { it.copy(screen = screen, showModeDialog = false, statusToast = null) }
    }

    fun openModePicker() = _state.update { it.copy(showModeDialog = true) }
    fun closeModePicker() = _state.update { it.copy(showModeDialog = false) }
    fun clearToast() = _state.update { it.copy(statusToast = null) }

    fun selectMode(mode: CalcMode) {
        _state.update { s ->
            val nextScreen = when (mode) {
                CalcMode.COMP, CalcMode.CMPLX, CalcMode.BASE_N -> AppScreen.CALCULATOR
                CalcMode.EQN, CalcMode.INEQ -> AppScreen.EQUATION
                CalcMode.STAT, CalcMode.DIST -> AppScreen.STAT
                CalcMode.MATRIX, CalcMode.VECTOR -> AppScreen.MATRIX_VECTOR
                CalcMode.TABLE -> AppScreen.TABLE
            }
            val updated = s.copy(
                mode = mode,
                screen = nextScreen,
                showModeDialog = false,
                errorBanner = null,
                shiftActive = false,
                alphaActive = false,
            )
            if (nextScreen == AppScreen.CALCULATOR) computeLivePreview(updated) else updated
        }
    }

    fun updateSettings(transform: (CalcSettings) -> CalcSettings) {
        val next = transform(_state.value.settings)
        context.settings = next
        store.saveSettings(next)
        _state.update { s ->
            val updated = s.copy(settings = next)
            if (!updated.doc.isEmpty) computeLivePreview(updated)
            else {
                val v = updated.lastValue
                if (v != null) {
                    val ex = Formatter.formatExactStructured(v, next)
                    val dec = Formatter.formatDecimalStructured(v, next, updated.engShift)
                    val showDec = updated.showingDecimal || !next.defaultExact
                    updated.copy(
                        exactText = ex.plain,
                        decimalText = dec.plain,
                        resultText = if (showDec) dec.plain else ex.plain,
                        exactNode = ex.node,
                        decimalNode = dec.node,
                        resultNode = if (showDec) dec.node else ex.node,
                    )
                } else updated
            }
        }
    }

    fun cycleAngleUnit() = updateSettings { s ->
        val next = when (s.angleUnit) {
            AngleUnit.DEG -> AngleUnit.RAD
            AngleUnit.RAD -> AngleUnit.GRAD
            AngleUnit.GRAD -> AngleUnit.DEG
        }
        s.copy(angleUnit = next)
    }

    fun toggleShift() = _state.update { it.copy(shiftActive = !it.shiftActive, alphaActive = false, stoPending = false, rclPending = false) }
    fun toggleAlpha() = _state.update { it.copy(alphaActive = !it.alphaActive, shiftActive = false, stoPending = false, rclPending = false) }
    fun toggleHyp() = _state.update { it.copy(hypActive = !it.hypActive, shiftActive = false, alphaActive = false) }
    fun toggleSecondPage() = _state.update { it.copy(secondPage = !it.secondPage, shiftActive = false, alphaActive = false) }
    fun zoomIn() = setDisplayFontSize(_state.value.settings.displayFontSizeSp + 3f)
    fun zoomOut() = setDisplayFontSize(_state.value.settings.displayFontSizeSp - 3f)
    fun setDisplayFontSize(sp: Float) {
        val clamped = sp.coerceIn(14f, 48f)
        if (kotlin.math.abs(clamped - _state.value.settings.displayFontSizeSp) < 0.05f) return
        updateSettings { s -> s.copy(displayFontSizeSp = clamped) }
    }
    fun openCopySheet() = _state.update { it.copy(showCopySheet = true, shiftActive = false, alphaActive = false) }
    fun dismissCopySheet() = _state.update { it.copy(showCopySheet = false) }
    fun openNumberPropertiesWith(seed: String) {
        _state.update {
            it.copy(
                numberPropertiesSeed = seed.ifBlank { "28" },
                showCopySheet = false,
                screen = AppScreen.NUMBER_PROPERTIES,
            )
        }
    }

    /** Generates all relevant input & output copyable formats for the Copy Formats sheet. */
    fun buildCopyFormats(): List<CopyFormatOption> {
        val s = _state.value
        val out = mutableListOf<CopyFormatOption>()
        val v = s.lastValue

        // Output formats
        if (s.resultText.isNotBlank()) {
            out += CopyFormatOption("Output", "Displayed Result", s.resultText)
        }
        if (s.exactText.isNotBlank() && s.exactText != s.resultText) {
            out += CopyFormatOption("Output", "Exact / Symbolic", s.exactText)
        }
        if (v is Value.Scalar) {
            val n = v.n.cleaned()
            if (n.isReal) {
                val ex = n.exact
                val fullDec = if (ex != null && ex.isInteger) {
                    ex.num.toString()
                } else {
                    n.reBig.round(java.math.MathContext(105, java.math.RoundingMode.HALF_UP))
                        .stripTrailingZeros().toPlainString()
                }
                if (fullDec != s.resultText) {
                    out += CopyFormatOption("Output", "Full Precision Decimal", fullDec)
                }
                val sciU = Formatter.formatBigDecimal(n.reBig, s.settings.copy(displayFormat = DisplayFormat.SCI, formatDigits = 10, sciStyle = SciNotationStyle.TIMES_TEN))
                val sciE = Formatter.formatBigDecimal(n.reBig, s.settings.copy(displayFormat = DisplayFormat.SCI, formatDigits = 10, sciStyle = SciNotationStyle.E_NOTATION))
                out += CopyFormatOption("Output", "Scientific (×10ⁿ)", sciU)
                out += CopyFormatOption("Output", "Scientific / Code (E)", sciE)
                if (ex != null && !ex.isInteger) {
                    val imp = Formatter.formatRational(ex, s.settings.copy(fractionStyle = FractionStyle.IMPROPER))
                    val mix = Formatter.formatRational(ex, s.settings.copy(fractionStyle = FractionStyle.MIXED))
                    out += CopyFormatOption("Output", "Fraction (a/b)", imp)
                    if (mix != imp) out += CopyFormatOption("Output", "Mixed Fraction (w a/b)", mix)
                }
                if (n.re.isFinite() && kotlin.math.abs(n.re) < 1e9) {
                    out += CopyFormatOption("Output", "DMS (° ′ ″)", Formatter.formatDms(n.re))
                }
                if (n.re.isFinite() && kotlin.math.abs(n.re) <= 1e12 && n.re == kotlin.math.floor(n.re) && kotlin.math.abs(n.re) > 1.0) {
                    out += CopyFormatOption("Output", "Prime Factorization", Formatter.formatPrimeFactorization(n.re))
                }
            } else {
                out += CopyFormatOption("Output", "Rectangular (a + bi)", Formatter.formatExact(v, s.settings.copy(complexFormat = ComplexFormat.RECTANGULAR)))
                out += CopyFormatOption("Output", "Polar (r∠θ)", Formatter.formatExact(v, s.settings.copy(complexFormat = ComplexFormat.POLAR)))
            }
        }
        val latexOut = s.resultNode.toLatex().trim()
        if (latexOut.isNotEmpty()) {
            out += CopyFormatOption("Output", "LaTeX Output", latexOut)
        }

        // Input formats
        if (!s.doc.isEmpty) {
            val dispIn = s.doc.toDisplayString()
            val exprIn = s.doc.toExpression()
            val latexIn = s.doc.toLatex()
            out += CopyFormatOption("Input", "Plain Expression", dispIn)
            if (exprIn != dispIn) {
                out += CopyFormatOption("Input", "Computable / Code Syntax", exprIn)
            }
            if (latexIn.isNotBlank()) {
                out += CopyFormatOption("Input", "LaTeX Input", latexIn)
            }
            if (s.resultText.isNotBlank()) {
                out += CopyFormatOption("Equation", "Plain (input = output)", "$dispIn = ${s.resultText}")
                if (latexIn.isNotBlank() && latexOut.isNotBlank()) {
                    out += CopyFormatOption("Equation", "LaTeX (input = output)", "$latexIn = $latexOut")
                }
            }
        }
        return out.distinctBy { it.label to it.value }
    }
    fun clearAllWithMemory() {
        clearAllVariables()
        allClear()
        _state.update { it.copy(statusToast = "Cleared screen & memory") }
    }
    fun copyableText(): String {
        val s = _state.value
        return s.resultText.ifBlank { s.doc.toDisplayString() }
    }
    fun notifyToast(msg: String) = _state.update { it.copy(statusToast = msg, shiftActive = false, alphaActive = false) }
    fun startSto() = _state.update { it.copy(stoPending = true, rclPending = false, shiftActive = false, alphaActive = false, statusToast = "STO → press A–F, X, Y, or M") }
    fun startRcl() = _state.update { it.copy(rclPending = true, stoPending = false, shiftActive = false, alphaActive = false, statusToast = "RCL → press A–F, X, Y, or M") }

    fun setBaseRadix(radix: BaseNRadix) = _state.update { computeLivePreview(it.copy(baseRadix = radix)) }

    // ---------- Live Instant Auto-Evaluation ----------

    private fun snapshotContext(settings: CalcSettings): CalcContext = CalcContext(settings).apply {
        vars.clear(); vars.putAll(context.vars)
        assignedVars.clear(); assignedVars.addAll(context.assignedVars)
        matrices.clear(); matrices.putAll(context.matrices)
        vectors.clear(); vectors.putAll(context.vectors)
    }

    private fun computeLivePreview(s: CalcUiState): CalcUiState {
        val expr = s.doc.toExpression().trim()
        if (expr.isEmpty()) {
            return s.copy(
                resultText = "",
                exactText = "",
                decimalText = "",
                resultNode = ResultNode.Text(""),
                exactNode = ResultNode.Text(""),
                decimalNode = ResultNode.Text(""),
                infoHint = null,
                errorBanner = null,
                lastValue = null,
                baseValue = 0L,
                showingDms = false,
                showingFact = false,
                engShift = 0,
            )
        }

        if (s.mode == CalcMode.BASE_N) {
            return try {
                val res = BaseNEngine.evaluate(expr, s.baseRadix, s.settings.baseNBitWidth, s.settings.baseNSigned)
                val formatted = BaseNEngine.format(res, s.baseRadix, s.settings.baseNBitWidth, s.settings.baseNSigned)
                val node = ResultNode.Text(formatted)
                s.copy(
                    baseValue = res,
                    resultText = formatted,
                    exactText = formatted,
                    decimalText = formatted,
                    resultNode = node,
                    exactNode = node,
                    decimalNode = node,
                    infoHint = "DEC: $res",
                    errorBanner = null,
                )
            } catch (ce: CalcException) {
                if (ce.error == CalcError.MATH) {
                    s.copy(resultText = "", resultNode = ResultNode.Text(""), infoHint = null, errorBanner = ce.error.title)
                } else {
                    s.copy(resultText = "", resultNode = ResultNode.Text(""), infoHint = null, errorBanner = null)
                }
            } catch (_: Exception) {
                s.copy(resultText = "", resultNode = ResultNode.Text(""), infoHint = null, errorBanner = null)
            }
        }

        return try {
            val out = Evaluator.evaluate(expr, snapshotContext(s.settings))
            val showDec = s.showingDecimal || !s.settings.defaultExact
            val sym = out.symbolicText
            val shown: String = sym ?: if (showDec) out.decimalText else out.exactText
            val shownNode: ResultNode = if (sym != null) out.exactNode
            else if (showDec) out.decimalNode else out.exactNode
            s.copy(
                lastValue = out.value,
                exactText = out.exactText,
                decimalText = out.decimalText,
                resultText = shown,
                exactNode = out.exactNode,
                decimalNode = out.decimalNode,
                resultNode = shownNode,
                infoHint = out.infoHint,
                errorBanner = null,
                showingDms = false,
                showingFact = false,
                engShift = 0,
            )
        } catch (ce: CalcException) {
            if (ce.error == CalcError.MATH || ce.error == CalcError.DIMENSION) {
                s.copy(resultText = "", exactText = "", decimalText = "", resultNode = ResultNode.Text(""), infoHint = null, lastValue = null, errorBanner = ce.error.title)
            } else {
                s.copy(resultText = "", exactText = "", decimalText = "", resultNode = ResultNode.Text(""), infoHint = null, lastValue = null, errorBanner = null)
            }
        } catch (_: Exception) {
            s.copy(resultText = "", exactText = "", decimalText = "", resultNode = ResultNode.Text(""), infoHint = null, lastValue = null, errorBanner = null)
        }
    }

    // ---------- Document Editing ----------

    fun insertAtom(display: String, expr: String = display, continueFromAns: Boolean = false) {
        _state.update { s ->
            // Handle STO/RCL variable tap
            val vName = expr.trim()
            if (s.stoPending && vName in listOf("A", "B", "C", "D", "E", "F", "X", "Y", "M")) {
                val valToStore = s.lastValue ?: tryEvaluateCurrent(s.doc) ?: Num.ZERO.v()
                context.setVar(vName, valToStore)
                return@update s.copy(
                    stoPending = false,
                    hasMemory = isMemoryNonZero(),
                    statusToast = "Stored in $vName = ${Formatter.formatExact(valToStore, s.settings)}",
                )
            }
            if (s.rclPending && vName in listOf("A", "B", "C", "D", "E", "F", "X", "Y", "M")) {
                val v = context.getVar(vName)
                val txt = Formatter.formatExact(v, s.settings)
                return@update computeLivePreview(
                    s.copy(
                        rclPending = false,
                        doc = s.doc.insertAtom(vName),
                        statusToast = "$vName = $txt",
                    )
                )
            }

            var doc = s.doc
            if (s.justEvaluated) {
                doc = if (continueFromAns && s.lastValue != null) {
                    MathDocument.EMPTY.insertAtom("Ans")
                } else {
                    MathDocument.EMPTY
                }
            }
            val nextDoc = doc.insertAtom(display, expr)
            computeLivePreview(
                s.copy(
                    doc = nextDoc,
                    justEvaluated = false,
                    shiftActive = false,
                    alphaActive = false,
                    hypActive = false,
                    errorBanner = null,
                    historyIndex = -1,
                )
            )
        }
    }

    fun insertTemplate(item: MathItem, initialSlot: Int = 0, capturePreceding: Boolean = false) {
        _state.update { s ->
            val base = if (s.justEvaluated) MathDocument.EMPTY else s.doc
            computeLivePreview(
                s.copy(
                    doc = base.insertTemplate(item, initialSlot, capturePreceding),
                    justEvaluated = false,
                    shiftActive = false,
                    alphaActive = false,
                    errorBanner = null,
                )
            )
        }
    }

    fun insertFilledPower(display: String, expr: String = display) {
        _state.update { s ->
            val base = if (s.justEvaluated && s.lastValue != null) MathDocument.EMPTY.insertAtom("Ans") else s.doc
            computeLivePreview(
                s.copy(
                    doc = base.insertFilledPower(display, expr),
                    justEvaluated = false,
                    shiftActive = false,
                    alphaActive = false,
                    errorBanner = null,
                )
            )
        }
    }

    fun insertFunctionCall(displayPrefix: String, exprPrefix: String = displayPrefix) {
        _state.update { s ->
            val base = if (s.justEvaluated) MathDocument.EMPTY else s.doc
            var d = base.insertAtom(displayPrefix, exprPrefix)
            if (s.settings.autoCloseBracket) {
                d = d.insertAtom(")").moveLeft()
            }
            computeLivePreview(
                s.copy(
                    doc = d,
                    justEvaluated = false,
                    shiftActive = false,
                    alphaActive = false,
                    hypActive = false,
                    errorBanner = null,
                )
            )
        }
    }

    fun insertRawText(raw: String, replaceDoc: Boolean = false) {
        _state.update { s ->
            val next = if (replaceDoc || s.justEvaluated) MathDocument.fromPlainString(raw)
            else {
                var d = s.doc
                for (item in MathDocument.fromPlainString(raw).root.items) {
                    if (item is MathItem.Atom) d = d.insertAtom(item.display, item.expr)
                }
                d
            }
            computeLivePreview(s.copy(doc = next, justEvaluated = false, errorBanner = null, screen = AppScreen.CALCULATOR))
        }
    }

    fun moveCursorTo(cursor: Cursor) = _state.update { it.copy(doc = it.doc.copy(cursor = cursor), justEvaluated = false) }
    fun moveLeft() = _state.update { it.copy(doc = it.doc.moveLeft(), justEvaluated = false) }
    fun moveRight() = _state.update { it.copy(doc = it.doc.moveRight(), justEvaluated = false) }

    fun moveUp() {
        val s = _state.value
        val up = s.doc.moveUp()
        if (up != null) {
            _state.update { it.copy(doc = up, justEvaluated = false) }
        } else if (s.history.isNotEmpty()) {
            val nextIdx = (s.historyIndex + 1).coerceAtMost(s.history.lastIndex)
            val entry = s.history[nextIdx]
            _state.update {
                computeLivePreview(
                    it.copy(
                        historyIndex = nextIdx,
                        doc = MathDocument.fromPlainString(entry.rawExpr),
                        justEvaluated = true,
                        errorBanner = null,
                    )
                )
            }
        }
    }

    fun moveDown() {
        val s = _state.value
        val down = s.doc.moveDown()
        if (down != null) {
            _state.update { it.copy(doc = down, justEvaluated = false) }
        } else if (s.historyIndex > 0) {
            val nextIdx = s.historyIndex - 1
            val entry = s.history[nextIdx]
            _state.update {
                computeLivePreview(
                    it.copy(
                        historyIndex = nextIdx,
                        doc = MathDocument.fromPlainString(entry.rawExpr),
                        justEvaluated = true,
                        errorBanner = null,
                    )
                )
            }
        }
    }

    fun backspace() = _state.update { computeLivePreview(it.copy(doc = it.doc.backspace(), justEvaluated = false, errorBanner = null)) }

    fun allClear() = _state.update {
        it.copy(
            doc = MathDocument.EMPTY,
            resultText = "",
            exactText = "",
            decimalText = "",
            resultNode = ResultNode.Text(""),
            exactNode = ResultNode.Text(""),
            decimalNode = ResultNode.Text(""),
            infoHint = null,
            errorBanner = null,
            showingDecimal = false,
            showingDms = false,
            showingFact = false,
            engShift = 0,
            justEvaluated = false,
            shiftActive = false,
            alphaActive = false,
            hypActive = false,
            stoPending = false,
            rclPending = false,
            historyIndex = -1,
        )
    }

    // ---------- Evaluation & Result Format Toggles ----------

    fun evaluate(forceDecimal: Boolean = false) {
        val s = _state.value
        val expr = s.doc.toExpression().trim()
        if (expr.isEmpty()) return

        if (s.mode == CalcMode.BASE_N) {
            try {
                val res = BaseNEngine.evaluate(expr, s.baseRadix, s.settings.baseNBitWidth, s.settings.baseNSigned)
                val formatted = BaseNEngine.format(res, s.baseRadix, s.settings.baseNBitWidth, s.settings.baseNSigned)
                val entry = HistoryItem(System.currentTimeMillis(), s.doc.toDisplayString(), expr, formatted, "BASE-${s.baseRadix.label}")
                val newHist = (listOf(entry) + s.history).take(150)
                store.saveHistory(newHist)
                val node = ResultNode.Text(formatted)
                _state.update {
                    it.copy(
                        baseValue = res,
                        resultText = formatted,
                        exactText = formatted,
                        decimalText = formatted,
                        resultNode = node,
                        exactNode = node,
                        decimalNode = node,
                        infoHint = "DEC: $res",
                        errorBanner = null,
                        justEvaluated = true,
                        history = newHist,
                        shiftActive = false,
                        alphaActive = false,
                    )
                }
            } catch (ce: CalcException) {
                _state.update { it.copy(errorBanner = "${ce.error.title}: ${ce.message ?: ce.error.hint}", shiftActive = false, alphaActive = false) }
            } catch (_: Exception) {
                _state.update { it.copy(errorBanner = CalcError.SYNTAX.title, shiftActive = false, alphaActive = false) }
            }
            return
        }

        try {
            val out = Evaluator.evaluate(expr, context)
            out.value?.let { context.recordAns(it) }
            val showDec = forceDecimal || !s.settings.defaultExact
            val sym = out.symbolicText
            val shown: String = sym ?: if (showDec) out.decimalText else out.exactText
            val shownNode: ResultNode = if (sym != null) out.exactNode
            else if (showDec) out.decimalNode else out.exactNode
            val entry = HistoryItem(System.currentTimeMillis(), s.doc.toDisplayString(), expr, shown, s.mode.label)
            val newHist = (listOf(entry) + s.history).take(150)
            store.saveHistory(newHist)

            _state.update {
                it.copy(
                    lastValue = out.value,
                    exactText = out.exactText,
                    decimalText = out.decimalText,
                    resultText = shown,
                    exactNode = out.exactNode,
                    decimalNode = out.decimalNode,
                    resultNode = shownNode,
                    infoHint = out.infoHint,
                    errorBanner = null,
                    showingDecimal = showDec,
                    showingDms = false,
                    showingFact = false,
                    engShift = 0,
                    justEvaluated = true,
                    shiftActive = false,
                    alphaActive = false,
                    hypActive = false,
                    history = newHist,
                )
            }
        } catch (ce: CalcException) {
            _state.update {
                it.copy(
                    errorBanner = "${ce.error.title}${ce.message?.takeIf { m -> m != ce.error.title }?.let { m -> " — $m" } ?: ""}",
                    shiftActive = false,
                    alphaActive = false,
                )
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    errorBanner = "Syntax ERROR",
                    shiftActive = false,
                    alphaActive = false,
                )
            }
        }
    }

    fun toggleSd() {
        _state.update { s ->
            val v = s.lastValue ?: return@update s
            val nextDec = !s.showingDecimal
            val fmt = if (nextDec) Formatter.formatDecimalStructured(v, s.settings, 0) else Formatter.formatExactStructured(v, s.settings)
            s.copy(showingDecimal = nextDec, showingDms = false, showingFact = false, engShift = 0, resultText = fmt.plain, resultNode = fmt.node)
        }
    }

    fun toggleMixedFraction() {
        val next = if (_state.value.settings.fractionStyle == FractionStyle.IMPROPER) FractionStyle.MIXED else FractionStyle.IMPROPER
        _state.update { it.copy(showingDecimal = false, statusToast = "Fraction: ${next.label}") }
        updateSettings { it.copy(fractionStyle = next) }
    }

    fun shiftEng(delta: Int) {
        _state.update { s ->
            val v = s.lastValue ?: return@update s
            val nextShift = s.engShift + delta
            val fmt = Formatter.formatDecimalStructured(v, s.settings, nextShift)
            s.copy(engShift = nextShift, showingDecimal = true, showingDms = false, showingFact = false, resultText = fmt.plain, resultNode = fmt.node, shiftActive = false)
        }
    }

    fun toggleDmsDisplay() {
        _state.update { s ->
            val n = (s.lastValue as? Value.Scalar)?.n ?: return@update s
            if (!n.isReal) return@update s
            val nextDms = !s.showingDms
            if (nextDms) {
                val txt = Formatter.formatDms(n.re)
                s.copy(showingDms = true, showingFact = false, resultText = txt, resultNode = ResultNode.Text(txt))
            } else {
                val txt = if (s.showingDecimal) s.decimalText else s.exactText
                val node = if (s.showingDecimal) s.decimalNode else s.exactNode
                s.copy(showingDms = false, showingFact = false, resultText = txt, resultNode = node)
            }
        }
    }

    fun togglePrimeFactor() {
        _state.update { s ->
            val n = (s.lastValue as? Value.Scalar)?.n ?: return@update s
            if (!n.isReal) return@update s
            val nextFact = !s.showingFact
            if (nextFact) {
                val txt = Formatter.formatPrimeFactorization(n.re)
                s.copy(showingFact = true, showingDms = false, resultText = txt, resultNode = ResultNode.Text(txt), shiftActive = false)
            } else {
                s.copy(showingFact = false, showingDms = false, resultText = s.exactText, resultNode = s.exactNode, shiftActive = false)
            }
        }
    }

    fun memoryAdd(subtract: Boolean = false) {
        val s = _state.value
        val cur = s.lastValue ?: tryEvaluateCurrent(s.doc) ?: return
        val m = context.getVar("M").scalar()
        val delta = cur.scalar()
        val next = if (subtract) m - delta else m + delta
        context.setVar("M", next.v())
        _state.update {
            it.copy(
                hasMemory = isMemoryNonZero(),
                shiftActive = false,
                statusToast = "M = ${Formatter.formatExact(next.v(), s.settings)}",
            )
        }
    }

    fun openCalcPrompt() {
        val expr = _state.value.doc.toExpression()
        if (expr.isBlank()) return
        val varsFound = listOf("A", "B", "C", "D", "E", "F", "X", "Y", "x", "y").filter { v ->
            Regex("(?<![A-Za-z0-9_])$v(?![A-Za-z0-9_])").containsMatchIn(expr)
        }.map { it.uppercase() }.distinct()
        _state.update { it.copy(showCalcPrompt = true, calcPromptVars = varsFound.ifEmpty { listOf("X") }, shiftActive = false) }
    }

    fun dismissCalcPrompt() = _state.update { it.copy(showCalcPrompt = false) }

    fun executeCalcWithVars(values: Map<String, Double>) {
        for ((k, v) in values) context.setVar(k, Num.real(v).v())
        _state.update { it.copy(showCalcPrompt = false) }
        evaluate()
    }

    fun openSolveDialog() = _state.update { it.copy(showSolveDialog = true, shiftActive = false) }
    fun dismissSolveDialog() = _state.update { it.copy(showSolveDialog = false) }

    fun executeNumericSolve(initialGuess: Double) {
        val expr = _state.value.doc.toExpression()
        _state.update { it.copy(showSolveDialog = false) }
        try {
            val root = Evaluator.solveNumeric(expr, "x", initialGuess, context)
            val v = Num.real(root).v()
            context.setVar("X", v)
            context.recordAns(v)
            val fmt = Formatter.formatExactStructured(v, context.settings)
            val dec = Formatter.formatDecimalStructured(v, context.settings)
            val eqNode = ResultNode.Row(listOf(ResultNode.Text("x", italic = true), ResultNode.Text(" = "), fmt.node))
            _state.update {
                it.copy(
                    lastValue = v,
                    exactText = "x = ${fmt.plain}",
                    decimalText = "x = ${dec.plain}",
                    resultText = "x = ${fmt.plain}",
                    exactNode = eqNode,
                    decimalNode = ResultNode.Row(listOf(ResultNode.Text("x", italic = true), ResultNode.Text(" = "), dec.node)),
                    resultNode = eqNode,
                    infoHint = "SOLVE (x₀ = $initialGuess)",
                    errorBanner = null,
                    justEvaluated = true,
                )
            }
        } catch (ce: CalcException) {
            _state.update { it.copy(errorBanner = ce.error.title) }
        }
    }

    fun openGraphWith(expr: String) {
        _state.update { it.copy(graphPresetExpr = expr, screen = AppScreen.GRAPH_2D) }
    }

    fun setVariable(name: String, rawValue: String) {
        val v = try {
            Evaluator.evaluate(rawValue, context).value ?: Num.ZERO.v()
        } catch (_: Exception) { Num.ZERO.v() }
        context.setVar(name, v)
        _state.update { it.copy(hasMemory = isMemoryNonZero(), statusToast = "$name updated") }
    }

    fun clearAllVariables() {
        listOf("A", "B", "C", "D", "E", "F", "X", "Y", "M", "Ans", "PreAns").forEach {
            context.setVar(it, Num.ZERO.v())
        }
        context.assignedVars.clear()
        _state.update { it.copy(hasMemory = false, statusToast = "All variables cleared") }
    }

    fun clearHistory() {
        store.saveHistory(emptyList())
        _state.update { it.copy(history = emptyList(), historyIndex = -1) }
    }

    fun deleteHistoryItem(id: Long) {
        val next = _state.value.history.filterNot { it.id == id }
        store.saveHistory(next)
        _state.update { it.copy(history = next) }
    }

    private fun tryEvaluateCurrent(doc: MathDocument): Value? = try {
        val e = doc.toExpression().trim()
        if (e.isEmpty()) null else Evaluator.evaluate(e, context).value
    } catch (_: Exception) { null }

    private fun isMemoryNonZero(): Boolean {
        val m = context.getVar("M")
        return m is Value.Scalar && !m.n.isZero
    }
}
