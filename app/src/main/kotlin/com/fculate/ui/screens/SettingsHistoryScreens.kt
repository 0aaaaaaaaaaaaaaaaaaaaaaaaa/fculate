package com.fculate.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.engine.*
import com.fculate.ui.theme.CalcSkins
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcUiState
import com.fculate.viewmodel.CalcViewModel

// ==================== CALCULATION HISTORY ====================

@Composable
fun HistoryScreen(state: CalcUiState, vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.history, query) {
        state.history.filter {
            query.isBlank() || it.displayExpr.contains(query, true) || it.result.contains(query, true)
        }
    }
    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text("Search history...") },
                singleLine = true, modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { vm.clearHistory() }) {
                Icon(Icons.Default.DeleteSweep, "Clear all", tint = skin.delKeyTop)
            }
        }
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No calculation history yet.", color = skin.lcdSubText)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { it.id }) { item ->
                    Card(
                        onClick = { vm.insertRawText(item.rawExpr, replaceDoc = true) },
                        colors = CardDefaults.cardColors(containerColor = skin.numKeyTop)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(item.modeLabel, color = skin.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(item.displayExpr, color = skin.numKeyText.copy(alpha = 0.85f), fontSize = 13.sp, fontFamily = FontFamily.Serif)
                                Text("= ${item.result}", color = skin.shiftLegend, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                            }
                            IconButton(onClick = { vm.deleteHistoryItem(item.id) }) {
                                Icon(Icons.Default.Delete, "Delete", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== MEMORY VARIABLES INSPECTOR ====================

@Composable
fun VariablesScreen(state: CalcUiState, vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val varNames = listOf("A", "B", "C", "D", "E", "F", "X", "Y", "M", "Ans", "PreAns")
    var editingVar by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Stored Memory Variables", fontWeight = FontWeight.Bold, color = skin.accent)
            OutlinedButton(onClick = { vm.clearAllVariables() }) { Text("Clear All") }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(varNames) { name ->
                val v = vm.context.getVar(name)
                val formatted = Formatter.formatExact(v, state.settings)
                Card(
                    onClick = { editingVar = name; editText = formatted.replace("−", "-") },
                    colors = CardDefaults.cardColors(containerColor = skin.numKeyTop)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, color = skin.alphaLegend, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, fontFamily = FontFamily.Serif)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatted, color = skin.numKeyText, fontSize = 15.sp, fontFamily = FontFamily.Monospace)
                            TextButton(onClick = { vm.insertRawText(name, replaceDoc = false) }) { Text("Use") }
                        }
                    }
                }
            }
        }
    }

    editingVar?.let { name ->
        AlertDialog(
            onDismissRequest = { editingVar = null },
            title = { Text("Edit Variable $name") },
            text = {
                OutlinedTextField(
                    value = editText, onValueChange = { editText = it },
                    label = { Text("Expression or Number") }, singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.setVariable(name, editText); editingVar = null }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingVar = null }) { Text("Cancel") }
            }
        )
    }
}

// ==================== SETUP & SETTINGS ====================

