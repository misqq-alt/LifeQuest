package ru.afe.lifequest

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private val chest = """
................
..############..
.#gyyggggggyyg#.
#gygppppppppgyg#
#gygaaaaaaaagyg#
#gygbbbbbbbbgyg#
#gyg########gyg#
#yyyyyyyyyyyyyg#
#ggggg#yy#ggggg#
#gygaa#gg#aagyg#
#gygaaabbaaagyg#
#gygbbbbbbbbgyg#
#gyggggggggggyg#
#gyyyyyyyyyyyyg#
.##############.
................
""".trim().lines()

@Composable
internal fun RelicIcon(item: Relic?, modifier: Modifier, dim: Boolean = false) {
    val rows = item?.rows ?: chest
    val tint = if (dim) Color(0xff8493ac) else item?.let { Color(it.hue) } ?: Color(0xffdf594a)
    val gold = if (dim) Color(0xff697594) else Color(0xffe09a3a)
    val light = if (dim) Color(0xffafbad1) else Color(0xffffdb7c)
    Canvas(modifier) {
        val pixel = (size.minDimension / 16).toInt().coerceAtLeast(1).toFloat()
        val start = center - Offset(8 * pixel, 8 * pixel)
        for ((y, row) in rows.withIndex()) for ((x, tile) in row.withIndex()) {
            val color = when (tile) {
                '#' -> Color(0xff0d0f22)
                'w' -> Color.White
                'p' -> lerp(tint, Color.White, .48f)
                'a' -> tint
                'b' -> lerp(tint, Color(0xff261045), .55f)
                'g' -> gold
                'y' -> light
                else -> continue
            }
            drawRect(color, start + Offset(x * pixel, y * pixel), Size(pixel, pixel))
        }
    }
}

@Composable
internal fun RelicSlot(items: List<Treasure>, active: Treasure?, open: () -> Unit) {
    val count = items.count { it.rank > 0 }
    val tint = active?.let { Color(it.item.hue) } ?: colors.accent
    val ink = colors.sub
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card)
        .clickable(role = Role.Button, onClickLabel = "Выбрать реликвию", onClick = open)
        .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RelicIcon(active?.item, Modifier.size(48.dp).background(tint.copy(alpha = .13f), RoundedCornerShape(15.dp))
            .padding(6.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Label(active?.let { "${it.item.title}  ${it.tier}" } ?: "Реликвии  ·  $count / ${items.size}", 16)
            Label(active?.let { it.item.effect(it.rank) } ?: if (count == 0) "Как открыть за дела" else "Выбери одну для соло", 14, colors.sub)
        }
        Canvas(Modifier.size(15.dp)) {
            val d = size.minDimension * .27f
            val tip = center + Offset(d * .5f, 0f)
            for (sign in -1..1 step 2) drawLine(ink, tip, tip + Offset(-d, d * sign), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

// The home screen and the scrollable arena use the same full-size layer. Its scrim
// belongs to the composition, so it cannot outlive the panel as a window dim flag.
private data class RelicRequest(
    val items: List<Treasure>, val active: Treasure?, val close: () -> Unit, val equip: (Relic?) -> Unit
)
private class RelicLayer {
    var current by mutableStateOf<State<RelicRequest>?>(null)
}
private val LocalRelics = staticCompositionLocalOf<RelicLayer> { error("Missing RelicHost") }

@Composable
internal fun RelicHost(content: @Composable () -> Unit) {
    val layer = remember { RelicLayer() }
    val request = layer.current
    Box(Modifier.fillMaxSize()) {
        val background = if (request == null) Modifier else Modifier.clearAndSetSemantics {}
        CompositionLocalProvider(LocalRelics provides layer) {
            Box(Modifier.fillMaxSize().then(background)) { content() }
        }
        if (request != null) {
            val focus = LocalFocusManager.current
            LaunchedEffect(request) { focus.clearFocus(force = true) }
            fun finish(commit: Boolean, item: Relic?) {
                if (layer.current !== request) return
                layer.current = null
                val owner = request.value
                owner.close()
                if (commit) owner.equip(item)
            }
            val dismiss = { finish(false, null) }
            BackHandler(onBack = dismiss)
            RelicPanel(request.value.items, request.value.active, dismiss) { finish(true, it) }
        }
    }
}

@Composable
internal fun RelicDialog(items: List<Treasure>, active: Treasure?, close: () -> Unit, equip: (Relic?) -> Unit) {
    val layer = LocalRelics.current
    val request = rememberUpdatedState(RelicRequest(items, active, close, equip))
    DisposableEffect(layer) {
        layer.current = request
        onDispose { if (layer.current === request) layer.current = null }
    }
}

@Composable
private fun RelicShowcase(relic: Treasure, equipped: Boolean, compact: Boolean) {
    val item = relic.item
    val tint = Color(item.hue)
    val motion = LocalMotion.current
    val pulse = remember(item, motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(pulse) { if (motion) pulse.animateTo(1f, tween(380)) }
    val base = Color(0xff141827)
    val background = Brush.linearGradient(listOf(lerp(base, tint, .32f), lerp(base, tint, .08f), base))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(background)
        .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (compact) 62.dp else 86.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension * .48f
                drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .36f), Color.Transparent), center, r), r)
                drawCircle(tint.copy(alpha = .4f), r * .88f, style = Stroke(1.dp.toPx()))
                repeat(12) { i ->
                    val angle = i * 2.4f
                    val orbit = r * (.86f + .04f * (i % 5) + .19f * pulse.value)
                    val width = (1 + i % 3).dp.toPx()
                    val dot = center + Offset(cos(angle), sin(angle)) * orbit
                    drawRect(tint.copy(alpha = .8f - .10f * (i % 5)), dot, Size(width, width))
                }
            }
            RelicIcon(item, Modifier.fillMaxSize(.72f).graphicsLayer {
                val scale = .76f + .24f * pulse.value + .13f * sin(pulse.value * 3.14159f)
                scaleX = scale
                scaleY = scale
            })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val status = when {
                relic.rank == 0 -> "Не открыто"
                equipped -> "На герое  ·  ${relic.tier}"
                else -> "Ранг ${relic.tier}"
            }
            Label(status, 12, lerp(tint, Color.White, .56f), bold = true)
            Label(item.title, if (compact) 17 else 19, Color.White)
            Label(item.effect(relic.rank), 14, Color(0xffe5e9f8))
        }
    }
}

