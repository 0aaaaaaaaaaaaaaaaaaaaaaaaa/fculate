package com.fculate.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fculate.R
import com.fculate.engine.CalcMode
import com.fculate.engine.MathItem
import com.fculate.engine.Seq
import com.fculate.ui.theme.LocalCalcSkin
import com.fculate.viewmodel.AppScreen
import com.fculate.viewmodel.CalcUiState
import com.fculate.viewmodel.CalcViewModel

private enum class KeyStyle { NUM, SCI, OP, DEL, EQ, SHIFT_BTN, ALPHA_BTN, SECOND_ACTIVE, ACCENT }

@Composable
fun CalculatorKeypad(
    state: CalcUiState,
    vm: CalcViewModel,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current

    fun tap(action: () -> Unit) {
        if (state.settings.hapticFeedback) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        action()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Optional BASE-N quick hex & bitwise logic strip
        if (state.mode == CalcMode.BASE_N) {
            BaseNToolbar(onInsert = { tok -> tap { vm.insertAtom(tok) } })
        }

        // Row 1 (6 keys): SHIFT, ALPHA, left, right, MODE, 2nd
        Row(
            modifier = Modifier.weight(0.92f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconCalcKey(
                keyIcon = R.drawable.ic_key_shift,
                desc = "SHIFT",
                style = KeyStyle.SHIFT_BTN,
                highlighted = state.shiftActive,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = { tap { vm.toggleShift() } }
            )
            IconCalcKey(
                keyIcon = R.drawable.ic_key_alpha,
                desc = "ALPHA",
                style = KeyStyle.ALPHA_BTN,
                highlighted = state.alphaActive,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = { tap { vm.toggleAlpha() } }
            )
            IconCalcKey(
                keyIcon = R.drawable.ic_key_arrow_left,
                desc = "Left",
                style = KeyStyle.SCI,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = { tap { vm.moveLeft() } }
            )
            IconCalcKey(
                keyIcon = R.drawable.ic_key_arrow_right,
                desc = "Right",
                style = KeyStyle.SCI,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = { tap { vm.moveRight() } }
            )
            IconCalcKey(
                keyIcon = R.drawable.ic_key_mode,
                desc = "MODE",
                style = KeyStyle.SCI,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = {
                    tap {
                        if (state.shiftActive) vm.navigate(AppScreen.SETTINGS)
                        else vm.openModePicker()
                    }
                }
            )
            IconCalcKey(
                keyIcon = R.drawable.ic_key_second,
                desc = "2nd",
                style = if (state.secondPage) KeyStyle.SECOND_ACTIVE else KeyStyle.SCI,
                highlighted = state.secondPage,
                showLegendSlot = false,
                modifier = Modifier.weight(1f),
                onClick = { tap { vm.toggleSecondPage() } }
            )
        }

        if (!state.secondPage) {
            // Primary scientific and numeric rows
            Column(modifier = Modifier.weight(8.6f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Row 2: CALC, ∫dx, ▲, ▼, x⁻¹, Logₐx
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_calc, desc = "CALC",
                        shiftIcon = R.drawable.ic_sec_solve, alphaIcon = R.drawable.ic_sec_equals_alpha,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.openSolveDialog()
                                state.alphaActive -> vm.insertAtom("=")
                                else -> vm.openCalcPrompt()
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_integral, desc = "Integral",
                        shiftIcon = R.drawable.ic_sec_derivative, alphaIcon = R.drawable.ic_sec_colon,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertTemplate(MathItem.Derivative(), 0)
                                state.alphaActive -> vm.insertAtom(",")
                                else -> vm.insertTemplate(MathItem.Integral(), 0)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_arrow_up, desc = "Up",
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) { tap { vm.moveUp() } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_arrow_down, desc = "Down",
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) { tap { vm.moveDown() } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_inverse, desc = "Inverse",
                        shiftIcon = R.drawable.ic_sec_factorial,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) vm.insertAtom("!", continueFromAns = true)
                            else vm.insertFilledPower("−1", "-1")
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_log_base, desc = "Log Base",
                        shiftIcon = R.drawable.ic_sec_sum, alphaIcon = R.drawable.ic_sec_product,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertTemplate(MathItem.Sum(), 0)
                                state.alphaActive -> vm.insertTemplate(MathItem.Prod(), 0)
                                else -> vm.insertTemplate(MathItem.LogBase(), 0)
                            }
                        }
                    }
                }

                // Row 3: ▯/▯, √▯, x², x▯, Log, Ln
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_fraction, desc = "Fraction",
                        shiftIcon = R.drawable.ic_sec_mixed_fraction, alphaIcon = R.drawable.ic_sec_div_remainder,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertTemplate(MathItem.MixedFrac(), 0)
                                state.alphaActive -> vm.insertAtom("÷R", "÷R", continueFromAns = true)
                                else -> vm.insertTemplate(MathItem.Frac(), 0, capturePreceding = true)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_sqrt, desc = "Sqrt",
                        shiftIcon = R.drawable.ic_sec_cube_root, alphaIcon = R.drawable.ic_sec_mod,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertTemplate(MathItem.NthRoot(index = Seq(listOf(MathItem.Atom("3")))), 1)
                                state.alphaActive -> vm.insertFunctionCall("mod(")
                                else -> vm.insertTemplate(MathItem.Sqrt(), 0)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_square, desc = "Square",
                        shiftIcon = R.drawable.ic_sec_cube,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) vm.insertFilledPower("3")
                            else vm.insertFilledPower("2")
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_power, desc = "Power",
                        shiftIcon = R.drawable.ic_sec_nth_root,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) vm.insertTemplate(MathItem.NthRoot(), 0)
                            else vm.insertTemplate(MathItem.Superscript(), 0)
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_log, desc = "Log",
                        shiftIcon = R.drawable.ic_sec_ten_power,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) { vm.insertAtom("10"); vm.insertTemplate(MathItem.Superscript(), 0) }
                            else vm.insertFunctionCall("log(")
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_ln, desc = "Ln",
                        shiftIcon = R.drawable.ic_sec_exp_e,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) { vm.insertAtom("e"); vm.insertTemplate(MathItem.Superscript(), 0) }
                            else vm.insertFunctionCall("ln(")
                        }
                    }
                }

                // Row 4: (-), °′″, hyp, Sin, Cos, Tan
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_negative, desc = "Negative",
                        shiftIcon = R.drawable.ic_sec_angle, alphaIcon = R.drawable.ic_sec_alpha_a,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom("∠")
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("A")
                                else -> vm.insertAtom("−", "-")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_dms, desc = "DMS",
                        shiftIcon = R.drawable.ic_sec_fact, alphaIcon = R.drawable.ic_sec_alpha_b,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.togglePrimeFactor()
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("B")
                                state.justEvaluated -> vm.toggleDmsDisplay()
                                else -> vm.insertAtom("°")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_hyp, desc = "Hyp",
                        shiftIcon = R.drawable.ic_sec_abs, alphaIcon = R.drawable.ic_sec_alpha_c,
                        style = KeyStyle.SCI, highlighted = state.hypActive, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertTemplate(MathItem.Abs(), 0)
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("C")
                                else -> vm.toggleHyp()
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_sin, desc = "Sin",
                        shiftIcon = R.drawable.ic_sec_asin, alphaIcon = R.drawable.ic_sec_alpha_d,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("D")
                                state.hypActive && state.shiftActive -> vm.insertFunctionCall("asinh(")
                                state.hypActive -> vm.insertFunctionCall("sinh(")
                                state.shiftActive -> vm.insertFunctionCall("sin⁻¹(", "asin(")
                                else -> vm.insertFunctionCall("sin(")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_cos, desc = "Cos",
                        shiftIcon = R.drawable.ic_sec_acos, alphaIcon = R.drawable.ic_sec_alpha_e,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("E")
                                state.hypActive && state.shiftActive -> vm.insertFunctionCall("acosh(")
                                state.hypActive -> vm.insertFunctionCall("cosh(")
                                state.shiftActive -> vm.insertFunctionCall("cos⁻¹(", "acos(")
                                else -> vm.insertFunctionCall("cos(")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_tan, desc = "Tan",
                        shiftIcon = R.drawable.ic_sec_atan, alphaIcon = R.drawable.ic_sec_alpha_f,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("F")
                                state.hypActive && state.shiftActive -> vm.insertFunctionCall("atanh(")
                                state.hypActive -> vm.insertFunctionCall("tanh(")
                                state.shiftActive -> vm.insertFunctionCall("tan⁻¹(", "atan(")
                                else -> vm.insertFunctionCall("tan(")
                            }
                        }
                    }
                }

                // Row 5: RCL, ENG, (, ), S⇌D, M+
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_rcl, desc = "RCL",
                        shiftIcon = R.drawable.ic_sec_sto, alphaIcon = R.drawable.ic_sec_clrv,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.startSto()
                                state.alphaActive -> vm.navigate(AppScreen.VARIABLES)
                                else -> vm.startRcl()
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_eng, desc = "ENG",
                        shiftIcon = R.drawable.ic_sec_imag_i, alphaIcon = R.drawable.ic_sec_cot,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom("i")
                                state.alphaActive -> vm.insertFunctionCall("cot(")
                                else -> vm.shiftEng(+1)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_paren_open, desc = "(",
                        shiftIcon = R.drawable.ic_sec_percent, alphaIcon = R.drawable.ic_sec_acot,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom("%", continueFromAns = true)
                                state.alphaActive -> vm.insertFunctionCall("acot(")
                                else -> vm.insertFunctionCall("(")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_paren_close, desc = ")",
                        shiftIcon = R.drawable.ic_sec_comma, alphaIcon = R.drawable.ic_sec_var_x,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom(",")
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("x")
                                else -> vm.insertAtom(")")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_sd_toggle, desc = "S⇌D",
                        shiftIcon = R.drawable.ic_sec_frac_convert, alphaIcon = R.drawable.ic_sec_var_y,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.toggleMixedFraction()
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("y")
                                else -> vm.toggleSd()
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_m_plus, desc = "M+",
                        shiftIcon = R.drawable.ic_sec_m_minus, alphaIcon = R.drawable.ic_sec_var_m,
                        style = KeyStyle.SCI, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.memoryAdd(subtract = true)
                                state.alphaActive || state.stoPending || state.rclPending -> vm.insertAtom("M")
                                else -> vm.memoryAdd(subtract = false)
                            }
                        }
                    }
                }

                // Row 6: 7, 8, 9, DEL, AC
                Row(modifier = Modifier.weight(1.18f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_7, desc = "7",
                        shiftIcon = R.drawable.ic_sec_const,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.navigate(AppScreen.CONSTANTS) else vm.insertAtom("7") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_8, desc = "8",
                        shiftIcon = R.drawable.ic_sec_conv,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.navigate(AppScreen.UNITS) else vm.insertAtom("8") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_9, desc = "9",
                        shiftIcon = R.drawable.ic_sec_limit, alphaIcon = R.drawable.ic_sec_infinity,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertFunctionCall("limit(")
                                state.alphaActive -> vm.insertAtom("∞", "inf")
                                else -> vm.insertAtom("9")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_del, desc = "DEL",
                        style = KeyStyle.DEL, modifier = Modifier.weight(1f)
                    ) { tap { vm.backspace() } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_ac, desc = "AC",
                        shiftIcon = R.drawable.ic_sec_clr_all,
                        style = KeyStyle.DEL, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.clearAllWithMemory() else vm.allClear() } }
                }

                // Row 7: 4, 5, 6, ×, ÷
                Row(modifier = Modifier.weight(1.18f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_4, desc = "4",
                        shiftIcon = R.drawable.ic_sec_matrix, alphaIcon = R.drawable.ic_sec_matrix_box,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive || state.alphaActive -> vm.selectMode(CalcMode.MATRIX)
                                else -> vm.insertAtom("4")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_5, desc = "5",
                        shiftIcon = R.drawable.ic_sec_vector,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.selectMode(CalcMode.VECTOR) else vm.insertAtom("5") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_6, desc = "6",
                        shiftIcon = R.drawable.ic_sec_func, alphaIcon = R.drawable.ic_sec_help,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive || state.alphaActive -> vm.navigate(AppScreen.FORMULAS)
                                else -> vm.insertAtom("6")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_multiply, desc = "Multiply",
                        shiftIcon = R.drawable.ic_sec_npr, alphaIcon = R.drawable.ic_sec_gcd,
                        style = KeyStyle.OP, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom(" nPr ", " nPr ", continueFromAns = true)
                                state.alphaActive -> vm.insertFunctionCall("gcd(")
                                else -> vm.insertAtom(state.settings.multiplicationSign, "*", continueFromAns = true)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_divide, desc = "Divide",
                        shiftIcon = R.drawable.ic_sec_ncr, alphaIcon = R.drawable.ic_sec_lcm,
                        style = KeyStyle.OP, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom(" nCr ", " nCr ", continueFromAns = true)
                                state.alphaActive -> vm.insertFunctionCall("lcm(")
                                else -> vm.insertAtom(state.settings.divisionSign, "/", continueFromAns = true)
                            }
                        }
                    }
                }

                // Row 8: 1, 2, 3, +, −
                Row(modifier = Modifier.weight(1.18f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_1, desc = "1",
                        shiftIcon = R.drawable.ic_sec_stat,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.selectMode(CalcMode.STAT) else vm.insertAtom("1") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_2, desc = "2",
                        shiftIcon = R.drawable.ic_sec_cmplx,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.selectMode(CalcMode.CMPLX) else vm.insertAtom("2") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_3, desc = "3",
                        shiftIcon = R.drawable.ic_sec_distr,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) { tap { if (state.shiftActive) vm.selectMode(CalcMode.DIST) else vm.insertAtom("3") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_add, desc = "Add",
                        shiftIcon = R.drawable.ic_sec_pol, alphaIcon = R.drawable.ic_sec_ceil,
                        style = KeyStyle.OP, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertFunctionCall("Pol(")
                                state.alphaActive -> vm.insertFunctionCall("ceil(")
                                else -> vm.insertAtom("+", "+", continueFromAns = true)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_subtract, desc = "Subtract",
                        shiftIcon = R.drawable.ic_sec_rec, alphaIcon = R.drawable.ic_sec_floor,
                        style = KeyStyle.OP, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertFunctionCall("Rec(")
                                state.alphaActive -> vm.insertFunctionCall("floor(")
                                else -> vm.insertAtom("−", "-", continueFromAns = true)
                            }
                        }
                    }
                }

                // Row 9: 0, ., Exp, Ans, =
                Row(modifier = Modifier.weight(1.18f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_digit_0, desc = "0",
                        shiftIcon = R.drawable.ic_sec_copy, alphaIcon = R.drawable.ic_sec_paste,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> {
                                    if (vm.buildCopyFormats().isNotEmpty()) vm.openCopySheet()
                                    else vm.notifyToast("Nothing to copy")
                                }
                                state.alphaActive -> {
                                    val clip = clipboard.getText()?.text?.trim()
                                    if (!clip.isNullOrEmpty()) vm.insertRawText(clip, replaceDoc = false)
                                    else vm.notifyToast("Clipboard empty")
                                }
                                else -> vm.insertAtom("0")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_decimal, desc = ".",
                        shiftIcon = R.drawable.ic_sec_ran_hash, alphaIcon = R.drawable.ic_sec_ran_int,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom("Ran#")
                                state.alphaActive -> vm.insertFunctionCall("RanInt(")
                                else -> vm.insertAtom(state.settings.decimalSeparator.ch.toString(), ".")
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_exp, desc = "Exp",
                        shiftIcon = R.drawable.ic_sec_pi, alphaIcon = R.drawable.ic_sec_euler_e,
                        style = KeyStyle.NUM, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            when {
                                state.shiftActive -> vm.insertAtom("π")
                                state.alphaActive -> vm.insertAtom("e")
                                else -> vm.insertAtom("×10^", "×10^", continueFromAns = true)
                            }
                        }
                    }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_ans, desc = "Ans",
                        alphaIcon = R.drawable.ic_sec_pre_ans,
                        style = KeyStyle.OP, modifier = Modifier.weight(1f)
                    ) { tap { if (state.alphaActive) vm.insertAtom("PreAns") else vm.insertAtom("Ans") } }
                    IconCalcKey(
                        keyIcon = R.drawable.ic_key_equals, desc = "Equals",
                        shiftIcon = R.drawable.ic_sec_history,
                        style = KeyStyle.EQ, modifier = Modifier.weight(1f)
                    ) {
                        tap {
                            if (state.shiftActive) vm.navigate(AppScreen.HISTORY)
                            else vm.evaluate(forceDecimal = false)
                        }
                    }
                }
            }
        } else {
            // 2nd Page: Symbolic CAS, Extended Functions & Quick Tools
            CasExtrasPage(vm = vm, tap = ::tap, modifier = Modifier.weight(8.6f).fillMaxWidth())
        }
    }
}