@Composable
fun SettingsScreen(state: CalcUiState, vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val s = state.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hardware Skin Switcher (10 skins with live color previews)
        SectionTitle("Calculator Skin (10 Themes)")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CalcSkins.all.forEach { sk ->
                val active = sk.id == s.skinId
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(sk.chassisTop)
                        .border(if (active) 2.5.dp else 1.dp, if (active) sk.accent else sk.bezel, RoundedCornerShape(10.dp))
                        .clickable { vm.updateSettings { it.copy(skinId = sk.id) } }
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(4.dp)).background(sk.lcdBg))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(sk.numKeyTop))
                        Box(modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(sk.delKeyTop))
                        Box(modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(2.dp)).background(sk.eqKeyTop))
                    }
                    Text(sk.name, color = sk.numKeyText, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        // 2. Angle Unit
        SectionTitle("Angle Unit")
        ChipSelector(
            options = AngleUnit.entries,
            selected = s.angleUnit,
            label = { "${it.label} (${it.badge})" },
            onSelect = { u -> vm.updateSettings { it.copy(angleUnit = u) } }
        )

        // 3. Default Output & Fraction Style
        SectionTitle("Default Output & Fraction Format")
        ChipSelector(
            options = listOf(true, false),
            selected = s.defaultExact,
            label = { if (it) "Exact (Fraction / √ / π)" else "Decimal" },
            onSelect = { ex -> vm.updateSettings { it.copy(defaultExact = ex) } }
        )
        ChipSelector(
            options = FractionStyle.entries,
            selected = s.fractionStyle,
            label = { it.label },
            onSelect = { fs -> vm.updateSettings { it.copy(fractionStyle = fs) } }
        )

        // 4. Number Format (Norm1, Norm2, Fix, Sci, ENG, ENG SI)
        SectionTitle("Decimal Number Format")
        ChipSelector(
            options = DisplayFormat.entries,
            selected = s.displayFormat,
            label = { it.label },
            onSelect = { df -> vm.updateSettings { it.copy(displayFormat = df) } }
        )
        if (s.displayFormat == DisplayFormat.FIX || s.displayFormat == DisplayFormat.SCI) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Digits: ${s.formatDigits}", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = s.formatDigits.toFloat(),
                    onValueChange = { v -> vm.updateSettings { it.copy(formatDigits = v.toInt()) } },
                    valueRange = if (s.displayFormat == DisplayFormat.FIX) 0f..9f else 1f..10f,
                    steps = 8,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 5. Complex Format & Precedence & Percent
        SectionTitle("Calculation Behavior")
        Text("Complex Number Display", fontSize = 12.sp, color = skin.lcdSubText)
        ChipSelector(ComplexFormat.entries, s.complexFormat, { it.label }) { v -> vm.updateSettings { it.copy(complexFormat = v) } }

        Text("Implied Multiplication Precedence", fontSize = 12.sp, color = skin.lcdSubText)
        ChipSelector(ImpliedMulMode.entries, s.impliedMul, { it.label }) { v -> vm.updateSettings { it.copy(impliedMul = v) } }

        Text("Percentage Calculation Mode", fontSize = 12.sp, color = skin.lcdSubText)
        ChipSelector(PercentMode.entries, s.percentMode, { it.label }) { v -> vm.updateSettings { it.copy(percentMode = v) } }

        // 6. Separators, Scientific Notation & Symbols
        SectionTitle("Separators & Symbols")
        ChipSelector(SciNotationStyle.entries, s.sciStyle, { it.label }) { v -> vm.updateSettings { it.copy(sciStyle = v) } }
        ChipSelector(DecimalSeparator.entries, s.decimalSeparator, { it.label }) { v -> vm.updateSettings { it.copy(decimalSeparator = v) } }
        ChipSelector(DigitGrouping.entries, s.digitGrouping, { it.label }) { v -> vm.updateSettings { it.copy(digitGrouping = v) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipSelector(listOf("×", "*"), s.multiplicationSign, { "Mul: $it" }) { v -> vm.updateSettings { it.copy(multiplicationSign = v) } }
            ChipSelector(listOf("÷", "/"), s.divisionSign, { "Div: $it" }) { v -> vm.updateSettings { it.copy(divisionSign = v) } }
        }

        // 7. BASE-N Configuration
        SectionTitle("BASE-N Bit Width & Sign")
        ChipSelector(listOf(8, 16, 32, 64), s.baseNBitWidth, { "${it}-bit" }) { v -> vm.updateSettings { it.copy(baseNBitWidth = v) } }
        ChipSelector(listOf(true, false), s.baseNSigned, { if (it) "Signed (2's comp)" else "Unsigned" }) { v -> vm.updateSettings { it.copy(baseNSigned = v) } }

        // 8. Toggles
        SectionTitle("Display & Tactile")
        ToggleRow("Show calculation info / decimal hint", s.showCalcInfo) { v -> vm.updateSettings { it.copy(showCalcInfo = v) } }
        ToggleRow("Auto-insert closing bracket ')'", s.autoCloseBracket) { v -> vm.updateSettings { it.copy(autoCloseBracket = v) } }
        ToggleRow("Key haptic feedback", s.hapticFeedback) { v -> vm.updateSettings { it.copy(hapticFeedback = v) } }
        ToggleRow("Keep screen on", s.keepScreenOn) { v -> vm.updateSettings { it.copy(keepScreenOn = v) } }

        // Privacy Footer
        Text(
            "fculate v1.0 (com.bedugger.fculate) — lightweight FOSS scientific calculator · 100% Offline · Zero Permissions",
            color = skin.lcdSubText, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp)
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    val skin = LocalCalcSkin.current
    Text(title, color = skin.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
}

@Composable
private fun <T> ChipSelector(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { opt ->
            FilterChip(selected = opt == selected, onClick = { onSelect(opt) }, label = { Text(label(opt), fontSize = 11.5.sp) })
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
