package ru.afe.lifequest

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val panelShape = RoundedCornerShape(21.dp)
private val ruMonth = DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))
private val ruDay = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))
private val heat = listOf(Color(0xffc8f3de), Color(0xff70dbac), Color(0xff167557))

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(panelShape).background(colors.card)
        .border(.8.dp, colors.hairline, panelShape), content = content)
}

@Composable
private fun Hairline(inset: Int = 0) {
    Box(Modifier.fillMaxWidth().padding(start = inset.dp).height(1.dp).background(colors.hairline))
}

@Composable
private fun SectionTitle(title: String, detail: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(title, 20, modifier = Modifier.weight(1f).semantics { heading() })
        if (detail != null) Label(detail, 14, colors.sub)
    }
}

@Composable
private fun Tile(symbol: WorldSymbol, tint: Color) {
    WorldGlyph(symbol, tint, Modifier.size(38.dp)
        .background(tint.copy(alpha = .13f), RoundedCornerShape(12.dp)).padding(8.dp))
}

@Composable
private fun Counter(symbol: WorldSymbol, value: String, color: Color, description: String, text: Color = colors.ink) {
    Row(Modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        WorldGlyph(symbol, color, Modifier.size(17.dp))
        Label(value, 14, text, bold = true)
    }
}

@Composable
private fun MonthArrow(forward: Boolean, enabled: Boolean = true, click: () -> Unit) {
    val symbol = if (forward) Mark.NEXT else Mark.BACK
    Box(Modifier.size(46.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = click)
        .semantics { contentDescription = if (forward) "Следующий месяц" else "Предыдущий месяц" },
        contentAlignment = Alignment.Center) {
        LineIcon(symbol, if (enabled) colors.accent else colors.track, Modifier.size(22.dp))
    }
}

