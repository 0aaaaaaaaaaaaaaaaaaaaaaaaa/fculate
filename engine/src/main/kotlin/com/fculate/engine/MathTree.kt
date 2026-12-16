package com.fculate.engine

/**
 * 2D Natural Textbook expression document model.
 * Every expression is a tree of [Seq] (ordered list of [MathItem]s), where compound
 * math constructs (fractions, powers, roots, integrals, derivatives, sums, logs, abs)
 * own child [Seq] slots. A [Cursor] identifies a unique insertion slot & index inside the tree.
 */
data class Seq(val items: List<MathItem> = emptyList()) {
    val isEmpty get() = items.isEmpty()
    val size get() = items.size
}

sealed class MathItem {
    /** Atomic token displayed inline, e.g. "7", "+", "sin(", "π", "Ans", "MatA". */
    data class Atom(val display: String, val expr: String = display) : MathItem()

    /** Standard fraction num / den. */
    data class Frac(val num: Seq = Seq(), val den: Seq = Seq()) : MathItem()

    /** Mixed fraction whole + num / den. */
    data class MixedFrac(val whole: Seq = Seq(), val num: Seq = Seq(), val den: Seq = Seq()) : MathItem()

    /** Square root √(radicand). */
    data class Sqrt(val body: Seq = Seq()) : MathItem()

    /** Nth root ⁿ√(radicand). */
    data class NthRoot(val index: Seq = Seq(), val body: Seq = Seq()) : MathItem()

    /** Superscript exponent attached to the preceding item(s). */
    data class Superscript(val exp: Seq = Seq()) : MathItem()

    /** Logarithm with explicit base: log_base(arg). */
    data class LogBase(val base: Seq = Seq(), val arg: Seq = Seq()) : MathItem()

    /** Absolute value bars |body|. */
    data class Abs(val body: Seq = Seq()) : MathItem()

    /** Definite integral ∫_lower^upper (body) dx. */
    data class Integral(val body: Seq = Seq(), val lower: Seq = Seq(), val upper: Seq = Seq()) : MathItem()

    /** Numerical/symbolic derivative d/dx(body)|_{x=at}. */
    data class Derivative(val body: Seq = Seq(), val at: Seq = Seq()) : MathItem()

    /** Summation Σ_{x=lower}^{upper} (body). */
    data class Sum(val body: Seq = Seq(), val lower: Seq = Seq(), val upper: Seq = Seq()) : MathItem()

    /** Product Π_{x=lower}^{upper} (body). */
    data class Prod(val body: Seq = Seq(), val lower: Seq = Seq(), val upper: Seq = Seq()) : MathItem()

    fun slotCount(): Int = when (this) {
        is Atom -> 0
        is Frac -> 2
        is MixedFrac -> 3
        is Sqrt -> 1
        is NthRoot -> 2
        is Superscript -> 1
        is LogBase -> 2
        is Abs -> 1
        is Integral -> 3 // 0: body, 1: lower, 2: upper
        is Derivative -> 2 // 0: body, 1: at
        is Sum -> 3 // 0: body, 1: lower, 2: upper
        is Prod -> 3 // 0: body, 1: lower, 2: upper
    }

    fun slot(idx: Int): Seq = when (this) {
        is Atom -> error("Atom has no slots")
        is Frac -> if (idx == 0) num else den
        is MixedFrac -> when (idx) { 0 -> whole; 1 -> num; else -> den }
        is Sqrt -> body
        is NthRoot -> if (idx == 0) index else body
        is Superscript -> exp
        is LogBase -> if (idx == 0) base else arg
        is Abs -> body
        is Integral -> when (idx) { 0 -> body; 1 -> lower; else -> upper }
        is Derivative -> if (idx == 0) body else at
        is Sum -> when (idx) { 0 -> body; 1 -> lower; else -> upper }
        is Prod -> when (idx) { 0 -> body; 1 -> lower; else -> upper }
    }

