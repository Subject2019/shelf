package com.echoshelf.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 与 Web 端 accent.ts 的 6 套主题色对齐（500 主色）。 */
val BRAND_BASES = listOf(
    Color(0xFFE8843C), // 暖橙
    Color(0xFF3B82F6), // 海蓝
    Color(0xFF8B5CF6), // 紫罗兰
    Color(0xFF10B981), // 松绿
    Color(0xFFF43F5E), // 玫红
    Color(0xFF64748B), // 石墨
)

@Immutable
data class BrandShades(
    val c50: Color,
    val c100: Color,
    val c200: Color,
    val c300: Color,
    val c400: Color,
    val c500: Color,
    val c600: Color,
    val c700: Color,
    val c800: Color,
    val c900: Color,
)

private fun mix(a: Color, b: Color, weight: Float): Color = Color(
    red = a.red + (b.red - a.red) * weight,
    green = a.green + (b.green - a.green) * weight,
    blue = a.blue + (b.blue - a.blue) * weight,
    alpha = a.alpha + (b.alpha - a.alpha) * weight,
)

private fun shadesOf(base: Color): BrandShades {
    val white = Color.White
    val black = Color.Black
    return BrandShades(
        c50 = mix(base, white, 0.92f),
        c100 = mix(base, white, 0.84f),
        c200 = mix(base, white, 0.68f),
        c300 = mix(base, white, 0.46f),
        c400 = mix(base, white, 0.22f),
        c500 = base,
        c600 = mix(base, black, 0.12f),
        c700 = mix(base, black, 0.26f),
        c800 = mix(base, black, 0.42f),
        c900 = mix(base, black, 0.56f),
    )
}

@Immutable
data class ShelfColors(
    val dark: Boolean,
    val brand: BrandShades,
    val brandGradient: Brush,
    val canvas: Color,
    val card: Color,
    val cardBorder: Color,
    val panel: Color,
    val bar: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val chipBg: Color,
    val inputBg: Color,
    val inputBorder: Color,
    val trackBg: Color,
    val onBrand: Color,
    val scrim: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val indigo: Color,
)

private fun buildColors(mode: String, brandIndex: Int): ShelfColors {
    val dark = mode != "light"
    val brand = shadesOf(BRAND_BASES[brandIndex.coerceIn(0, BRAND_BASES.lastIndex)])
    return if (dark) {
        ShelfColors(
            dark = true,
            brand = brand,
            brandGradient = Brush.linearGradient(listOf(brand.c400, brand.c500, brand.c600)),
            canvas = Color(0xFF0B0D10),
            card = Color.White.copy(alpha = 0.055f),
            cardBorder = Color.White.copy(alpha = 0.10f),
            panel = Color(0xFF111418).copy(alpha = 0.86f),
            bar = Color(0xFF0B0D10).copy(alpha = 0.82f),
            textPrimary = Color(0xFFF4F4F5),
            textSecondary = Color(0xFFA1A1AA),
            textTertiary = Color(0xFF71717A),
            divider = Color.White.copy(alpha = 0.08f),
            chipBg = Color.White.copy(alpha = 0.06f),
            inputBg = Color.White.copy(alpha = 0.045f),
            inputBorder = Color.White.copy(alpha = 0.10f),
            trackBg = Color.White.copy(alpha = 0.16f),
            onBrand = Color(0xFF0B0D10),
            scrim = Color.Black.copy(alpha = 0.45f),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            error = Color(0xFFFB7185),
            indigo = Color(0xFF818CF8),
        )
    } else {
        ShelfColors(
            dark = false,
            brand = brand,
            brandGradient = Brush.linearGradient(listOf(brand.c400, brand.c500, brand.c600)),
            canvas = Color(0xFFFAFAFA),
            card = Color.White.copy(alpha = 0.72f),
            cardBorder = Color(0xFFE4E4E7).copy(alpha = 0.85f),
            panel = Color.White.copy(alpha = 0.94f),
            bar = Color.White.copy(alpha = 0.88f),
            textPrimary = Color(0xFF18181B),
            textSecondary = Color(0xFF71717A),
            textTertiary = Color(0xFFA1A1AA),
            divider = Color(0xFFE4E4E7),
            chipBg = Color(0xFFF4F4F5),
            inputBg = Color.White,
            inputBorder = Color(0xFFD4D4D8),
            trackBg = Color(0xFFD4D4D8).copy(alpha = 0.65f),
            onBrand = Color(0xFF0B0D10),
            scrim = Color.Black.copy(alpha = 0.32f),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706),
            error = Color(0xFFE11D48),
            indigo = Color(0xFF6366F1),
        )
    }
}

val LocalShelfColors = staticCompositionLocalOf { buildColors("dark", 0) }

object ShelfTheme {
    val colors: ShelfColors
        @Composable
        @ReadOnlyComposable
        get() = LocalShelfColors.current
}

private val ShelfTypography = Typography(
    headlineLarge = Typography().headlineLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = Typography().headlineMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = Typography().titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = Typography().titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = Typography().bodyLarge.copy(fontSize = 15.sp),
    bodyMedium = Typography().bodyMedium.copy(fontSize = 14.sp),
    bodySmall = Typography().bodySmall.copy(fontSize = 12.sp),
    labelMedium = Typography().labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = Typography().labelSmall.copy(fontSize = 10.sp),
)

@Composable
fun ShelfTextFieldColors(): TextFieldColors {
    val c = ShelfTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        disabledTextColor = c.textSecondary,
        focusedContainerColor = c.inputBg,
        unfocusedContainerColor = c.inputBg,
        disabledContainerColor = c.chipBg,
        cursorColor = c.brand.c500,
        focusedBorderColor = c.brand.c500.copy(alpha = 0.65f),
        unfocusedBorderColor = c.inputBorder,
        disabledBorderColor = c.divider,
        focusedPlaceholderColor = c.textTertiary,
        unfocusedPlaceholderColor = c.textTertiary,
    )
}

@Composable
fun ShelfTheme(
    mode: String = "dark",
    brandIndex: Int = 0,
    content: @Composable () -> Unit,
) {
    val colors = remember(mode, brandIndex) { buildColors(mode, brandIndex) }
    val scheme = if (colors.dark) {
        darkColorScheme(
            primary = colors.brand.c500,
            onPrimary = colors.onBrand,
            secondary = colors.brand.c400,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = Color(0xFF111418),
            onSurface = colors.textPrimary,
            surfaceVariant = Color(0xFF1C2129),
            onSurfaceVariant = colors.textSecondary,
            outline = colors.divider,
            error = colors.error,
        )
    } else {
        lightColorScheme(
            primary = colors.brand.c500,
            onPrimary = colors.onBrand,
            secondary = colors.brand.c400,
            background = colors.canvas,
            onBackground = colors.textPrimary,
            surface = Color.White,
            onSurface = colors.textPrimary,
            surfaceVariant = Color(0xFFF4F4F5),
            onSurfaceVariant = colors.textSecondary,
            outline = colors.divider,
            error = colors.error,
        )
    }

    CompositionLocalProvider(LocalShelfColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ShelfTypography,
            content = content,
        )
    }
}
