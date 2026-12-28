package ru.afe.lifequest

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.util.UUID

internal enum class Goods(val title: String, val cost: Int, val info: String) {
    RONIN("Ронин", 50, "Мечник из сумеречных гор. Вихрь клинков и шаг сквозь тени."),
    ORACLE("Провидица", 65, "Хранительница звёзд. Атакует издалека и исцеляет себя."),
    PATH("Путь молний", 24, "Вторая ветка эволюции для каждого оружия. Запускает цепной разряд."),
    FOX("Лисёнок", 16, "Спутник в комнате и в одиночном бою. Помогает атаковать."),
    OWL("Полярная сова", 26, "Спутник восстанавливает 2 HP каждые 8 секунд."),
    ICE("Лунный доспех", 20, "Серебристый облик героя."),
    FLAME("Искры кометы", 12, "Яркий след ударов в бою."),
    RUG("Царский ковёр", 6, "Мягкий ковёр с золотым узором."),
    TREE("Дерево желаний", 10, "Цветущее дерево у окна."),
    NIGHT("Ночное небо", 14, "Звёздная ночь за окном убежища.")
}

internal data class Goal(val title: String, val steps: List<String>,
    val id: String = UUID.randomUUID().toString(), val done: Set<Int> = emptySet(), val archived: Boolean = false) {
    val complete get() = done.size == steps.size
    fun change(index: Int) = if (complete || index !in steps.indices) this else
        copy(done = if (index in done) done - index else done + index)
}

internal data class Journey(
    val goals: List<Goal> = emptyList(), val bought: Set<Goods> = emptySet(),
    val worn: Set<Goods> = emptySet(), val title: Int = -1, val trophies: Set<Zone> = emptySet(),
    val sound: Boolean = true, val music: Boolean = false, val haptic: Boolean = true, val shake: Boolean = true,
    val badges: Set<Int> = emptySet()
) {
    fun unlocked(id: Int) = when(id) { 7 -> Goods.RONIN in bought; 8 -> Goods.ORACLE in bought; else -> id in heroesById }
    val spent get() = bought.sumOf { it.cost }
    fun toggle(item: Goods, wallet: Int): Journey {
        if (item !in bought && item.cost > wallet) return this
        val group = when (item) {
            Goods.FOX, Goods.OWL -> setOf(Goods.FOX, Goods.OWL)
            else -> emptySet()
        }
        val equipped = if (item in worn) worn - item else worn - group + item
        return copy(bought = bought + item, worn = equipped)
    }

    fun encode(): JSONObject = JSONObject().apply {
        put("goals", JSONArray().also { arr ->
            for (g in goals) arr.put(JSONObject().put("id",g.id).put("name",g.title)
                .put("steps",JSONArray(g.steps)).put("done",JSONArray(g.done.toList())).put("archived",g.archived))
        })
        put("purchases", JSONArray(bought.map { it.name }))
        put("equipment", JSONArray(worn.map { it.name }))
        put("trophies", JSONArray(trophies.map { it.name }))
        put("badges", JSONArray(badges.toList()))
        put("title",title)
        put("sound",sound)
        put("music",music)
        put("haptic",haptic)
        put("shake",shake)
    }

    companion object {
        fun decode(obj: JSONObject): Journey {
            fun JSONArray.rows() = 0 until length()
            fun names(key: String) = obj.getJSONArray(key).run { rows().map { getString(it) } }
            val goals = obj.getJSONArray("goals").run {
                rows().map {
                    val g = getJSONObject(it)
                    val steps = g.getJSONArray("steps").run { rows().map { getString(it) } }
                    val done = g.getJSONArray("done").run { rows().map { getInt(it) }.toSet() }
                    val result = Goal(g.getString("name"), steps, g.getString("id"), done, g.optBoolean("archived"))
                    require(result.title.isNotBlank() && result.title.length <= 70 && result.id.isNotBlank())
                    require(steps.size in 1..30 && steps.all { it.isNotBlank() && it.length <= 100 })
                    require(done.all { it in steps.indices } && (!result.archived || result.complete))
                    result
                }
            }
            require(goals.distinctBy { it.id }.size == goals.size)
            val bought = names("purchases").map { Goods.valueOf(it) }.toSet()
            val worn = names("equipment").map { Goods.valueOf(it) }.toSet()
            require(worn.all { it in bought } && !(Goods.FOX in worn && Goods.OWL in worn))
            return Journey(goals,bought,worn,obj.getInt("title").also { require(it in -1..4) },
                names("trophies").map { Zone.valueOf(it) }.toSet(),obj.getBoolean("sound"),
                obj.getBoolean("music"),obj.getBoolean("haptic"),obj.getBoolean("shake"),
                obj.getJSONArray("badges").run { rows().map { getInt(it).also { n -> require(n in 0..4) } }.toSet() })
        }
    }
}

