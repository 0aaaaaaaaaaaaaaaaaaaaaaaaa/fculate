package com.fculate.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.data.*
import com.fculate.engine.*
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcViewModel

// ==================== SCIENTIFIC CONSTANTS (47 CODATA) ====================

@Composable
fun ConstantsScreen(vm: CalcViewModel) {
    val ctx = LocalContext.current
    val skin = LocalCalcSkin.current
    val all = remember { ReferenceRepository.loadConstants(ctx) }
    val categories = remember(all) { listOf("All") + all.map { it.category }.distinct() }
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("All") }

    val filtered = remember(all, query, selectedCat) {
        all.filter { c ->
            (selectedCat == "All" || c.category == selectedCat) &&
                (query.isBlank() || c.name.contains(query, ignoreCase = true) || c.symbol.contains(query, ignoreCase = true))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search ${all.size} CODATA constants...") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat, fontSize = 11.sp) })
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.code }) { c ->
                Card(
                    onClick = { vm.insertRawText(c.value.toString(), replaceDoc = false) },
                    colors = CardDefaults.cardColors(containerColor = skin.numKeyTop)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(c.symbol, color = skin.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                                Text(c.name, color = skin.numKeyText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(c.category, color = skin.lcdSubText, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Formatter.formatDouble(c.value, vm.context.settings),
                                color = skin.shiftLegend, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold
                            )
                            Text(c.unit, color = skin.numKeyText.copy(alpha = 0.7f), fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

// ==================== UNIT CONVERTER (12 CATEGORIES + 40 CLASSIC 991) ====================

@Composable
fun UnitsScreen(vm: CalcViewModel) {
    val ctx = LocalContext.current
    val skin = LocalCalcSkin.current
    var tab by remember { mutableIntStateOf(0) }
    val quickList = remember { ReferenceRepository.loadQuickConversions(ctx) }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = skin.sciKeyTop, contentColor = skin.accent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Unit Converter (12)") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("991 Quick Conv (40)") })
        }
        if (tab == 0) InteractiveUnitConverter(vm) else Quick991Conversions(quickList, vm)
    }
}

@Composable
private fun InteractiveUnitConverter(vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val cats = ReferenceRepository.unitCategories
    var catIdx by remember { mutableIntStateOf(0) }
    val cat = cats[catIdx]
    var fromIdx by remember(catIdx) { mutableIntStateOf(0) }
    var toIdx by remember(catIdx) { mutableIntStateOf(1.coerceAtMost(cat.units.lastIndex)) }
    var inputStr by remember { mutableStateOf("1") }

    val inputVal = inputStr.toDoubleOrNull() ?: 0.0
    val baseVal = cat.units[fromIdx].toBase(inputVal)
    val convertedVal = cat.units[toIdx].fromBase(baseVal)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEachIndexed { i, c ->
                FilterChip(selected = catIdx == i, onClick = { catIdx = i }, label = { Text(c.name, fontSize = 11.sp) })
            }
        }
        OutlinedTextField(
            value = inputStr, onValueChange = { inputStr = it },
            label = { Text("Value in ${cat.units[fromIdx].name} (${cat.units[fromIdx].symbol})") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            UnitPicker("From", cat.units, fromIdx, { fromIdx = it }, Modifier.weight(1f))
            IconButton(onClick = { val t = fromIdx; fromIdx = toIdx; toIdx = t }) {
                Icon(Icons.Default.SwapVert, "Swap", tint = skin.accent)
            }
            UnitPicker("To", cat.units, toIdx, { toIdx = it }, Modifier.weight(1f))
        }
        ResultCard(
            title = "${cat.units[fromIdx].symbol} → ${cat.units[toIdx].symbol}",
            lines = listOf("${Formatter.formatDouble(convertedVal, vm.context.settings)} ${cat.units[toIdx].symbol}"),
            error = null
        )
        // All-units quick comparison table
        Text("All ${cat.name} equivalents:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = skin.accent)
        cat.units.forEachIndexed { idx, u ->
            val v = u.fromBase(baseVal)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (idx == toIdx) skin.accent.copy(alpha = 0.16f) else skin.numKeyTop.copy(alpha = 0.5f))
                    .clickable { toIdx = idx }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${u.name} (${u.symbol})", fontSize = 12.sp)
                Text(Formatter.formatDouble(v, vm.context.settings), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun UnitPicker(label: String, units: List<UnitDef>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${units[selected].symbol}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            units.forEachIndexed { idx, u ->
                DropdownMenuItem(text = { Text("${u.name} (${u.symbol})") }, onClick = { onSelect(idx); open = false })
            }
        }
    }
}

@Composable
private fun Quick991Conversions(list: List<QuickConversion>, vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(list, query) {
        list.filter { query.isBlank() || it.symbol.contains(query, true) || it.desc.contains(query, true) || it.order.contains(query) }
    }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Filter 01–40 classic conversions...") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered) { q ->
                Card(
                    onClick = { vm.insertRawText("*(${q.factorExpr})", replaceDoc = false) },
                    colors = CardDefaults.cardColors(containerColor = skin.numKeyTop)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${q.order}: ${q.symbol}", color = skin.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(q.desc, color = skin.numKeyText.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                        Text("×${q.factorExpr}", color = skin.shiftLegend, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ==================== PERIODIC TABLE + MOLAR MASS + EQUATION BALANCER ====================

@Composable
fun PeriodicTableScreen(vm: CalcViewModel) {
    val ctx = LocalContext.current
    val skin = LocalCalcSkin.current
    val elements = remember { ReferenceRepository.loadElements(ctx) }
    val massMap = remember(elements) { elements.associate { it.symbol to it.atomicWeight } }
    var tab by remember { mutableIntStateOf(0) }
    var selectedElement by remember { mutableStateOf<ChemElement?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TabRow(selectedTabIndex = tab, containerColor = skin.sciKeyTop, contentColor = skin.accent) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Periodic Table", fontSize = 11.sp) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Molar Mass", fontSize = 11.sp) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Balancer", fontSize = 11.sp) })
        }
        when (tab) {
            0 -> PeriodicGridPane(elements, onPick = { selectedElement = it })
            1 -> MolarMassPane(massMap, vm)
            else -> ChemBalancerPane()
        }
    }

    selectedElement?.let { el ->
        AlertDialog(
            onDismissRequest = { selectedElement = null },
            title = { Text("${el.z}. ${el.name} (${el.symbol})", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Category: ${el.category.replace('_', ' ')}", fontWeight = FontWeight.SemiBold)
                    Text("Atomic Weight: ${el.atomicWeightText} u")
                    Text("Electron Config: ${el.electronConfig}")
                    if (el.shells.isNotEmpty()) Text("Shells: ${el.shells.joinToString(", ")}")
                    if (el.oxidationStates.isNotEmpty()) Text("Oxidation States: ${el.oxidationStates.joinToString(", ")}")
                    el.standardState?.let { Text("Standard State: $it") }
                    el.electronegativity?.let { Text("Electronegativity (Pauling): $it") }
                    el.ionizationEnergy?.let { Text("1st Ionization Energy: $it kJ/mol") }
                    el.atomicRadius?.let { Text("Atomic Radius: $it pm") }
                    el.meltingPointK?.let { Text("Melting Point: $it K") }
                    el.boilingPointK?.let { Text("Boiling Point: $it K") }
                    el.densityText?.let { Text("Density: $it") }
                    el.discoveryYear?.let { Text("Discovered: $it") }
                    if (el.isotopes.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Key Isotopes:", fontWeight = FontWeight.Bold)
                        el.isotopes.forEach { iso ->
                            Text("  ${el.symbol}-${iso.massNumber}: ${iso.mass} u (${iso.abundance}%)", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.insertRawText(el.atomicWeight.toString(), replaceDoc = false)
                    selectedElement = null
                }) { Text("Insert Mass") }
            },
            dismissButton = {
                TextButton(onClick = { selectedElement = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PeriodicGridPane(elements: List<ChemElement>, onPick: (ChemElement) -> Unit) {
    var query by remember { mutableStateOf("") }
    val byPos = remember(elements) { elements.associateBy { it.row to it.column } }

    fun catColor(cat: String): Color = when {
        "alkali_metal" == cat -> Color(0xFFEF4444)
        "alkaline_earth" in cat -> Color(0xFFF97316)
        "transition" in cat -> Color(0xFF3B82F6)
        "lanthan" in cat -> Color(0xFFEC4899)
        "actin" in cat -> Color(0xFFA855F7)
        "metalloid" in cat -> Color(0xFF14B8A6)
        "noble" in cat -> Color(0xFF06B6D4)
        "nonmetal" in cat || "halogen" in cat -> Color(0xFF22C55E)
        else -> Color(0xFF64748B)
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search element name, symbol, or Z...") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (query.isNotBlank()) {
            val hits = elements.filter {
                it.name.contains(query, true) || it.symbol.equals(query, true) || it.z.toString() == query.trim()
            }
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(hits, key = { it.z }) { el ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(catColor(el.category).copy(alpha = 0.2f))
                            .clickable { onPick(el) }
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${el.z}  ${el.symbol} — ${el.name}", fontWeight = FontWeight.Bold)
                        Text("${el.atomicWeightText} u", fontFamily = FontFamily.Monospace)
                    }
                }
            }
        } else {
            // Scrollable 18-column x 10-row authentic IUPAC periodic grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .verticalScroll(rememberScrollState())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (row in 1..10) {
                        if (row == 8) Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (col in 1..18) {
                                val el = byPos[row to col]
                                if (el != null) {
                                    val colBg = catColor(el.category)
                                    Column(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colBg.copy(alpha = 0.24f))
                                            .border(1.dp, colBg.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                            .clickable { onPick(el) }
                                            .padding(3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${el.z}", fontSize = 8.5.sp, modifier = Modifier.align(Alignment.Start))
                                        Text(el.symbol, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                        Text(el.atomicWeightText.take(6), fontSize = 7.5.sp, maxLines = 1)
                                    }
                                } else {
                                    Spacer(Modifier.size(54.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MolarMassPane(massMap: Map<String, Double>, vm: CalcViewModel) {
    var formula by remember { mutableStateOf("CuSO4·5H2O") }
    var res by remember { mutableStateOf<MolarMassResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = formula, onValueChange = { formula = it },
            label = { Text("Chemical Formula (e.g. H2SO4, Ca(OH)2, CuSO4·5H2O)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("H2O", "H2SO4", "C6H12O6", "Ca(OH)2", "Fe2(SO4)3", "CuSO4·5H2O").forEach { p ->
                AssistChip(onClick = { formula = p }, label = { Text(p, fontSize = 11.sp) })
            }
        }
        Button(
            onClick = {
                try {
                    res = ChemistryEngine.molarMass(formula, massMap); err = null
                } catch (e: Exception) {
                    err = e.message ?: "Invalid formula"; res = null
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Calculate Molar Mass") }

        val lines = res?.let { r ->
            listOf("Molar Mass = ${"%.4f".format(r.totalMass)} g/mol") +
                r.composition.map { (sym, cnt, pct) -> "  $sym × $cnt : ${"%.2f".format(pct)}%" }
        } ?: emptyList()
        ResultCard("Molar Mass & Composition", lines, err)
        res?.let { r ->
            FilledTonalButton(onClick = { vm.insertRawText("%.6f".format(r.totalMass), replaceDoc = false) }) {
                Text("Insert Molar Mass into Calculator")
            }
        }
    }
}

@Composable
private fun ChemBalancerPane() {
    var eq by remember { mutableStateOf("KMnO4 + HCl -> KCl + MnCl2 + Cl2 + H2O") }
    var balanced by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = eq, onValueChange = { eq = it },
            label = { Text("Unbalanced Equation (use -> or =)") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Fe + O2 -> Fe2O3",
                "C3H8 + O2 -> CO2 + H2O",
                "Al + HCl -> AlCl3 + H2",
                "KMnO4 + HCl -> KCl + MnCl2 + Cl2 + H2O",
            ).forEach { p ->
                AssistChip(onClick = { eq = p }, label = { Text(p.substringBefore("->").trim(), fontSize = 11.sp) })
            }
        }
        Button(
            onClick = {
                try {
                    balanced = ChemistryEngine.balanceEquation(eq); err = null
                } catch (e: Exception) {
                    err = e.message ?: "Could not balance"; balanced = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Balance Chemical Equation") }
        ResultCard("Balanced Stoichiometry", if (balanced.isNotEmpty()) listOf(balanced) else emptyList(), err)
    }
}

// ==================== FORMULAS & CAS FUNCTION GUIDE ====================

@Composable
fun FormulasScreen(vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val all = ReferenceRepository.formulas
    val categories = remember { listOf("All") + all.map { it.category }.distinct() }
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("All") }

    val filtered = remember(query, selectedCat) {
        all.filter { f ->
            (selectedCat == "All" || f.category == selectedCat) &&
                (query.isBlank() || f.title.contains(query, true) || f.expression.contains(query, true) || f.notes.contains(query, true))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search formulas & CAS guides...") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                FilterChip(selected = selectedCat == cat, onClick = { selectedCat = cat }, label = { Text(cat, fontSize = 11.sp) })
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { f ->
                Card(colors = CardDefaults.cardColors(containerColor = skin.numKeyTop)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(f.title, color = skin.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(f.category, color = skin.lcdSubText, fontSize = 10.sp)
                        }
                        Text(
                            f.expression,
                            color = skin.numKeyText, fontSize = 14.sp, fontFamily = FontFamily.Serif,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(skin.sciKeyBottom)
                                .padding(8.dp)
                        )
                        Text(f.notes, color = skin.numKeyText.copy(alpha = 0.75f), fontSize = 11.5.sp)
                        f.tryExpr?.let { sample ->
                            TextButton(
                                onClick = {
                                    vm.insertRawText(sample, replaceDoc = true)
                                    vm.evaluate()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text("Try in Calculator →") }
                        }
                    }
                }
            }
        }
    }
}
