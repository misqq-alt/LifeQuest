package ru.afe.lifequest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

internal data class StreakStats(
    val current: Int,
    val best: Int,
    val activeToday: Boolean,
    val totalActiveDays: Int
)

internal enum class PeriodKind(val days: Int, val title: String) {
    WEEK(7, "7 дней"),
    MONTH(30, "30 дней")
}

internal class DayBucket(
    val date: LocalDate,
    val bySkill: IntArray,
    val totalXp: Int,
    val count: Int,
    val minutes: Int
)

internal class PeriodStats(
    val kind: PeriodKind,
    val days: List<DayBucket>,
    val totalXp: Int,
    val skillXp: IntArray,
    val skillCounts: IntArray,
    val skillMinutes: IntArray,
    val totalCount: Int,
    val totalMinutes: Int,
    val activeDays: Int,
    val avgPerDay: Int
)

internal fun calculateStreak(
    entries: List<Entry>,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): StreakStats {
    if (entries.isEmpty()) return StreakStats(0, 0, activeToday = false, totalActiveDays = 0)
    val activeDates = HashSet<LocalDate>(entries.size)
    for (entry in entries) {
        activeDates.add(Instant.ofEpochMilli(entry.time).atZone(zone).toLocalDate())
    }
    return streakByDate(activeDates, today)
}

internal fun streakByDate(activeDates: Set<LocalDate>, today: LocalDate): StreakStats {
    val activeToday = today in activeDates
    var current = 0
    var cursor = if (activeToday) today else today.minusDays(1)
    while (cursor in activeDates) {
        current++
        cursor = cursor.minusDays(1)
    }

    val sorted = activeDates.sorted()
    var best = 0
    var run = 0
    var prev: LocalDate? = null
    for (d in sorted) {
        run = if (prev != null && d == prev.plusDays(1)) run + 1 else 1
        if (run > best) best = run
        prev = d
    }
    return StreakStats(current, best, activeToday, activeDates.size)
}

internal fun calculatePeriodStats(
    entries: List<Entry>,
    kind: PeriodKind,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): PeriodStats {
    val start = today.minusDays((kind.days - 1).toLong())
    val byDate = HashMap<LocalDate, MutableList<Entry>>()
    val skillXp = IntArray(skills.size)
    val skillCounts = IntArray(skills.size)
    val skillMinutes = IntArray(skills.size)
    var totalXp = 0
    var totalCount = 0
    var totalMinutes = 0

    for (entry in entries) {
        val date = Instant.ofEpochMilli(entry.time).atZone(zone).toLocalDate()
        if (date.isBefore(start) || date.isAfter(today)) continue
        byDate.getOrPut(date) { mutableListOf() }.add(entry)
        val s = entry.skill.coerceIn(0, skills.lastIndex)
        skillXp[s] += entry.points
        skillCounts[s]++
        skillMinutes[s] += entry.minutes
        totalXp += entry.points
        totalCount++
        totalMinutes += entry.minutes
    }

    val buckets = ArrayList<DayBucket>(kind.days)
    var activeDays = 0
    for (offset in 0 until kind.days) {
        val date = start.plusDays(offset.toLong())
        val dayEntries = byDate[date]
        val daySkills = IntArray(skills.size)
        var dayXp = 0
        var dayMinutes = 0
        val dayCount = dayEntries?.size ?: 0
        if (dayEntries != null) {
            activeDays++
            for (entry in dayEntries) {
                val s = entry.skill.coerceIn(0, skills.lastIndex)
                daySkills[s] += entry.points
                dayXp += entry.points
                dayMinutes += entry.minutes
            }
        }
        buckets.add(DayBucket(date, daySkills, dayXp, dayCount, dayMinutes))
    }

    val avg = (totalXp.toFloat() / kind.days).roundToInt()
    return PeriodStats(
        kind = kind,
        days = buckets,
        totalXp = totalXp,
        skillXp = skillXp,
        skillCounts = skillCounts,
        skillMinutes = skillMinutes,
        totalCount = totalCount,
        totalMinutes = totalMinutes,
        activeDays = activeDays,
        avgPerDay = avg
    )
}

private val shortDayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("ru"))
private val weekdayNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

private fun formatMinutes(minutes: Int): String = when {
    minutes <= 0 -> "0 мин"
    minutes < 60 -> "$minutes мин"
    minutes % 60 == 0 -> "${minutes / 60} ч"
    else -> "${minutes / 60} ч ${minutes % 60} м"
}