    fun withSlot(idx: Int, seq: Seq): MathItem = when (this) {
        is Atom -> this
        is Frac -> if (idx == 0) copy(num = seq) else copy(den = seq)
        is MixedFrac -> when (idx) { 0 -> copy(whole = seq); 1 -> copy(num = seq); else -> copy(den = seq) }
        is Sqrt -> copy(body = seq)
        is NthRoot -> if (idx == 0) copy(index = seq) else copy(body = seq)
        is Superscript -> copy(exp = seq)
        is LogBase -> if (idx == 0) copy(base = seq) else copy(arg = seq)
        is Abs -> copy(body = seq)
        is Integral -> when (idx) { 0 -> copy(body = seq); 1 -> copy(lower = seq); else -> copy(upper = seq) }
        is Derivative -> if (idx == 0) copy(body = seq) else copy(at = seq)
        is Sum -> when (idx) { 0 -> copy(body = seq); 1 -> copy(lower = seq); else -> copy(upper = seq) }
        is Prod -> when (idx) { 0 -> copy(body = seq); 1 -> copy(lower = seq); else -> copy(upper = seq) }
    }

    /** Natural left-to-right slot traversal order (e.g. Integral: lower -> upper -> body). */
    fun visualSlotOrder(): List<Int> = when (this) {
        is Atom -> emptyList()
        is Frac -> listOf(0, 1)
        is MixedFrac -> listOf(0, 1, 2)
        is Sqrt -> listOf(0)
        is NthRoot -> listOf(0, 1)
        is Superscript -> listOf(0)
        is LogBase -> listOf(0, 1)
        is Abs -> listOf(0)
        is Integral -> listOf(1, 2, 0)
        is Derivative -> listOf(0, 1)
        is Sum -> listOf(1, 2, 0)
        is Prod -> listOf(1, 2, 0)
    }
}

/** One descent step from a [Seq] into item at [itemIndex], child slot [slotIndex]. */
data class PathStep(val itemIndex: Int, val slotIndex: Int)

/** Immutable cursor inside a [MathDocument]. */
data class Cursor(val path: List<PathStep> = emptyList(), val offset: Int = 0)

