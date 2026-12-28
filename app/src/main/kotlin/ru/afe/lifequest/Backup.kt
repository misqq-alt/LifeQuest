package ru.afe.lifequest

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.CharacterCodingException

internal sealed class DecodeOutcome<out T> {
    data class Valid<T>(val data: T) : DecodeOutcome<T>()
    data class Corrupted(val raw: String, val reason: String) : DecodeOutcome<Nothing>()
}

internal data class ProfileSnapshot(
    val ready: Boolean,
    val name: String,
    val hero: Int,
    val bestFloor: Int,
    val globalStage: Boolean,
    val light: Boolean,
    val accent: Accent,
    val motion: Boolean,
    val quickTaps: Map<String, Int>,
    val plans: List<Plan>,
    val entries: List<Entry>,
    val exportedAt: Long,
    val equipped: Relic? = null,
    val journey: Journey = Journey(), val checkpoint: String? = null
)

internal data class BackupPreview(
    val name: String,
    val hero: Int,
    val level: Int,
    val totalXp: Int,
    val entryCount: Int,
    val planCount: Int,
    val bestFloor: Int,
    val exportedAt: Long,
    val omitted: List<String> = emptyList()
)

internal sealed class BackupValidation {
    data class Valid(val snapshot: ProfileSnapshot, val preview: BackupPreview) : BackupValidation()
    data class Invalid(val reason: String) : BackupValidation()
}

internal object ProfileBackup {
    const val APP_ID = "ru.afe.lifequest"
    const val FORMAT_VERSION = 1
    private const val MAX_FILE_BYTES = 16 * 1024 * 1024
    private const val MAX_DEPTH = 64
    private val sectionNames = mapOf("log" to "журнал", "plans" to "план", "world" to "мир", "run" to "забег")

    fun encode(snapshot: ProfileSnapshot, appVersion: String = "2.2", omitted: List<String> = emptyList()): String {
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("formatVersion", FORMAT_VERSION)
        root.put("appVersion", appVersion)
        root.put("exportedAt", snapshot.exportedAt)
        if (omitted.isNotEmpty()) root.put("omitted", JSONArray(omitted))

        val profile = JSONObject()
            .put("ready", snapshot.ready)
            .put("name", snapshot.name)
            .put("hero", snapshot.hero)
            .put("bestFloor", snapshot.bestFloor)
            .put("globalStage", snapshot.globalStage)
        root.put("profile", profile)
        root.put("world",snapshot.journey.encode())
        snapshot.checkpoint?.let { root.put("run",it) }

        val settings = JSONObject()
            .put("light", snapshot.light)
            .put("accent", snapshot.accent.key)
            .put("motion", snapshot.motion)
            .put("relic", snapshot.equipped?.name.orEmpty())
        root.put("settings", settings)

        val quick = JSONObject()
        for ((k, v) in snapshot.quickTaps) {
            if (k.isNotEmpty() && v > 0) quick.put(k, v)
        }
        root.put("quick", quick)

        root.put("plans", JSONArray(Plans.encode(snapshot.plans)))
        root.put("log", JSONArray(Journal.encode(snapshot.entries)))
        return root.toString(2)
    }

    // SAF providers may stream without a known length. Read at most one byte past the cap.
    // The caller owns the stream.
    fun parseStream(stream: InputStream): BackupValidation {
        val buffer = ByteArray(8192)
        val data = ByteArrayOutputStream(buffer.size)
        val raw = try {
            while (true) {
                val left = MAX_FILE_BYTES - data.size()
                val count = stream.read(buffer, 0, minOf(buffer.size, left + 1))
                if (count < 0) break
                if (count == 0) return BackupValidation.Invalid("Не удалось дочитать файл.")
                if (count > left) return BackupValidation.Invalid("Размер резервной копии превышает 16 МиБ.")
                data.write(buffer, 0, count)
            }
            data.toByteArray().decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            return BackupValidation.Invalid("Сохрани файл резервной копии в кодировке UTF-8.")
        } catch (_: IOException) {
            return BackupValidation.Invalid("Не удалось прочитать файл резервной копии.")
        }
        return parse(raw.removePrefix("\uFEFF"))
    }

    // Android's JSONObject parser is recursive. Ignore brackets in strings, including
    // escaped JSON inside the checkpoint and user-entered task descriptions.
    private fun tooDeep(raw: String): Boolean {
        var depth = 0
        var quoted = false
        var escaped = false
        for (c in raw) {
            when {
                escaped -> escaped = false
                quoted && c == '\\' -> escaped = true
                c == '"' -> quoted = !quoted
                quoted -> continue
                c == '[' || c == '{' -> if (++depth > MAX_DEPTH) return true
                c == ']' || c == '}' -> if (depth > 0) depth--
            }
        }
        return false
    }

