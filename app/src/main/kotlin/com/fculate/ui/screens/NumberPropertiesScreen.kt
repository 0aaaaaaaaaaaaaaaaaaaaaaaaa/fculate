package com.fculate.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.engine.NumberPropertiesEngine
import com.fculate.engine.NumberPropertiesReport
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.CalcViewModel

@Composable
fun NumberPropertiesScreen(vm: CalcViewModel, initialSeed: String) {
    val skin = LocalCalcSkin.current
    var input by remember(initialSeed) { mutableStateOf(initialSeed) }
    var search by remember { mutableStateOf("") }
    var trueOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }

    val analysis: Pair<NumberPropertiesReport?, String?> = remember(input, vm.context.settings) {
        if (input.isBlank()) null to null
        else try {
            NumberPropertiesEngine.analyze(input, vm.context) to null
        } catch (e: Exception) {
            null to (e.message ?: "Invalid number or expression")
        }
    }
    val report = analysis.first
    val error = analysis.second

    val categories = remember(report) {
        listOf("All") + (report?.properties?.map { it.category }?.distinct() ?: emptyList())
    }
    val filteredProps = remember(report, search, trueOnly, selectedCategory) {
        report?.properties?.filter { p ->
            (!trueOnly || p.value) &&
                (selectedCategory == "All" || p.category == selectedCategory) &&
                (search.isBlank() || p.name.contains(search, ignoreCase = true) || p.detail.contains(search, ignoreCase = true))
        } ?: emptyList()
    }
    val trueCount = report?.properties?.count { it.value } ?: 0
    val totalCount = report?.properties?.size ?: 69

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Number / Expression Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Number or expression (e.g. 561, √2, π, 3i, NaN)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 15.sp),
            )
            FilledTonalButton(
                onClick = {
                    val ans = vm.copyableText()
                    if (ans.isNotBlank()) input = ans.replace("−", "-")
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text("Ans", fontSize = 12.sp)
            }
        }

        // Quick preset interesting numbers
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("6", "28", "70", "72", "145", "153", "561", "1729", "65537", "2^31-1", "π", "sqrt(2)", "3i", "NaN", "Infinity").forEach { ex ->
                AssistChip(
                    onClick = { input = ex },
                    label = { Text(ex, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        if (error != null) {
            Text(error, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }

        // Compact Mathematical Summary Card
        report?.let { rep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(skin.lcdBg)
                    .border(1.dp, skin.lcdBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = rep.displayValue,
                        color = skin.lcdText,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Serif,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF15803D))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text("$trueCount / $totalCount TRUE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                rep.primeFactorization?.let { pf ->
                    Text("Factors: $pf", color = skin.lcdText, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
                if (rep.divisorCount != null && rep.properDivisorSum != null) {
                    Text(
                        "Divisors d(n) = ${rep.divisorCount}   ·   Proper sum s(n) = ${rep.properDivisorSum}",
                        color = skin.lcdSubText, fontSize = 11.sp, fontFamily = FontFamily.Monospace
                    )
                }
                if (rep.binary != null && rep.hex != null) {
                    Text(
                        "HEX: ${rep.hex}   ·   BIN: ${rep.binary}",
                        color = skin.lcdSubText, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Filter bar: Search + True-Only toggle + Categories
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                placeholder = { Text("Filter 69 properties...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
            )
            FilterChip(
                selected = trueOnly,
                onClick = { trueOnly = !trueOnly },
                leadingIcon = if (trueOnly) ({ Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(16.dp)) }) else null,
                label = { Text("True", fontSize = 11.5.sp) }
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                )
            }
        }

        // All 67 Properties List
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(filteredProps, key = { it.name }) { item ->
                val bg = if (item.value) Color(0xFF16A34A).copy(alpha = 0.14f) else skin.numKeyTop.copy(alpha = 0.55f)
                val badgeBg = if (item.value) Color(0xFF16A34A) else skin.sciKeyBottom
                val badgeFg = if (item.value) Color.White else skin.lcdSubText
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            color = skin.numKeyText,
                            fontSize = 13.5.sp,
                            fontWeight = if (item.value) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                        )
                        if (item.detail.isNotEmpty()) {
                            Text(
                                text = item.detail,
                                color = skin.lcdSubText,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (item.value) "TRUE" else "FALSE",
                            color = badgeFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}