@Composable
internal fun ActivityCalendar(ledger: Ledger) {
    // A null selection follows midnight. Keep an explicit selection while browsing the past.
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val today = ledger.today
    val day = selectedDay?.let { minOf(LocalDate.ofEpochDay(it), today) } ?: today
    val month = day.withDayOfMonth(1)
    val start = month.minusDays(month.dayOfWeek.value - 1L)
    val totals = remember(ledger, month) {
        List(month.lengthOfMonth()) { n -> ledger.days[month.plusDays(n.toLong())].orEmpty().sumOf { it.points } }
    }
    fun select(date: LocalDate) {
        selectedDay = date.takeIf { it < today }?.toEpochDay()
    }
    Gap(14)
    Panel {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            MonthArrow(false) { select(day.minusMonths(1)) }
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Вернуться к сегодняшнему дню") { select(today) },
                contentAlignment = Alignment.Center) {
                Label(month.format(ruMonth).replaceFirstChar { it.uppercase() }, 18, center = true)
            }
            MonthArrow(true, month.plusMonths(1) <= today) { select(day.plusMonths(1)) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            // Fit the widest two-digit date even with larger Android text settings.
            val dateSize = minOf(14f, (maxWidth.value - 28f) / 7f / LocalDensity.current.fontScale / 1.55f).coerceAtLeast(8f)
            Column {
                Row {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                        Label(it, minOf(12, dateSize.toInt()), colors.sub, Modifier.weight(1f), center = true)
                    }
                }
                Gap(6)
                repeat((month.dayOfWeek.value - 1 + month.lengthOfMonth() + 6) / 7) { week ->
                    Row {
                        repeat(7) { weekday ->
                            val date = start.plusDays((week * 7 + weekday).toLong())
                            val cell = Modifier.weight(1f).height(42.dp)
                            if (date.month != month.month) {
                                Spacer(cell)
                            } else {
                                val xp = totals[date.dayOfMonth - 1]
                                val active = date == day
                                val shape = RoundedCornerShape(11.dp)
                                val bg = when {
                                    xp >= 60 -> heat[2]
                                    xp >= 25 -> heat[1]
                                    xp > 0 -> heat[0]
                                    else -> lerp(colors.card, colors.track, .29f)
                                }
                                val textColor = when {
                                    xp >= 60 -> Color.White
                                    xp > 0 -> Color(0xff0a3729)
                                    date > today -> colors.sub.copy(alpha = .43f)
                                    else -> colors.ink
                                }
                                Box(cell.selectable(active, date <= today, Role.Button) { select(date) }
                                    .semantics { contentDescription = "${date.format(ruDay)}, $xp XP" }
                                    .padding(2.dp).clip(shape).background(bg)
                                    .then(if (active) Modifier.border(2.dp, colors.ink, shape) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    Text(date.dayOfMonth.toString(), color = textColor, fontSize = dateSize.sp,
                                        lineHeight = (dateSize + 3).sp, maxLines = 1,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                                    if (!active && date == today) {
                                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                                            .size(4.dp).background(textColor, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            listOf("1–24", "25–59", "60+ XP").forEachIndexed { i, value ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(11.dp).background(heat[i], RoundedCornerShape(3.dp)))
                    Label(value, 12, colors.sub)
                }
            }
        }
        Hairline()
        DayLog(day, ledger.days[day].orEmpty(), totals[day.dayOfMonth - 1])
    }
}

@Composable
private fun DayLog(date: LocalDate, log: List<Entry>, xp: Int) {
    var expanded by rememberSaveable(date) { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(date.format(ruDay), 17, modifier = Modifier.weight(1f))
            Label("$xp XP", 15, colors.accent, bold = true)
        }
        if (log.isEmpty()) Label("В этот день записей нет", 14, colors.sub)
        val records = if (expanded) log.size else minOf(4, log.size)
        repeat(records) { index ->
            val entry = log[log.lastIndex - index]
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(top = 7.dp).size(7.dp).background(colors.accents[entry.skill], CircleShape))
                Column(Modifier.weight(1f)) {
                    Label(entry.task, 15)
                    if (entry.description.isNotBlank()) Label(entry.description, 13, colors.sub)
                }
                Label("+${entry.points} XP", 14, colors.accents[entry.skill])
            }
        }
        if (log.size > 4) Action(if (expanded) "Свернуть" else "Показать ещё · ${log.size - 4}",
            size = 14, height = 44) { expanded = !expanded }
    }
}

@Composable
private fun ProgressStrip(value: Int, total: Int, tint: Color) {
    val progress = (value.toFloat() / total).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(colors.track).progressSemantics(progress)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(tint, CircleShape))
    }
}

@Composable
private fun Camp(j: Journey, progress: Progress, hero: Int, wallet: Int) {
    val assets = LocalContext.current.assets
    val stars = j.goals.count { it.complete }
    // Checkmarks on an unfinished goal, music and vibration never change the pixel scene.
    val room = remember(progress, stars, j.worn, j.trophies, j.outfit().night) {
        refuge(progress, j).asImageBitmap()
    }
    val actor = remember(hero, j.outfit()) { HeroArt(assets,hero,j.outfit()) }
    Gap(14)
    Panel {
        Image(room, "Убежище героя", Modifier.fillMaxWidth().aspectRatio(room.width.toFloat() / room.height)
              .drawWithContent {
                  drawContent()
                  val canvas = drawContext.canvas.nativeCanvas
                  val save = canvas.save()
                  canvas.scale(size.width / room.width, size.height / room.height)
                  actor.fighter(canvas, progress.stage, 0, 115f, 69f)
                  canvas.restoreToCount(save)
              },
            filterQuality = FilterQuality.None)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("Убежище", 20, modifier = Modifier.weight(1f))
                Counter(WorldSymbol.Crystal, wallet.toString(), colors.accents[2], "Кристаллы воли, $wallet")
            }
            Gap(6)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Counter(WorldSymbol.Star, "$stars", colors.accents[3], "Звёзды целей, $stars", colors.sub)
                Counter(WorldSymbol.Trophy, "${j.trophies.size} / ${Zone.entries.size}", colors.accents[3],
                    "Трофеи, ${j.trophies.size} из ${Zone.entries.size}", colors.sub)
            }
        }
    }
}

