package ru.afe.lifequest

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

internal val skills = listOf("Сила", "Интеллект", "Выносливость", "Дисциплина")
internal val thresholds = listOf(1, 10, 25)

internal fun level(xp: Int) = 1 + xp / 100
internal fun stageFor(xp: Int) = thresholds.indexOfLast { level(xp) >= it }

internal data class Entry(val task: String, val skill: Int, val points: Int, val time: Long,
    val minutes: Int = 0, val effort: Int = 0, val bonus: Int = 0, val description: String = "",
    val late: Boolean = bonus < 0)

internal fun recalculateEntry(
    original: Entry,
    task: String,
    skill: Int,
    effort: Int,
    minutes: Int,
    description: String
): Entry {
    if (minutes <= 0) {
        return original.copy(
            task = task,
            skill = skill,
            effort = effort,
            description = description
        )
    }
    require(minutes in 1..1440)
    val base = (minutes * rates[effort] / 60.0).roundToInt().coerceAtLeast(1)
    val newBonus: Int
    val newPoints: Int
    when {
        original.bonus > 0 -> {
            newBonus = (base * .25).roundToInt().coerceAtLeast(1)
            newPoints = base + newBonus
        }
        original.late || original.bonus < 0 -> {
            newPoints = (base * .90).roundToInt().coerceAtLeast(1)
            newBonus = newPoints - base
        }
        else -> {
            newBonus = 0
            newPoints = base
        }
    }
    return original.copy(
        task = task,
        skill = skill,
        points = newPoints,
        minutes = minutes,
        effort = effort,
        bonus = newBonus,
        description = description
    )
}

internal class Progress(val entries: List<Entry>) {
    val total = entries.sumOf { it.points }
    val stats = IntArray(skills.size).apply {
        entries.forEach { this[it.skill] += it.points }
    }
    val stage = stageFor(total)
    fun remainingForForm(): Int {
        val target = thresholds.getOrNull(stage + 1) ?: return 0
        return (target - 1) * 100 - total
    }

    fun reward(entry: Entry): Reward {
        val skill = entry.skill
        val old = stats[skill]
        val new = old + entry.points
        val message = when {
            level(total + entry.points) > level(total) -> "Уровень ${level(total + entry.points)}!"
            level(new) > level(old) -> "${skills[skill]}  ${level(new)}!"
            else -> null
        }
        val evolves = stageFor(total + entry.points) > stage
        return Reward(skill, entry.points, message, evolves)
    }
}

internal data class Reward(val skill: Int, val points: Int, val message: String?, val evolves: Boolean, val previousStage: Int? = null)

