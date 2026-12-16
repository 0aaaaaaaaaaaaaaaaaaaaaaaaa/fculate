package com.fculate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class CalcSkin(
    val id: String,
    val name: String,
    val isLight: Boolean,
    val chassisTop: Color,
    val chassisBottom: Color,
    val bezel: Color,
    val lcdBg: Color,
    val lcdBorder: Color,
    val lcdText: Color,
    val lcdSubText: Color,
    val lcdAccent: Color,
    val shiftLegend: Color,
    val alphaLegend: Color,
    val numKeyTop: Color,
    val numKeyBottom: Color,
    val numKeyText: Color,
    val sciKeyTop: Color,
    val sciKeyBottom: Color,
    val sciKeyText: Color,
    val opKeyTop: Color,
    val opKeyBottom: Color,
    val opKeyText: Color,
    val delKeyTop: Color,
    val delKeyBottom: Color,
    val delKeyText: Color,
    val eqKeyTop: Color,
    val eqKeyBottom: Color,
    val eqKeyText: Color,
    val dpadSurface: Color,
    val dpadRing: Color,
    val accent: Color,
)

object CalcSkins {
    val all: List<CalcSkin> = listOf(
        // 1. ClassWiz 991EX Dark Graphite (default)
        CalcSkin(
            id = "classwiz_dark", name = "ClassWiz 991EX Dark", isLight = false,
            chassisTop = Color(0xFF121316), chassisBottom = Color(0xFF0B0C0E),
            bezel = Color(0xFF1F2126),
            lcdBg = Color(0xFFDCE5E4), lcdBorder = Color(0xFF2B3139),
            lcdText = Color(0xFF11171A), lcdSubText = Color(0xFF475569), lcdAccent = Color(0xFFEF4444),
            shiftLegend = Color(0xFFF6C644), alphaLegend = Color(0xFF9C91E8),
            numKeyTop = Color(0xFF33353B), numKeyBottom = Color(0xFF26282D), numKeyText = Color(0xFFFFFFFF),
            sciKeyTop = Color(0xFF4D4F56), sciKeyBottom = Color(0xFF3C3E44), sciKeyText = Color(0xFFFFFFFF),
            opKeyTop = Color(0xFF3A3C42), opKeyBottom = Color(0xFF2B2D32), opKeyText = Color(0xFFFFFFFF),
            delKeyTop = Color(0xFFEF9B52), delKeyBottom = Color(0xFFD97E34), delKeyText = Color(0xFF111316),
            eqKeyTop = Color(0xFF3A3C42), eqKeyBottom = Color(0xFF2B2D32), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFF3E4047), dpadRing = Color(0xFF5A5D66), accent = Color(0xFF9C91E8),
        ),
        // 2. Classic 991ES Plus Brushed Silver
        CalcSkin(
            id = "classic_silver", name = "991ES Plus Silver", isLight = true,
            chassisTop = Color(0xFFD9DFE6), chassisBottom = Color(0xFFC2CBD6),
            bezel = Color(0xFF435061),
            lcdBg = Color(0xFFC9D9C2), lcdBorder = Color(0xFF5C6B7A),
            lcdText = Color(0xFF131B15), lcdSubText = Color(0xFF3B4F40), lcdAccent = Color(0xFF1E3A8A),
            shiftLegend = Color(0xFFB45309), alphaLegend = Color(0xFFBE185D),
            numKeyTop = Color(0xFFF4F6F9), numKeyBottom = Color(0xFFDCE2EA), numKeyText = Color(0xFF0F172A),
            sciKeyTop = Color(0xFF334155), sciKeyBottom = Color(0xFF1E293B), sciKeyText = Color(0xFFF8FAFC),
            opKeyTop = Color(0xFFE5EAF0), opKeyBottom = Color(0xFFCCD5E0), opKeyText = Color(0xFF0F172A),
            delKeyTop = Color(0xFFE07A38), delKeyBottom = Color(0xFFC25B1E), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF1E40AF), eqKeyBottom = Color(0xFF1E3A8A), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFFCBD5E1), dpadRing = Color(0xFF64748B), accent = Color(0xFF2563EB),
        ),
        // 3. AMOLED Pitch Black
        CalcSkin(
            id = "amoled_black", name = "AMOLED Pitch Black", isLight = false,
            chassisTop = Color(0xFF000000), chassisBottom = Color(0xFF000000),
            bezel = Color(0xFF1A1A1A),
            lcdBg = Color(0xFF0B0E12), lcdBorder = Color(0xFF26303D),
            lcdText = Color(0xFFF1F5F9), lcdSubText = Color(0xFF94A3B8), lcdAccent = Color(0xFF38BDF8),
            shiftLegend = Color(0xFFFBBF24), alphaLegend = Color(0xFFFB7185),
            numKeyTop = Color(0xFF181C22), numKeyBottom = Color(0xFF111418), numKeyText = Color(0xFFFFFFFF),
            sciKeyTop = Color(0xFF101318), sciKeyBottom = Color(0xFF0B0D11), sciKeyText = Color(0xFFCBD5E1),
            opKeyTop = Color(0xFF1F2630), opKeyBottom = Color(0xFF161B22), opKeyText = Color(0xFF38BDF8),
            delKeyTop = Color(0xFFDC2626), delKeyBottom = Color(0xFF991B1B), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF0284C7), eqKeyBottom = Color(0xFF0369A1), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFF14181F), dpadRing = Color(0xFF334155), accent = Color(0xFF38BDF8),
        ),
        // 4. Material Dark Slate
        CalcSkin(
            id = "material_dark", name = "Material Dark", isLight = false,
            chassisTop = Color(0xFF14171C), chassisBottom = Color(0xFF14171C),
            bezel = Color(0xFF272C36),
            lcdBg = Color(0xFF1E242E), lcdBorder = Color(0xFF364152),
            lcdText = Color(0xFFEFF4FA), lcdSubText = Color(0xFF94A3B8), lcdAccent = Color(0xFF818CF8),
            shiftLegend = Color(0xFFFCD34D), alphaLegend = Color(0xFFF472B6),
            numKeyTop = Color(0xFF29313D), numKeyBottom = Color(0xFF222934), numKeyText = Color(0xFFF8FAFC),
            sciKeyTop = Color(0xFF1F2530), sciKeyBottom = Color(0xFF1A2029), sciKeyText = Color(0xFFCBD5E1),
            opKeyTop = Color(0xFF333D4D), opKeyBottom = Color(0xFF2A3341), opKeyText = Color(0xFFA5B4FC),
            delKeyTop = Color(0xFFE11D48), delKeyBottom = Color(0xFFBE123C), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF6366F1), eqKeyBottom = Color(0xFF4F46E5), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFF252C38), dpadRing = Color(0xFF475569), accent = Color(0xFF818CF8),
        ),
        // 5. Material Paper Light
        CalcSkin(
            id = "material_light", name = "Paper Daylight", isLight = true,
            chassisTop = Color(0xFFF4F6FA), chassisBottom = Color(0xFFE9EEF5),
            bezel = Color(0xFFCBD5E1),
            lcdBg = Color(0xFFFFFFFF), lcdBorder = Color(0xFFCBD5E1),
            lcdText = Color(0xFF0F172A), lcdSubText = Color(0xFF64748B), lcdAccent = Color(0xFF2563EB),
            shiftLegend = Color(0xFFD97706), alphaLegend = Color(0xFFDB2777),
            numKeyTop = Color(0xFFFFFFFF), numKeyBottom = Color(0xFFF1F5F9), numKeyText = Color(0xFF0F172A),
            sciKeyTop = Color(0xFFE2E8F0), sciKeyBottom = Color(0xFFD5DEE9), sciKeyText = Color(0xFF1E293B),
            opKeyTop = Color(0xFFDBEAFE), opKeyBottom = Color(0xFFBFDBFE), opKeyText = Color(0xFF1E40AF),
            delKeyTop = Color(0xFFEF4444), delKeyBottom = Color(0xFFDC2626), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF2563EB), eqKeyBottom = Color(0xFF1D4ED8), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFFE2E8F0), dpadRing = Color(0xFF94A3B8), accent = Color(0xFF2563EB),
        ),
        // 6. Engineering Blueprint
        CalcSkin(
            id = "blueprint", name = "Engineering Blueprint", isLight = false,
            chassisTop = Color(0xFF0D213D), chassisBottom = Color(0xFF081529),
            bezel = Color(0xFF1E406B),
            lcdBg = Color(0xFF0A1B33), lcdBorder = Color(0xFF3B82F6),
            lcdText = Color(0xFFE0F2FE), lcdSubText = Color(0xFF7DD3FC), lcdAccent = Color(0xFF38BDF8),
            shiftLegend = Color(0xFFFDE047), alphaLegend = Color(0xFF67E8F9),
            numKeyTop = Color(0xFF15345E), numKeyBottom = Color(0xFF102849), numKeyText = Color(0xFFF0F9FF),
            sciKeyTop = Color(0xFF102849), sciKeyBottom = Color(0xFF0C1E38), sciKeyText = Color(0xFFBAE6FD),
            opKeyTop = Color(0xFF1D467C), opKeyBottom = Color(0xFF163661), opKeyText = Color(0xFFFFFFFF),
            delKeyTop = Color(0xFFEA580C), delKeyBottom = Color(0xFFC2410C), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF0EA5E9), eqKeyBottom = Color(0xFF0284C7), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFF143159), dpadRing = Color(0xFF38BDF8), accent = Color(0xFF38BDF8),
        ),
        // 7. Retro Vintage 80s LCD
        CalcSkin(
            id = "retro_80s", name = "Retro Vintage 80s", isLight = false,
            chassisTop = Color(0xFF2D2A26), chassisBottom = Color(0xFF1F1C19),
            bezel = Color(0xFF575046),
            lcdBg = Color(0xFFC5CE9A), lcdBorder = Color(0xFF6B6556),
            lcdText = Color(0xFF1E2414), lcdSubText = Color(0xFF475034), lcdAccent = Color(0xFF7C2D12),
            shiftLegend = Color(0xFFF59E0B), alphaLegend = Color(0xFFFB923C),
            numKeyTop = Color(0xFF474139), numKeyBottom = Color(0xFF38332C), numKeyText = Color(0xFFFAF5EE),
            sciKeyTop = Color(0xFF35302A), sciKeyBottom = Color(0xFF292520), sciKeyText = Color(0xFFE7DFD3),
            opKeyTop = Color(0xFF5C5246), opKeyBottom = Color(0xFF4A4137), opKeyText = Color(0xFFFDE68A),
            delKeyTop = Color(0xFFC2410C), delKeyBottom = Color(0xFF9A3412), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFFD97706), eqKeyBottom = Color(0xFFB45309), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFF433D35), dpadRing = Color(0xFF8C7E6A), accent = Color(0xFFF59E0B),
        ),
        // 8. Neon Synthwave
        CalcSkin(
            id = "neon_cyber", name = "Neon Synthwave", isLight = false,
            chassisTop = Color(0xFF120C24), chassisBottom = Color(0xFF0A0614),
            bezel = Color(0xFF3B1D6E),
            lcdBg = Color(0xFF180E30), lcdBorder = Color(0xFFE879F9),
            lcdText = Color(0xFF67E8F9), lcdSubText = Color(0xFFD8B4FE), lcdAccent = Color(0xFFF472B6),
            shiftLegend = Color(0xFFFDE047), alphaLegend = Color(0xFFF472B6),
            numKeyTop = Color(0xFF241747), numKeyBottom = Color(0xFF1A1036), numKeyText = Color(0xFFF5F3FF),
            sciKeyTop = Color(0xFF1B1038), sciKeyBottom = Color(0xFF140B29), sciKeyText = Color(0xFF67E8F9),
            opKeyTop = Color(0xFF351C63), opKeyBottom = Color(0xFF27144A), opKeyText = Color(0xFFF472B6),
            delKeyTop = Color(0xFFDB2777), delKeyBottom = Color(0xFF9D174D), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFF06B6D4), eqKeyBottom = Color(0xFF0891B2), eqKeyText = Color(0xFF04141A),
            dpadSurface = Color(0xFF241547), dpadRing = Color(0xFFC084FC), accent = Color(0xFF22D3EE),
        ),
        // 9. Solarized Dark
        CalcSkin(
            id = "solarized_dark", name = "Solarized Dark", isLight = false,
            chassisTop = Color(0xFF002B36), chassisBottom = Color(0xFF00212B),
            bezel = Color(0xFF073642),
            lcdBg = Color(0xFF073642), lcdBorder = Color(0xFF586E75),
            lcdText = Color(0xFFFDF6E3), lcdSubText = Color(0xFF93A1A1), lcdAccent = Color(0xFF2AA198),
            shiftLegend = Color(0xFFB58900), alphaLegend = Color(0xFFD33682),
            numKeyTop = Color(0xFF0B4250), numKeyBottom = Color(0xFF073642), numKeyText = Color(0xFFEEE8D5),
            sciKeyTop = Color(0xFF06303B), sciKeyBottom = Color(0xFF042630), sciKeyText = Color(0xFF93A1A1),
            opKeyTop = Color(0xFF0E4F5F), opKeyBottom = Color(0xFF0A3D4A), opKeyText = Color(0xFF2AA198),
            delKeyTop = Color(0xFFCB4B16), delKeyBottom = Color(0xFFA3390E), delKeyText = Color(0xFFFDF6E3),
            eqKeyTop = Color(0xFF268BD2), eqKeyBottom = Color(0xFF1D6FA8), eqKeyText = Color(0xFFFDF6E3),
            dpadSurface = Color(0xFF083945), dpadRing = Color(0xFF586E75), accent = Color(0xFF2AA198),
        ),
        // 10. Rose Quartz Pastel
        CalcSkin(
            id = "rose_pastel", name = "Rose Quartz", isLight = true,
            chassisTop = Color(0xFFFCE7F3), chassisBottom = Color(0xFFFBCFE8),
            bezel = Color(0xFFF472B6),
            lcdBg = Color(0xFFFFF5FA), lcdBorder = Color(0xFFF9A8D4),
            lcdText = Color(0xFF4A0E2B), lcdSubText = Color(0xFF9D4B74), lcdAccent = Color(0xFFDB2777),
            shiftLegend = Color(0xFFB45309), alphaLegend = Color(0xFF7E22CE),
            numKeyTop = Color(0xFFFFFFFF), numKeyBottom = Color(0xFFFDF2F8), numKeyText = Color(0xFF500724),
            sciKeyTop = Color(0xFFF9A8D4), sciKeyBottom = Color(0xFFF472B6), sciKeyText = Color(0xFF500724),
            opKeyTop = Color(0xFFFCE7F3), opKeyBottom = Color(0xFFFBCFE8), opKeyText = Color(0xFF9D174D),
            delKeyTop = Color(0xFFE11D48), delKeyBottom = Color(0xFFBE123C), delKeyText = Color(0xFFFFFFFF),
            eqKeyTop = Color(0xFFDB2777), eqKeyBottom = Color(0xFFBE185D), eqKeyText = Color(0xFFFFFFFF),
            dpadSurface = Color(0xFFFDF2F8), dpadRing = Color(0xFFEC4899), accent = Color(0xFFDB2777),
        ),
    )

    fun byId(id: String): CalcSkin = all.firstOrNull { it.id == id } ?: all.first()
}

val LocalCalcSkin = staticCompositionLocalOf { CalcSkins.all.first() }

@Composable
fun FculateTheme(skin: CalcSkin, content: @Composable () -> Unit) {
    val scheme = if (skin.isLight) {
        lightColorScheme(
            primary = skin.accent,
            secondary = skin.shiftLegend,
            tertiary = skin.alphaLegend,
            background = skin.chassisTop,
            surface = skin.lcdBg,
            onBackground = skin.numKeyText,
            onSurface = skin.lcdText,
        )
    } else {
        darkColorScheme(
            primary = skin.accent,
            secondary = skin.shiftLegend,
            tertiary = skin.alphaLegend,
            background = skin.chassisTop,
            surface = skin.numKeyTop,
            onBackground = skin.numKeyText,
            onSurface = skin.numKeyText,
        )
    }
    CompositionLocalProvider(LocalCalcSkin provides skin) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