@Composable
private fun WorldTabs(section: Int, change: (Int) -> Unit) {
    val options = listOf("Квесты", "Цели", "Награды", "Лавка")
    val widths = listOf(1.05f, .85f, 1.16f, .94f)
    BoxWithConstraints(Modifier.fillMaxWidth().background(colors.bg).padding(top = 12.dp, bottom = 4.dp)) {
        val scaledWidth = maxWidth.value / LocalDensity.current.fontScale
        val columns = if (scaledWidth >= 248) 4 else 2
        val font = if (scaledWidth < 289 && columns == 4) 13 else 14
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(lerp(colors.card, colors.track, .43f)).selectableGroup().padding(4.dp)) {
            repeat(options.size / columns) { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    repeat(columns) { col ->
                        val index = row * columns + col
                        val active = index == section
                        val shape = RoundedCornerShape(12.dp)
                        val selected = if (!active) Modifier else Modifier.shadow(2.dp, shape).background(colors.card, shape)
                        Box(Modifier.weight(if (columns == 4) widths[index] else 1f).fillMaxHeight()
                            .heightIn(min = 40.dp).then(selected).clip(shape)
                            .selectable(active, role = Role.Tab) { change(index) }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center) {
                            Label(options[index], font, if (active) colors.ink else colors.sub, bold = active, center = true)
                        }
                    }
                }
            }
        }
    }
}

private val skillIcons = listOf(WorldSymbol.Bolt, WorldSymbol.Book, WorldSymbol.Heart, WorldSymbol.Clock)
private val medalIcons = listOf(WorldSymbol.Bolt, WorldSymbol.Book, WorldSymbol.Streak, WorldSymbol.Plan, WorldSymbol.Moon)

@Composable
private fun QuestRow(m: Milestone, glyph: WorldSymbol, tint: Color) {
    val status = if (m.reached) "Получено" else "Награда"
    Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Tile(if (m.reached) WorldSymbol.Plan else glyph, tint)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(m.name, 16, modifier = Modifier.weight(1f))
                Counter(WorldSymbol.Crystal, m.prize.substringBefore(' '), colors.accents[2],
                    "$status, ${m.prize.substringBefore(' ')}", if (m.reached) colors.accent else colors.ink)
            }
            Gap(3)
            Label("${m.description}  ·  ${m.current} / ${m.target}", 13, colors.sub)
            Gap(10)
            ProgressStrip(m.current, m.target, tint)
        }
    }
}

@Composable
private fun QuestGroup(title: String, quests: List<Milestone>, weekly: Boolean) {
    SectionTitle(title, "${quests.count { it.reached }} из ${quests.size}")
    Panel {
        quests.forEachIndexed { i, m ->
            if (i > 0) Hairline(64)
            val skill = skills.indexOf(m.name)
            val glyph = when {
                skill >= 0 -> skillIcons[skill]
                !weekly -> WorldSymbol.Plan
                i == 0 -> WorldSymbol.Streak
                else -> WorldSymbol.Balance
            }
            val tint = when {
                skill >= 0 -> colors.accents[skill]
                !weekly -> colors.accent
                i == 0 -> colors.accents[3]
                else -> colors.accents[1]
            }
            QuestRow(m, glyph, tint)
        }
    }
}

@Composable
private fun MedalCard(m: Milestone, index: Int, unlocked: Boolean, active: Boolean, choose: () -> Unit) {
    val tint = colors.accents[index % colors.accents.size]
    Gap(10)
    Panel {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(medalIcons[index], tint)
                Column(Modifier.weight(1f)) {
                    Label(m.name, 17)
                    Label("${m.description}  ·  ${m.current} / ${m.target}", 13, colors.sub)
                }
                if (unlocked) WorldGlyph(WorldSymbol.Plan, colors.accent,
                    Modifier.size(23.dp).semantics { contentDescription = "Открыто" })
            }
            if (!unlocked) ProgressStrip(m.current, m.target, tint)
            Label("${m.prize}  ·  «${m.honor}»", 14, colors.sub)
            if (unlocked) Action(if (active) "Снять титул" else "Выбрать титул",
                active = active, size = 14, height = 44, onClick = choose)
        }
    }
}

