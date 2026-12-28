package ru.afe.lifequest

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Int.grouped() = toString().reversed().chunked(3).joinToString("\u202f").reversed()

@Composable
private fun Meter(value: Int, fill: Color, track: Color, height: Int) {
    val pill = RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().height(height.dp).clip(pill).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((value % 100) / 100f).background(fill, pill))
    }
}

private val shade = Brush.horizontalGradient(
    0f to Color(0xff101426), .34f to Color(0xf8101426), .51f to Color(0xe5101426),
    .65f to Color(0x22101426), .73f to Color.Transparent
)

@Composable
private fun Banner(hero: Int, progress: Progress, reward: Reward?, outfit: Outfit) {
    Box(Modifier.fillMaxWidth()) {
        HeroScene(hero, progress.stage, Modifier.matchParentSize(), side = true, reward = reward, outfit = outfit)
        Box(Modifier.matchParentSize().background(shade))
        Column(
            Modifier.fillMaxWidth(.535f).heightIn(min = 198.dp).padding(start = 16.dp, end = 6.dp, top = 13.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
        ) {
            skills.forEachIndexed { index, skill ->
                val value = progress.stats[index]
                val rank = level(value)
                val tint = bright[index]
                Column(Modifier.fillMaxWidth().clearAndSetSemantics {
                    contentDescription = "$skill, уровень $rank, ${value % 100} из 100 XP"
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Label(skill, 13, Color(0xfff3f5ff), Modifier.weight(1f), lines = 18)
                        Label("Ур.\u00a0$rank", 12, tint, bold = true)
                    }
                    Gap(5)
                    Meter(value, tint, Color(0x35ffffff), 4)
                }
            }
        }
    }
}

@Composable
private fun HeroBadge(name: String, form: String, total: Int, emerald: Boolean, chooseHero: () -> Unit) {
    val rim = if (emerald) Color(0xff89ffce) else Color(0xffffdc86)
    Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable(
        role = Role.Button, onClickLabel = "Сменить героя", onClick = chooseHero
    )) {
        Box(Modifier.padding(horizontal = 13.dp)) { LevelPlate(name, form, total, emerald) }
        Canvas(Modifier.align(Alignment.CenterEnd).offset(y = (-20).dp).size(28.dp)
            .background(rim, CircleShape).border(2.dp, colors.card, CircleShape).padding(7.dp)) {
            val k = size.minDimension / 16f
            val ink = Color(0xff161a2a)
            for (sign in listOf(-1f, 1f)) {
                val tip = center + Offset(6f, -3f) * (k * sign)
                drawLine(ink, tip, tip - Offset(12f, 0f) * (k * sign), 2f * k, StrokeCap.Round)
                drawLine(ink, tip, tip - Offset(3f, 3f) * (k * sign), 2f * k, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun HeroMetric(value: Int, streak: Boolean) {
    val tint = if (streak) colors.accents[0] else colors.accent
    Column(Modifier.padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(20.dp)) {
            val unit = size.minDimension / 24f
            fun point(x: Int, y: Int) = Offset(x * unit, y * unit)
            if (streak) {
                val fire = Path().apply {
                    moveTo(10*unit, 1*unit)
                    cubicTo(11*unit, 8*unit, 4*unit, 9*unit, 4*unit, 15*unit)
                    cubicTo(4*unit, 25*unit, 20*unit, 25*unit, 20*unit, 14*unit)
                    quadraticTo(20*unit, 10*unit, 17*unit, 7*unit)
                    quadraticTo(17*unit, 10*unit, 15*unit, 11*unit)
                    quadraticTo(16*unit, 5*unit, 10*unit, unit)
                    close()
                }
                drawPath(fire, tint)
                drawCircle(Color.White.copy(alpha = .62f), 3*unit, point(12, 17))
            } else {
                drawPath(Path().apply {
                    moveTo(14*unit, unit)
                    lineTo(4*unit, 14*unit)
                    lineTo(11*unit, 14*unit)
                    lineTo(10*unit, 23*unit)
                    lineTo(20*unit, 10*unit)
                    lineTo(13*unit, 10*unit)
                    close()
                }, tint)
            }
        }
        Gap(2)
        Label(value.grouped(), 18, center = true)
        Label(if (streak) "Дней подряд" else "Всего XP", 12, colors.sub, center = true)
    }
}

// The pixel plate grows with the nickname. Measure it before placing either counter.
@Composable
private fun HeroSummary(name: String, form: String, total: Int, streak: Int, emerald: Boolean, chooseHero: () -> Unit) {
    Layout(modifier = Modifier.fillMaxWidth(), content = {
        HeroBadge(name, form, total, emerald, chooseHero)
        HeroMetric(streak, true)
        HeroMetric(total, false)
    }) { children, constraints ->
        val width = constraints.maxWidth
        val plate = children[0].measure(constraints.copy(minWidth = 0))
        val limits = constraints.copy(minWidth = 0, maxWidth = width / 2)
        val left = children[1].measure(limits)
        val right = children[2].measure(limits)
        val available = (width - plate.width) / 2
        val height = maxOf(left.height, right.height)
        val stacked = maxOf(left.width, right.width) + 6.dp.roundToPx() > available ||
            height + 24.dp.roundToPx() > plate.height
        val half = if (stacked) width / 2 else available
        val top = if (stacked) plate.height + 8.dp.roundToPx()
            else (plate.height + 20.dp.roundToPx() - height) / 2
        layout(width, maxOf(plate.height, top + height)) {
            plate.placeRelative(available, 0)
            left.placeRelative((half - left.width) / 2, top)
            right.placeRelative(width - (half + right.width) / 2, top)
        }
    }
}

@Composable
internal fun Dashboard(name: String, hero: Int, progress: Progress, reward: Reward?, streak: Int, journey: Journey, ledger: Ledger, chooseHero: () -> Unit) {
    val total = progress.total
    val stage = progress.stage
    val forms = formsFor(hero)
    val shape = RoundedCornerShape(24.dp)
    // Reuse the whole hero card as one texture during a fling instead of redrawing the
    // gradient, level plate, sprite and every stat label at each new scroll offset.
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        this.shape = shape
        clip = true
    }.background(colors.card)
        .border(1.dp, colors.ink.copy(alpha = .055f), shape)) {
        Column(verticalArrangement = Arrangement.spacedBy((-21).dp)) {
            Banner(hero, progress, reward, journey.outfit())
            HeroSummary(name, ledger.honor(journey) ?: forms[stage], total, streak, 2 in journey.badges, chooseHero)
        }
        Column(Modifier.padding(horizontal = 17.dp).padding(top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("До уровня ${level(total)+1} ещё ${100-total%100} XP", 13, colors.sub, Modifier.weight(1f))
                Label("${total%100} / 100 XP", 13, colors.accent, bold = true)
            }
            Gap(7)
            Meter(total, colors.accent, colors.track, 7)
            Gap(10)
            val hint = if (stage < forms.lastIndex)
                "«${forms[stage+1]}» на ур. ${thresholds[stage+1]}  ·  ещё ${progress.remainingForForm().grouped()} XP"
            else "Все формы героя открыты"
            Label(hint, 13, colors.sub, Modifier.fillMaxWidth(), center = true)
        }
    }
}

internal class JournalDay(val date: LocalDate, val records: List<IndexedValue<Entry>>) {
    val xp = IntArray(skills.size).apply {
        records.forEach { this[it.value.skill] += it.value.points }
    }
    val total = xp.sum()
}

internal fun journalDays(entries: List<Entry>, zone: ZoneId, query: String = "", skill: Int = -1): List<JournalDay> {
    val needle = query.trim().lowercase(Locale.ROOT).replace('ё', 'е')
    fun matches(text: String) = text.lowercase(Locale.ROOT).replace('ё', 'е').contains(needle)
    return entries.withIndex().filter { (_, entry) ->
        (skill < 0 || entry.skill == skill) && (needle.isEmpty() || matches(entry.task) || matches(entry.description))
    }.groupBy { Instant.ofEpochMilli(it.value.time).atZone(zone).toLocalDate() }
        .toSortedMap(reverseOrder()).map { (day, records) ->
            JournalDay(day, records.sortedWith(compareByDescending<IndexedValue<Entry>> { it.value.time }
                .thenByDescending { it.index }))
        }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun DaySummary(day: JournalDay, zone: ZoneId) {
    val today = Instant.ofEpochMilli(clockMillis()).atZone(zone).toLocalDate()
    val relative = when (day.date) {
        today -> "Сегодня"
        today.minusDays(1) -> "Вчера"
        else -> null
    }
    val date = day.date.format(dayFormat)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Label(relative ?: date, 17, modifier = Modifier.semantics { heading() })
                if (relative != null) Label(date, 13, colors.sub)
            }
            Label("+${day.total.grouped()} XP", 16, colors.accent)
        }
        if (day.total == 0) return@Column
        Gap(10)
        Row(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)) {
            day.xp.forEachIndexed { i, points ->
                if (points > 0) Box(Modifier.weight(points.toFloat()).fillMaxHeight().background(colors.accents[i]))
            }
        }
        val columns = if (LocalDensity.current.fontScale > 1.2f) 1 else 2
        skills.indices.filter { day.xp[it] > 0 }.chunked(columns).forEach { pair ->
            Gap(6)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { i ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).background(colors.accents[i], CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Label("${skills[i]}  +${day.xp[i].grouped()}", 13, colors.sub)
                    }
                }
            }
        }
    }
}