/** Immutable 2D math document + cursor state. */
data class MathDocument(
    val root: Seq = Seq(),
    val cursor: Cursor = Cursor(),
) {
    val isEmpty: Boolean get() = root.isEmpty

    companion object {
        val EMPTY = MathDocument()

        /** Parses a simple linear string into a flat [MathDocument] (used for history/presets). */
        fun fromPlainString(s: String): MathDocument {
            val items = mutableListOf<MathItem>()
            var i = 0
            while (i < s.length) {
                val matched = multiCharTokens.firstOrNull { s.startsWith(it, i) }
                if (matched != null) {
                    items += MathItem.Atom(matched)
                    i += matched.length
                } else {
                    items += MathItem.Atom(s[i].toString())
                    i++
                }
            }
            return MathDocument(Seq(items), Cursor(emptyList(), items.size))
        }

        private val multiCharTokens = listOf(
            "PreAns", "RanInt(", "Ran#", "MatAns", "VctAns",
            "MatA", "MatB", "MatC", "MatD", "VctA", "VctB", "VctC", "VctD",
            "sin⁻¹(", "cos⁻¹(", "tan⁻¹(", "asinh(", "acosh(", "atanh(",
            "sinh(", "cosh(", "tanh(", "sin(", "cos(", "tan(", "csc(", "sec(", "cot(",
            "asin(", "acos(", "atan(", "ln(", "log(", "Abs(", "Pol(", "Rec(",
            "gcd(", "lcm(", "mod(", "det(", "Trn(", "Rref(", "Ref(", "Dot(", "Cross(",
            "Ans", "nPr", "nCr", "×10^", "÷R",
            "simplify(", "expand(", "factor(", "diff(", "integrate(", "solve(", "taylor(", "limit(", "apart(", "together("
        )
    }

    /** Returns the [Seq] currently focused by [cursor]. */
    fun currentSeq(): Seq = seqAt(root, cursor.path)

    private fun seqAt(seq: Seq, path: List<PathStep>): Seq {
        var cur = seq
        for (step in path) {
            cur = cur.items[step.itemIndex].slot(step.slotIndex)
        }
        return cur
    }

    private fun replaceSeqAt(seq: Seq, path: List<PathStep>, transform: (Seq) -> Seq): Seq {
        if (path.isEmpty()) return transform(seq)
        val head = path.first()
        val item = seq.items[head.itemIndex]
        val updatedSlot = replaceSeqAt(item.slot(head.slotIndex), path.drop(1), transform)
        val updatedItems = seq.items.toMutableList()
        updatedItems[head.itemIndex] = item.withSlot(head.slotIndex, updatedSlot)
        return Seq(updatedItems)
    }

    fun insertAtom(display: String, expr: String = display): MathDocument {
        val idx = cursor.offset
        val newRoot = replaceSeqAt(root, cursor.path) { seq ->
            val list = seq.items.toMutableList()
            list.add(idx.coerceIn(0, list.size), MathItem.Atom(display, expr))
            Seq(list)
        }
        return MathDocument(newRoot, cursor.copy(offset = idx + 1))
    }

    /**
     * Inserts a 2D template item and places the cursor inside [initialSlot].
     * For [MathItem.Frac], if the cursor immediately follows a plain number/variable/closing paren
     * and [capturePreceding] is true, pulls that preceding term into the numerator (authentic 991 UX!).
     */
    fun insertTemplate(item: MathItem, initialSlot: Int = 0, capturePreceding: Boolean = false): MathDocument {
        val cur = currentSeq()
        val pos = cursor.offset.coerceIn(0, cur.size)
        if (capturePreceding && item is MathItem.Frac && pos > 0) {
            val captured = extractPrecedingTerm(cur.items, pos)
            if (captured.isNotEmpty()) {
                val startIdx = pos - captured.size
                val frac = MathItem.Frac(num = Seq(captured), den = Seq())
                val newRoot = replaceSeqAt(root, cursor.path) { seq ->
                    val list = seq.items.toMutableList()
                    repeat(captured.size) { list.removeAt(startIdx) }
                    list.add(startIdx, frac)
                    Seq(list)
                }
                return MathDocument(newRoot, Cursor(cursor.path + PathStep(startIdx, 1), 0))
            }
        }
        val newRoot = replaceSeqAt(root, cursor.path) { seq ->
            val list = seq.items.toMutableList()
            list.add(pos, item)
            Seq(list)
        }
        return if (item.slotCount() > 0) {
            val slot = initialSlot.coerceIn(0, item.slotCount() - 1)
            MathDocument(newRoot, Cursor(cursor.path + PathStep(pos, slot), 0))
        } else {
            MathDocument(newRoot, cursor.copy(offset = pos + 1))
        }
    }

    /** Inserts a superscript filled with [exponentDisplay] (e.g. `x²`, `x³`, `x⁻¹`), keeping cursor outside. */
    fun insertFilledPower(exponentDisplay: String, exponentExpr: String = exponentDisplay): MathDocument {
        val sup = MathItem.Superscript(Seq(listOf(MathItem.Atom(exponentDisplay, exponentExpr))))
        val pos = cursor.offset
        val newRoot = replaceSeqAt(root, cursor.path) { seq ->
            val list = seq.items.toMutableList()
            list.add(pos.coerceIn(0, list.size), sup)
            Seq(list)
        }
        return MathDocument(newRoot, cursor.copy(offset = pos + 1))
    }

    private fun extractPrecedingTerm(items: List<MathItem>, endExclusive: Int): List<MathItem> {
        var i = endExclusive - 1
        val last = items[i]
        if (last is MathItem.Atom && last.display == ")") {
            var depth = 0
            while (i >= 0) {
                val it = items[i]
                if (it is MathItem.Atom) {
                    if (it.display == ")") depth++
                    else if (it.display.endsWith("(")) {
                        depth--
                        if (depth == 0) return items.subList(i, endExclusive)
                    }
                }
                i--
            }
            return emptyList()
        }
        val stopOps = setOf("+", "-", "−", "×", "÷", "*", "/", "=", ",", "(", "∠", "nPr", "nCr")
        while (i >= 0) {
            val it = items[i]
            if (it is MathItem.Atom && (it.display in stopOps || it.display.endsWith("("))) break
            i--
        }
        return items.subList(i + 1, endExclusive)
    }

    /** Moves cursor one logical step left (entering templates from the right). */
    fun moveLeft(): MathDocument {
        val cur = currentSeq()
        val pos = cursor.offset.coerceIn(0, cur.size)
        if (pos > 0) {
            val leftItem = cur.items[pos - 1]
            val slots = leftItem.visualSlotOrder()
            return if (slots.isNotEmpty()) {
                val lastSlot = slots.last()
                val slotSeq = leftItem.slot(lastSlot)
                copy(cursor = Cursor(cursor.path + PathStep(pos - 1, lastSlot), slotSeq.size))
            } else {
                copy(cursor = cursor.copy(offset = pos - 1))
            }
        }
        if (cursor.path.isEmpty()) {
            // Wrap to end of document (like Casio REPLAY left at start)
            return copy(cursor = Cursor(emptyList(), root.size))
        }
        val parentPath = cursor.path.dropLast(1)
        val step = cursor.path.last()
        val parentSeq = seqAt(root, parentPath)
        val parentItem = parentSeq.items[step.itemIndex]
        val order = parentItem.visualSlotOrder()
        val idxInOrder = order.indexOf(step.slotIndex)
        return if (idxInOrder > 0) {
            val prevSlot = order[idxInOrder - 1]
            copy(cursor = Cursor(parentPath + PathStep(step.itemIndex, prevSlot), parentItem.slot(prevSlot).size))
        } else {
            copy(cursor = Cursor(parentPath, step.itemIndex))
        }
    }

    /** Moves cursor one logical step right (entering templates from the left). */
    fun moveRight(): MathDocument {
        val cur = currentSeq()
        val pos = cursor.offset.coerceIn(0, cur.size)
        if (pos < cur.size) {
            val rightItem = cur.items[pos]
            val slots = rightItem.visualSlotOrder()
            return if (slots.isNotEmpty()) {
                val firstSlot = slots.first()
                copy(cursor = Cursor(cursor.path + PathStep(pos, firstSlot), 0))
            } else {
                copy(cursor = cursor.copy(offset = pos + 1))
            }
        }
        if (cursor.path.isEmpty()) {
            // Wrap to start of document
            return copy(cursor = Cursor(emptyList(), 0))
        }
        val parentPath = cursor.path.dropLast(1)
        val step = cursor.path.last()
        val parentSeq = seqAt(root, parentPath)
        val parentItem = parentSeq.items[step.itemIndex]
        val order = parentItem.visualSlotOrder()
        val idxInOrder = order.indexOf(step.slotIndex)
        return if (idxInOrder >= 0 && idxInOrder + 1 < order.size) {
            val nextSlot = order[idxInOrder + 1]
            copy(cursor = Cursor(parentPath + PathStep(step.itemIndex, nextSlot), 0))
        } else {
            copy(cursor = Cursor(parentPath, step.itemIndex + 1))
        }
    }

    /** Moves up between stacked slots (denominator -> numerator, lower -> upper bound). */
    fun moveUp(): MathDocument? {
        if (cursor.path.isEmpty()) return null
        val parentPath = cursor.path.dropLast(1)
        val step = cursor.path.last()
        val item = seqAt(root, parentPath).items[step.itemIndex]
        val targetSlot = when (item) {
            is MathItem.Frac -> if (step.slotIndex == 1) 0 else null
            is MathItem.MixedFrac -> if (step.slotIndex == 2) 1 else null
            is MathItem.Integral -> if (step.slotIndex == 1) 2 else null
            is MathItem.Sum -> if (step.slotIndex == 1) 2 else null
            is MathItem.Prod -> if (step.slotIndex == 1) 2 else null
            else -> null
        } ?: return null
        val targetLen = item.slot(targetSlot).size
        val atEnd = cursor.offset >= item.slot(step.slotIndex).size
        val nextOffset = if (atEnd) targetLen else cursor.offset.coerceAtMost(targetLen)
        return copy(cursor = Cursor(parentPath + PathStep(step.itemIndex, targetSlot), nextOffset))
    }

    /** Moves down between stacked slots (numerator -> denominator, upper -> lower bound). */
    fun moveDown(): MathDocument? {
        if (cursor.path.isEmpty()) return null
        val parentPath = cursor.path.dropLast(1)
        val step = cursor.path.last()
        val item = seqAt(root, parentPath).items[step.itemIndex]
        val targetSlot = when (item) {
            is MathItem.Frac -> if (step.slotIndex == 0) 1 else null
            is MathItem.MixedFrac -> if (step.slotIndex == 1) 2 else null
            is MathItem.Integral -> if (step.slotIndex == 2) 1 else null
            is MathItem.Sum -> if (step.slotIndex == 2) 1 else null
            is MathItem.Prod -> if (step.slotIndex == 2) 1 else null
            else -> null
        } ?: return null
        val targetLen = item.slot(targetSlot).size
        val atEnd = cursor.offset >= item.slot(step.slotIndex).size
        val nextOffset = if (atEnd) targetLen else cursor.offset.coerceAtMost(targetLen)
        return copy(cursor = Cursor(parentPath + PathStep(step.itemIndex, targetSlot), nextOffset))
    }

    /** Deletes item immediately before cursor, or unwraps/deletes template cleanly. */
    fun backspace(): MathDocument {
        val cur = currentSeq()
        val pos = cursor.offset.coerceIn(0, cur.size)
        if (pos > 0) {
            val prev = cur.items[pos - 1]
            if (prev.slotCount() > 0) {
                // If all slots empty, remove the whole template; otherwise enter its last slot!
                val allEmpty = (0 until prev.slotCount()).all { prev.slot(it).isEmpty }
                if (!allEmpty) {
                    val lastSlot = prev.visualSlotOrder().last()
                    return copy(cursor = Cursor(cursor.path + PathStep(pos - 1, lastSlot), prev.slot(lastSlot).size))
                }
            }
            val newRoot = replaceSeqAt(root, cursor.path) { seq ->
                val list = seq.items.toMutableList()
                list.removeAt(pos - 1)
                Seq(list)
            }
            return MathDocument(newRoot, cursor.copy(offset = pos - 1))
        }
        // At start of a child slot: unwrap if first slot or move out/remove template
        if (cursor.path.isEmpty()) return this
        val parentPath = cursor.path.dropLast(1)
        val step = cursor.path.last()
        val parentSeq = seqAt(root, parentPath)
        val item = parentSeq.items[step.itemIndex]
        // Replace template with its non-empty primary content if user backspaces from start of first slot
        val order = item.visualSlotOrder()
        if (step.slotIndex == order.first()) {
            val keep = if (item is MathItem.Frac) item.num.items + item.den.items
            else if (item is MathItem.Sqrt) item.body.items
            else if (item is MathItem.Abs) item.body.items
            else emptyList()
            val newRoot = replaceSeqAt(root, parentPath) { seq ->
                val list = seq.items.toMutableList()
                list.removeAt(step.itemIndex)
                list.addAll(step.itemIndex, keep)
                Seq(list)
            }
            return MathDocument(newRoot, Cursor(parentPath, step.itemIndex))
        }
        return moveLeft()
    }

    /** Converts the 2D math document into an evaluatable expression string. */
    fun toExpression(): String = seqToExpr(root)

    /** Converts the 2D math document into a compact human-readable linear preview (for history). */
    fun toDisplayString(): String = seqToDisplay(root)

    /** Converts the 2D math document into publication-grade LaTeX markup. */
    fun toLatex(): String = seqToLatex(root)

    private fun seqToLatex(seq: Seq): String {
        val sb = StringBuilder()
        for (item in seq.items) {
            when (item) {
                is MathItem.Atom -> sb.append(
                    when (item.display) {
                        "×" -> "\\times "
                        "÷" -> "\\div "
                        "−" -> "-"
                        "π" -> "\\pi "
                        "∞" -> "\\infty "
                        "∠" -> "\\angle "
                        "sin(" -> "\\sin("
                        "cos(" -> "\\cos("
                        "tan(" -> "\\tan("
                        "sin⁻¹(" -> "\\sin^{-1}("
                        "cos⁻¹(" -> "\\cos^{-1}("
                        "tan⁻¹(" -> "\\tan^{-1}("
                        "ln(" -> "\\ln("
                        "log(" -> "\\log("
                        "×10^" -> "\\times 10^{}"
                        else -> item.display
                    }
                )
                is MathItem.Frac -> sb.append("\\frac{").append(seqToLatex(item.num)).append("}{").append(seqToLatex(item.den)).append("}")
                is MathItem.MixedFrac -> sb.append(seqToLatex(item.whole)).append("\\frac{").append(seqToLatex(item.num)).append("}{").append(seqToLatex(item.den)).append("}")
                is MathItem.Sqrt -> sb.append("\\sqrt{").append(seqToLatex(item.body)).append("}")
                is MathItem.NthRoot -> sb.append("\\sqrt[").append(seqToLatex(item.index)).append("]{").append(seqToLatex(item.body)).append("}")
                is MathItem.Superscript -> sb.append("^{").append(seqToLatex(item.exp)).append("}")
                is MathItem.LogBase -> sb.append("\\log_{").append(seqToLatex(item.base)).append("}\\left(").append(seqToLatex(item.arg)).append("\\right)")
                is MathItem.Abs -> sb.append("\\left|").append(seqToLatex(item.body)).append("\\right|")
                is MathItem.Integral -> {
                    if (item.lower.isEmpty && item.upper.isEmpty) {
                        sb.append("\\int ").append(seqToLatex(item.body)).append("\\,dx")
                    } else {
                        sb.append("\\int_{").append(seqToLatex(item.lower)).append("}^{").append(seqToLatex(item.upper)).append("} ").append(seqToLatex(item.body)).append("\\,dx")
                    }
                }
                is MathItem.Derivative -> {
                    if (item.at.isEmpty) {
                        sb.append("\\frac{d}{dx}\\left(").append(seqToLatex(item.body)).append("\\right)")
                    } else {
                        sb.append("\\left.\\frac{d}{dx}\\left(").append(seqToLatex(item.body)).append("\\right)\\right|_{x=").append(seqToLatex(item.at)).append("}")
                    }
                }
                is MathItem.Sum -> sb.append("\\sum_{x=").append(seqToLatex(item.lower)).append("}^{").append(seqToLatex(item.upper)).append("} ").append(seqToLatex(item.body))
                is MathItem.Prod -> sb.append("\\prod_{x=").append(seqToLatex(item.lower)).append("}^{").append(seqToLatex(item.upper)).append("} ").append(seqToLatex(item.body))
            }
        }
        return sb.toString().trim()
    }

    private fun seqToExpr(seq: Seq): String {
        val sb = StringBuilder()
        for (item in seq.items) {
            when (item) {
                is MathItem.Atom -> sb.append(item.expr)
                is MathItem.Frac -> sb.append("((").append(seqToExpr(item.num)).append(")/(").append(seqToExpr(item.den)).append("))")
                is MathItem.MixedFrac -> sb.append("((").append(seqToExpr(item.whole)).append(")+(").append(seqToExpr(item.num)).append(")/(").append(seqToExpr(item.den)).append("))")
                is MathItem.Sqrt -> sb.append("sqrt(").append(seqToExpr(item.body)).append(")")
                is MathItem.NthRoot -> sb.append("nthRoot(").append(seqToExpr(item.index)).append(",").append(seqToExpr(item.body)).append(")")
                is MathItem.Superscript -> sb.append("^(").append(seqToExpr(item.exp)).append(")")
                is MathItem.LogBase -> sb.append("logBase(").append(seqToExpr(item.base)).append(",").append(seqToExpr(item.arg)).append(")")
                is MathItem.Abs -> sb.append("abs(").append(seqToExpr(item.body)).append(")")
                is MathItem.Integral -> {
                    if (item.lower.isEmpty && item.upper.isEmpty) {
                        sb.append("integrate(").append(seqToExpr(item.body)).append(",x)")
                    } else {
                        sb.append("integrate(").append(seqToExpr(item.body)).append(",x,").append(seqToExpr(item.lower)).append(",").append(seqToExpr(item.upper)).append(")")
                    }
                }
                is MathItem.Derivative -> {
                    if (item.at.isEmpty) {
                        sb.append("diff(").append(seqToExpr(item.body)).append(",x)")
                    } else {
                        sb.append("deriv(").append(seqToExpr(item.body)).append(",x,").append(seqToExpr(item.at)).append(")")
                    }
                }
                is MathItem.Sum -> sb.append("sum(").append(seqToExpr(item.body)).append(",x,").append(seqToExpr(item.lower)).append(",").append(seqToExpr(item.upper)).append(")")
                is MathItem.Prod -> sb.append("prod(").append(seqToExpr(item.body)).append(",x,").append(seqToExpr(item.lower)).append(",").append(seqToExpr(item.upper)).append(")")
            }
        }
        return sb.toString()
    }

    private fun seqToDisplay(seq: Seq): String {
        val sb = StringBuilder()
        for (item in seq.items) {
            when (item) {
                is MathItem.Atom -> sb.append(item.display)
                is MathItem.Frac -> sb.append("(").append(seqToDisplay(item.num)).append(")/(").append(seqToDisplay(item.den)).append(")")
                is MathItem.MixedFrac -> sb.append(seqToDisplay(item.whole)).append(" ").append(seqToDisplay(item.num)).append("/").append(seqToDisplay(item.den))
                is MathItem.Sqrt -> sb.append("√(").append(seqToDisplay(item.body)).append(")")
                is MathItem.NthRoot -> sb.append(seqToDisplay(item.index)).append("√(").append(seqToDisplay(item.body)).append(")")
                is MathItem.Superscript -> sb.append("^(").append(seqToDisplay(item.exp)).append(")")
                is MathItem.LogBase -> sb.append("log_").append(seqToDisplay(item.base)).append("(").append(seqToDisplay(item.arg)).append(")")
                is MathItem.Abs -> sb.append("|").append(seqToDisplay(item.body)).append("|")
                is MathItem.Integral -> {
                    if (item.lower.isEmpty && item.upper.isEmpty) {
                        sb.append("∫(").append(seqToDisplay(item.body)).append(")dx")
                    } else {
                        sb.append("∫[").append(seqToDisplay(item.lower)).append(",").append(seqToDisplay(item.upper)).append("](").append(seqToDisplay(item.body)).append(")dx")
                    }
                }
                is MathItem.Derivative -> {
                    if (item.at.isEmpty) {
                        sb.append("d/dx(").append(seqToDisplay(item.body)).append(")")
                    } else {
                        sb.append("d/dx(").append(seqToDisplay(item.body)).append(")|x=").append(seqToDisplay(item.at))
                    }
                }
                is MathItem.Sum -> sb.append("Σ[").append(seqToDisplay(item.lower)).append("..").append(seqToDisplay(item.upper)).append("](").append(seqToDisplay(item.body)).append(")")
                is MathItem.Prod -> sb.append("Π[").append(seqToDisplay(item.lower)).append("..").append(seqToDisplay(item.upper)).append("](").append(seqToDisplay(item.body)).append(")")
            }
        }
        return sb.toString()
    }
}
