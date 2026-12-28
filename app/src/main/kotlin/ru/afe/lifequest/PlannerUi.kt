package ru.afe.lifequest

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import kotlinx.coroutines.delay

@Composable
internal fun clockMillis(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60000 - System.currentTimeMillis() % 60000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
internal fun DeadlineInput(due: Long, change: (Long) -> Unit) {
    val ctx = LocalContext.current
    val local = localDue(due)
    Gap(18)
    Label("Срок выполнения", 18)
    Gap(8)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(deadline(due).substringBeforeLast(" "), Modifier.weight(1.3f), size = 15) {
            DatePickerDialog(ctx, { _, y, m, d ->
                change(dueTime(LocalDateTime.of(LocalDate.of(y, m+1, d), local.toLocalTime())))
            }, local.year, local.monthValue-1, local.dayOfMonth).apply {
                datePicker.minDate = System.currentTimeMillis()
            }.show()
        }
        Action(deadline(due).substringAfterLast(" "), Modifier.weight(1f), size = 15) {
            TimePickerDialog(ctx, { _, h, m ->
                change(dueTime(local.withHour(h).withMinute(m)))
            }, local.hour, local.minute, true).show()
        }
    }
    Gap(10)
    Label("При выполнении укажи затраченное время. В срок +25% к базовому опыту, после срока −10%.", 14, colors.sub)
}

@Composable
internal fun DurationInput(minutes: Int, update: (Int) -> Unit) {
    val ctx = LocalContext.current
    Gap(18)
    Label("Затраченное время", 18)
    Gap(8)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(15, 30, 60).forEach { n ->
            Action("$n мин", Modifier.weight(1f), size = 14, height = 46, active = minutes == n) { update(n) }
        }
        Action("Своё", Modifier.weight(1f), size = 14, height = 46, active = minutes !in listOf(15,30,60)) {
            TimePickerDialog(ctx, { _, h, m -> update(60*h+m) },
                (minutes/60).coerceAtMost(23), minutes%60, true).apply { setTitle("Длительность · часы и минуты") }.show()
        }
    }
}

@Composable
internal fun PlanHeader(add: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Label("План на день", 21, modifier = Modifier.weight(1f))
        Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(16.dp))
            .semantics { contentDescription = "Добавить задачу" }.clickable(role=Role.Button,onClick=add)
            .padding(start=10.dp,end=5.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            LineIcon(Mark.PLUS,colors.accent,Modifier.size(18.dp))
            Label("Задача",16,colors.accent)
        }
    }
}

@Composable
internal fun EmptyPlan() {
    Row(Modifier.padding(top=6.dp).fillMaxWidth().background(colors.card,RoundedCornerShape(20.dp))
        .padding(16.dp),horizontalArrangement=Arrangement.spacedBy(13.dp),verticalAlignment=Alignment.CenterVertically) {
        LineIcon(Mark.PLAN,colors.accent,Modifier.size(46.dp)
            .background(colors.accent.copy(alpha=.09f),RoundedCornerShape(14.dp)).padding(10.dp))
        Column(Modifier.weight(1f)) {
            Label("День свободен", 17)
            Gap(4)
            Label("Составь план и получай на 25% больше опыта за задачи в срок.", 14, colors.sub)
        }
    }
}

