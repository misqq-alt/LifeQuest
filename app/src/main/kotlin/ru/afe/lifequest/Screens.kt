package ru.afe.lifequest

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
private fun Preview(hero: Int, stage: Int, height: Int, sequence: Int = 0) {
    Gap(20)
    HeroScene(hero, stage, Modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(22.dp)),
        preview = sequence)
}

@Composable
private fun Paragraph(text: String, gap: Int) {
    Gap(gap)
    Label(text, 15, colors.sub, lines = 21)
}

@Composable
internal fun Welcome(next: () -> Unit) {
    Preview(0, 0, 232)
    Gap(24)
    Label("Твои дела — опыт героя", 26)
    Paragraph("Записывай то, что сделал за день. Тренировка развивает силу, учёба — интеллект, а прогулка — выносливость.", 12)
    Paragraph("За каждое дело ты получаешь опыт. Каждые 100 XP повышают уровень героя.", 12)
    Gap(28)
    Action("Продолжить  →", primary = true, onClick = next)
}

@Composable
internal fun NameStep(hero: Int, stage: Int, name: String, editing: Boolean, update: (String) -> Unit, next: () -> Unit) {
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    fun proceed() {
        if (name.isBlank()) error = "Введи имя" else next()
    }
    Preview(hero, stage, 172)
    Gap(24)
    Label(if (editing) "Изменить ник" else "Как тебя называть?", 24)
    Gap(14)
    Input(name, "Введи имя", 18, error, { error = null; update(it) }, ::proceed)
    Paragraph(if (editing) "До 18 символов. Этот ник увидят друзья в лобби."
        else "До 18 символов. Имя и героя можно изменить в любой момент.", 10)
    Gap(24)
    Action(if (editing) "Сохранить ник" else "Выбрать героя  →", primary = true, onClick = ::proceed)
}

@Composable
internal fun Choose(
    hero: Int, earned: Int, ready: Boolean, world: Journey, onSelect: (Int) -> Unit,
    onPreview: () -> Unit, onConfirm: () -> Unit
) {
    var stage by rememberSaveable(hero) { mutableIntStateOf(earned) }
    var sequence by remember(hero) { mutableIntStateOf(0) }
    Preview(hero, stage, 208, sequence)
    Gap(16)
    Label(heroNames.getValue(hero), 25, modifier = Modifier.fillMaxWidth(), center = true)
    Gap(4)
    Label("${places.getValue(hero)}  ·  ${heroSpec(hero).attackTitle(stage)}", 15, colors.sub, Modifier.fillMaxWidth(), center = true)
    Gap(20)
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        heroNames.keys.filter { world.unlocked(it) }.forEach { id ->
            val shape = RoundedCornerShape(14.dp)
            val border = if (hero == id) Modifier.border(2.dp, colors.accent, shape) else Modifier
            HeroScene(id, earned, Modifier.weight(1f).height(70.dp).clip(shape).background(colors.card)
                .then(border).semantics { selected = hero == id }.clickable {
                    stage = earned
                    sequence = 0
                    onSelect(id)
                }, portrait = true)
        }
    }
    val forms = formsFor(hero)
    Column {
        Gap(16)
        if (!world.unlocked(7) || !world.unlocked(8)) { Label("Новые герои доступны во вкладке «Мир»", 13, colors.sub); Gap(10) }
        Label("Формы героя  ·  предпросмотр", 16)
        Gap(10)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            forms.forEachIndexed { index, form ->
                Action("$form\nУр. ${thresholds[index]}", Modifier.weight(1f), size = 13, active = index == stage) {
                    stage = index
                    sequence++
                    onPreview()
                }
            }
        }
        Paragraph(when(hero) {
            7 -> listOf("Рубит мечом перед собой.","Круговой удар катаной замедляет цель.","Вращает клинок, задевая всех вокруг.")[stage]
            8 -> listOf("Звёздный свет переходит от врага к врагу.","Рассыпает три искры за раз.","Звезда пробивает противников насквозь.")[stage]
            else -> heroSpec(hero).weapons[stage].description
        }, 8)
        Paragraph("Твоя форма — ${forms[earned]}. Нажми на любую стадию, чтобы посмотреть её.", 10)
    }
    Gap(22)
    Action(if (ready) "Сохранить" else "Начать игру", primary = true, onClick = onConfirm)
}

