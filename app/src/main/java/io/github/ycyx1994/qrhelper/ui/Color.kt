package io.github.ycyx1994.qrhelper.ui

import androidx.compose.ui.graphics.Color
import io.github.ycyx1994.qrhelper.data.AccentPref

/** 明暗双套整组配色（对齐 src/app.css 6 色×明暗令牌，ARGB） */
data class Palette(
    val primary: Color,
    val primaryContainer: Color,
    val onPrimary: Color,
    val onPrimaryContainer: Color,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val text: Color,
    val muted: Color,
    val line: Color
)

private fun c(argb: Long) = Color(argb)

private val greenLight = Palette(
    c(0xFF2E6B3E), c(0xFFB4F0C4), c(0xFFFFFFFF), c(0xFF062812),
    c(0xFFF6FAF4), c(0xFFFFFFFF), c(0xFFE9F1E4), c(0xFF171D19), c(0xFF5C6A5F), c(0xFFDDE6D8)
)
private val greenDark = Palette(
    c(0xFF8DDC9F), c(0xFF245A31), c(0xFF0A2B13), c(0xFFB4F0C4),
    c(0xFF0E1411), c(0xFF161E19), c(0xFF202921), c(0xFFDCE8DF), c(0xFF94A598), c(0xFF28322B)
)
private val blueLight = Palette(
    c(0xFF1D4ED8), c(0xFFD9E2FF), c(0xFFFFFFFF), c(0xFF00174D),
    c(0xFFF4F7FC), c(0xFFFFFFFF), c(0xFFE4ECF8), c(0xFF161B22), c(0xFF56627A), c(0xFFD3DEEE)
)
private val blueDark = Palette(
    c(0xFFAFC6FF), c(0xFF27418C), c(0xFF072A66), c(0xFFD9E2FF),
    c(0xFF0D1220), c(0xFF141B2B), c(0xFF1E2740), c(0xFFDBE2F5), c(0xFF94A0C2), c(0xFF273049)
)
private val violetLight = Palette(
    c(0xFF6D28D9), c(0xFFE9DDFF), c(0xFFFFFFFF), c(0xFF22005C),
    c(0xFFF7F5FC), c(0xFFFFFFFF), c(0xFFEAE4F8), c(0xFF1B1622), c(0xFF625A76), c(0xFFDCD3EE)
)
private val violetDark = Palette(
    c(0xFFCFB6FF), c(0xFF4A2582), c(0xFF2B0063), c(0xFFE9DDFF),
    c(0xFF120E1F), c(0xFF191429), c(0xFF241F3A), c(0xFFE0DAF5), c(0xFF9E95C2), c(0xFF2F2A4A)
)
private val pinkLight = Palette(
    c(0xFFBE185D), c(0xFFFFD9E4), c(0xFFFFFFFF), c(0xFF3E001E),
    c(0xFFFCF4F7), c(0xFFFFFFFF), c(0xFFF8E4EC), c(0xFF22161C), c(0xFF755A66), c(0xFFF0D2DE)
)
private val pinkDark = Palette(
    c(0xFFFFB1C8), c(0xFF5E1133), c(0xFF54002B), c(0xFFFFD9E4),
    c(0xFF1A0F15), c(0xFF231520), c(0xFF33202B), c(0xFFF2DAE4), c(0xFFBC93A5), c(0xFF482A3B)
)
private val orangeLight = Palette(
    c(0xFFC2410C), c(0xFFFFDBCF), c(0xFFFFFFFF), c(0xFF380D00),
    c(0xFFFCF6F2), c(0xFFFFFFFF), c(0xFFF8E7DC), c(0xFF221812), c(0xFF775C4A), c(0xFFEFD5C5)
)
private val orangeDark = Palette(
    c(0xFFFFB59B), c(0xFF723317), c(0xFF541500), c(0xFFFFDBCF),
    c(0xFF180F09), c(0xFF221710), c(0xFF322214), c(0xFFF2DFD2), c(0xFFBC9778), c(0xFF4A2F1D)
)
private val slateLight = Palette(
    c(0xFF475569), c(0xFFD7E3F4), c(0xFFFFFFFF), c(0xFF0B1D2E),
    c(0xFFF5F7FA), c(0xFFFFFFFF), c(0xFFE6ECF3), c(0xFF161B22), c(0xFF566273), c(0xFFD4DDE8)
)
private val slateDark = Palette(
    c(0xFFB5C8DD), c(0xFF2E3F50), c(0xFF1F3242), c(0xFFD7E3F4),
    c(0xFF0D1118), c(0xFF141A24), c(0xFF1E2632), c(0xFFDBE2EE), c(0xFF8E9AB0), c(0xFF29333F)
)

val dangerLight = c(0xFFB3261E)
val dangerDark = c(0xFFFFB4AB)

fun paletteFor(accent: AccentPref, dark: Boolean): Palette = when (accent) {
    AccentPref.green -> if (dark) greenDark else greenLight
    AccentPref.blue -> if (dark) blueDark else blueLight
    AccentPref.violet -> if (dark) violetDark else violetLight
    AccentPref.pink -> if (dark) pinkDark else pinkLight
    AccentPref.orange -> if (dark) orangeDark else orangeLight
    AccentPref.slate -> if (dark) slateDark else slateLight
}