internal data class Milestone(val name: String, val description: String, val current: Int, val target: Int,
    val prize: String, val honor: String = "") {
    val reached get() = current >= target
}

internal fun Progress.medals(bestStreak: Int = calculateStreak(entries).best) = listOf(
    Milestone("Железная воля","Силовые занятия",entries.count { it.skill == 0 },30,"Титул","Несокрушимый"),
    Milestone("Гений","Минуты учёбы",entries.filter { it.skill == 1 }.sumOf { it.minutes },6000,"Аура знаний","Гений"),
    Milestone("Без выходных","Дни подряд",bestStreak,14,"Изумрудная рамка","Неутомимый"),
    Milestone("Человек слова","Задачи в срок",entries.count { it.bonus > 0 },50,"Золотой облик","Человек слова"),
    Milestone("Ночной мыслитель","Занятия после 22 часов",entries.count { localDue(it.time).hour >= 22 },10,"Лунный фон","Мыслитель")
)

internal class Ledger(progress: Progress, val today: LocalDate) {
    private val zone = java.time.ZoneId.systemDefault()
    val days = progress.entries.groupBy { java.time.Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
    val streak = streakByDate(days.keys, today)
    val medals = progress.medals(streak.best)
    private val weeks by lazy { days.keys.groupBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) } }
    private val week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    // Only past days determine the focus. Completing a challenge cannot move its own target.
    fun daily(date: LocalDate): List<Milestone> {
        val history = IntArray(4)
        for (d in 1L..14L) days[date.minusDays(d)]?.forEach { history[it.skill]++ }
        val skill = if (history.sum() == 0) 1 else history.indices.maxBy { history[it] }
        val log = days[date].orEmpty()
        return listOf(
            Milestone(skills[skill],"Минуты за день",log.filter { it.skill == skill }.sumOf { it.minutes },45,"+2 ◆"),
            Milestone("Всё по плану","Задачи в срок",log.count { it.bonus > 0 },3,"+2 ◆")
        )
    }
    fun weekly(start: LocalDate = week): List<Milestone> {
        val dates = weeks[start].orEmpty()
        val focus = dates.flatMap { days[it].orEmpty() }.map { it.skill }.distinct().size
        return listOf(Milestone("В ритме","Дни активности",dates.size,5,"+8 ◆"),
            Milestone("Баланс","Разные характеристики",focus,4,"+8 ◆"))
    }
    val base = progress.total / 10
    val challenge by lazy {
        days.keys.sumOf { day -> daily(day).count { it.reached } * 2 } +
            weeks.keys.sumOf { start -> weekly(start).count { it.reached } * 8 }
    }
    fun balance(j: Journey) = (base + challenge - j.spent).coerceAtLeast(0)
    fun available(j: Journey) = medals.indices.filter { medals[it].reached || it in j.badges }.toSet()
    fun honor(j: Journey) = medals.getOrNull(j.title)?.takeIf { j.title in available(j) }?.honor

}