internal data class Shortcut(val task: String, val skill: Int, val effort: Int = 1) {
    val key = task.trim().lowercase().let { if (it == "тренировка в зале") "зал" else it }
    val title = if (key == "зал") "Зал" else task
}

internal fun shortcuts(entries: List<Entry>, plans: List<Plan>, taps: (String) -> Int): List<Shortcut> {
    val choices = linkedMapOf<String, Shortcut>()
    val uses = mutableMapOf<String, Int>()
    fun add(item: Shortcut, count: Boolean = true) {
        choices[item.key] = item
        if (count) uses[item.key] = (uses[item.key] ?: 0) + 1
    }
    listOf("Тренировка в зале", "Учёба", "Прогулка", "Уборка").forEachIndexed { i, title ->
        add(Shortcut(title, i), false)
    }
    entries.forEach { add(Shortcut(it.task, it.skill, if (it.minutes > 0) it.effort else 1)) }
    plans.forEach { add(Shortcut(it.task, it.skill, it.effort)) }
    return choices.values.sortedWith(compareByDescending<Shortcut> { taps(it.key) }
        .thenByDescending { uses[it.key] ?: 0 })
}

@Composable
internal fun Record(
    planning: Boolean,
    plan: Plan? = null,
    editPlan: Plan? = null,
    editEntry: Entry? = null,
    history: List<Shortcut>,
    tap: (String) -> Unit,
    schedule: (Plan) -> Unit,
    save: (Entry) -> Unit
) {
    var task by rememberSaveable { mutableStateOf(plan?.task ?: editPlan?.task ?: editEntry?.task ?: "") }
    var skill by rememberSaveable { mutableIntStateOf(plan?.skill ?: editPlan?.skill ?: editEntry?.skill ?: 0) }
    var effort by rememberSaveable { mutableIntStateOf(plan?.effort ?: editPlan?.effort ?: editEntry?.effort ?: 1) }
    var description by rememberSaveable { mutableStateOf(plan?.description ?: editPlan?.description ?: editEntry?.description ?: "") }
    var minutes by rememberSaveable { mutableIntStateOf(editEntry?.minutes ?: plan?.duration() ?: 30) }
    var repeat by rememberSaveable { mutableStateOf(editPlan?.repeat ?: RepeatRule.ONCE) }
    var due by rememberSaveable { mutableLongStateOf(editPlan?.due ?: dueTime(java.time.LocalDate.now().atTime(23,59))) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Gap(22)
    if (plan != null) {
        Label(task, 21)
        Gap(8)
        Label("${skills[skill]}  ·  ${difficulty[effort]}  ·  ${rates[effort]} XP/ч", 15, colors.sub)
        Label("Срок  ·  ${deadline(plan.due)}", 15, colors.sub)
    } else {
        val heading = when {
            editPlan != null -> "Название задачи"
            editEntry != null -> "Название дела"
            planning -> "Что запланировать?"
            else -> "Что удалось сделать?"
        }
        Label(heading, 20)
        Gap(10)
        Input(task, "Например, прочитать главу", 70, null, { error = null; task = it })
        Gap(10)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it.key }) { item ->
                ShortcutChip(item, task.equals(item.task, ignoreCase = true)) {
                    task = item.task
                    skill = item.skill
                    effort = item.effort
                    tap(item.key)
                    error = null
                }
            }
        }
        Gap(18)
        Label("Характеристика", 18)
        skills.indices.chunked(2).forEach { pair ->
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { i ->
                    Action(skills[i], Modifier.weight(1f), size = 15, height = 48, active = skill == i,
                        accent = colors.accents[i]) { skill = i }
                }
            }
        }
        Gap(18)
        Label("Сложность", 18)
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            difficulty.forEachIndexed { i, text ->
                Action("$text\n${rates[i]} XP/ч", Modifier.weight(1f), size = 14, height = 62,
                    active = effort == i) { effort = i }
            }
        }
    }
    val now = clockMillis()
    val preview = when {
        planning -> null
        editEntry != null -> recalculateEntry(editEntry, task, skill, effort, minutes, description)
        minutes > 0 -> earned(task, skill, effort, minutes, now, plan?.due)
        else -> null
    }
    Gap(18)
    Label(if (planning) "Описание задачи" else "Описание", 18)
    Gap(8)
    Input(description, if (planning) "Что нужно сделать? (необязательно)" else "Что именно сделал? (необязательно)",
        1000, null, { description = it }, multiline = true)
    if (planning) {
        DeadlineInput(due) { due = it; error = null }
        RepeatInput(repeat) { repeat = it; error = null }
    }
    else {
        if (plan != null && plan.elapsed > 0) Paragraph("По секундомеру — ${plan.duration()} мин. Можно поправить перед записью.", 12)
        DurationInput(minutes) { minutes = it; error = null }
        Gap(10)
        if (editEntry != null && minutes == 0) {
            Label("Архивная запись · сохранит ${editEntry.points} XP (укажи время для пересчёта)", 14, colors.sub)
        } else {
            val bonus = preview?.bonus ?: 0
            val extra = when {
                editEntry != null && bonus > 0 -> "  +  $bonus XP за план"
                editEntry != null && editEntry.late -> "  ·  просрочено −10%"
                plan == null -> ""
                now > plan.due -> "  ·  просрочено −10%"
                else -> "  +  $bonus XP за план"
            }
            Label("${minutes/60} ч ${minutes%60} мин  ·  ${(preview?.points ?: 0) - bonus} XP$extra", 14, colors.sub)
        }
    }
    Gap(14)
    error?.let { Label(it, 14, colors.accents[0]); Gap(8) }
    val actionTitle = when {
        editPlan != null -> "Сохранить задачу"
        planning -> "Добавить в план"
        editEntry != null -> "Сохранить  ·  +${preview?.points ?: editEntry.points} XP"
        else -> "Записать  ·  +${preview?.points ?: 0} XP"
    }
    Action(actionTitle, primary = true) {
        val timestamp = System.currentTimeMillis()
        when {
            task.isBlank() -> error = "Введи дело или выбери пример"
            planning && editPlan == null && due < timestamp -> error = "Выбери будущий срок"
            planning && editPlan != null && due != editPlan.due && due < timestamp -> error = "Выбери будущий срок"
            planning && repeat == RepeatRule.WORKDAYS && localDue(due).dayOfWeek.value > 5 ->
                error = "Для повтора по будням выбери первый срок с понедельника по пятницу"
            planning -> schedule(
                if (editPlan != null) editPlan.copy(task = task.trim(), skill = skill, effort = effort, due = due, description = description.trim(), repeat = repeat)
                else Plan(task.trim(), skill, effort, due, description = description.trim(), repeat = repeat)
            )
            editEntry != null && editEntry.minutes > 0 && minutes == 0 -> error = "Укажи хотя бы минуту"
            editEntry == null && minutes == 0 -> error = "Укажи хотя бы минуту"
            editEntry != null -> save(recalculateEntry(editEntry, task.trim(), skill, effort, minutes, description.trim()))
            else -> save(earned(task.trim(), skill, effort, minutes, timestamp, plan?.due).copy(description = description.trim()))
        }
    }
}

@Composable
private fun ShortcutChip(item: Shortcut, active: Boolean, onClick: () -> Unit) {
    val tint = colors.accents[item.skill]
    val shape = RoundedCornerShape(50)
    Box(Modifier.heightIn(min = 48.dp).clip(shape)
        .semantics { selected = active }
        .clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 240.dp).clip(shape)
            .background(if (active) tint.copy(alpha = .13f) else colors.card)
            .border(1.dp, if (active) tint else colors.track.copy(alpha = .65f), shape)
            .padding(horizontal = 15.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(tint, shape))
            Text(item.title, color = if (active) tint else colors.ink, fontWeight = FontWeight.Medium,
                fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