// Keep the Java release's preference keys and tuple order. Opening the app never rewrites the log.
internal class ProgressStore(
    private val prefs: SharedPreferences,
    private val backupPrefs: SharedPreferences? = null
) {
    var logCorrupted: Boolean = false
        private set
    var plansCorrupted: Boolean = false
        private set

    // A missing world is normal before v2.0. A damaged world must never be
    // replaced by the empty one shown on screen, even on automatic badge grants.
    private class StoredGame(val worldText: String?, val runText: String?) {
        val world = if (worldText == null) Journey() else
            worldText.let { raw -> runCatching { Journey.decode(JSONObject(raw)) }.getOrNull() }
        val playableRun = runText?.takeIf { world != null && restoreRun(it, world) != null }
    }
    private var cachedGame: StoredGame? = null
    private fun storedGame(): StoredGame {
        val world = prefs.getString("world", null)
        val run = prefs.getString("run", null)
        return cachedGame?.takeIf { it.worldText == world && it.runText == run }
            ?: StoredGame(world, run).also { cachedGame = it }
    }
    val worldCorrupted get() = storedGame().world == null
    val runCorrupted get() = storedGame().let { it.runText != null && it.playableRun == null }

    var journey: Journey
        get() = storedGame().world ?: Journey()
        set(value) {
            if (!worldCorrupted) prefs.edit().putString("world", value.encode().toString()).apply()
        }

    var checkpoint: String?
        get() = storedGame().playableRun
        set(value) {
            if (worldCorrupted || runCorrupted) return
            if (value != null && restoreRun(value, journey) == null) return
            prefs.edit().putString("run", value).apply()
        }

    var equipped: Relic?
        get() = Relic.entries.find { it.name == prefs.getString("relic", null) }
        set(value) { prefs.edit().putString("relic", value?.name).apply() }

    var bestFloor: Int
        get() = prefs.getInt("bestFloor", 0)
        set(value) { if (value > bestFloor) prefs.edit().putInt("bestFloor", value).apply() }

    val ready get() = prefs.getBoolean("ready", false)
    val hero get() = prefs.getInt("hero", 0).takeIf { it in heroesById } ?: defaultHeroSpec.id
    val name get() = prefs.getString("name", "").orEmpty()
    var accent: Accent
        get() = Accent.fromKey(prefs.getString("accent", null))
        set(value) { prefs.edit().putString("accent", value.key).apply() }
    var motion: Boolean
        get() = prefs.getBoolean("motion", true)
        set(value) { prefs.edit().putBoolean("motion", value).apply() }
    var light: Boolean
        get() = prefs.getBoolean("light", false)
        set(value) { prefs.edit().putBoolean("light", value).apply() }

    fun saveProfile(name: String, hero: Int) {
        prefs.edit().putString("name", name).putInt("hero", hero).putBoolean("ready", true).apply()
    }

    fun migrationEffect(progress: Progress): Reward? {
        if (prefs.getBoolean("globalStage", false)) return null
        val previous = stageFor(progress.stats[heroSpec(hero).migrationSkill])
        return if (ready && progress.stage > previous) Reward(0, 0, null, true, previous) else null
    }

    fun markMigrated() = prefs.edit().putBoolean("globalStage", true).apply()

    fun taps(key: String) = prefs.getInt("quick:$key", 0)
    fun tap(key: String) = prefs.edit().putInt("quick:$key", taps(key) + 1).apply()

    fun allQuickTaps(): Map<String, Int> {
        val result = linkedMapOf<String, Int>()
        for ((k, v) in prefs.all) {
            if (k.startsWith("quick:") && v is Int && v > 0) {
                result[k.removePrefix("quick:")] = v
            }
        }
        return result
    }

    fun load(): Progress {
        val raw = prefs.getString("log", "[]") ?: "[]"
        return when (val outcome = Journal.decodeSafe(raw)) {
            is DecodeOutcome.Valid -> {
                logCorrupted = false
                Progress(outcome.data)
            }
            is DecodeOutcome.Corrupted -> {
                logCorrupted = true
                Progress(emptyList())
            }
        }
    }

    fun plans(): List<Plan> {
        val raw = prefs.getString("plans", "[]") ?: "[]"
        return when (val outcome = Plans.decodeSafe(raw)) {
            is DecodeOutcome.Valid -> {
                plansCorrupted = false
                outcome.data
            }
            is DecodeOutcome.Corrupted -> {
                plansCorrupted = true
                emptyList()
            }
        }
    }

    fun savePlans(plans: List<Plan>): Boolean {
        if (plansCorrupted) return false
        prefs.edit().putString("plans", Plans.encode(plans)).apply()
        return true
    }

    fun save(entries: List<Entry>, remaining: List<Plan>? = null): Progress {
        if (logCorrupted) {
            if (remaining != null && !plansCorrupted) {
                prefs.edit().putString("plans", Plans.encode(remaining)).apply()
            }
            return Progress(emptyList())
        }
        val edit = prefs.edit().putString("log", Journal.encode(entries))
        if (remaining != null && !plansCorrupted) edit.putString("plans", Plans.encode(remaining))
        edit.apply()
        return Progress(entries)
    }

    fun snapshot(now: Long = System.currentTimeMillis()): ProfileSnapshot {
        val currentProgress = load()
        val currentPlans = plans()
        val game = storedGame()
        val world = game.world ?: Journey()
        return ProfileSnapshot(
            ready = ready,
            name = name,
            // An unlockable hero cannot be imported without its purchase.
            // Keep its original ID alongside the raw world for a local rollback.
            hero = hero.takeIf(world::unlocked) ?: defaultHeroSpec.id,
            bestFloor = bestFloor,
            globalStage = prefs.getBoolean("globalStage", false),
            light = light,
            accent = accent,
            motion = motion,
            quickTaps = allQuickTaps(),
            plans = currentPlans.map { it.paused(now) },
            equipped = equipped,
            journey = world, checkpoint = game.playableRun,
            entries = currentProgress.entries,
            exportedAt = now
        )
    }

    fun omittedSections() = buildList {
        if (logCorrupted) add("log")
        if (plansCorrupted) add("plans")
        if (worldCorrupted) add("world")
        if (runCorrupted) add("run")
    }

    fun exportJson(now: Long = System.currentTimeMillis()): String =
        ProfileBackup.encode(snapshot(now), omitted = omittedSections())

    fun createPreRestoreBackup(now: Long = System.currentTimeMillis()) {
        val store = backupPrefs ?: return
        val snap = snapshot(now)
        val rawLog = if (logCorrupted) prefs.getString("log", null) else null
        val rawPlans = if (plansCorrupted) prefs.getString("plans", null) else null
        val game = storedGame()
        store.edit().apply {
            putString("pre_restore_json", ProfileBackup.encode(snap, omitted = omittedSections()))
            putString("pre_restore_raw_log", rawLog)
            putString("pre_restore_raw_plans", rawPlans)
            putString("pre_restore_raw_world", if (worldCorrupted) game.worldText else null)
            putString("pre_restore_raw_run", if (runCorrupted) game.runText else null)
            if (snap.hero != hero) putInt("pre_restore_hero", hero) else remove("pre_restore_hero")
            apply()
        }
    }

    fun hasPreRestoreBackup(): Boolean {
        val raw = backupPrefs?.getString("pre_restore_json", null) ?: return false
        return ProfileBackup.parse(raw) is BackupValidation.Valid
    }

    fun preRestorePreview(): BackupPreview? {
        val raw = backupPrefs?.getString("pre_restore_json", null) ?: return null
        return (ProfileBackup.parse(raw) as? BackupValidation.Valid)?.preview
    }

    fun restoreSnapshot(snapshot: ProfileSnapshot, saveCurrentBackupFirst: Boolean = true) {
        require(snapshot.journey.unlocked(snapshot.hero))
        require(snapshot.checkpoint == null || restoreRun(snapshot.checkpoint, snapshot.journey) != null)
        if (saveCurrentBackupFirst) createPreRestoreBackup()
        writeSnapshot(snapshot)
    }

    // Raw fields only come from this installation's rollback slot, never an imported file.
    // Restore them in the same edit as the profile so no intermediate empty data is persisted.
    private fun writeSnapshot(snapshot: ProfileSnapshot, originals: SharedPreferences? = null) {
        val rawLog = originals?.getString("pre_restore_raw_log", null)
        val rawPlans = originals?.getString("pre_restore_raw_plans", null)
        val rawWorld = originals?.getString("pre_restore_raw_world", null)
        val rawRun = originals?.getString("pre_restore_raw_run", null)
        val edit = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith("quick:")) edit.remove(key)
        }
        for ((k, v) in snapshot.quickTaps) {
            if (k.isNotBlank() && v > 0) edit.putInt("quick:$k", v)
        }
        edit.putBoolean("ready", snapshot.ready)
            .putString("name", snapshot.name)
            .putInt("hero", originals?.getInt("pre_restore_hero", snapshot.hero) ?: snapshot.hero)
            .putString("relic", snapshot.equipped?.name)
            .putString("world", rawWorld ?: snapshot.journey.encode().toString())
            .putString("run", rawRun ?: snapshot.checkpoint)
            .putInt("bestFloor", snapshot.bestFloor)
            .putBoolean("globalStage", snapshot.globalStage)
            .putBoolean("light", snapshot.light)
            .putString("accent", snapshot.accent.key)
            .putBoolean("motion", snapshot.motion)
            .putString("plans", rawPlans ?: Plans.encode(snapshot.plans))
            .putString("log", rawLog ?: Journal.encode(snapshot.entries))
            .apply()
        logCorrupted = rawLog != null
        plansCorrupted = rawPlans != null
    }

    fun rollbackPreRestoreBackup(): Boolean {
        val store = backupPrefs ?: return false
        val raw = store.getString("pre_restore_json", null) ?: return false
        val parsed = ProfileBackup.parse(raw) as? BackupValidation.Valid ?: return false
        writeSnapshot(parsed.snapshot, store)
        return true
    }
}

