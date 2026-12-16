package com.fculate

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fculate.engine.CalcMode
import com.fculate.ui.components.CalculatorKeypad
import com.fculate.ui.components.NaturalMathDisplay
import com.fculate.ui.screens.*
import com.fculate.ui.theme.CalcSkins
import com.fculate.ui.theme.FculateTheme
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.AppScreen
import com.fculate.viewmodel.CalcUiState
import com.fculate.viewmodel.CalcViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: CalcViewModel = viewModel()
            val state by vm.state.collectAsState()
            val skin = remember(state.settings.skinId) { CalcSkins.byId(state.settings.skinId) }

            LaunchedEffect(state.settings.keepScreenOn) {
                if (state.settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            FculateTheme(skin = skin) {
                FculateRoot(state = state, vm = vm)
            }
        }
    }
}

@Composable
private fun FculateRoot(state: CalcUiState, vm: CalcViewModel) {
    val skin = LocalCalcSkin.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val drawerItems = listOf(
        Triple(AppScreen.CALCULATOR, "Scientific & CAS Calculator", Icons.Default.Calculate),
        Triple(AppScreen.PERIODIC_TABLE, "Periodic Table & Chem", Icons.Default.Biotech),
        Triple(AppScreen.NUMBER_PROPERTIES, "Number Properties", Icons.Default.Tag),
        Triple(AppScreen.GRAPH_2D, "2D Graphing", Icons.AutoMirrored.Filled.ShowChart),
        Triple(AppScreen.GRAPH_3D, "3D Surface Plot", Icons.Default.ViewInAr),
        Triple(AppScreen.EQUATION, "Equations & Inequalities", Icons.Default.Functions),
        Triple(AppScreen.STAT, "Statistics & Distributions", Icons.Default.BarChart),
        Triple(AppScreen.MATRIX_VECTOR, "Matrix & Vector Lab", Icons.Default.GridOn),
        Triple(AppScreen.TABLE, "Function Table", Icons.Default.TableChart),
        Triple(AppScreen.CONSTANTS, "Scientific Constants (47)", Icons.Default.Science),
        Triple(AppScreen.UNITS, "Unit Converter", Icons.Default.Straighten),
        Triple(AppScreen.FORMULAS, "Formulas & CAS Guide", Icons.AutoMirrored.Filled.MenuBook),
        Triple(AppScreen.HISTORY, "Calculation History", Icons.Default.History),
        Triple(AppScreen.VARIABLES, "Memory Variables", Icons.Default.Memory),
        Triple(AppScreen.SETTINGS, "Setup & 10 Skins", Icons.Default.Settings),
    )

    // Compact left-to-right swipeable side toolbar drawer (no name/description header!)
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = skin.chassisTop,
                drawerContentColor = skin.numKeyText,
                modifier = Modifier.width(250.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 10.dp)
                ) {
                    items(drawerItems) { (screen, label, icon) ->
                        DrawerRow(
                            label = label,
                            icon = icon,
                            selected = state.screen == screen,
                            onClick = {
                                scope.launch { drawerState.close() }
                                vm.navigate(screen)
                            }
                        )
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(skin.chassisTop, skin.chassisBottom)))
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Full-screen Calculator: NO top header bar on CALCULATOR!
            // Sub-screens get a compact return bar so the user can return with one tap.
            if (state.screen != AppScreen.CALCULATOR) {
                SubScreenHeaderBar(
                    title = state.screen.title,
                    onBack = { vm.navigate(AppScreen.CALCULATOR) },
                    onOpenMenu = { scope.launch { drawerState.open() } },
                )
            }

            // Transient status toast banner (e.g. STO/RCL/M+/COPY/skin switch)
            state.statusToast?.let { msg ->
                LaunchedEffect(msg) {
                    kotlinx.coroutines.delay(2000)
                    vm.clearToast()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(skin.accent.copy(alpha = 0.22f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(msg, color = skin.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Active Screen Content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.screen) {
                    AppScreen.CALCULATOR -> {
                        var swipeAccum by remember { mutableFloatStateOf(0f) }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { swipeAccum = 0f },
                                        onHorizontalDrag = { _, dragAmount ->
                                            swipeAccum += dragAmount
                                            if (swipeAccum > 72f) {
                                                swipeAccum = -9999f
                                                scope.launch { drawerState.open() }
                                            }
                                        }
                                    )
                                }
                        ) {
                            NaturalMathDisplay(
                                state = state,
                                onCursorClick = vm::moveCursorTo,
                                onToggleAngle = vm::cycleAngleUnit,
                                onToggleSd = vm::toggleSd,
                                onSelectBaseRadix = vm::setBaseRadix,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onCycleSkin = {
                                    val idx = CalcSkins.all.indexOfFirst { it.id == state.settings.skinId }.coerceAtLeast(0)
                                    val next = CalcSkins.all[(idx + 1) % CalcSkins.all.size]
                                    vm.updateSettings { it.copy(skinId = next.id) }
                                    vm.notifyToast("Skin: ${next.name}")
                                },
                                onOpenFormulas = { vm.navigate(AppScreen.FORMULAS) },
                                onOpenSettings = { vm.navigate(AppScreen.SETTINGS) },
                                onZoomOut = vm::zoomOut,
                                onZoomIn = vm::zoomIn,
                                onSetFontSize = vm::setDisplayFontSize,
                                onOpenCopySheet = vm::openCopySheet,
                                modifier = Modifier.weight(0.31f)
                            )
                            CalculatorKeypad(
                                state = state,
                                vm = vm,
                                modifier = Modifier.weight(0.69f)
                            )
                        }
                    }
                    AppScreen.NUMBER_PROPERTIES -> NumberPropertiesScreen(vm, state.numberPropertiesSeed)
                    AppScreen.EQUATION -> EquationScreen(vm, initialTab = if (state.mode == CalcMode.INEQ) 2 else 0)
                    AppScreen.STAT -> StatScreen(vm, initialTab = if (state.mode == CalcMode.DIST) 2 else 0)
                    AppScreen.MATRIX_VECTOR -> MatrixVectorScreen(vm, initialTab = if (state.mode == CalcMode.VECTOR) 1 else 0)
                    AppScreen.TABLE -> TableScreen(vm)
                    AppScreen.GRAPH_2D -> Graph2DScreen(vm, state.graphPresetExpr)
                    AppScreen.GRAPH_3D -> Graph3DScreen(vm)
                    AppScreen.CONSTANTS -> ConstantsScreen(vm)
                    AppScreen.UNITS -> UnitsScreen(vm)
                    AppScreen.PERIODIC_TABLE -> PeriodicTableScreen(vm)
                    AppScreen.FORMULAS -> FormulasScreen(vm)
                    AppScreen.HISTORY -> HistoryScreen(state, vm)
                    AppScreen.VARIABLES -> VariablesScreen(state, vm)
                    AppScreen.SETTINGS -> SettingsScreen(state, vm)
                }
            }
        }
    }

    // MODE Picker Dialog
    if (state.showModeDialog) {
        AlertDialog(
            onDismissRequest = vm::closeModePicker,
            title = { Text("Select Calculator Mode", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(CalcMode.entries) { m ->
                        val active = state.mode == m
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) skin.accent.copy(alpha = 0.2f) else skin.numKeyTop.copy(alpha = 0.4f))
                                .clickable { vm.selectMode(m) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("${m.code}:", color = skin.shiftLegend, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            Column {
                                Text(m.label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(m.description, fontSize = 11.sp, color = skin.lcdSubText)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = vm::closeModePicker) { Text("Close") } }
        )
    }

    // CALC Variable Value Prompt Dialog
    if (state.showCalcPrompt) {
        var vals by remember(state.calcPromptVars) {
            mutableStateOf(state.calcPromptVars.associateWith {
                vm.context.getVar(it).let { v -> if (v is com.fculate.engine.Value.Scalar) v.n.re.toString() else "0" }
            })
        }
        AlertDialog(
            onDismissRequest = vm::dismissCalcPrompt,
            title = { Text("CALC — Assign Variables") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.calcPromptVars.forEach { v ->
                        OutlinedTextField(
                            value = vals[v] ?: "0",
                            onValueChange = { nv -> vals = vals + (v to nv) },
                            label = { Text("$v =") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.executeCalcWithVars(vals.mapValues { it.value.toDoubleOrNull() ?: 0.0 })
                }) { Text("Evaluate") }
            },
            dismissButton = { TextButton(onClick = vm::dismissCalcPrompt) { Text("Cancel") } }
        )
    }

    // SOLVE Numerical Root Finder Dialog
    if (state.showSolveDialog) {
        var guess by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = vm::dismissSolveDialog,
            title = { Text("SOLVE for x") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Expression: ${state.doc.toDisplayString()}", fontSize = 13.sp)
                    OutlinedTextField(
                        value = guess, onValueChange = { guess = it },
                        label = { Text("Initial value for x") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.executeNumericSolve(guess.toDoubleOrNull() ?: 0.0) }) { Text("Solve") }
            },
            dismissButton = { TextButton(onClick = vm::dismissSolveDialog) { Text("Cancel") } }
        )
    }

    // Copy Input / Output in Various Forms Dialog
    if (state.showCopySheet) {
        val clipboard = LocalClipboardManager.current
        val options = remember(state.doc, state.resultText, state.exactText, state.lastValue, state.settings) {
            vm.buildCopyFormats()
        }
        AlertDialog(
            onDismissRequest = vm::dismissCopySheet,
            title = { Text("Copy Input / Output", fontWeight = FontWeight.Bold) },
            text = {
                if (options.isEmpty()) {
                    Text("Nothing to copy yet.", fontSize = 13.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(options) { opt ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(skin.numKeyTop.copy(alpha = 0.65f))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(opt.value))
                                        vm.dismissCopySheet()
                                        vm.notifyToast("Copied ${opt.label}")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(opt.label, color = skin.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(opt.group, color = skin.shiftLegend, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text(
                                    text = opt.value,
                                    color = skin.numKeyText,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (state.resultText.isNotBlank()) {
                    TextButton(onClick = {
                        vm.openNumberPropertiesWith(state.resultText.replace("−", "-"))
                    }) { Text("Number Properties") }
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissCopySheet) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SubScreenHeaderBar(
    title: String,
    onBack: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val skin = LocalCalcSkin.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Calculator", tint = skin.numKeyText)
            }
            Text(title, color = skin.numKeyText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        IconButton(onClick = onOpenMenu, modifier = Modifier.size(36.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_tb_menu),
                contentDescription = "Tools Menu",
                colorFilter = ColorFilter.tint(skin.accent),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DrawerRow(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val skin = LocalCalcSkin.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.5.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) skin.accent.copy(alpha = 0.2f) else skin.chassisTop)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = if (selected) skin.accent else skin.numKeyText.copy(alpha = 0.78f), modifier = Modifier.size(19.dp))
        Text(
            label,
            color = if (selected) skin.accent else skin.numKeyText,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