    fun parse(raw: String): BackupValidation {
        if (raw.isBlank()) return BackupValidation.Invalid("Файл пустой.")
        if (tooDeep(raw)) return BackupValidation.Invalid("Слишком глубокая вложенность JSON.")
        val root = try {
            JSONObject(raw)
        } catch (_: StackOverflowError) {
            return BackupValidation.Invalid("Слишком глубокая вложенность JSON.")
        } catch (_: Exception) {
            return BackupValidation.Invalid("Файл не является корректным JSON.")
        }

        if (root.optString("app") != APP_ID) {
            return BackupValidation.Invalid("Этот файл не относится к LifeQuest.")
        }
        val version = root.optInt("formatVersion", -1)
        if (version != FORMAT_VERSION) {
            return BackupValidation.Invalid("Неподдерживаемая версия резервной копии: $version.")
        }

        val profile = root.optJSONObject("profile")
            ?: return BackupValidation.Invalid("В файле отсутствует раздел profile.")
        val settings = root.optJSONObject("settings")
            ?: return BackupValidation.Invalid("В файле отсутствует раздел settings.")
        val plansArray = root.optJSONArray("plans")
            ?: return BackupValidation.Invalid("В файле отсутствует список задач plans.")
        val logArray = root.optJSONArray("log")
            ?: return BackupValidation.Invalid("В файле отсутствует журнал log.")

        val ready = profile.optBoolean("ready", false)
        val rawName = profile.optString("name", "").trim()
        if (ready && rawName.isEmpty()) {
            return BackupValidation.Invalid("В активном профиле не указано имя героя.")
        }
        val name = rawName.take(18)
        val heroRaw = profile.optInt("hero", 2)
        val hero = if (heroRaw in heroesById) heroRaw else defaultHeroSpec.id
        val bestFloor = profile.optInt("bestFloor", 0).coerceAtLeast(0)
        val globalStage = profile.optBoolean("globalStage", false)

        val light = settings.optBoolean("light", false)
        val accent = Accent.fromKey(settings.optString("accent", Accent.Green.key))
        val motion = settings.optBoolean("motion", true)

        val quickTaps = linkedMapOf<String, Int>()
        val quickObj = root.optJSONObject("quick")
        if (quickObj != null) {
            val keys = quickObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val count = quickObj.optInt(key, -1)
                if (key.isNotBlank() && count >= 0) quickTaps[key] = count
            }
        }

        val plansOutcome = Plans.decodeSafe(plansArray.toString())
        if (plansOutcome is DecodeOutcome.Corrupted) {
            return BackupValidation.Invalid("Список задач повреждён: ${plansOutcome.reason}")
        }
        val plans = (plansOutcome as DecodeOutcome.Valid).data

        val logOutcome = Journal.decodeSafe(logArray.toString())
        if (logOutcome is DecodeOutcome.Corrupted) {
            return BackupValidation.Invalid("Журнал повреждён: ${logOutcome.reason}")
        }
        val entries = (logOutcome as DecodeOutcome.Valid).data

        val exportedAt = root.optLong("exportedAt", 0L).coerceAtLeast(0L)
        val totalXp = entries.sumOf { it.points }
        val world = try {
            if (root.has("world")) Journey.decode(root.getJSONObject("world")) else Journey()
        } catch (_: Exception) { return BackupValidation.Invalid("Повреждены данные мира.") }
        if (!world.unlocked(hero)) return BackupValidation.Invalid("Этот герой не открыт в профиле.")
        // Never silently accept an unrecognised run from an external file.
        val run = if (root.isNull("run") || root.opt("run") == "") null else
            (root.opt("run") as? String)?.takeIf { it.isNotBlank() }
                ?: return BackupValidation.Invalid("Некорректная запись забега.")
        if (run != null && (tooDeep(run) || restoreRun(run, world) == null)) {
            return BackupValidation.Invalid("Повреждён забег.")
        }
        val snapshot = ProfileSnapshot(
            journey = world, checkpoint = run,
            ready = ready,
            name = name,
            hero = hero,
            bestFloor = bestFloor,
            globalStage = globalStage,
            light = light,
            accent = accent,
            motion = motion,
            quickTaps = quickTaps,
            plans = plans,
            equipped = Relic.entries.find { it.name == settings.optString("relic") },
            entries = entries,
            exportedAt = exportedAt
        )
        val preview = BackupPreview(
            name = name.ifBlank { "Без имени" },
            hero = hero,
            level = level(totalXp),
            totalXp = totalXp,
            entryCount = entries.size,
            planCount = plans.size,
            bestFloor = bestFloor,
            exportedAt = exportedAt,
            omitted = root.optJSONArray("omitted")?.run {
                (0 until length()).mapNotNull { sectionNames[optString(it)] }.distinct()
            }.orEmpty()
        )
        return BackupValidation.Valid(snapshot, preview)
    }
}
