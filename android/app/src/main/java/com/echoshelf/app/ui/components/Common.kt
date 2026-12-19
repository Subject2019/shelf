package com.echoshelf.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.echoshelf.app.ui.theme.ShelfTheme

/** 三团模糊光斑，颜色跟随当前主题品牌色和深浅模式。 */
@Composable
fun GlowBackground() {
    val c = ShelfTheme.colors
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        fun blob(cx: Float, cy: Float, radius: Float, color: Color, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = alpha),
                    0.55f to color.copy(alpha = alpha * 0.32f),
                    1f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
        val boost = if (c.dark) 1f else 0.62f
        blob(-w * 0.1f, -h * 0.02f, w * 1.0f, c.brand.c500, 0.34f * boost)
        blob(w * 1.05f, h * 0.16f, w * 0.8f, c.indigo, 0.18f * boost)
        blob(w * 0.3f, h * 1.02f, w * 0.9f, c.error, 0.12f * boost)
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit,
) {
    val c = ShelfTheme.colors
    Surface(
        modifier = modifier,
        shape = shape,
        color = c.card,
        contentColor = c.textPrimary,
        border = BorderStroke(1.dp, c.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        content = content,
    )
}

@Composable
fun BrandButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(50),
) {
    val c = ShelfTheme.colors
    val gradient = if (enabled) {
        c.brandGradient
    } else {
        Brush.linearGradient(
            listOf(
                c.brand.c400.copy(alpha = 0.35f),
                c.brand.c500.copy(alpha = 0.35f),
                c.brand.c600.copy(alpha = 0.35f),
            ),
        )
    }
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(gradient)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = c.onBrand,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(50),
) {
    val c = ShelfTheme.colors
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = Color.Transparent,
        contentColor = c.textPrimary,
        border = BorderStroke(1.dp, if (enabled) c.inputBorder else c.divider),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.background(c.chipBg)) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) c.textPrimary else c.textTertiary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** 无封面时按书名生成稳定渐变，和 Web 的 Cover 组件思路一致。 */
fun coverBrush(title: String): Brush {
    val hue = ((title.hashCode() % 360) + 360) % 360
    val a = Color.hsl(hue.toFloat(), 0.46f, 0.42f)
    val b = Color.hsl(((hue + 40) % 360).toFloat(), 0.50f, 0.20f)
    return Brush.linearGradient(listOf(a, b))
}

/** material-icons-core 里没有 Pause，画两根圆角竖条，按容器尺寸居中。 */
@Composable
fun PauseBars(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val barW = size.width * 0.18f
        val gap = size.width * 0.18f
        val barH = size.height * 0.64f
        val left = (size.width - (barW * 2 + gap)) / 2f
        val top = (size.height - barH) / 2f
        val radius = CornerRadius(barW / 2f, barW / 2f)
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(barW, barH),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(left + barW + gap, top),
            size = Size(barW, barH),
            cornerRadius = radius,
        )
    }
}

@Composable
fun Dot(active: Boolean, modifier: Modifier = Modifier) {
    val c = ShelfTheme.colors
    Box(
        modifier = modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (active) c.success else c.textTertiary),
    )
}

@Composable
fun TagChip(
    text: String,
    brand: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(50)
    val bg = if (brand) c.brand.c500.copy(alpha = 0.10f) else Color.Transparent
    val border = if (brand) c.brand.c500.copy(alpha = 0.40f) else c.divider
    val tint = if (brand) c.brand.c500 else c.textSecondary
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = bg,
        contentColor = tint,
        border = BorderStroke(1.dp, border),
        tonalElevation = 0.dp,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

/** 虚线边框空状态卡片，与 Web 的 border-dashed 空态一致。 */
@Composable
fun DashedBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = ShelfTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(c.card.copy(alpha = c.card.alpha * 0.5f))
            .drawBehind {
                drawRoundRect(
                    color = c.divider,
                    cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f),
                    ),
                )
            }
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
