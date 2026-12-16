package com.fculate.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.engine.*
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcViewModel
import kotlin.math.*

// ==================== EQUATION & INEQUALITY SOLVER ====================

@Composable
fun EquationScreen(vm: CalcViewModel, initialTab: Int = 0) {
    val skin = LocalCalcSkin.current
    val settings = vm.context.settings
    var tab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Linear System", "Polynomial", "Inequality")

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = skin.sciKeyTop, contentColor = skin.accent) {
            tabs.forEachIndexed { idx, t ->
                Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(t, fontSize = 12.sp, maxLines = 1) })
            }
        }
        Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                0 -> LinearSolverPane(settings)
                1 -> PolySolverPane(settings)
                else -> InequalitySolverPane(settings)
            }
        }
    }
}

@Composable
private fun LinearSolverPane(settings: CalcSettings) {
    val skin = LocalCalcSkin.current
    var n by remember { mutableIntStateOf(2) }
    val defaultGrid = remember(n) {
        when (n) {
            2 -> listOf(listOf("2", "1", "5"), listOf("1", "-1", "1"))
            3 -> listOf(listOf("2", "1", "-1", "8"), listOf("-3", "-1", "2", "-11"), listOf("-2", "1", "2", "-3"))
            else -> List(n) { r -> List(n + 1) { c -> if (r == c) "1" else if (c == n) "${r + 1}" else "0" } }
        }
    }
    var cells by remember(n) { mutableStateOf(defaultGrid) }
    var output by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    val varNames = listOf("x", "y", "z", "w")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Unknowns:", color = skin.numKeyText, fontWeight = FontWeight.SemiBold)
            listOf(2, 3, 4).forEach { k ->
                FilterChip(selected = n == k, onClick = { n = k; output = emptyList(); err = null }, label = { Text("${k}×${k}") })
            }
        }
        // Matrix input rows
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until n) {
                    Text(varNames[c], modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = skin.accent, fontWeight = FontWeight.Bold)
                }
                Text("= rhs", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, color = skin.shiftLegend, fontWeight = FontWeight.Bold)
            }
            for (r in 0 until n) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0..n) {
                        OutlinedTextField(
                            value = cells[r][c],
                            onValueChange = { v ->
                                cells = cells.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, old -> if (ci == c) v else old } else row }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                        )
                    }
                }
            }
        }
        Button(
            onClick = {
                try {
                    val mat = cells.map { row -> row.take(n).map { it.toDoubleOrNull() ?: 0.0 } }
                    val rhs = cells.map { it[n].toDoubleOrNull() ?: 0.0 }
                    val sol = EquationEngine.solveLinear(mat, rhs)
                    output = sol.mapIndexed { i, v -> "${varNames[i]} = ${Formatter.formatExact(Num.real(v).v(), settings)}   (≈ ${Formatter.formatDouble(v, settings)})" }
                    err = null
                } catch (ce: CalcException) {
                    err = ce.error.title
                    output = emptyList()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Solve System") }

        ResultCard(title = "Solution", lines = output, error = err)
    }
}

@Composable
private fun PolySolverPane(settings: CalcSettings) {
    val skin = LocalCalcSkin.current
    var deg by remember { mutableIntStateOf(2) }
    val defaults = remember(deg) {
        when (deg) {
            2 -> listOf("1", "-5", "6")
            3 -> listOf("1", "-6", "11", "-6")
            else -> listOf("1", "0", "-5", "0", "4")
        }
    }
    var coeffs by remember(deg) { mutableStateOf(defaults) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Degree:", color = skin.numKeyText, fontWeight = FontWeight.SemiBold)
            listOf(2, 3, 4).forEach { d ->
                FilterChip(selected = deg == d, onClick = { deg = d; lines = emptyList(); err = null }, label = { Text("Deg $d") })
            }
        }
        val labels = (deg downTo 0).map { p -> when (p) { 0 -> "c"; 1 -> "x"; else -> "x${Formatter.toSuperscript(p.toString())}" } }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            coeffs.forEachIndexed { i, v ->
                OutlinedTextField(
                    value = v,
                    onValueChange = { nv -> coeffs = coeffs.mapIndexed { idx, old -> if (idx == i) nv else old } },
                    label = { Text(labels[i], fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                )
            }
        }
        Button(
            onClick = {
                try {
                    val ds = coeffs.map { it.toDoubleOrNull() ?: 0.0 }
                    val res = EquationEngine.solvePolynomial(ds)
                    val out = mutableListOf<String>()
                    res.roots.forEachIndexed { idx, root ->
                        out += "x${idx + 1} = ${Formatter.formatExact(root.v(), settings)}"
                    }
                    res.discriminant?.let { out += "Discriminant Δ = ${Formatter.formatDouble(it, settings)}" }
                    res.vertex?.let { (vx, vy) -> out += "Vertex = (${Formatter.formatDouble(vx, settings)}, ${Formatter.formatDouble(vy, settings)})" }
                    lines = out
                    err = null
                } catch (ce: CalcException) {
                    err = ce.error.title
                    lines = emptyList()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Find All Real & Complex Roots") }

        ResultCard(title = "Polynomial Roots", lines = lines, error = err)
    }
}

@Composable
private fun InequalitySolverPane(settings: CalcSettings) {
    val skin = LocalCalcSkin.current
    var deg by remember { mutableIntStateOf(2) }
    var op by remember { mutableStateOf(IneqOp.GT) }
    var coeffs by remember(deg) { mutableStateOf(if (deg == 2) listOf("1", "-4", "3") else listOf("1", "-6", "11", "-6")) }
    var result by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2, 3).forEach { d -> FilterChip(selected = deg == d, onClick = { deg = d }, label = { Text("Degree $d") }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IneqOp.entries.forEach { o ->
                FilterChip(selected = op == o, onClick = { op = o }, label = { Text("P(x) ${o.symbol} 0") })
            }
        }
        val labels = (deg downTo 0).map { p -> when (p) { 0 -> "c"; 1 -> "x"; else -> "x${Formatter.toSuperscript(p.toString())}" } }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            coeffs.forEachIndexed { i, v ->
                OutlinedTextField(
                    value = v,
                    onValueChange = { nv -> coeffs = coeffs.mapIndexed { idx, old -> if (idx == i) nv else old } },
                    label = { Text(labels[i], fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Button(
            onClick = {
                try {
                    result = EquationEngine.solveInequality(coeffs.map { it.toDoubleOrNull() ?: 0.0 }, op, settings)
                    err = null
                } catch (ce: CalcException) {
                    err = ce.error.title
                    result = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Solve Inequality") }

        ResultCard(title = "Solution Interval", lines = if (result.isNotEmpty()) listOf("x ∈ $result") else emptyList(), error = err)
    }
}

// ==================== STATISTICS & DISTRIBUTIONS ====================

@Composable
fun StatScreen(vm: CalcViewModel, initialTab: Int = 0) {
    val skin = LocalCalcSkin.current
    val settings = vm.context.settings
    var tab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("1-Var Stat", "2-Var / Reg", "Distributions")

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = skin.sciKeyTop, contentColor = skin.accent) {
            tabs.forEachIndexed { idx, t ->
                Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(t, fontSize = 12.sp, maxLines = 1) })
            }
        }
        Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                0 -> Stat1VarPane(settings)
                1 -> Stat2VarRegPane(settings)
                else -> DistributionsPane(settings)
            }
        }
    }
}

@Composable
private fun Stat1VarPane(settings: CalcSettings) {
    var rows by remember { mutableStateOf(listOf("2" to "1", "4" to "3", "5" to "2", "7" to "1", "9" to "1")) }
    var res by remember { mutableStateOf<Stat1VarResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Data (x, Freq)", fontWeight = FontWeight.Bold)
            TextButton(onClick = { rows = rows + ("" to "1") }) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Text("Add Row")
            }
        }
        rows.forEachIndexed { idx, (x, f) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}.", modifier = Modifier.width(24.dp), fontSize = 12.sp)
                OutlinedTextField(
                    value = x, onValueChange = { nv -> rows = rows.mapIndexed { i, p -> if (i == idx) nv to p.second else p } },
                    label = { Text("x", fontSize = 11.sp) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = f, onValueChange = { nv -> rows = rows.mapIndexed { i, p -> if (i == idx) p.first to nv else p } },
                    label = { Text("Freq", fontSize = 11.sp) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.8f)
                )
                IconButton(onClick = { if (rows.size > 1) rows = rows.filterIndexed { i, _ -> i != idx } }) {
                    Icon(Icons.Default.Delete, "Remove", modifier = Modifier.size(18.dp))
                }
            }
        }
        Button(
            onClick = {
                try {
                    val pts = rows.mapNotNull { (x, f) ->
                        val xd = x.toDoubleOrNull() ?: return@mapNotNull null
                        val fd = f.toDoubleOrNull() ?: 1.0
                        xd to fd
                    }
                    res = StatEngine.compute1Var(pts)
                    err = null
                } catch (ce: CalcException) {
                    err = ce.error.title; res = null
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Compute 1-Var Statistics") }

        val lines = res?.let { r ->
            fun f(d: Double) = Formatter.formatDouble(d, settings)
            listOf(
                "n = ${f(r.n)}     Σx = ${f(r.sumX)}     Σx² = ${f(r.sumX2)}",
                "Mean (x̄) = ${f(r.mean)}",
                "Pop StdDev (σx) = ${f(r.popStd)}   |   Sample (sx) = ${f(r.sampleStd)}",
                "Min = ${f(r.minX)}   Q₁ = ${f(r.q1)}   Med = ${f(r.median)}   Q₃ = ${f(r.q3)}   Max = ${f(r.maxX)}",
                "IQR (Q₃ − Q₁) = ${f(r.iqr)}",
            )
        } ?: emptyList()
        ResultCard("1-Variable Summary", lines, err)
    }
}

@Composable
private fun Stat2VarRegPane(settings: CalcSettings) {
    val skin = LocalCalcSkin.current
    var model by remember { mutableStateOf(RegressionModel.LINEAR) }
    var rows by remember { mutableStateOf(listOf("1" to "2.1", "2" to "3.9", "3" to "6.2", "4" to "8.1", "5" to "9.8")) }
    var predX by remember { mutableStateOf("6") }
    var res by remember { mutableStateOf<RegressionResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RegressionModel.entries.forEach { m ->
                FilterChip(selected = model == m, onClick = { model = m }, label = { Text(m.label, fontSize = 11.sp) })
            }
        }
        Text("Model: ${model.formula}", color = skin.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Points (x, y)", fontWeight = FontWeight.Bold)
            TextButton(onClick = { rows = rows + ("" to "") }) { Icon(Icons.Default.Add, null, Modifier.size(16.dp)); Text("Add Point") }
        }
        rows.forEachIndexed { idx, (x, y) ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = x, onValueChange = { nv -> rows = rows.mapIndexed { i, p -> if (i == idx) nv to p.second else p } },
                    label = { Text("x${idx + 1}", fontSize = 11.sp) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = y, onValueChange = { nv -> rows = rows.mapIndexed { i, p -> if (i == idx) p.first to nv else p } },
                    label = { Text("y${idx + 1}", fontSize = 11.sp) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { if (rows.size > 2) rows = rows.filterIndexed { i, _ -> i != idx } }) {
                    Icon(Icons.Default.Delete, "Remove", Modifier.size(18.dp))
                }
            }
        }
        Button(
            onClick = {
                try {
                    val pts = rows.mapNotNull { (x, y) ->
                        val xd = x.toDoubleOrNull() ?: return@mapNotNull null
                        val yd = y.toDoubleOrNull() ?: return@mapNotNull null
                        xd to yd
                    }
                    res = StatEngine.computeRegression(pts, model)
                    err = null
                } catch (ce: CalcException) {
                    err = ce.error.title; res = null
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Fit Regression") }

        res?.let { r ->
            fun f(d: Double) = Formatter.formatDouble(d, settings)
            val lines = mutableListOf(
                "a = ${f(r.a)}",
                "b = ${f(r.b)}",
            )
            r.c?.let { lines += "c = ${f(it)}" }
            lines += "r = ${f(r.r)}     R² = ${f(r.r2)}"
            val px = predX.toDoubleOrNull()
            if (px != null) lines += "ŷ($predX) = ${f(r.predictY(px))}"
            ResultCard("Regression Result (${r.model.formula})", lines, err)

            OutlinedTextField(
                value = predX, onValueChange = { predX = it },
                label = { Text("Predict ŷ for x =") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            // Mini scatter + regression curve chart
            val pts = rows.mapNotNull { (x, y) ->
                val xd = x.toDoubleOrNull() ?: return@mapNotNull null
                val yd = y.toDoubleOrNull() ?: return@mapNotNull null
                xd to yd
            }
            if (pts.size >= 2) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(skin.lcdBg)
                        .border(1.dp, skin.lcdBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    val minX = pts.minOf { it.first }; val maxX = pts.maxOf { it.first }
                    val minY = pts.minOf { it.second }; val maxY = pts.maxOf { it.second }
                    val spanX = max(1e-6, (maxX - minX) * 1.2)
                    val spanY = max(1e-6, (maxY - minY) * 1.2)
                    val ox = minX - (maxX - minX) * 0.1
                    val oy = minY - (maxY - minY) * 0.1
                    fun tx(x: Double) = ((x - ox) / spanX * size.width).toFloat()
                    fun ty(y: Double) = (size.height - (y - oy) / spanY * size.height).toFloat()

                    val path = Path()
                    var started = false
                    for (i in 0..80) {
                        val x = ox + spanX * i / 80.0
                        val y = r.predictY(x)
                        if (y.isFinite()) {
                            val pxF = tx(x); val pyF = ty(y).coerceIn(-50f, size.height + 50f)
                            if (!started) { path.moveTo(pxF, pyF); started = true } else path.lineTo(pxF, pyF)
                        }
                    }
                    drawPath(path, skin.lcdAccent, style = Stroke(width = 3.5f))
                    pts.forEach { (x, y) ->
                        drawCircle(skin.delKeyTop, radius = 6f, center = Offset(tx(x), ty(y)))
                    }
                }
            }
        } ?: ResultCard("Regression", emptyList(), err)
    }
}

@Composable
private fun DistributionsPane(settings: CalcSettings) {
    val dists = listOf("Normal CD", "Normal PD", "Inv Normal", "Binomial PD/CD", "Poisson PD/CD")
    var sel by remember { mutableIntStateOf(0) }
    var p1 by remember { mutableStateOf("-1.96") }
    var p2 by remember { mutableStateOf("1.96") }
    var p3 by remember { mutableStateOf("0") }
    var p4 by remember { mutableStateOf("1") }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dists.forEachIndexed { i, d ->
                FilterChip(selected = sel == i, onClick = {
                    sel = i; lines = emptyList(); err = null
                    when (i) {
                        0 -> { p1 = "-1.96"; p2 = "1.96"; p3 = "0"; p4 = "1" }
                        1 -> { p1 = "0"; p2 = "0"; p3 = "1" }
                        2 -> { p1 = "0.975"; p2 = "0"; p3 = "1" }
                        3 -> { p1 = "3"; p2 = "10"; p3 = "0.5" }
                        4 -> { p1 = "4"; p2 = "3.5" }
                    }
                }, label = { Text(d, fontSize = 11.sp) })
            }
        }
        when (sel) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p1, { p1 = it }, label = { Text("Lower") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p2, { p2 = it }, label = { Text("Upper") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p3, { p3 = it }, label = { Text("Mean μ") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p4, { p4 = it }, label = { Text("StdDev σ") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
            1 -> {
                OutlinedTextField(p1, { p1 = it }, label = { Text("x") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p2, { p2 = it }, label = { Text("Mean μ") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p3, { p3 = it }, label = { Text("StdDev σ") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
            2 -> {
                OutlinedTextField(p1, { p1 = it }, label = { Text("Area (0 < p < 1)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p2, { p2 = it }, label = { Text("Mean μ") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p3, { p3 = it }, label = { Text("StdDev σ") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
            3 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p1, { p1 = it }, label = { Text("k") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p2, { p2 = it }, label = { Text("n (trials)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p3, { p3 = it }, label = { Text("p") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
            4 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p1, { p1 = it }, label = { Text("k") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(p2, { p2 = it }, label = { Text("λ (rate)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
            }
        }
        Button(
            onClick = {
                try {
                    fun f(d: Double) = Formatter.formatDouble(d, settings)
                    lines = when (sel) {
                        0 -> listOf("P(${p1} ≤ X ≤ ${p2}) = ${f(StatEngine.normalCd(p1.toDouble(), p2.toDouble(), p3.toDouble(), p4.toDouble()))}")
                        1 -> listOf("PDF f(${p1}) = ${f(StatEngine.normalPdf(p1.toDouble(), p2.toDouble(), p3.toDouble()))}")
                        2 -> listOf("x = ${f(StatEngine.invNormal(p1.toDouble(), p2.toDouble(), p3.toDouble()))}")
                        3 -> {
                            val k = p1.toInt(); val n = p2.toInt(); val p = p3.toDouble()
                            listOf("P(X = $k) = ${f(StatEngine.binomialPd(k, n, p))}", "P(X ≤ $k) = ${f(StatEngine.binomialCd(k, n, p))}")
                        }
                        else -> {
                            val k = p1.toInt(); val lam = p2.toDouble()
                            listOf("P(X = $k) = ${f(StatEngine.poissonPd(k, lam))}", "P(X ≤ $k) = ${f(StatEngine.poissonCd(k, lam))}")
                        }
                    }
                    err = null
                } catch (e: Exception) {
                    err = (e as? CalcException)?.error?.title ?: "Argument ERROR"; lines = emptyList()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Calculate Distribution") }

        ResultCard(dists[sel], lines, err)
    }
}

// ==================== MATRIX & VECTOR LAB ====================

@Composable
fun MatrixVectorScreen(vm: CalcViewModel, initialTab: Int = 0) {
    val skin = LocalCalcSkin.current
    var tab by remember { mutableIntStateOf(initialTab) }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = skin.sciKeyTop, contentColor = skin.accent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Matrix Lab") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Vector Lab") })
        }
        Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (tab == 0) MatrixLabPane(vm) else VectorLabPane(vm)
        }
    }
}

@Composable
private fun MatrixLabPane(vm: CalcViewModel) {
    val settings = vm.context.settings
    var activeName by remember { mutableStateOf("MatA") }
    var rows by remember { mutableIntStateOf(vm.context.matrices["MatA"]?.rows ?: 2) }
    var cols by remember { mutableIntStateOf(vm.context.matrices["MatA"]?.cols ?: 2) }
    var cells by remember(activeName, rows, cols) {
        val m = vm.context.matrices[activeName]
        mutableStateOf(List(rows) { r ->
            List(cols) { c ->
                if (m != null && r < m.rows && c < m.cols) Formatter.formatExact(m[r, c].v(), settings).replace("−", "-")
                else if (r == c) "1" else "0"
            }
        })
    }
    var resultLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    fun saveCurrent(): Value.Matrix {
        val m = Value.Matrix.build(rows, cols) { r, c -> Num.real(cells[r][c].toDoubleOrNull() ?: 0.0) }
        vm.context.matrices[activeName] = m
        return m
    }

    fun runOp(label: String, block: () -> Value) {
        try {
            saveCurrent()
            val v = block()
            vm.context.recordAns(v)
            resultLines = listOf("$label:") + Formatter.formatExact(v, settings).split("\n")
            err = null
        } catch (ce: CalcException) {
            err = ce.error.title; resultLines = emptyList()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("MatA", "MatB", "MatC", "MatD").forEach { name ->
                FilterChip(selected = activeName == name, onClick = {
                    saveCurrent()
                    activeName = name
                    val m = vm.context.matrices[name]
                    if (m != null) { rows = m.rows; cols = m.cols }
                }, label = { Text(name) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Rows:", fontSize = 12.sp)
            (1..5).forEach { r -> FilterChip(selected = rows == r, onClick = { rows = r }, label = { Text("$r") }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Cols:", fontSize = 12.sp)
            (1..5).forEach { c -> FilterChip(selected = cols == c, onClick = { cols = c }, label = { Text("$c") }) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until rows) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0 until cols) {
                        OutlinedTextField(
                            value = cells[r][c],
                            onValueChange = { nv ->
                                cells = cells.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, old -> if (ci == c) nv else old } else row }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textAlign = TextAlign.Center),
                        )
                    }
                }
            }
        }

        val ops = listOf<Pair<String, () -> Value>>(
            "det($activeName)" to { LinAlg.det(saveCurrent()).v() },
            "${activeName}⁻¹" to { LinAlg.inverse(saveCurrent()) },
            "${activeName}ᵀ" to { LinAlg.transpose(saveCurrent()) },
            "RREF($activeName)" to { LinAlg.echelon(saveCurrent(), true) },
            "A + B" to { LinAlg.add(vm.context.matrices["MatA"]!!, vm.context.matrices["MatB"]!!, 1) },
            "A − B" to { LinAlg.add(vm.context.matrices["MatA"]!!, vm.context.matrices["MatB"]!!, -1) },
            "A × B" to { LinAlg.mul(vm.context.matrices["MatA"]!!, vm.context.matrices["MatB"]!!) },
            "${activeName}²" to { LinAlg.power(saveCurrent(), 2) },
        )
        ops.chunked(4).forEach { chunk ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chunk.forEach { (lbl, fn) ->
                    FilledTonalButton(onClick = { runOp(lbl, fn) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                        Text(lbl, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
        ResultCard("Matrix Output", resultLines, err)
    }
}

@Composable
private fun VectorLabPane(vm: CalcViewModel) {
    val settings = vm.context.settings
    var dim by remember { mutableIntStateOf(3) }
    var vA by remember { mutableStateOf(listOf("1", "2", "3")) }
    var vB by remember { mutableStateOf(listOf("4", "-1", "2")) }
    var resultLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    fun toVec(list: List<String>) = Value.Vector(list.take(dim).map { Num.real(it.toDoubleOrNull() ?: 0.0) })

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Dimension:")
            listOf(2, 3, 4).forEach { d ->
                FilterChip(selected = dim == d, onClick = {
                    dim = d
                    vA = List(d) { vA.getOrElse(it) { "0" } }
                    vB = List(d) { vB.getOrElse(it) { "0" } }
                }, label = { Text("${d}D") })
            }
        }
        Text("VctA", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until dim) {
                OutlinedTextField(vA[i], { nv -> vA = vA.mapIndexed { idx, old -> if (idx == i) nv else old } },
                    label = { Text(listOf("x", "y", "z", "w")[i]) }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        Text("VctB", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until dim) {
                OutlinedTextField(vB[i], { nv -> vB = vB.mapIndexed { idx, old -> if (idx == i) nv else old } },
                    label = { Text(listOf("x", "y", "z", "w")[i]) }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        Button(
            onClick = {
                try {
                    val a = toVec(vA); val b = toVec(vB)
                    vm.context.vectors["VctA"] = a; vm.context.vectors["VctB"] = b
                    val dot = LinAlg.dot(a, b)
                    val na = LinAlg.norm(a); val nb = LinAlg.norm(b)
                    val angle = if (na.re * nb.re > 0) settings.angleUnit.fromRadians(acos((dot.re / (na.re * nb.re)).coerceIn(-1.0, 1.0))) else Double.NaN
                    val sum = Value.Vector(a.data.indices.map { a.data[it] + b.data[it] })
                    val diff = Value.Vector(a.data.indices.map { a.data[it] - b.data[it] })
                    val out = mutableListOf(
                        "A + B = ${Formatter.formatExact(sum, settings)}",
                        "A − B = ${Formatter.formatExact(diff, settings)}",
                        "A · B = ${Formatter.formatExact(dot.v(), settings)}",
                        "|A| = ${Formatter.formatExact(na.v(), settings)}    |B| = ${Formatter.formatExact(nb.v(), settings)}",
                        "Angle(A, B) = ${Formatter.formatDouble(angle, settings)} ${settings.angleUnit.label}",
                    )
                    if (dim in 2..3) out += "A × B = ${Formatter.formatExact(LinAlg.cross(a, b), settings)}"
                    resultLines = out; err = null
                } catch (ce: CalcException) {
                    err = ce.error.title; resultLines = emptyList()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Compute All Vector Operations") }

        ResultCard("Vector Analysis", resultLines, err)
    }
}

// ==================== FUNCTION TABLE ====================

@Composable
fun TableScreen(vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val settings = vm.context.settings
    var fExpr by remember { mutableStateOf("x^2 - 2*x") }
    var gExpr by remember { mutableStateOf("2*x + 1") }
    var startStr by remember { mutableStateOf("-5") }
    var endStr by remember { mutableStateOf("5") }
    var stepStr by remember { mutableStateOf("1") }
    var table by remember { mutableStateOf<List<TableRow>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(fExpr, { fExpr = it }, label = { Text("f(x)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(gExpr, { gExpr = it }, label = { Text("g(x) optional") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(startStr, { startStr = it }, label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(endStr, { endStr = it }, label = { Text("End") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(stepStr, { stepStr = it }, label = { Text("Step") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    try {
                        table = TableEngine.generate(
                            fExpr, gExpr.takeIf { it.isNotBlank() },
                            startStr.toDouble(), endStr.toDouble(), stepStr.toDouble(), vm.context
                        )
                        err = null
                    } catch (e: Exception) {
                        err = (e as? CalcException)?.error?.title ?: "Range / Syntax ERROR"
                        table = emptyList()
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Generate Table") }
            FilledTonalButton(onClick = { vm.openGraphWith(fExpr) }) {
                Icon(Icons.Default.ShowChart, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Graph")
            }
        }
        if (err != null) Text(err!!, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
        if (table.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(skin.sciKeyTop, RoundedCornerShape(8.dp)).padding(8.dp)
            ) {
                Text("x", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, color = skin.accent)
                Text("f(x)", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, color = skin.shiftLegend)
                if (gExpr.isNotBlank()) Text("g(x)", modifier = Modifier.weight(1.2f), fontWeight = FontWeight.Bold, color = skin.alphaLegend)
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                itemsIndexed(table) { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx % 2 == 0) skin.numKeyTop.copy(alpha = 0.4f) else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(Formatter.formatDouble(row.x, settings), modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        Text(row.fx?.let { Formatter.formatDouble(it, settings) } ?: "undef", modifier = Modifier.weight(1.2f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        if (gExpr.isNotBlank()) {
                            Text(row.gx?.let { Formatter.formatDouble(it, settings) } ?: "undef", modifier = Modifier.weight(1.2f), fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResultCard(title: String, lines: List<String>, error: String?) {
    val skin = LocalCalcSkin.current
    if (error == null && lines.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(skin.lcdBg)
            .border(1.dp, skin.lcdBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = skin.lcdSubText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (error != null) {
            Text(error, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        } else {
            lines.forEach { line ->
                Text(line, color = skin.lcdText, fontSize = 15.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium)
            }
        }
    }
}