@Composable
private fun GoalEditor(close: () -> Unit, create: (Goal) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val steps = remember(text) { text.lines().map { it.trim() }.filter { it.isNotEmpty() } }
    Gap(12)
    Label("Название", 15, bold = true)
    Gap(8)
    Input(name, "Изучить машинное обучение", 70, null, { name = it; error = null })
    Gap(16)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Этапы", 15, modifier = Modifier.weight(1f), bold = true)
        Label("${steps.size} / 30", 13, colors.sub)
    }
    Gap(4)
    Label("Каждый этап с новой строки, до 100 символов.", 14, colors.sub)
    Gap(8)
    Input(text, "Изучить Python\nРазобрать NumPy\nСделать проект", 3029, error,
        { text = it; error = null }, multiline = true)
    Gap(14)
    Action("Создать цель", primary = true) {
        error = when {
            name.isBlank() -> "Укажи название цели"
            steps.isEmpty() -> "Добавь хотя бы один этап"
            steps.size > 30 -> "У цели может быть до 30 этапов"
            steps.any { it.length > 100 } -> "Сократи этап №${steps.indexOfFirst { it.length > 100 } + 1} до 100 символов"
            else -> null
        }
        if (error == null) {
            create(Goal(name.trim(), steps))
            close()
        }
    }
    Gap(8)
    Action("Отмена", height = 46, onClick = close)
}

@Composable
private fun GoalCard(g: Goal, edit: (Goal?) -> Unit) {
    var confirm by rememberSaveable(g.id, g.complete) { mutableStateOf(false) }
    Gap(12)
    Panel {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Label(g.title, 18)
            Gap(6)
            Row {
                Label("Этапы  ·  ${g.done.size} из ${g.steps.size}", 14, colors.sub, Modifier.weight(1f))
                Label("${100 * g.done.size / g.steps.size}%", 14, colors.accent, bold = true)
            }
            Gap(9)
            ProgressStrip(g.done.size, g.steps.size, colors.accent)
        }
        g.steps.forEachIndexed { i, step ->
            val done = i in g.done
            val circle = if (done) Modifier.background(colors.accent, CircleShape)
                else Modifier.border(1.5.dp, colors.sub, CircleShape)
            Row(Modifier.fillMaxWidth().toggleable(done, enabled = !g.complete, role = Role.Checkbox) {
                edit(g.change(i))
            }.heightIn(min = 47.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(23.dp).then(circle)) {
                    if (done) LineIcon(Mark.CHECK, colors.bg, Modifier.padding(3.dp).fillMaxSize())
                }
                Label(step, 15, if (done) colors.sub else colors.ink, Modifier.weight(1f))
            }
        }
        if (g.complete) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                WorldGlyph(WorldSymbol.Star, colors.accents[3], Modifier.size(18.dp))
                Label("Звезда цели получена", 15, colors.accent)
            }
        }
        Hairline(16)
        val title = if (g.complete) "Скрыть" else "Удалить цель"
        if (confirm) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(if (g.complete) "Звезда останется в убежище." else "Прогресс всех этапов будет удалён.", 14)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("Отмена", Modifier.weight(1f), size = 14, height = 44) { confirm = false }
                    Action(title, Modifier.weight(1.2f), primary = true, size = 14, height = 44) {
                        confirm = false
                        edit(if (g.complete) g.copy(archived = true) else null)
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().clickable(role = Role.Button) { confirm = true }.heightIn(min = 46.dp),
                contentAlignment = Alignment.Center) {
                Label(title, 14, if (g.complete) colors.accent else colors.accents[0])
            }
        }
    }
}