internal fun LazyListScope.statistics(progress: Progress) {
    item(key = "stats_content") {
        val zone = ZoneId.systemDefault()
        val nowMillis = clockMillis()
        val today = remember(nowMillis) {
            Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        }
        val streak = remember(progress.entries, today) {
            calculateStreak(progress.entries, today, zone)
        }
        var period by rememberSaveable { mutableStateOf(PeriodKind.WEEK) }
        val stats = remember(progress.entries, period, today) {
            calculatePeriodStats(progress.entries, period, today, zone)
        }
        val weekBuckets = remember(progress.entries, today) {
            calculatePeriodStats(progress.entries, PeriodKind.WEEK, today, zone).days
        }

        Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Статистика", 21, modifier = Modifier.weight(1f))
                Label("Активных дней: ${streak.totalActiveDays}", 13, colors.sub)
            }
            Gap(14)

            StreakCard(streak, weekBuckets)
            Gap(16)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PeriodKind.entries.forEach { kind ->
                    Action(
                        title = kind.title,
                        modifier = Modifier.weight(1f),
                        size = 14,
                        height = 46,
                        active = period == kind
                    ) { period = kind }
                }
            }
            Gap(14)

            PeriodSummaryGrid(stats)
            Gap(14)

            ActivityChartCard(stats)
            Gap(14)

            SkillBreakdownCard(stats)
        }
    }
}

@Composable
private fun StreakCard(streak: StreakStats, last7Days: List<DayBucket>) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Серия активности", 14, colors.sub)
                Gap(4)
                val unit = when {
                    streak.current % 10 == 1 && streak.current % 100 != 11 -> "день подряд"
                    streak.current % 10 in 2..4 && streak.current % 100 !in 12..14 -> "дня подряд"
                    else -> "дней подряд"
                }
                Label("${streak.current} $unit", 22, colors.accent)
            }
            Column(horizontalAlignment = Alignment.End) {
                Label("Рекорд", 12, colors.sub)
                Gap(2)
                Label("${streak.best} дн.", 17, colors.ink)
            }
        }
        Gap(10)
        val hint = when {
            streak.activeToday -> "Сегодня уже есть запись — серия в безопасности."
            streak.current > 0 -> "Запиши хотя бы одно дело сегодня, чтобы не потерять серию."
            else -> "Запиши первое дело сегодня и начни новую серию."
        }
        Label(hint, 13, colors.sub)
        Gap(14)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            last7Days.forEach { day ->
                val active = day.count > 0
                val dayTitle = weekdayNames[day.date.dayOfWeek.value - 1]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .background(if (active) colors.accent else colors.track.copy(alpha = .5f))
                            .border(
                                1.dp,
                                if (active) colors.accent else colors.track,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Label(
                            if (active) "✓" else "·",
                            13,
                            if (active) colors.buttonText else colors.sub,
                            bold = true
                        )
                    }
                    Gap(5)
                    Label(dayTitle, 11, if (active) colors.ink else colors.sub)
                }
            }
        }
    }
}

@Composable
private fun PeriodSummaryGrid(stats: PeriodStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Опыт за период", "+${stats.totalXp} XP", Modifier.weight(1f), colors.accent)
            MetricTile("Выполнено дел", "${stats.totalCount}", Modifier.weight(1f), colors.ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Затрачено времени", formatMinutes(stats.totalMinutes), Modifier.weight(1f), colors.ink)
            MetricTile("В среднем в день", "${stats.avgPerDay} XP", Modifier.weight(1f), colors.ink)
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier, valueColor: Color) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(colors.card).padding(14.dp)
    ) {
        Label(label, 12, colors.sub)
        Gap(4)
        Label(value, 18, valueColor)
    }
}

