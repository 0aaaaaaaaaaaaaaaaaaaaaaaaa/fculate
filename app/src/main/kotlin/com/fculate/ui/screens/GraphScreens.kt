package com.fculate.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fculate.engine.*
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcViewModel
import kotlin.math.*

private enum class Graph2DMode(val label: String) { FUNCTION("y = f(x)"), PARAMETRIC("x(t), y(t)"), POLAR("r = f(θ)") }

private data class GraphCurve(val expr: String, val exprY: String = "", val color: Color)

@Composable
fun Graph2DScreen(vm: CalcViewModel, initialExpr: String) {
    val skin = LocalCalcSkin.current
    val palette = listOf(Color(0xFF2563EB), Color(0xFFDC2626), Color(0xFF059669), Color(0xFFD97706), Color(0xFF9333EA))
    var graphMode by remember { mutableStateOf(Graph2DMode.FUNCTION) }
    var curves by remember { mutableStateOf(listOf(GraphCurve(initialExpr.ifBlank { "sin(x)" }, color = palette[0]))) }
    var paramX by remember { mutableStateOf("3*cos(t)") }
    var paramY by remember { mutableStateOf("2*sin(2*t)") }
    var polarExpr by remember { mutableStateOf("3*cos(3*t)") }

    var centerX by remember { mutableDoubleStateOf(0.0) }
    var centerY by remember { mutableDoubleStateOf(0.0) }
    var spanX by remember { mutableDoubleStateOf(16.0) }
    var traceX by remember { mutableStateOf<Double?>(null) }

    val radCtx = remember(vm.context.settings) { CalcContext(vm.context.settings.copy(angleUnit = AngleUnit.RAD)) }

    // Detect roots & extrema for primary curve in FUNCTION mode
    val rootsInfo = remember(curves, centerX, spanX, graphMode) {
        if (graphMode != Graph2DMode.FUNCTION || curves.isEmpty()) emptyList()
        else try {
            val ast = Evaluator.compile(curves[0].expr)
            val lo = centerX - spanX / 2; val hi = centerX + spanX / 2
            val found = mutableListOf<Double>()
            val steps = 160
            var prevX = lo
            var prevY = try { Evaluator.evalCompiled(ast, mapOf("x" to prevX), radCtx) } catch (_: Exception) { Double.NaN }
            for (i in 1..steps) {
                val x = lo + (hi - lo) * i / steps
                val y = try { Evaluator.evalCompiled(ast, mapOf("x" to x), radCtx) } catch (_: Exception) { Double.NaN }
                if (prevY.isFinite() && y.isFinite() && prevY * y <= 0.0 && abs(y - prevY) < spanX * 2) {
                    var a = prevX; var b = x; var fa = prevY
                    repeat(28) {
                        val m = 0.5 * (a + b)
                        val fm = Evaluator.evalCompiled(ast, mapOf("x" to m), radCtx)
                        if (fa * fm <= 0.0) b = m else { a = m; fa = fm }
                    }
                    val r = 0.5 * (a + b)
                    if (found.none { abs(it - r) < 1e-3 }) found += r
                }
                prevX = x; prevY = y
            }
            found.take(6)
        } catch (_: Exception) { emptyList() }
    }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Mode chips + reset view
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Graph2DMode.entries.forEach { m ->
                    FilterChip(selected = graphMode == m, onClick = { graphMode = m; traceX = null }, label = { Text(m.label, fontSize = 11.sp) })
                }
            }
            IconButton(onClick = { centerX = 0.0; centerY = 0.0; spanX = 16.0; traceX = null }) {
                Icon(Icons.Default.CenterFocusStrong, "Reset view", tint = skin.accent)
            }
        }

        // Interactive 2D Graph Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (skin.isLight) Color.White else Color(0xFF0E141D))
                .border(1.2.dp, skin.lcdBorder, RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val aspect = size.height.toDouble() / max(1, size.width).toDouble()
                        val spanY = spanX * aspect
                        centerX -= pan.x / size.width * spanX
                        centerY += pan.y / size.height * spanY
                        if (zoom != 1f && zoom.isFinite()) {
                            spanX = (spanX / zoom).coerceIn(0.05, 5000.0)
                        }
                        traceX = centerX + (centroid.x / size.width - 0.5) * spanX
                    }
                }
        ) {
            val gridColor = if (skin.isLight) Color(0xFFE2E8F0) else Color(0xFF1F2A3A)
            val axisColor = if (skin.isLight) Color(0xFF475569) else Color(0xFF64748B)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                val aspect = h.toDouble() / max(1f, w).toDouble()
                val spanY = spanX * aspect
                val xMin = centerX - spanX / 2.0; val xMax = centerX + spanX / 2.0
                val yMin = centerY - spanY / 2.0; val yMax = centerY + spanY / 2.0

                fun toPx(x: Double) = ((x - xMin) / spanX * w).toFloat()
                fun toPy(y: Double) = (h - (y - yMin) / spanY * h).toFloat()

                // Adaptive grid spacing (1, 2, 5 × 10^k)
                val rawStep = spanX / 8.0
                val mag = 10.0.pow(floor(log10(rawStep)))
                val step = when {
                    rawStep / mag < 1.5 -> mag
                    rawStep / mag < 3.5 -> 2.0 * mag
                    rawStep / mag < 7.5 -> 5.0 * mag
                    else -> 10.0 * mag
                }
                var gx = ceil(xMin / step) * step
                while (gx <= xMax) {
                    val px = toPx(gx)
                    drawLine(gridColor, Offset(px, 0f), Offset(px, h), strokeWidth = 1f)
                    gx += step
                }
                var gy = ceil(yMin / step) * step
                while (gy <= yMax) {
                    val py = toPy(gy)
                    drawLine(gridColor, Offset(0f, py), Offset(w, py), strokeWidth = 1f)
                    gy += step
                }
                // Axes
                val axX = toPx(0.0); val axY = toPy(0.0)
                if (axX in 0f..w) drawLine(axisColor, Offset(axX, 0f), Offset(axX, h), strokeWidth = 2.5f)
                if (axY in 0f..h) drawLine(axisColor, Offset(0f, axY), Offset(w, axY), strokeWidth = 2.5f)

                // Plot curves
                when (graphMode) {
                    Graph2DMode.FUNCTION -> {
                        val samples = 360
                        curves.forEach { curve ->
                            if (curve.expr.isBlank()) return@forEach
                            val ast = try { Evaluator.compile(curve.expr) } catch (_: Exception) { return@forEach }
                            val path = Path()
                            var penDown = false
                            var prevY = Double.NaN
                            for (i in 0..samples) {
                                val x = xMin + spanX * i / samples
                                val y = try { Evaluator.evalCompiled(ast, mapOf("x" to x), radCtx) } catch (_: Exception) { Double.NaN }
                                if (y.isFinite() && abs(y - centerY) < spanY * 6) {
                                    val py = toPy(y)
                                    val px = toPx(x)
                                    // Break across vertical asymptotes
                                    if (!penDown || (prevY.isFinite() && abs(y - prevY) > spanY * 1.5)) {
                                        path.moveTo(px, py); penDown = true
                                    } else {
                                        path.lineTo(px, py)
                                    }
                                } else {
                                    penDown = false
                                }
                                prevY = y
                            }
                            drawPath(path, curve.color, style = Stroke(width = 4f))
                        }
                        // Highlight detected zeros on primary curve
                        rootsInfo.forEach { r ->
                            drawCircle(Color(0xFFF59E0B), radius = 6.5f, center = Offset(toPx(r), toPy(0.0)))
                        }
                        // Trace crosshair
                        traceX?.let { tx ->
                            val px = toPx(tx)
                            drawLine(Color(0xFF94A3B8).copy(alpha = 0.6f), Offset(px, 0f), Offset(px, h), strokeWidth = 1.5f)
                            curves.firstOrNull()?.let { c ->
                                val y = try { Evaluator.evalReal(c.expr, "x", tx, radCtx) } catch (_: Exception) { Double.NaN }
                                if (y.isFinite()) drawCircle(c.color, radius = 8f, center = Offset(px, toPy(y)))
                            }
                        }
                    }
                    Graph2DMode.PARAMETRIC -> {
                        val astX = try { Evaluator.compile(paramX) } catch (_: Exception) { null }
                        val astY = try { Evaluator.compile(paramY) } catch (_: Exception) { null }
                        if (astX != null && astY != null) {
                            val path = Path(); var started = false
                            for (i in 0..400) {
                                val t = 2.0 * Math.PI * i / 400.0
                                val x = try { Evaluator.evalCompiled(astX, mapOf("t" to t), radCtx) } catch (_: Exception) { Double.NaN }
                                val y = try { Evaluator.evalCompiled(astY, mapOf("t" to t), radCtx) } catch (_: Exception) { Double.NaN }
                                if (x.isFinite() && y.isFinite()) {
                                    if (!started) { path.moveTo(toPx(x), toPy(y)); started = true }
                                    else path.lineTo(toPx(x), toPy(y))
                                } else started = false
                            }
                            drawPath(path, palette[0], style = Stroke(width = 4f))
                        }
                    }
                    Graph2DMode.POLAR -> {
                        val astR = try { Evaluator.compile(polarExpr) } catch (_: Exception) { null }
                        if (astR != null) {
                            val path = Path(); var started = false
                            for (i in 0..500) {
                                val theta = 4.0 * Math.PI * i / 500.0
                                val r = try { Evaluator.evalCompiled(astR, mapOf("t" to theta, "x" to theta), radCtx) } catch (_: Exception) { Double.NaN }
                                if (r.isFinite()) {
                                    val x = r * cos(theta); val y = r * sin(theta)
                                    if (!started) { path.moveTo(toPx(x), toPy(y)); started = true }
                                    else path.lineTo(toPx(x), toPy(y))
                                } else started = false
                            }
                            drawPath(path, palette[4], style = Stroke(width = 4f))
                        }
                    }
                }
            }

            // Coordinate & roots HUD overlay
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val tx = traceX
                if (tx != null && graphMode == Graph2DMode.FUNCTION && curves.isNotEmpty()) {
                    val ty = try { Evaluator.evalReal(curves[0].expr, "x", tx, radCtx) } catch (_: Exception) { Double.NaN }
                    Text(
                        "x = ${Formatter.formatDouble(tx, vm.context.settings)}   y = ${Formatter.formatDouble(ty, vm.context.settings)}",
                        color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace
                    )
                } else {
                    Text(
                        "x ∈ [${"%.1f".format(centerX - spanX / 2)}, ${"%.1f".format(centerX + spanX / 2)}] · Pinch/drag",
                        color = Color(0xFFCBD5E1), fontSize = 10.sp
                    )
                }
                if (rootsInfo.isNotEmpty()) {
                    Text(
                        "Zeros: " + rootsInfo.joinToString(", ") { "%.3f".format(it) },
                        color = Color(0xFFFBBF24), fontSize = 10.sp, fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Function input panel
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (graphMode) {
                Graph2DMode.FUNCTION -> {
                    curves.forEachIndexed { idx, c ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c.color))
                            OutlinedTextField(
                                value = c.expr,
                                onValueChange = { nv -> curves = curves.mapIndexed { i, old -> if (i == idx) old.copy(expr = nv) else old } },
                                label = { Text("y${idx + 1}(x)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                            )
                            if (curves.size > 1) {
                                IconButton(onClick = { curves = curves.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Default.Delete, "Remove", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (curves.size < 4) {
                            FilledTonalButton(onClick = { curves = curves + GraphCurve("cos(x)", color = palette[curves.size % palette.size]) }) {
                                Icon(Icons.Default.Add, null, Modifier.size(16.dp)); Text("Add y(x)", fontSize = 12.sp)
                            }
                        }
                        listOf("x^2 - 4", "sin(x)/x", "x^3 - 3*x", "ln(x)").forEach { preset ->
                            AssistChip(onClick = { curves = listOf(GraphCurve(preset, color = palette[0])) }, label = { Text(preset, fontSize = 11.sp) })
                        }
                    }
                }
                Graph2DMode.PARAMETRIC -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(paramX, { paramX = it }, label = { Text("x(t)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(paramY, { paramY = it }, label = { Text("y(t)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                Graph2DMode.POLAR -> {
                    OutlinedTextField(polarExpr, { polarExpr = it }, label = { Text("r(t)  [t = θ]") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("3*cos(3*t)", "2+2*cos(t)", "0.4*t").forEach { p ->
                            AssistChip(onClick = { polarExpr = p }, label = { Text(p, fontSize = 11.sp) })
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3D SURFACE PLOTTER (OFFLINE THREE.JS + NATIVE FALLBACK) ====================

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Graph3DScreen(vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    var expr by remember { mutableStateOf("sin(sqrt(x^2 + y^2))") }
    var bound by remember { mutableStateOf("6") }
    var wireframe by remember { mutableStateOf(false) }
    var useNativeCanvas by remember { mutableStateOf(false) }
    var yaw by remember { mutableFloatStateOf(0.65f) }
    var pitch by remember { mutableFloatStateOf(0.55f) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webReady by remember { mutableStateOf(false) }

    val radCtx = remember { CalcContext(CalcSettings(angleUnit = AngleUnit.RAD)) }

    // Evaluate surface z(x, y) grid in Kotlin (fast & uses full CalcEngine!)
    val gridN = 36
    val lim = (bound.toDoubleOrNull() ?: 6.0).coerceIn(1.0, 50.0)
    val surfaceGrid = remember(expr, lim) {
        val out = DoubleArray(gridN * gridN) { Double.NaN }
        try {
            val ast = Evaluator.compile(expr)
            for (iy in 0 until gridN) {
                val y = -lim + 2.0 * lim * iy / (gridN - 1)
                for (ix in 0 until gridN) {
                    val x = -lim + 2.0 * lim * ix / (gridN - 1)
                    out[iy * gridN + ix] = try {
                        Evaluator.evalCompiled(ast, mapOf("x" to x, "y" to y), radCtx)
                    } catch (_: Exception) { Double.NaN }
                }
            }
        } catch (_: Exception) {}
        out
    }

    LaunchedEffect(surfaceGrid, wireframe, webReady, useNativeCanvas) {
        if (!useNativeCanvas && webReady) {
            val jsArr = surfaceGrid.joinToString(",", "[", "]") { if (it.isFinite()) "%.5f".format(it) else "NaN" }
            webViewRef?.evaluateJavascript("window.plotSurface && window.plotSurface($jsArr, $gridN, -$lim, $lim, -$lim, $lim, $wireframe);", null)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = expr, onValueChange = { expr = it },
                label = { Text("z = f(x, y)") }, singleLine = true, modifier = Modifier.weight(1f),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
            )
            OutlinedTextField(
                value = bound, onValueChange = { bound = it },
                label = { Text("±Range") }, singleLine = true, modifier = Modifier.width(78.dp)
            )
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = wireframe, onClick = { wireframe = !wireframe }, label = { Text("Wireframe", fontSize = 11.sp) })
            FilterChip(selected = useNativeCanvas, onClick = { useNativeCanvas = !useNativeCanvas }, label = { Text(if (useNativeCanvas) "Canvas 3D" else "WebGL 3D", fontSize = 11.sp) })
            listOf(
                "sin(sqrt(x^2+y^2))" to "Ripple",
                "(x^2-y^2)/6" to "Saddle",
                "cos(x)*sin(y)" to "Eggbox",
                "3*exp(-(x^2+y^2)/8)" to "Gaussian",
            ).forEach { (e, name) ->
                AssistChip(onClick = { expr = e }, label = { Text(name, fontSize = 11.sp) })
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0F141C))
                .border(1.dp, skin.lcdBorder, RoundedCornerShape(14.dp))
        ) {
            if (!useNativeCanvas) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = true
                            settings.allowFileAccessFromFileURLs = true
                            settings.allowUniversalAccessFromFileURLs = true
                            settings.blockNetworkLoads = true // 100% offline guarantee!
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    webReady = true
                                }
                            }
                            loadUrl("file:///android_asset/graph3d.html")
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Pure-Compose isometric 3D wireframe fallback (zero WebView dependency)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, _, _ ->
                                yaw += pan.x * 0.01f
                                pitch = (pitch + pan.y * 0.01f).coerceIn(-1.4f, 1.4f)
                            }
                        }
                ) {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val scale = min(size.width, size.height) * 0.36f
                    val validZ = surfaceGrid.filter { it.isFinite() }
                    val zMin = validZ.minOrNull() ?: -1.0
                    val zMax = validZ.maxOrNull() ?: 1.0
                    val zSpan = max(1e-6, zMax - zMin)

                    fun proj(ix: Int, iy: Int): Pair<Offset, Float>? {
                        val z = surfaceGrid[iy * gridN + ix]
                        if (!z.isFinite()) return null
                        val nx = (ix.toFloat() / (gridN - 1) - 0.5f) * 2f
                        val ny = (iy.toFloat() / (gridN - 1) - 0.5f) * 2f
                        val nz = (((z - zMin) / zSpan) - 0.5).toFloat() * 1.2f
                        val x1 = nx * cos(yaw) - ny * sin(yaw)
                        val y1 = nx * sin(yaw) + ny * cos(yaw)
                        val z2 = nz * cos(pitch) - y1 * sin(pitch)
                        return Offset(cx + x1 * scale, cy - z2 * scale) to ((z - zMin) / zSpan).toFloat()
                    }

                    val step = 2
                    for (iy in 0 until gridN step step) {
                        for (ix in 0 until gridN step step) {
                            val p = proj(ix, iy) ?: continue
                            val col = Color.hsv((240f - 220f * p.second).coerceIn(0f, 360f), 0.85f, 0.95f)
                            if (ix + step < gridN) proj(ix + step, iy)?.let { drawLine(col, p.first, it.first, 2f) }
                            if (iy + step < gridN) proj(ix, iy + step)?.let { drawLine(col, p.first, it.first, 2f) }
                        }
                    }
                }
            }
        }
    }
}