@Composable
private fun Option(icon: WorldSymbol, title: String, tint: Color, value: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Switch, onValueChange = set)
        .heightIn(min = 56.dp).padding(horizontal = 15.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(icon, tint)
        Label(title, 15, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = null)
    }
}

@Composable
internal fun GameOptions(j: Journey, update: (Journey) -> Unit) {
    Label("Одиночная игра", 19)
    Gap(12)
    Panel {
        Option(WorldSymbol.Sound, "Звуки ударов", colors.accents[2], j.sound) { update(j.copy(sound = it)) }
        Hairline(65)
        Option(WorldSymbol.Music, "Музыка в бою", colors.accents[1], j.music) { update(j.copy(music = it)) }
        Hairline(65)
        Option(WorldSymbol.Haptic, "Вибрация", colors.accents[3], j.haptic) { update(j.copy(haptic = it)) }
        Hairline(65)
        Option(WorldSymbol.Shake, "Тряска экрана", colors.accents[0], j.shake) { update(j.copy(shake = it)) }
    }
    Gap(24)
}

@Composable
private fun ProductIcon(item: Goods) {
    when (item) {
        Goods.FOX, Goods.OWL -> {
            val image = remember(item) { petImage(item == Goods.FOX).asImageBitmap() }
            Image(image, null, Modifier.size(44.dp).background(colors.bg, RoundedCornerShape(13.dp))
                .padding(4.dp), filterQuality = FilterQuality.None)
        }
        Goods.PATH -> Tile(WorldSymbol.Bolt, colors.accents[3])
        Goods.ICE -> Tile(WorldSymbol.Crystal, colors.accents[2])
        Goods.FLAME -> Tile(WorldSymbol.Fire, colors.accents[0])
        Goods.RUG -> Tile(WorldSymbol.Rug, colors.accents[1])
        Goods.TREE -> Tile(WorldSymbol.Tree, colors.accent)
        Goods.NIGHT -> Tile(WorldSymbol.Moon, colors.accents[1])
        Goods.RONIN, Goods.ORACLE -> Unit
    }
}