@Composable
private fun RelicProgress(relic: Treasure) {
    val next = relic.next
    val item = relic.item
    val fraction = if (next == null) 1f else (relic.score.toFloat() / next).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(item.goal, 14, colors.sub, Modifier.weight(1f))
        Label(if (next != null) "${relic.score} / $next" else relic.score.toString(), 14, bold = true)
    }
    Gap(7)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.track).progressSemantics(fraction)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(Color(item.hue), CircleShape))
    }
    Gap(7)
    Label(when {
        next == null -> "Достигнут высший ранг"
        relic.rank > 0 -> "Следующий ранг  ·  ${item.effect(relic.rank + 1)}"
        item == Relic.WARD -> "Выполни три задачи до дедлайна."
        item == Relic.CROWN -> "Записывай дела три дня подряд."
        else -> "Набери $next XP в этой характеристике."
    }, 13, colors.sub)
}

@Composable
private fun RelicGrid(items: List<Treasure>, active: Treasure?, focus: Relic, select: (Relic) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { relic ->
                    val shape = RoundedCornerShape(16.dp)
                    val selected = relic.item == focus
                    val live = active?.item == relic.item
                    val locked = relic.rank == 0
                    val accent = colors.accent
                    val bg = if (selected) lerp(colors.card, accent, .12f) else colors.card
                    val border = if (selected) Modifier.border(1.5.dp, accent, shape) else Modifier
                    Column(Modifier.weight(1f).clip(shape).background(bg).then(border)
                        .selectable(selected, role = Role.RadioButton) { select(relic.item) }
                        .semantics {
                            contentDescription = relic.item.title
                            stateDescription = when {
                                live -> "На герое, ранг ${relic.tier}"
                                locked -> "Закрыто"
                                else -> "Ранг ${relic.tier}"
                            }
                        }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        RelicIcon(relic.item, Modifier.size(40.dp), locked)
                        Gap(2)
                        Label(if (live) "✓  ${relic.tier}" else relic.tier, 12,
                            if (live || selected) accent else colors.sub, Modifier.clearAndSetSemantics {},
                            bold = live || selected, center = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun RelicPanel(items: List<Treasure>, active: Treasure?, close: () -> Unit, equip: (Relic?) -> Unit) {
    var focus by rememberSaveable {
        mutableStateOf(active?.item ?: items.firstOrNull { it.rank > 0 }?.item ?: Relic.BLADE)
    }
    val current = items.first { it.item == focus }
    val equipped = active?.item == focus
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val compact = maxWidth < 360.dp || maxHeight < 600.dp
        // Separate hit targets keep a tap on the panel's empty space from closing it.
        Box(Modifier.matchParentSize().background(Color(0x8c030611))
            .pointerInput(Unit) { detectTapGestures { close() } })
        val shape = RoundedCornerShape(28.dp)
        val margin = if (compact) 12.dp else 18.dp
        Column(Modifier.padding(margin).widthIn(max = 424.dp).fillMaxWidth()
            .clip(shape).background(colors.bg).border(1.dp, colors.ink.copy(alpha = .08f), shape)
            .pointerInput(Unit) { /* Occlude the scrim in the whole panel. */ }
            .semantics { dialog(); paneTitle = "Реликвии"; dismiss { close(); true } }
            .padding(horizontal = margin, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("Реликвии", 23)
                    Label("Открыто ${items.count { it.rank > 0 }} из ${items.size}", 13, colors.sub)
                }
                val ink = colors.sub
                Canvas(Modifier.size(48.dp).clip(CircleShape).background(colors.card)
                    .clickable(role = Role.Button, onClick = close)
                    .semantics { contentDescription = "Закрыть реликвии" }.padding(17.dp)) {
                    val width = 2.dp.toPx()
                    drawLine(ink, Offset.Zero, Offset(size.width, size.height), width, StrokeCap.Round)
                    drawLine(ink, Offset(0f, size.height), Offset(size.width, 0f), width, StrokeCap.Round)
                }
            }
            Gap(12)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                RelicShowcase(current, equipped, compact)
                Gap(14)
                RelicProgress(current)
                Gap(16)
                RelicGrid(items, active, focus) { focus = it }
                Gap(12)
                Label("В одиночный бой можно взять одну реликвию. XP сохраняется.", 13,
                    colors.sub, Modifier.fillMaxWidth(), center = true)
            }
            Gap(14)
            when {
                current.rank == 0 -> Action("Готово", height = 50, onClick = close)
                equipped -> Action("Снять", height = 50) { equip(null) }
                else -> Action("Экипировать", primary = true, height = 50) { equip(focus) }
            }
        }
    }
}