@Composable
internal fun PlanRow(plan: Plan, complete: () -> Unit, edit: () -> Unit, remove: () -> Unit,
                     toggle: () -> Unit, reset: () -> Unit, skip: () -> Unit) {
    var expanded by rememberSaveable(plan.id) { mutableStateOf(false) }
    var confirm by rememberSaveable(plan.id) { mutableIntStateOf(0) }
    val now = clockMillis()
    val late = now > plan.due
    val repeats = plan.repeat != RepeatRule.ONCE
    val tint = colors.accents[plan.skill]
    val shape = RoundedCornerShape(21.dp)
    Column(Modifier.padding(top = 7.dp, bottom=5.dp).fillMaxWidth()
        .graphicsLayer {
            this.shape = shape
            clip = true
            // Very tall descriptions should stay tiled by the renderer.
            if (size.height < 500.dp.toPx()) compositingStrategy = CompositingStrategy.Offscreen
        }.background(colors.card)
        .border(.8.dp,colors.hairline,shape).padding(start=16.dp,end=16.dp,top=10.dp,bottom=14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(8.dp).background(tint,CircleShape))
                Label(skills[plan.skill],13,tint,bold=true)
                Label(difficulty[plan.effort],13,colors.sub)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(role=Role.Button) { expanded=!expanded;confirm=0 }
                .semantics { contentDescription = "Действия с задачей"; stateDescription=if(expanded)"Открыто" else "Закрыто" },
                contentAlignment=Alignment.Center) {
                LineIcon(if(expanded) Mark.CLOSE else Mark.MORE,colors.sub)
            }
        }
        Column(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel="Изменить задачу",onClick=edit)) {
            Label(plan.task,19)
            if (plan.description.isNotBlank()) {
                Gap(4)
                Label(plan.description,15,colors.sub,lines=21)
            }
            Gap(9)
            val dateColor=if(late) colors.accents[0] else colors.sub
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                LineIcon(Mark.CLOCK,dateColor,Modifier.size(15.dp))
                Label((if(late) "Просрочено · " else "")+deadline(plan.due,now),13,dateColor)
            }
            if(repeats) {
                Gap(5)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    LineIcon(Mark.REPEAT,colors.sub,Modifier.size(15.dp))
                    Label(plan.repeat.title,13,colors.sub)
                }
            }
        }
        Gap(13)
        if(confirm!=0) {
            val message=when(confirm) {
                1 -> if(repeats) "Удалить задачу и все повторы?" else "Удалить задачу?"
                2 -> "Сбросить время на секундомере?"
                else -> "Пропустить без XP? Следующий срок — "+(plan.following(now)?.let {deadline(it.due,now)} ?: "—")
            }
            Label(message,15,bold=true)
            Gap(10)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Action("Отмена",Modifier.weight(1f),height=44,size=14) { confirm=0 }
                Action(when(confirm){1->"Удалить";2->"Сбросить";else->"Пропустить"},
                    Modifier.weight(1f),height=44,size=14,active=true,accent=colors.accents[0]) {
                    val action=when(confirm){1->remove;2->reset;else->skip}
                    expanded=false;confirm=0;action()
                }
            }
        } else {
            if(expanded) {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Action("Изменить",Modifier.weight(1f),height=44,size=14,onClick=edit)
                    if(repeats) Action("Пропустить",Modifier.weight(1.2f),height=44,size=14) { confirm=3 }
                    Action("Убрать",Modifier.weight(.88f),height=44,size=14) { confirm=1 }
                }
                Gap(10)
            }
            TimerRow(plan,toggle,{ confirm=2 })
            Gap(9)
            Action(if(late) "Выполнить  −10%" else "Выполнить  +25%",Modifier.fillMaxWidth(),
                active=true, height=46,size=15,icon=Mark.CHECK,onClick=complete)
        }
    }
}

@Composable
internal fun RepeatInput(rule: RepeatRule, change: (RepeatRule) -> Unit) {
    Gap(18)
    Label("Повторение", 18)
    RepeatRule.entries.chunked(2).forEach { pair ->
        Gap(8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { value ->
                Action(value.title, Modifier.weight(1f), size = 14, height = 46, active = rule == value) { change(value) }
            }
        }
    }
    if (rule != RepeatRule.ONCE) {
        Gap(8)
        Label("После выполнения или пропуска следующая задача появится автоматически.", 14, colors.sub)
    }
}

@Composable
private fun TimerRow(plan: Plan, toggle: () -> Unit, reset: () -> Unit) {
    var now by remember(plan) { mutableLongStateOf(System.currentTimeMillis()) }
    if (plan.started > 0L) LaunchedEffect(plan) {
        while (plan.spent(now) < TIMER_LIMIT) {
            delay(1000L - plan.spent(now) % 1000L)
            now = System.currentTimeMillis()
        }
    }
    val ms = plan.spent(now)
    val sec = ms / 1000
    val full = ms == TIMER_LIMIT
    val running = plan.started > 0L && !full
    val tint = if (running) colors.accent else colors.ink
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(colors.bg)
        .padding(start = 12.dp, end = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(if (ms == 0L && !running) "Секундомер" else
            "%02d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60), 15, tint, Modifier.weight(1f), bold = true)
        if (ms > 0L && !running) Box(Modifier.size(46.dp).clickable(role = Role.Button,
            onClickLabel = "Сбросить секундомер", onClick = reset), contentAlignment = Alignment.Center) {
            LineIcon(Mark.RESET, colors.sub,Modifier.size(19.dp))
        }
        if (!full) Box(Modifier.widthIn(max=142.dp).heightIn(min = 46.dp).clickable(role = Role.Button, onClick = toggle)
            .padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                LineIcon(if(running) Mark.PAUSE else Mark.PLAY,colors.accent,Modifier.size(15.dp))
                Label(when {
                    running -> "Пауза"
                    ms > 0 -> "Продолжить"
                    else -> "Старт"
                }, 14, colors.accent, bold = true)
            }
        }
    }
}