@Composable
private fun BaseNToolbar(onInsert: (String) -> Unit) {
    val skin = LocalCalcSkin.current
    val keys = listOf("A", "B", "C", "D", "E", "F", "AND", "OR", "XOR", "NOT", "<<", ">>")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        keys.forEach { k ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(skin.sciKeyTop)
                    .border(0.8.dp, skin.dpadRing.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .clickable { onInsert(if (k.length > 1) " $k " else k) },
                contentAlignment = Alignment.Center
            ) {
                Text(k, color = skin.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IconCalcKey(
    @DrawableRes keyIcon: Int,
    desc: String,
    style: KeyStyle,
    modifier: Modifier = Modifier,
    @DrawableRes shiftIcon: Int? = null,
    @DrawableRes alphaIcon: Int? = null,
    highlighted: Boolean = false,
    showLegendSlot: Boolean = true,
    onClick: () -> Unit,
) {
    val skin = LocalCalcSkin.current
    val (topC, botC, iconTint) = when (style) {
        KeyStyle.SHIFT_BTN -> Triple(skin.shiftLegend, skin.shiftLegend.copy(alpha = 0.85f), Color(0xFF111316))
        KeyStyle.ALPHA_BTN -> Triple(skin.alphaLegend, skin.alphaLegend.copy(alpha = 0.82f), Color.White)
        KeyStyle.SECOND_ACTIVE -> Triple(skin.accent, skin.accent.copy(alpha = 0.82f), Color.White)
        KeyStyle.NUM -> Triple(skin.numKeyTop, skin.numKeyBottom, skin.numKeyText)
        KeyStyle.SCI -> Triple(skin.sciKeyTop, skin.sciKeyBottom, skin.sciKeyText)
        KeyStyle.OP -> Triple(skin.opKeyTop, skin.opKeyBottom, skin.opKeyText)
        KeyStyle.DEL -> Triple(skin.delKeyTop, skin.delKeyBottom, skin.delKeyText)
        KeyStyle.EQ -> Triple(skin.eqKeyTop, skin.eqKeyBottom, skin.eqKeyText)
        KeyStyle.ACCENT -> Triple(skin.sciKeyTop, skin.sciKeyBottom, skin.accent)
    }

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Secondary SHIFT (yellow) + ALPHA (lavender) icon legend row directly above the keycap
        if (showLegendSlot) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(11.dp)
                    .padding(horizontal = 2.dp),
                horizontalArrangement = when {
                    shiftIcon != null && alphaIcon != null -> Arrangement.SpaceBetween
                    shiftIcon != null -> Arrangement.Center
                    alphaIcon != null -> Arrangement.End
                    else -> Arrangement.Center
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (shiftIcon != null) {
                    Image(
                        painter = painterResource(shiftIcon),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(skin.shiftLegend),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(8.5.dp)
                            .weight(1f, fill = false)
                    )
                }
                if (shiftIcon != null && alphaIcon != null) {
                    Spacer(Modifier.width(3.dp))
                }
                if (alphaIcon != null) {
                    Image(
                        painter = painterResource(alphaIcon),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(skin.alphaLegend),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(8.5.dp)
                            .weight(1f, fill = false)
                    )
                }
            }
        }

        val radius = if (style == KeyStyle.NUM || style == KeyStyle.OP || style == KeyStyle.DEL || style == KeyStyle.EQ) 8.dp else 9.dp
        val borderColor = if (highlighted) Color.White else Color.White.copy(alpha = if (skin.isLight) 0.45f else 0.14f)
        val borderWidth = if (highlighted) 1.6.dp else 0.7.dp
        val isLargeKey = style == KeyStyle.NUM || style == KeyStyle.OP || style == KeyStyle.DEL || style == KeyStyle.EQ

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(radius))
                .background(Brush.verticalGradient(listOf(topC, botC)))
                .border(borderWidth, borderColor, RoundedCornerShape(radius))
                .clickable { onClick() }
                .padding(
                    horizontal = if (isLargeKey) 11.dp else 7.dp,
                    vertical = if (isLargeKey) 8.dp else 6.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(keyIcon),
                contentDescription = desc,
                colorFilter = ColorFilter.tint(iconTint),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = if (isLargeKey) 22.dp else 16.dp)
            )
        }
    }
}