@Composable
private fun JournalSearch(query: String, skill: Int, search: (String, Int) -> Unit) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(15.dp)
    val sub = colors.sub
    BasicTextField(
        value = query, onValueChange = { search(it.take(100), skill) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            .background(colors.card, shape)
            .border(1.dp, if (focused) colors.accent else colors.ink.copy(alpha = .055f), shape),
        textStyle = TextStyle(color = colors.ink, fontSize = 16.sp, lineHeight = 21.sp),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { input ->
            Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(18.dp)) {
                    val d = size.minDimension / 20f
                    drawCircle(sub, 6.5f*d, Offset(8*d, 8*d), style = androidx.compose.ui.graphics.drawscope.Stroke(2*d))
                    drawLine(sub, Offset(13*d, 13*d), Offset(18*d, 18*d), 2*d, StrokeCap.Round)
                }
                Box(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 8.dp)) {
                    if (query.isEmpty()) Label("Название или описание", 15, colors.sub)
                    input()
                }
                if (query.isNotEmpty()) {
                    val surface = colors.card
                    Canvas(Modifier.size(46.dp).clip(CircleShape).semantics { contentDescription = "Очистить поиск" }
                        .clickable(role = Role.Button) { search("", skill) }.padding(14.dp)) {
                        drawCircle(sub)
                        val delta = size.minDimension * .17f
                        for (offset in listOf(Offset(delta, delta), Offset(-delta, delta))) {
                            drawLine(surface, center-offset, center+offset, 1.6.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
        }
    )
    val filterScroll = rememberScrollState()
    var lastSkill by rememberSaveable { mutableIntStateOf(skill) }
    LaunchedEffect(skill) {
        if (skill == -1 && lastSkill != -1) filterScroll.scrollTo(0)
        lastSkill = skill
    }
    Gap(7)
    Row(Modifier.horizontalScroll(filterScroll).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (i in -1..skills.lastIndex) {
            val tint = colors.accents.getOrNull(i) ?: colors.accent
            val active = skill == i
            Box(Modifier.heightIn(min = 46.dp).selectable(selected = active, role = Role.RadioButton) {
                focus.clearFocus()
                search(query, i)
            }, contentAlignment = Alignment.Center) {
                Row(Modifier.background(if (active) tint.copy(alpha = .14f) else colors.card, CircleShape)
                    .padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (i >= 0) Box(Modifier.size(7.dp).background(tint, CircleShape))
                    Label(skills.getOrNull(i) ?: "Все", 14, if (active) tint else colors.ink, bold = active)
                }
            }
        }
    }
}

internal fun LazyListScope.journal(progress: Progress, days: List<JournalDay>, query: String, skill: Int,
                                   search: (String, Int) -> Unit, edit: (Int) -> Unit, remove: (Int) -> Unit) {
    val filtered = query.isNotEmpty() || skill != -1
    item(key = "journal_header") {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("Журнал", 22, modifier = Modifier.weight(1f).semantics { heading() })
            Label("Всего  ${progress.total.grouped()} XP", 14, colors.sub)
        }
        if (progress.entries.isNotEmpty() || filtered) {
            Gap(12)
            JournalSearch(query, skill, search)
            if (filtered) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val result = if (days.isEmpty()) "Ничего не найдено"
                        else "Найдено ${days.sumOf { it.records.size }}  ·  ${days.sumOf { it.total }.grouped()} XP"
                    Label(result, 14, colors.sub, Modifier.weight(1f))
                    val focus = LocalFocusManager.current
                    Label("Сбросить", 14, colors.accent, Modifier.clip(CircleShape).clickable(role = Role.Button) {
                        focus.clearFocus()
                        search("", -1)
                    }.padding(horizontal = 11.dp, vertical = 12.dp), bold = true)
                }
            }
        }
    }
    if (progress.entries.isEmpty() && !filtered) item(key = "journal_empty") {
        Column(Modifier.padding(top = 14.dp).fillMaxWidth().background(colors.card, RoundedCornerShape(18.dp))
            .padding(18.dp)) {
            Label("Пока нет записей", 17)
            Gap(6)
            Label("Открой «План» и нажми «Записать дело». Здесь появятся дела и заработанный за день опыт.", 15, colors.sub)
        }
    }
    val zone = ZoneId.systemDefault()
    days.forEach { day ->
        item(key = "day_${day.date}", contentType = "day") { DaySummary(day, zone) }
        items(day.records.size, key = { position ->
            val rec = day.records[position]
            "entry_${rec.index}_${rec.value.time}"
        }, contentType = { "record" }) { position ->
            val (index, entry) = day.records[position]
            JournalRow(entry, zone, position == 0, position == day.records.lastIndex,
                onEdit = { edit(index) }, remove = { remove(index) })
        }
    }
}