internal object Journal {
    fun decodeSafe(raw: String): DecodeOutcome<List<Entry>> {
        val rows = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return DecodeOutcome.Corrupted(raw, e.message ?: "Некорректный JSON")
        }
        val list = ArrayList<Entry>(rows.length())
        var sum = 0L
        for (index in 0 until rows.length()) {
            val row = rows.optJSONArray(index)
                ?: return DecodeOutcome.Corrupted(raw, "Элемент #$index не является массивом")
            if (row.length() < 4) {
                return DecodeOutcome.Corrupted(raw, "Недостаточно полей в записи #$index")
            }
            val task = row.optString(0, "")
            val skill = row.optInt(1, -1)
            val points = row.optInt(2, -1)
            val time = row.optLong(3, Long.MIN_VALUE)
            val minutes = row.optInt(4, 0)
            sum += points.toLong()
            if (sum > Int.MAX_VALUE || minutes !in 0..1440 || task.isBlank() || skill !in skills.indices || points < 0 || time == Long.MIN_VALUE) {
                return DecodeOutcome.Corrupted(raw, "Некорректные значения в записи #$index")
            }
            list.add(
                Entry(
                    task = task,
                    skill = skill,
                    points = points,
                    time = time,
                    minutes = minutes,
                    effort = row.optInt(5, 0).coerceIn(0, difficulty.lastIndex),
                    bonus = row.optInt(6, 0),
                    description = row.optString(7, ""),
                    late = row.optInt(6, 0) < 0 || row.optBoolean(8, false)
                )
            )
        }
        return DecodeOutcome.Valid(list)
    }

    fun decode(raw: String): List<Entry> = when (val outcome = decodeSafe(raw)) {
        is DecodeOutcome.Valid -> outcome.data
        is DecodeOutcome.Corrupted -> emptyList()
    }

    fun encode(entries: List<Entry>): String {
        val rows = JSONArray()
        for (entry in entries) {
            val row = JSONArray().put(entry.task).put(entry.skill).put(entry.points).put(entry.time)
            if (entry.minutes > 0 || entry.description.isNotEmpty()) row.put(entry.minutes).put(entry.effort).put(entry.bonus)
            if (entry.description.isNotEmpty() || entry.late) row.put(entry.description)
            if (entry.late) row.put(true)
            rows.put(row)
        }
        return rows.toString()
    }
}