@Composable
private fun CasExtrasPage(
    vm: CalcViewModel,
    tap: (() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("SIMPLIFY", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("simplify(") } }
            TextCalcKey("EXPAND", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("expand(") } }
            TextCalcKey("FACTOR", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("factor(") } }
            TextCalcKey("DIFF", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("diff(") } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("∫ SYM", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("integrate(") } }
            TextCalcKey("SOLVE", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("solve(") } }
            TextCalcKey("TAYLOR", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("taylor(") } }
            TextCalcKey("LIMIT", KeyStyle.ACCENT, Modifier.weight(1f)) { tap { vm.insertFunctionCall("limit(") } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("APART", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("apart(") } }
            TextCalcKey("TOGETHER", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("together(") } }
            TextCalcKey("x", KeyStyle.NUM, Modifier.weight(0.75f)) { tap { vm.insertAtom("x") } }
            TextCalcKey("y", KeyStyle.NUM, Modifier.weight(0.75f)) { tap { vm.insertAtom("y") } }
            TextCalcKey(",", KeyStyle.NUM, Modifier.weight(0.75f)) { tap { vm.insertAtom(",") } }
            TextCalcKey("=", KeyStyle.NUM, Modifier.weight(0.75f)) { tap { vm.insertAtom("=") } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("csc", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("csc(") } }
            TextCalcKey("sec", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("sec(") } }
            TextCalcKey("cot", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("cot(") } }
            TextCalcKey("arg", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("arg(") } }
            TextCalcKey("conj", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("conj(") } }
            TextCalcKey("Γ(x)", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("gamma(") } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("sinh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("sinh(") } }
            TextCalcKey("cosh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("cosh(") } }
            TextCalcKey("tanh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("tanh(") } }
            TextCalcKey("asinh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("asinh(") } }
            TextCalcKey("acosh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("acosh(") } }
            TextCalcKey("atanh", KeyStyle.SCI, Modifier.weight(1f)) { tap { vm.insertFunctionCall("atanh(") } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("2D GRAPH", KeyStyle.OP, Modifier.weight(1f)) { tap { vm.navigate(AppScreen.GRAPH_2D) } }
            TextCalcKey("3D GRAPH", KeyStyle.OP, Modifier.weight(1f)) { tap { vm.navigate(AppScreen.GRAPH_3D) } }
            TextCalcKey("PTABLE", KeyStyle.OP, Modifier.weight(1f)) { tap { vm.navigate(AppScreen.PERIODIC_TABLE) } }
            TextCalcKey("TABLE", KeyStyle.OP, Modifier.weight(1f)) { tap { vm.navigate(AppScreen.TABLE) } }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextCalcKey("(", KeyStyle.NUM, Modifier.weight(1f)) { tap { vm.insertFunctionCall("(") } }
            TextCalcKey(")", KeyStyle.NUM, Modifier.weight(1f)) { tap { vm.insertAtom(")") } }
            TextCalcKey("DEL", KeyStyle.DEL, Modifier.weight(1f)) { tap { vm.backspace() } }
            TextCalcKey("AC", KeyStyle.DEL, Modifier.weight(1f)) { tap { vm.allClear() } }
            TextCalcKey("=", KeyStyle.EQ, Modifier.weight(1.3f)) { tap { vm.evaluate() } }
        }
    }
}

@Composable
private fun TextCalcKey(
    label: String,
    style: KeyStyle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val skin = LocalCalcSkin.current
    val (topC, botC, txtC) = when (style) {
        KeyStyle.NUM -> Triple(skin.numKeyTop, skin.numKeyBottom, skin.numKeyText)
        KeyStyle.SCI -> Triple(skin.sciKeyTop, skin.sciKeyBottom, skin.sciKeyText)
        KeyStyle.OP -> Triple(skin.opKeyTop, skin.opKeyBottom, skin.opKeyText)
        KeyStyle.DEL -> Triple(skin.delKeyTop, skin.delKeyBottom, skin.delKeyText)
        KeyStyle.EQ -> Triple(skin.eqKeyTop, skin.eqKeyBottom, skin.eqKeyText)
        KeyStyle.ACCENT -> Triple(skin.sciKeyTop, skin.sciKeyBottom, skin.shiftLegend)
        else -> Triple(skin.sciKeyTop, skin.sciKeyBottom, skin.sciKeyText)
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(topC, botC)))
            .border(0.8.dp, Color.White.copy(alpha = if (skin.isLight) 0.45f else 0.14f), RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = txtC,
            fontSize = if (label.length >= 6) 11.sp else 13.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
