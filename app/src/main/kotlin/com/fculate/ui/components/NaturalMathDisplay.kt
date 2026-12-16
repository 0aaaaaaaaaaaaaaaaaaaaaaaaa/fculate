package com.fculate.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.R
import com.fculate.engine.*
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcUiState

@Composable
fun NaturalMathDisplay(
    state: CalcUiState,
    onCursorClick: (Cursor) -> Unit,
    onToggleAngle: () -> Unit,
    onToggleSd: () -> Unit,
    onSelectBaseRadix: (BaseNRadix) -> Unit,
    onOpenDrawer: () -> Unit,
    onCycleSkin: () -> Unit,
    onOpenFormulas: () -> Unit,
    onOpenSettings: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onSetFontSize: (Float) -> Unit,
    onOpenCopySheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalCalcSkin.current
    val scrollExpr = rememberScrollState()
    val scrollExprV = rememberScrollState()
    val scrollRes = rememberScrollState()
    val fontSizeSp = state.settings.displayFontSizeSp.coerceIn(14f, 48f)
    val currentFontSize by rememberUpdatedState(fontSizeSp)

    val infinite = rememberInfiniteTransition(label = "cursor")
    val cursorAlpha by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1000
                1f at 0
                1f at 480
                0f at 520
                0f at 960
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "cursorAlpha"
    )

    // Left-to-right swipe detector on display/toolbar to effortlessly open compact side drawer
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val swipeToOpenDrawer = Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { dragAccum = 0f },
            onHorizontalDrag = { _, dragAmount ->
                dragAccum += dragAmount
                if (dragAccum > 64f) {
                    dragAccum = -9999f
                    onOpenDrawer()
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(swipeToOpenDrawer)
    ) {
        // 1. Compact top-most micro-status strip right above the LCD ("NORM MATH DECI")
        TopMicroStatusStrip(state = state)

        // 2. Full-width LCD panel — input strictly TOP-LEFT, result BOTTOM-RIGHT, 2-finger pinch-to-zoom!
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(skin.lcdBg)
                .border(1.dp, skin.lcdBorder, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoom = event.calculateZoom()
                                if (zoom != 1f && zoom.isFinite()) {
                                    onSetFontSize(currentFontSize * zoom)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Editable 2D Natural Textbook Expression Area — TOP-MOST alignment!
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(scrollExprV)
                        .horizontalScroll(scrollExpr)
                        .clickable { onCursorClick(Cursor(emptyList(), state.doc.root.size)) },
                    contentAlignment = Alignment.TopStart
                ) {
                    if (state.doc.isEmpty) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 1.dp)
                        ) {
                            BlinkingCaret(alpha = cursorAlpha, heightSp = fontSizeSp, color = skin.lcdAccent)
                            if (state.mode == CalcMode.BASE_N) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${state.baseRadix.label}...",
                                    color = skin.lcdSubText.copy(alpha = 0.45f),
                                    fontSize = (fontSizeSp * 0.78f).sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    } else {
                        MathSeqView(
                            seq = state.doc.root,
                            path = emptyList(),
                            cursor = state.doc.cursor,
                            cursorAlpha = cursorAlpha,
                            fontSize = fontSizeSp.sp,
                            textColor = skin.lcdText,
                            caretColor = skin.lcdAccent,
                            onSlotClick = onCursorClick,
                        )
                    }
                }

                // Bottom-Right Result Area (or Base-N live simultaneous readout)
                if (state.mode == CalcMode.BASE_N) {
                    BaseNReadoutStrip(
                        value = state.baseValue,
                        activeRadix = state.baseRadix,
                        bitWidth = state.settings.baseNBitWidth,
                        signed = state.settings.baseNSigned,
                        onSelect = onSelectBaseRadix,
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        if (state.errorBanner != null) {
                            Text(
                                text = state.errorBanner,
                                color = Color(0xFFDC2626),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                            )
                        } else if (state.resultText.isNotEmpty()) {
                            if (!state.infoHint.isNullOrBlank()) {
                                Text(
                                    text = state.infoHint,
                                    color = skin.lcdSubText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (state.exactText != state.decimalText) {
                                    Text(
                                        text = if (state.showingDecimal) "DEC" else "EXACT",
                                        color = skin.lcdBg,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(skin.lcdAccent)
                                            .clickable { onToggleSd() }
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .horizontalScroll(scrollRes)
                                        .clickable { onOpenCopySheet() }
                                ) {
                                    val resSp = if (state.resultText.length > 22) (fontSizeSp * 0.78f).coerceIn(14f, 26f)
                                    else (fontSizeSp * 1.02f).coerceIn(17f, 38f)
                                    ResultNodeView(
                                        node = state.resultNode,
                                        fontSize = resSp.sp,
                                        textColor = skin.lcdText,
                                    )
                                }
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy in various forms",
                                    tint = skin.lcdSubText.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onOpenCopySheet() }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Compact Inline 7-Icon Toolbar Strip right below the LCD
        InlineRefToolbar(
            angleUnit = state.settings.angleUnit,
            onOpenDrawer = onOpenDrawer,
            onCycleSkin = onCycleSkin,
            onOpenFormulas = onOpenFormulas,
            onOpenSettings = onOpenSettings,
            onZoomOut = onZoomOut,
            onZoomIn = onZoomIn,
            onToggleAngle = onToggleAngle,
        )
    }
}

@Composable
private fun TopMicroStatusStrip(state: CalcUiState) {
    val skin = LocalCalcSkin.current
    val fmtLabel = when (state.settings.displayFormat) {
        DisplayFormat.NORM1, DisplayFormat.NORM2 -> "NORM"
        DisplayFormat.FIX -> "FIX${state.settings.formatDigits}"
        DisplayFormat.SCI -> "SCI${state.settings.formatDigits}"
        DisplayFormat.ENG -> "ENG"
        DisplayFormat.ENG_SI -> "ENG SI"
    }
    val outLabel = if (state.settings.defaultExact) "MATH" else "LINE"
    val decLabel = if (state.showingDecimal || !state.settings.defaultExact) "DECI" else "FRAC"
    val barTextColor = if (skin.isLight) skin.numKeyText.copy(alpha = 0.8f) else Color(0xFFE2E8F0)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$fmtLabel  $outLabel  $decLabel",
                color = barTextColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
            )
            if (state.mode != CalcMode.COMP) {
                MicroBadge(state.mode.label, skin.alphaLegend, Color.White)
            }
            if (state.shiftActive) MicroBadge("S", skin.shiftLegend, Color.Black)
            if (state.alphaActive) MicroBadge("A", skin.alphaLegend, Color.White)
            if (state.stoPending) MicroBadge("STO", skin.accent, Color.White)
            if (state.rclPending) MicroBadge("RCL", skin.accent, Color.White)
            if (state.hypActive) MicroBadge("HYP", skin.sciKeyTop, skin.sciKeyText)
            if (state.hasMemory) MicroBadge("M", skin.sciKeyTop, skin.shiftLegend)
        }
        if (state.history.isNotEmpty()) {
            Text("▲▼", color = barTextColor.copy(alpha = 0.65f), fontSize = 9.sp)
        }
    }
}

@Composable
private fun MicroBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 0.5.dp)
    ) {
        Text(text, color = fg, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun InlineRefToolbar(
    angleUnit: AngleUnit,
    onOpenDrawer: () -> Unit,
    onCycleSkin: () -> Unit,
    onOpenFormulas: () -> Unit,
    onOpenSettings: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomIn: () -> Unit,
    onToggleAngle: () -> Unit,
) {
    val skin = LocalCalcSkin.current
    val primaryTint = if (skin.isLight) skin.numKeyText else Color(0xFFF1F5F9)
    val accentTint = skin.alphaLegend

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarIconButton(R.drawable.ic_tb_menu, "Menu", accentTint, onOpenDrawer)
        ToolbarIconButton(R.drawable.ic_tb_app_logo, "Switch Theme", accentTint, onCycleSkin)
        ToolbarIconButton(R.drawable.ic_tb_sigma_circle, "Formulas & CAS", primaryTint, onOpenFormulas)
        ToolbarIconButton(R.drawable.ic_tb_settings, "Settings", primaryTint, onOpenSettings)
        ToolbarIconButton(R.drawable.ic_tb_zoom_out, "Decrease Font", primaryTint, onZoomOut)
        ToolbarIconButton(R.drawable.ic_tb_zoom_in, "Increase Font", primaryTint, onZoomIn)

        // DEG / RAD / GRAD badge (uses ic_tb_deg_badge for DEG, matching outline pill for RAD/GRAD)
        if (angleUnit == AngleUnit.DEG) {
            Image(
                painter = painterResource(R.drawable.ic_tb_deg_badge),
                contentDescription = "Angle unit DEG",
                colorFilter = ColorFilter.tint(primaryTint),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(17.dp)
                    .width(28.dp)
                    .clickable { onToggleAngle() }
            )
        } else {
            Box(
                modifier = Modifier
                    .height(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.2.dp, primaryTint, RoundedCornerShape(5.dp))
                    .clickable { onToggleAngle() }
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (angleUnit == AngleUnit.RAD) "RAD" else "GRA",
                    color = primaryTint,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    @DrawableRes resId: Int,
    desc: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickable { onClick() }
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(resId),
            contentDescription = desc,
            colorFilter = ColorFilter.tint(tint),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun BaseNReadoutStrip(
    value: Long,
    activeRadix: BaseNRadix,
    bitWidth: Int,
    signed: Boolean,
    onSelect: (BaseNRadix) -> Unit,
) {
    val skin = LocalCalcSkin.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BaseNRadix.entries.forEach { r ->
            val selected = r == activeRadix
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) skin.lcdAccent.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelect(r) }
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    r.label,
                    color = if (selected) skin.lcdAccent else skin.lcdSubText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    BaseNEngine.format(value, r, bitWidth, signed),
                    color = skin.lcdText,
                    fontSize = if (r == BaseNRadix.BIN) 11.sp else 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ==================== RECURSIVE 2D NATURAL MATH RENDERER ====================

@Composable
private fun BlinkingCaret(alpha: Float, heightSp: Float, color: Color) {
    Box(
        modifier = Modifier
            .width(2.dp)
            .height((heightSp * 1.15f).dp)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
private fun MathSeqView(
    seq: Seq,
    path: List<PathStep>,
    cursor: Cursor,
    cursorAlpha: Float,
    fontSize: TextUnit,
    textColor: Color,
    caretColor: Color,
    onSlotClick: (Cursor) -> Unit,
    showEmptyBox: Boolean = false,
) {
    val isActiveSlot = cursor.path == path
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { onSlotClick(Cursor(path, seq.size)) }
    ) {
        if (seq.isEmpty) {
            if (isActiveSlot) {
                Box(
                    modifier = Modifier
                        .size(width = (fontSize.value * 0.62f).dp, height = (fontSize.value * 1.02f).dp)
                        .border(1.2.dp, caretColor, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    BlinkingCaret(cursorAlpha, fontSize.value * 0.85f, caretColor)
                }
            } else if (showEmptyBox) {
                Box(
                    modifier = Modifier
                        .size(width = (fontSize.value * 0.62f).dp, height = (fontSize.value * 0.98f).dp)
                        .border(1.dp, textColor.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                )
            }
            return@Row
        }

        for (i in 0..seq.size) {
            if (isActiveSlot && cursor.offset == i) {
                BlinkingCaret(cursorAlpha, fontSize.value, caretColor)
            }
            if (i < seq.size) {
                MathItemView(
                    item = seq.items[i],
                    itemPath = path,
                    itemIndex = i,
                    cursor = cursor,
                    cursorAlpha = cursorAlpha,
                    fontSize = fontSize,
                    textColor = textColor,
                    caretColor = caretColor,
                    onSlotClick = onSlotClick,
                )
            }
        }
    }
}

@Composable
private fun MathItemView(
    item: MathItem,
    itemPath: List<PathStep>,
    itemIndex: Int,
    cursor: Cursor,
    cursorAlpha: Float,
    fontSize: TextUnit,
    textColor: Color,
    caretColor: Color,
    onSlotClick: (Cursor) -> Unit,
) {
    val subSize = (fontSize.value * 0.72f).coerceAtLeast(11f).sp
    val tinySize = (fontSize.value * 0.58f).coerceAtLeast(9.5f).sp
    fun childPath(slot: Int) = itemPath + PathStep(itemIndex, slot)

    when (item) {
        is MathItem.Atom -> {
            val isItalicVar = item.display in setOf("x", "y", "z", "e", "i", "A", "B", "C", "D", "E", "F", "X", "Y", "M")
            Text(
                text = item.display,
                color = textColor,
                fontSize = fontSize,
                fontFamily = FontFamily.Serif,
                fontStyle = if (isItalicVar) FontStyle.Italic else FontStyle.Normal,
                modifier = Modifier.clickable { onSlotClick(Cursor(itemPath, itemIndex + 1)) }
            )
        }
        is MathItem.Frac -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 3.dp).width(IntrinsicSize.Max)
            ) {
                MathSeqView(item.num, childPath(0), cursor, cursorAlpha, subSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Box(
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .height(1.5.dp)
                        .widthIn(min = 18.dp)
                        .fillMaxWidth()
                        .background(textColor)
                )
                MathSeqView(item.den, childPath(1), cursor, cursorAlpha, subSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
            }
        }
        is MathItem.MixedFrac -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                MathSeqView(item.whole, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Spacer(Modifier.width(2.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MathSeqView(item.num, childPath(1), cursor, cursorAlpha, subSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                    Box(modifier = Modifier.padding(vertical = 1.5.dp).height(1.4.dp).widthIn(min = 14.dp).background(textColor))
                    MathSeqView(item.den, childPath(2), cursor, cursorAlpha, subSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
            }
        }
        is MathItem.Sqrt -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        val path = Path().apply {
                            moveTo(1f, h * 0.56f)
                            lineTo(5f, h * 0.50f)
                            lineTo(9f, h * 0.90f)
                            lineTo(15f, 2f)
                            lineTo(w - 1f, 2f)
                        }
                        drawPath(path, textColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    .padding(start = 16.dp, top = 3.dp, end = 3.dp, bottom = 1.dp)
            ) {
                MathSeqView(item.body, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
            }
        }
        is MathItem.NthRoot -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                Box(modifier = Modifier.padding(bottom = (fontSize.value * 0.45f).dp)) {
                    MathSeqView(item.index, childPath(0), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .drawBehind {
                            val w = size.width
                            val h = size.height
                            val path = Path().apply {
                                moveTo(0f, h * 0.56f)
                                lineTo(4f, h * 0.50f)
                                lineTo(8f, h * 0.90f)
                                lineTo(14f, 2f)
                                lineTo(w - 1f, 2f)
                            }
                            drawPath(path, textColor, style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        .padding(start = 15.dp, top = 3.dp, end = 3.dp)
                ) {
                    MathSeqView(item.body, childPath(1), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
            }
        }
        is MathItem.Superscript -> {
            Box(modifier = Modifier.padding(bottom = (fontSize.value * 0.48f).dp, start = 1.dp, end = 1.dp)) {
                MathSeqView(item.exp, childPath(0), cursor, cursorAlpha, subSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
            }
        }
        is MathItem.LogBase -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 1.dp)) {
                Text("log", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                Box(modifier = Modifier.padding(top = (fontSize.value * 0.38f).dp)) {
                    MathSeqView(item.base, childPath(0), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
                Text("(", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                MathSeqView(item.arg, childPath(1), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Text(")", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
            }
        }
        is MathItem.Abs -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .drawBehind {
                        drawLine(textColor, Offset(2f, 2f), Offset(2f, size.height - 2f), strokeWidth = 2.5f)
                        drawLine(textColor, Offset(size.width - 2f, 2f), Offset(size.width - 2f, size.height - 2f), strokeWidth = 2.5f)
                    }
                    .padding(horizontal = 5.dp)
            ) {
                MathSeqView(item.body, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
            }
        }
        is MathItem.Integral -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                Text("∫", color = textColor, fontSize = (fontSize.value * 1.45f).sp, fontFamily = FontFamily.Serif)
                Column(horizontalAlignment = Alignment.Start, modifier = Modifier.padding(end = 3.dp)) {
                    MathSeqView(item.upper, childPath(2), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                    Spacer(Modifier.height(4.dp))
                    MathSeqView(item.lower, childPath(1), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
                Text("(", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                MathSeqView(item.body, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Text(")dx", color = textColor, fontSize = subSize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
            }
        }
        is MathItem.Derivative -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 2.dp)) {
                    Text("d", color = textColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                    Box(modifier = Modifier.height(1.2.dp).width(14.dp).background(textColor))
                    Text("dx", color = textColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                }
                Text("(", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                MathSeqView(item.body, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Text(")|", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("x=", color = textColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                    MathSeqView(item.at, childPath(1), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                }
            }
        }
        is MathItem.Sum, is MathItem.Prod -> {
            val sym = if (item is MathItem.Sum) "Σ" else "Π"
            val upper = if (item is MathItem.Sum) item.upper else (item as MathItem.Prod).upper
            val lower = if (item is MathItem.Sum) item.lower else (item as MathItem.Prod).lower
            val body = if (item is MathItem.Sum) item.body else (item as MathItem.Prod).body
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 3.dp)) {
                    MathSeqView(upper, childPath(2), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                    Text(sym, color = textColor, fontSize = (fontSize.value * 1.25f).sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("x=", color = textColor, fontSize = tinySize, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
                        MathSeqView(lower, childPath(1), cursor, cursorAlpha, tinySize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                    }
                }
                Text("(", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
                MathSeqView(body, childPath(0), cursor, cursorAlpha, fontSize, textColor, caretColor, onSlotClick, showEmptyBox = true)
                Text(")", color = textColor, fontSize = fontSize, fontFamily = FontFamily.Serif)
            }
        }
    }
}

// ==================== 2D MATHEMATICAL RESULT RENDERER ====================

@Composable
fun ResultNodeView(
    node: ResultNode,
    fontSize: TextUnit,
    textColor: Color,
) {
    val subSize = (fontSize.value * 0.72f).coerceAtLeast(11.5f).sp
    val expSize = (fontSize.value * 0.62f).coerceAtLeast(10f).sp

    when (node) {
        is ResultNode.Text -> {
            Text(
                text = node.text,
                color = textColor,
                fontSize = fontSize,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Serif,
                fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                maxLines = 1,
            )
        }
        is ResultNode.Row -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                node.items.forEach { child ->
                    ResultNodeView(child, fontSize, textColor)
                }
            }
        }
        is ResultNode.Frac -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(IntrinsicSize.Max)
            ) {
                Box(modifier = Modifier.padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                    ResultNodeView(node.num, subSize, textColor)
                }
                Box(
                    modifier = Modifier
                        .padding(vertical = 1.5.dp)
                        .height(1.8.dp)
                        .widthIn(min = 16.dp)
                        .fillMaxWidth()
                        .background(textColor)
                )
                Box(modifier = Modifier.padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                    ResultNodeView(node.den, subSize, textColor)
                }
            }
        }
        is ResultNode.MixedFrac -> {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                ResultNodeView(node.whole, fontSize, textColor)
                Spacer(Modifier.width(3.dp))
                ResultNodeView(ResultNode.Frac(node.num, node.den), fontSize, textColor)
            }
        }
        is ResultNode.Sqrt -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        val path = Path().apply {
                            moveTo(1f, h * 0.56f)
                            lineTo(5f, h * 0.50f)
                            lineTo(9f, h * 0.90f)
                            lineTo(14f, 2f)
                            lineTo(w - 1f, 2f)
                        }
                        drawPath(path, textColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    .padding(start = 15.dp, top = 2.5.dp, end = 3.dp)
            ) {
                ResultNodeView(node.body, fontSize, textColor)
            }
        }
        is ResultNode.Pow -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ResultNodeView(node.base, fontSize, textColor)
                Box(modifier = Modifier.padding(bottom = (fontSize.value * 0.42f).dp, start = 1.dp)) {
                    ResultNodeView(node.exp, expSize, textColor)
                }
            }
        }
        is ResultNode.SciTen -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${node.mantissa}×10",
                    color = textColor,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                )
                Text(
                    text = node.exponent,
                    color = textColor,
                    fontSize = expSize,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif,
                    modifier = Modifier.padding(bottom = (fontSize.value * 0.42f).dp, start = 1.dp)
                )
            }
        }
        is ResultNode.MatrixGrid -> {
            val cellSize = (fontSize.value * 0.68f).coerceAtLeast(11f).sp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .drawBehind {
                        val w = size.width; val h = size.height; val tick = 6f
                        val sw = 2.5f
                        // Left bracket [
                        drawLine(textColor, Offset(tick, 1f), Offset(1f, 1f), sw)
                        drawLine(textColor, Offset(1f, 1f), Offset(1f, h - 1f), sw)
                        drawLine(textColor, Offset(1f, h - 1f), Offset(tick, h - 1f), sw)
                        // Right bracket ]
                        drawLine(textColor, Offset(w - tick, 1f), Offset(w - 1f, 1f), sw)
                        drawLine(textColor, Offset(w - 1f, 1f), Offset(w - 1f, h - 1f), sw)
                        drawLine(textColor, Offset(w - 1f, h - 1f), Offset(w - tick, h - 1f), sw)
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    node.rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            row.forEach { cell ->
                                ResultNodeView(cell, cellSize, textColor)
                            }
                        }
                    }
                }
            }
        }
    }
}