@Composable
private fun JournalRow(entry: Entry, zone: ZoneId, first: Boolean, last: Boolean,
                       onEdit: () -> Unit, remove: () -> Unit) {
    val time = Instant.ofEpochMilli(entry.time).atZone(zone).format(timeFormat)
    val accent = colors.accents[entry.skill]
    var expanded by remember(entry) { mutableStateOf(false) }
    var confirm by remember(entry) { mutableStateOf(false) }
    val top = if (first) 18.dp else 0.dp
    val bottom = if (last) 18.dp else 0.dp
    val shape = RoundedCornerShape(top, top, bottom, bottom)
    val compact = LocalDensity.current.fontScale > 1.24f || entry.points >= 100_000
    val resize = if (LocalMotion.current) Modifier.animateContentSize() else Modifier
    val focus = LocalFocusManager.current
    val track = colors.track
    Column(Modifier.fillMaxWidth().clip(shape).background(colors.card).then(resize)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (expanded) "Свернуть" else "Действия с записью") {
            focus.clearFocus()
            expanded = !expanded
            confirm = false
        }.padding(horizontal = 14.dp)) {
            if (!compact) Label(time, 13, colors.sub, Modifier.padding(top = 17.dp, end = 9.dp))
            Box(Modifier.width(11.dp).padding(top = 20.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(9.dp).background(accent, CircleShape))
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Label(entry.task, 16, modifier = Modifier.weight(1f))
                        if (!compact) Label("+${entry.points.grouped()} XP", 15, accent, bold = true)
                    }
                    if (compact) Label("$time  ·  +${entry.points.grouped()} XP", 14, accent, bold = true)
                    if (entry.description.isNotBlank()) {
                        Gap(4)
                        Label(entry.description, 14, colors.ink, lines = 20)
                    }
                    Gap(4)
                    val meta = if (entry.minutes > 0)
                        "${skills[entry.skill]}  ·  ${entry.minutes} мин  ·  ${difficulty[entry.effort]}"
                    else skills[entry.skill]
                    Label(meta, 13, colors.sub)
                    if (entry.bonus > 0) Label("В срок  ·  бонус +${entry.bonus} XP", 13, colors.accent)
                    else if (entry.late) {
                        val penalty = if (entry.bonus == 0) "" else "  ·  −${-entry.bonus} XP"
                        Label("После срока$penalty", 13, colors.accents[0])
                    }
                }
                if (!last && !expanded) Box(Modifier.fillMaxWidth().height(1.dp).background(track.copy(alpha = .65f)))
            }
        }
        if (expanded) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirm) Label("Удалить запись и вычесть ${entry.points.grouped()} XP?", 14, colors.ink,
                    Modifier.fillMaxWidth(), center = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(if (confirm) "Отмена" else "Редактировать", Modifier.weight(1.4f), active = true,
                        size = 14, height = 46) {
                        if (confirm) confirm = false
                        else { expanded = false; onEdit() }
                    }
                    Action(if (confirm) "Да, удалить" else "Удалить", Modifier.weight(1f), active = true,
                        accent = colors.accents[0], size = 14, height = 46) {
                        if (!confirm) confirm = true
                        else { expanded = false; confirm = false; remove() }
                    }
                }
            }
        }
    }
}