@Composable
private fun Product(item: Goods, stage: Int, j: Journey, wallet: Int, save: (Journey) -> Unit) {
    val owned = item in j.bought
    val equipped = item in j.worn
    val id = when (item) { Goods.RONIN -> 7; Goods.ORACLE -> 8; else -> null }
    Gap(10)
    Panel {
        if (id != null) HeroScene(id, stage, Modifier.fillMaxWidth().height(134.dp))
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (id == null) ProductIcon(item)
                Column(Modifier.weight(1f)) {
                    Label(item.title, 17)
                    Gap(3)
                    Label(item.info, 14, colors.sub)
                }
            }
            when {
                owned && id != null -> Label("Открыто  ·  Выбери героя в настройках", 14, colors.accent)
                !owned && item.cost > wallet -> Label("Цена ${item.cost} ◆  ·  Не хватает ${item.cost - wallet} ◆",
                    14, colors.sub)
                else -> {
                    val action = when {
                        !owned -> "Купить  ·  ${item.cost} ◆"
                        equipped -> "Снять"
                        else -> "Включить"
                    }
                    Action(action, primary = !owned, size = 14, height = 44, active = if (owned) equipped else null) {
                        save(j.toggle(item, wallet))
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreHeader(l: Ledger, j: Journey, wallet: Int) {
    SectionTitle("Кристаллы воли", "$wallet ◆")
    Panel {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("Дела" to "+${l.base}", "Квесты" to "+${l.challenge}", "Покупки" to "−${j.spent}").forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(row.first, 14, colors.sub, Modifier.weight(1f))
                    Label(row.second, 14, colors.ink, bold = true)
                }
            }
            Hairline()
            Label("Каждые 10 XP дают 1 ◆. Правки в журнале меняют баланс. Купленные вещи остаются у тебя.",
                13, colors.sub)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.worldPage(
    l: Ledger, j: Journey, p: Progress, hero: Int, save: (Journey) -> Unit,
    scroll: LazyListState, section: Int, changeSection: (Int) -> Unit
) {
    val wallet = l.balance(j)
    item("camp") { Camp(j, p, hero, wallet) }
    stickyHeader(key = "world.sections") {
        WorldTabs(section) {
            changeSection(it)
            scroll.requestScrollToItem(0)
        }
    }
    when (section) {
        0 -> {
            item("world.today") {
                QuestGroup("Сегодня", remember(l) { l.daily(l.today) }, weekly = false)
                Gap(9)
                Label("Первый квест учитывает самый частый навык за последние 14 дней. Награды начисляются автоматически.",
                    13, colors.sub)
            }
            item("world.week") { QuestGroup("На этой неделе", remember(l) { l.weekly() }, weekly = true) }
            item("world.trophies") {
                SectionTitle("Трофеи", "${j.trophies.size} / ${Zone.entries.size}")
                Panel {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Label("Побеждай боссов в одиночном забеге. Их трофеи займут место на полке.", 14, colors.sub)
                        j.trophies.sortedBy { it.ordinal }.forEach { zone ->
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                WorldGlyph(WorldSymbol.Trophy, colors.accents[3], Modifier.size(19.dp))
                                Label(zone.bossName, 15)
                            }
                        }
                    }
                }
                SectionTitle("Как растёт убежище")
                Label("Сила открывает гантели, интеллект — книги и компьютер, выносливость — растения, дисциплина — светильники.",
                    14, colors.sub)
            }
        }
        1 -> {
            item("world.newGoal") {
                var adding by rememberSaveable { mutableStateOf(false) }
                if (adding) {
                    SectionTitle("Новая цель")
                    GoalEditor({ adding = false }) { save(j.copy(goals = listOf(it) + j.goals)) }
                } else {
                    SectionTitle("Мои цели")
                    Label("Цель даёт звезду после последнего этапа. Первые три звезды дают по 10% заряда способности в начале забега.",
                        14, colors.sub)
                    Gap(12)
                    Action("Новая цель", primary = true, icon = Mark.PLUS) {
                        adding = true
                        scroll.requestScrollToItem(1)
                    }
                }
            }
            val visible = j.goals.filterNot { it.archived }
            items(visible, key = { "goal.${it.id}" }, contentType = { "goal" }) { g ->
                GoalCard(g) { updated ->
                    save(j.copy(goals = j.goals.mapNotNull { if (it.id == g.id) updated else it }))
                }
            }
            if (visible.size < j.goals.size) item("world.archive") {
                Gap(12)
                Action("Показать скрытые цели  ·  ${j.goals.size - visible.size}", size = 14, height = 46) {
                    save(j.copy(goals = j.goals.map { it.copy(archived = false) }))
                }
            }
        }
        2 -> {
            item("world.achievements") {
                SectionTitle("Достижения", "${j.badges.size} из ${l.medals.size}")
                Label("Выбери титул для карточки героя. Рамка, фон и аура появятся автоматически. Титул «Человек слова» включает золотой облик.",
                    14, colors.sub)
                Gap(3)
            }
            itemsIndexed(l.medals, key = { i, _ -> "medal.$i" }, contentType = { _, _ -> "medal" }) { i, medal ->
                MedalCard(medal, i, i in j.badges, j.title == i) {
                    save(j.copy(title = if (j.title == i) -1 else i))
                }
            }
        }
        3 -> {
            item("world.balance") { StoreHeader(l, j, wallet) }
            items(Goods.entries, key = { "goods.${it.name}" }, contentType = { "product" }) { product ->
                when (product) {
                    Goods.RONIN -> SectionTitle("Герои")
                    Goods.PATH -> SectionTitle("Снаряжение и спутники")
                    Goods.RUG -> SectionTitle("Для убежища")
                    else -> Unit
                }
                Product(product, p.stage, j, wallet, save)
            }
        }
    }
}
