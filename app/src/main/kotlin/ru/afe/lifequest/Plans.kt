package ru.afe.lifequest

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.widget.RemoteViews
import org.json.JSONArray
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

internal val rates = listOf(8, 16, 24)
internal val difficulty = listOf("Легко", "Средне", "Сложно")
internal enum class RepeatRule(val title: String) {
    ONCE("Один раз"), DAILY("Каждый день"), WORKDAYS("По будням"), WEEKLY("Раз в неделю")
}

internal const val TIMER_LIMIT = 86_400_000L
internal data class Plan(val task: String, val skill: Int, val effort: Int, val due: Long,
                         val id: String = UUID.randomUUID().toString(), val description: String = "",
                         val repeat: RepeatRule = RepeatRule.ONCE, val elapsed: Long = 0L,
                         val started: Long = 0L) {
    fun spent(now: Long): Long {
        val interval = if (started > 0 && now > started) (now - started).coerceAtMost(TIMER_LIMIT) else 0L
        return (elapsed + interval).coerceIn(0L, TIMER_LIMIT)
    }

    fun paused(now: Long) = copy(elapsed = spent(now), started = 0)
    fun duration() = if (elapsed <= 0L) 30 else ((elapsed + 30000) / 60000).toInt().coerceIn(1, 1440)

    // Work with local calendar dates so a scheduled hour survives offset changes.
    fun following(now: Long, zone: ZoneId = ZoneId.systemDefault()): Plan? {
        if (repeat == RepeatRule.ONCE) return null
        val original = Instant.ofEpochMilli(due).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var day = maxOf(today, original.toLocalDate()).plusDays(1)
        when (repeat) {
            RepeatRule.WEEKLY -> day = day.with(java.time.temporal.TemporalAdjusters.nextOrSame(original.dayOfWeek))
            RepeatRule.WORKDAYS -> while (day.dayOfWeek.value > 5) day = day.plusDays(1)
            else -> Unit
        }
        return copy(id = UUID.randomUUID().toString(),
            due = day.atTime(original.toLocalTime()).atZone(zone).toInstant().toEpochMilli(),
            started = 0, elapsed = 0)
    }
}

internal fun List<Plan>.switchTimer(id: String, now: Long): List<Plan> {
    val target = firstOrNull { it.id == id } ?: return this
    return map { plan ->
        when {
            plan.started > 0 -> plan.paused(now)
            plan == target && plan.elapsed < TIMER_LIMIT -> plan.copy(started = now)
            else -> plan
        }
    }
}

internal fun List<Plan>.afterCompletion(done: Plan, now: Long): List<Plan> {
    if (done !in this) return this
    val next = done.following(now)
    return (filterNot { it.id == done.id } + listOfNotNull(next)).sortedBy { it.due }
}

internal fun earned(task: String, skill: Int, effort: Int, minutes: Int, now: Long, due: Long?): Entry {
    require(minutes in 1..1440)
    val base = (minutes * rates[effort] / 60.0).roundToInt().coerceAtLeast(1)
    val bonus = when {
        due == null -> 0
        now <= due -> (base * .25).roundToInt().coerceAtLeast(1)
        else -> (base * .90).roundToInt().coerceAtLeast(1) - base
    }
    return Entry(task, skill, base + bonus, now, minutes, effort, bonus, late = due != null && now > due)
}

internal object Plans {
    fun encode(plans: List<Plan>) = JSONArray().apply {
        plans.forEach { put(JSONArray().put(it.task).put(it.skill).put(it.effort).put(it.due).put(it.id).put(it.description)
            .put(it.repeat.name).put(it.elapsed).put(it.started)) }
    }.toString()

    fun decodeSafe(raw: String): DecodeOutcome<List<Plan>> {
        val rows = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return DecodeOutcome.Corrupted(raw, e.message ?: "Некорректный JSON")
        }
        val list = ArrayList<Plan>(rows.length())
        val ids = mutableSetOf<String>()
        var running = false
        for (index in 0 until rows.length()) {
            val row = rows.optJSONArray(index)
                ?: return DecodeOutcome.Corrupted(raw, "Элемент #$index не является массивом")
            if (row.length() < 5) {
                return DecodeOutcome.Corrupted(raw, "Недостаточно полей в задаче #$index")
            }
            val task = row.optString(0, "")
            val skill = row.optInt(1, -1)
            val effort = row.optInt(2, -1)
            val due = row.optLong(3, Long.MIN_VALUE)
            val id = row.optString(4, "")
            val rule = RepeatRule.entries.find { it.name == row.optString(6, "ONCE") }
            val elapsed = row.optLong(7, 0L)
            val started = row.optLong(8, 0L)
            if (rule == null || !ids.add(id) || elapsed !in 0..TIMER_LIMIT || started < 0 ||
                (started > 0 && running) || task.isBlank() || skill !in skills.indices || effort !in difficulty.indices ||
                due == Long.MIN_VALUE || id.isBlank()
            ) {
                return DecodeOutcome.Corrupted(raw, "Некорректные значения в задаче #$index")
            }
            if (started > 0) running = true
            list.add(Plan(task, skill, effort, due, id, row.optString(5, ""), rule, elapsed, started))
        }
        return DecodeOutcome.Valid(list.sortedBy { it.due })
    }

    fun decode(raw: String): List<Plan> = when (val outcome = decodeSafe(raw)) {
        is DecodeOutcome.Valid -> outcome.data
        is DecodeOutcome.Corrupted -> emptyList()
    }
}

internal fun localDue(due: Long): LocalDateTime =
    Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDateTime()

internal fun dueTime(date: LocalDateTime): Long =
    date.withSecond(59).withNano(999_000_000).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun deadline(due: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val local = localDue(due)
    val today = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val format = if (local.toLocalDate() == today) "'Сегодня' HH:mm" else "dd.MM.yy HH:mm"
    return local.format(DateTimeFormatter.ofPattern(format))
}

class PlanWidget : AppWidgetProvider() {
    companion object {
        const val ADD = "ru.afe.lifequest.ADD_PLAN"
        const val OPEN = "ru.afe.lifequest.OPEN_PLAN"

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PlanWidget::class.java))
            if (ids.isNotEmpty()) PlanWidget().onUpdate(context, manager, ids)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = ProgressStore(context.getSharedPreferences("hero", Context.MODE_PRIVATE))
        val plans = store.plans()
        val next = plans.firstOrNull { it.started > 0 } ?: plans.firstOrNull()
        val now = System.currentTimeMillis()
        val late = next != null && now > next.due
        fun launch(action: String, code: Int) = PendingIntent.getActivity(context, code,
            Intent(context, MainActivity::class.java).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val views = RemoteViews(context.packageName, R.layout.day_plan).apply {
            setTextViewText(R.id.next_task, next?.task ?: context.getString(R.string.widget_plan))
            val dueText = when {
                store.plansCorrupted -> "Ошибка данных задач"
                next == null -> context.getString(R.string.widget_empty)
                next.started > 0 -> "▶  Секундомер  ·  ${deadline(next.due, now)}"
                late -> "Просрочено · ${deadline(next.due, now)} · Всего ${plans.size}"
                else -> "${deadline(next.due, now)}  ·  Всего ${plans.size}"
            }
            setTextViewText(R.id.due, dueText)
            setTextColor(R.id.due, if (late || store.plansCorrupted) 0xFFFF957F.toInt() else 0xFFBCC4D8.toInt())
            setOnClickPendingIntent(R.id.open_plan, launch(OPEN, 1))
            setOnClickPendingIntent(R.id.add_plan, launch(ADD, 2))
        }
        manager.updateAppWidget(ids, views)
    }
}
