package ru.afe.lifequest

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

private val tabs = listOf("План" to Mark.PLAN, "Журнал" to Mark.JOURNAL, "Статистика" to Mark.STATS, "Мир" to Mark.WORLD)
private val gap = 7.dp
private val supportsBlur = Build.VERSION.SDK_INT >= 31

@Composable
internal fun GlassPager(
    pager: PagerState, modifier: Modifier, select: (Int) -> Unit,
    pageContent: @Composable (Int, Dp) -> Unit
) {
    var bar by remember { mutableStateOf(IntSize.Zero) }
    val inset = with(LocalDensity.current) { if (bar.height == 0) 88.dp else bar.height.toDp() + gap + 18.dp }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().frostedStrip(bar)) { page ->
            pageContent(page, inset)
        }
        HomeTabs(pager, Modifier.padding(horizontal = 14.dp, vertical = gap)
            .widthIn(max = 560.dp).fillMaxWidth().onSizeChanged { bar = it }, select)
    }
}

// Reuse the pager's display list. Only a half-resolution strip behind the glass
// gets an offscreen blur pass. No screen captures, bitmap copies or CPU filters.
@Composable
private fun Modifier.frostedStrip(bar: IntSize): Modifier {
    if (bar == IntSize.Zero) return this
    val background = colors.bg
    val page = if (supportsBlur) rememberGraphicsLayer() else null
    val strip = if (supportsBlur) rememberGraphicsLayer() else null
    return drawWithCache {
        val width = bar.width.toFloat()
        val height = bar.height.toFloat()
        val left = (size.width - width) / 2
        val top = size.height - gap.roundToPx() - height
        // Fade out the unfiltered edges so fragments of buttons can't peek
        // through the gap between the floating bar and the system gestures.
        val fade = Brush.verticalGradient(
            listOf(background.copy(alpha = 0f), background),
            startY = top, endY = top + height * .88f
        )
        val bottom = Size(size.width, size.height - top)
        if (page == null || strip == null) return@drawWithCache onDrawWithContent {
            drawContent()
            drawRect(fade, Offset(0f, top), bottom)
        }
        val mask = Path().apply {
            addRoundRect(RoundRect(Rect(left, top, left + width, top + height), CornerRadius(height / 2)))
        }
        val pad = 12.dp.toPx()
        val sample = IntSize((width / 2 + pad).roundToInt(), (height / 2 + pad).roundToInt())
        val radius = 5.dp.toPx()
        strip.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        onDrawWithContent {
            page.record { this@onDrawWithContent.drawContent() }
            drawLayer(page)
            drawRect(fade, Offset(0f, top), bottom)
            strip.record(size = sample) {
                drawRect(background)
                scale(.5f, .5f, Offset.Zero) {
                    translate(pad - left, pad - top) { drawLayer(page) }
                }
            }
            clipPath(mask) {
                translate(left - pad, top - pad) {
                    scale(2f, 2f, Offset.Zero) { drawLayer(strip) }
                }
            }
        }
    }
}

@Composable
private fun HomeTabs(pager: PagerState, modifier: Modifier, select: (Int) -> Unit) {
    val palette = colors
    val light = palette.bg.luminance() > .5f
    val motion = LocalMotion.current
    val position = remember(pager) { Animatable(pager.currentPage.toFloat()) }
    // Follow the finger directly. Animate only jumps that skip intermediate pages.
    if (motion) LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collectLatest { target ->
            if (abs(position.value - target) > 1f) position.animateTo(target, tween(280))
            else position.snapTo(target)
        }
    }
    val ink = lerp(palette.sub, palette.ink, .25f)
    val selected = if (light) palette.accent else lerp(palette.accent, Color.White, .24f)
    Box(modifier.drawWithCache {
        val h = size.height
        val w = size.width
        val corner = CornerRadius(h / 2)
        val base = if (light) Color(0xfffafbff) else Color(0xff151823)
        val opacity = if (!supportsBlur) .96f else if (light) .69f else .62f
        val body = Brush.verticalGradient(
            0f to lerp(base, Color.White, if (light) .8f else .20f).copy(alpha = opacity + .04f),
            .40f to base.copy(alpha = opacity),
            .78f to base.copy(alpha = opacity + .025f),
            1f to lerp(base, palette.track, .64f).copy(alpha = opacity)
        )
        val shine = Brush.linearGradient(
            0f to Color.White.copy(alpha = .78f), .22f to Color.White.copy(alpha = .32f),
            .5f to palette.ink.copy(alpha = .07f), .82f to Color.White.copy(alpha = .14f),
            1f to Color.White.copy(alpha = .64f), start = Offset(0f, h * .7f), end = Offset(w, h * .3f)
        )
        val bevel = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (light) 1f else .47f),
            .22f to Color.White.copy(alpha = .04f),
            .72f to Color.Transparent, 1f to palette.ink.copy(alpha = .16f)
        )
        val edge = .85.dp.toPx()
        val shadow = if (light) Color(0xff374269) else Color.Black
        onDrawBehind {
            for (i in 1..5) {
                val d = i.dp.toPx()
                drawRoundRect(shadow.copy(alpha = if (light) .022f else .055f), Offset(-d, d * .23f),
                    Size(w + 2*d, h + d), CornerRadius(h/2 + d))
            }
            drawRoundRect(body, cornerRadius = corner)
            val bounds = Size(w - edge, h - edge)
            val origin = Offset(edge/2, edge/2)
            drawRoundRect(shine, origin, bounds, corner, style = Stroke(edge))
            drawRoundRect(bevel, origin, bounds, corner, style = Stroke(edge))
        }
    }.padding(5.dp)) {
        Box(Modifier.matchParentSize().drawWithCache {
            val h = size.height
            val w = size.width / tabs.size
            val tint = palette.accent
            val edge = .9.dp.toPx()
            val fill = Brush.verticalGradient(
                0f to lerp(tint, Color.White, .53f).copy(alpha = if (light) .28f else .39f),
                .44f to tint.copy(alpha = if (light) .13f else .17f),
                1f to tint.copy(alpha = if (light) .19f else .29f)
            )
            val lip = Brush.verticalGradient(
                0f to Color.White.copy(alpha = .8f),
                .28f to Color.White.copy(alpha = .22f),
                .68f to tint.copy(alpha = .21f),
                1f to lerp(tint, Color.White, .42f).copy(alpha = .64f)
            )
            onDrawBehind {
                val current = if (motion) position.value else pager.currentPage.toFloat()
                val x = if (layoutDirection == LayoutDirection.Rtl) tabs.lastIndex - current else current
                val stretch = abs(x - x.roundToInt()) * .19f * w
                val width = w + stretch * 2
                val origin = Offset(x * w - stretch, 0f)
                drawRoundRect(fill, origin, Size(width, h), CornerRadius(h/2))
                drawRoundRect(lip, origin + Offset(edge/2, edge/2), Size(width - edge, h - edge),
                    CornerRadius(h/2), style = Stroke(edge))
            }
        })
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEachIndexed { i, (name, icon) ->
                val active = pager.currentPage == i
                val tint = if (active) selected else ink
                Column(Modifier.weight(1f).clip(CircleShape).selectable(active, role = Role.Tab) { select(i) }
                    .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LineIcon(icon, tint, Modifier.size(23.dp), active)
                    Gap(3)
                    Text(name, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = (-.2).sp, color = tint,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