@Composable
private fun ActivityChartCard(stats: PeriodStats) {
    var selectedIndex by remember(stats.kind, stats.days.size) {
        mutableIntStateOf(stats.days.indexOfLast { it.totalXp > 0 }.let { if (it >= 0) it else stats.days.lastIndex })
    }
    val maxDayXp = remember(stats) { max(10, stats.days.maxOfOrNull { it.totalXp } ?: 10) }
    val track = colors.track
    val accents = colors.accents
    val accent = colors.accent

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Активность по дням", 17, modifier = Modifier.weight(1f))
            Label("макс. $maxDayXp XP", 12, colors.sub)
        }
        Gap(14)

        Box(Modifier.fillMaxWidth().height(152.dp)) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(stats) {
                    detectTapGestures { offset ->
                        val count = stats.days.size
                        if (count > 0 && size.width > 0) {
                            val idx = ((offset.x / size.width) * count).toInt().coerceIn(0, count - 1)
                            selectedIndex = idx
                        }
                    }
                }
            ) {
                val count = stats.days.size
                if (count == 0) return@Canvas
                val chartHeight = size.height
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                for (fraction in listOf(0.25f, 0.5f, 0.75f, 1f)) {
                    val y = chartHeight * (1f - fraction)
                    drawLine(
                        color = track.copy(alpha = 0.65f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                val slotWidth = size.width / count
                val barWidth = (slotWidth * if (count <= 7) 0.52f else 0.68f).coerceAtLeast(3.dp.toPx())
                val minEmptyHeight = 3.dp.toPx()

                stats.days.forEachIndexed { index, bucket ->
                    val left = index * slotWidth + (slotWidth - barWidth) / 2f
                    if (index == selectedIndex) {
                        drawRoundRect(
                            color = accent.copy(alpha = 0.14f),
                            topLeft = Offset(index * slotWidth, 0f),
                            size = Size(slotWidth, chartHeight),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                    if (bucket.totalXp <= 0) {
                        drawRoundRect(
                            color = track.copy(alpha = 0.5f),
                            topLeft = Offset(left, chartHeight - minEmptyHeight),
                            size = Size(barWidth, minEmptyHeight),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    } else {
                        val totalHeight = (bucket.totalXp.toFloat() / maxDayXp) * (chartHeight - 4.dp.toPx())
                        var currentBottom = chartHeight
                        val radius = CornerRadius(minOf(barWidth / 2f, 5.dp.toPx()), minOf(barWidth / 2f, 5.dp.toPx()))
                        for (skill in skills.indices) {
                            val skillXp = bucket.bySkill[skill]
                            if (skillXp <= 0) continue
                            val segH = (skillXp.toFloat() / bucket.totalXp) * totalHeight
                            val segTop = currentBottom - segH
                            drawRoundRect(
                                color = accents[skill],
                                topLeft = Offset(left, segTop),
                                size = Size(barWidth, segH.coerceAtLeast(1.5f)),
                                cornerRadius = radius
                            )
                            currentBottom = segTop
                        }
                    }
                }
            }
        }

        Gap(6)
        if (stats.kind == PeriodKind.WEEK) {
            Row(Modifier.fillMaxWidth()) {
                stats.days.forEachIndexed { idx, bucket ->
                    Box(
                        Modifier.weight(1f).clickable { selectedIndex = idx },
                        contentAlignment = Alignment.Center
                    ) {
                        Label(
                            weekdayNames[bucket.date.dayOfWeek.value - 1],
                            11,
                            if (idx == selectedIndex) colors.accent else colors.sub,
                            bold = idx == selectedIndex
                        )
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, 7, 14, 21, stats.days.lastIndex).distinct().forEach { idx ->
                    val bucket = stats.days[idx]
                    Label(bucket.date.format(shortDayFormat), 11, colors.sub)
                }
            }
        }

        val chosen = stats.days.getOrNull(selectedIndex)
        if (chosen != null) {
            Gap(12)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(colors.bg).padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(chosen.date.format(shortDayFormat), 14, colors.ink, Modifier.weight(1f))
                    Label("+${chosen.totalXp} XP", 14, colors.accent)
                }
                Gap(3)
                val details = if (chosen.count == 0) "В этот день записей не было"
                else "Дел: ${chosen.count}  ·  ${formatMinutes(chosen.minutes)}"
                Label(details, 12, colors.sub)
            }
        }
    }
}

@Composable
private fun SkillBreakdownCard(stats: PeriodStats) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(16.dp)
    ) {
        Label("По характеристикам", 17)
        Gap(12)
        if (stats.totalXp <= 0) {
            Label("За выбранный период нет опыта.", 14, colors.sub)
            return@Column
        }
        Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp))) {
            skills.indices.forEach { i ->
                val xp = stats.skillXp[i]
                if (xp > 0) Box(Modifier.weight(xp.toFloat()).fillMaxHeight().background(colors.accents[i]))
            }
        }
        Gap(12)
        skills.forEachIndexed { i, title ->
            val xp = stats.skillXp[i]
            val pct = (xp * 100f / stats.totalXp).roundToInt()
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(colors.accents[i]))
                Spacer(Modifier.width(10.dp))
                Label(title, 14, colors.ink, Modifier.weight(1f), bold = false)
                Label("${stats.skillCounts[i]} д.", 12, colors.sub)
                Spacer(Modifier.width(10.dp))
                Label("+$xp XP ($pct%)", 14, colors.accents[i])
            }
        }
    }
}
