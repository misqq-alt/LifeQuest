package ru.afe.lifequest

import android.content.SharedPreferences
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

private class InMemoryPrefs : SharedPreferences {
    private val map = linkedMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(map)
    override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {}
        override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
        override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
        override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
        override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
        override fun clear() = apply { clearAll = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (clearAll) map.clear()
            for ((k, v) in pending) {
                if (v == null) map.remove(k) else map[k] = v
            }
        }
    }
}

class BackupTest {
    private val purchasedWorld = Journey(
        goals = listOf(Goal("Проект", listOf("Изучить тему", "Решить задачу"), id = "lesson", done = setOf(0))),
        bought = setOf(Goods.RONIN, Goods.FOX),
        worn = setOf(Goods.FOX),
        trophies = setOf(Zone.FOREST)
    )

    private fun savedRun() = Arena(7, Progress(emptyList()), path = Expedition(purchasedWorld, 42)).apply {
        phase = Phase.REWARD
        choices = listOf(Boon.POWER, Boon.HASTE, Boon.REACH)
    }.checkpoint()

    @Test fun brokenWorldGuardsDependentRunAndRestoresOriginalHeroOnRollback() {
        val main = InMemoryPrefs()
        val backup = InMemoryPrefs()
        val store = ProgressStore(main, backup)
        store.saveProfile("Ронин", 7)
        store.journey = purchasedWorld
        val run = savedRun()
        store.checkpoint = run
        assertEquals(run, store.checkpoint)
        val entry = Entry("Учёба", 1, 25, 1000L)
        val plan = Plan("Тест", 1, 2, 2000L, "next")
        store.save(listOf(entry), listOf(plan))

        // Simulate damage after the cached world has already been read.
        val brokenWorld = """{"purchases":["RONIN"],"goals":["""
        main.edit().putString("world", brokenWorld).apply()
        assertTrue(store.worldCorrupted)
        assertTrue(store.runCorrupted)
        store.journey = store.journey.copy(badges = setOf(0))
        store.checkpoint = null
        assertEquals(brokenWorld, main.getString("world", null))
        assertEquals(run, main.getString("run", null))

        val copy = ProfileBackup.parse(store.exportJson()) as BackupValidation.Valid
        assertEquals(listOf("мир", "забег"), copy.preview.omitted)
        assertEquals(defaultHeroSpec.id, copy.snapshot.hero)
        assertEquals(listOf(entry), copy.snapshot.entries)
        assertEquals(listOf(plan), copy.snapshot.plans)
        assertNull(copy.snapshot.checkpoint)
        assertEquals(7, store.hero)
        store.restoreSnapshot(copy.snapshot)
        assertFalse(store.worldCorrupted)
        assertFalse(store.runCorrupted)
        assertTrue(store.hasPreRestoreBackup())

        val reopened = ProgressStore(main, backup)
        assertEquals(listOf("мир", "забег"), reopened.preRestorePreview()?.omitted)
        assertTrue(reopened.rollbackPreRestoreBackup())
        assertEquals(7, reopened.hero)
        assertEquals(brokenWorld, main.getString("world", null))
        assertEquals(run, main.getString("run", null))
        assertTrue(reopened.worldCorrupted)
        assertTrue(reopened.runCorrupted)
    }

    @Test fun damagedRunIsIsolatedFromPurchasesAndCanBeRolledBack() {
        val main = InMemoryPrefs()
        val backup = InMemoryPrefs()
        main.edit().putString("world", purchasedWorld.encode().toString()).putString("run", "broken").apply()
        val store = ProgressStore(main, backup)
        store.saveProfile("Алёна", 7)
        assertTrue(store.runCorrupted)
        assertFalse(store.worldCorrupted)
        assertNull(store.checkpoint)
        store.checkpoint = savedRun()
        assertEquals("broken", main.getString("run", null))
        val updated = purchasedWorld.copy(music = true)
        store.journey = updated
        assertEquals(updated, store.journey)

        val partial = ProfileBackup.parse(store.exportJson()) as BackupValidation.Valid
        assertEquals(listOf("забег"), partial.preview.omitted)
        assertEquals(updated, partial.snapshot.journey)
        assertEquals(7, partial.snapshot.hero)
        assertNull(partial.snapshot.checkpoint)
        val fixed = partial.snapshot.copy(checkpoint = savedRun())
        store.restoreSnapshot(fixed)
        assertEquals(fixed.checkpoint, store.checkpoint)
        assertTrue(store.rollbackPreRestoreBackup())
        assertTrue(store.runCorrupted)
        assertEquals("broken", main.getString("run", null))
        assertEquals(updated, store.journey)

        // A healthy subsequent import must replace stale copies of damaged raw values.
        store.restoreSnapshot(fixed)
        store.restoreSnapshot(fixed.copy(name = "Другой"))
        assertTrue(store.rollbackPreRestoreBackup())
        assertFalse(store.runCorrupted)
        assertEquals(fixed.checkpoint, store.checkpoint)
        assertEquals("Алёна", store.name)
    }

    @Test fun malformedExternalGameIsRejectedAndLegacyProfileHasNoWarnings() {
        val store = ProgressStore(InMemoryPrefs())
        store.saveProfile("Студент", 2)
        assertFalse(store.worldCorrupted)
        assertFalse(store.runCorrupted)
        val root = JSONObject(store.exportJson())
        root.remove("world")
        val legacy = ProfileBackup.parse(root.toString()) as BackupValidation.Valid
        assertTrue(legacy.preview.omitted.isEmpty())
        assertEquals(Journey(), legacy.snapshot.journey)
        assertNull(legacy.snapshot.checkpoint)
        root.put("world", JSONObject())
        assertTrue(ProfileBackup.parse(root.toString()) is BackupValidation.Invalid)
        root.put("world", Journey().encode())
        for (invalid in listOf(JSONObject(), "broken", " ", savedRun())) {
            // Even a well-formed checkpoint cannot reference an unowned character or pet.
            root.put("run", invalid)
            assertTrue(ProfileBackup.parse(root.toString()) is BackupValidation.Invalid)
        }
        root.put("world", purchasedWorld.encode())
        assertTrue(ProfileBackup.parse(root.toString()) is BackupValidation.Valid)
    }

    @Test fun utf8StreamSupportsShortReadsAndIgnoresQuotedBrackets() {
        val store = ProgressStore(InMemoryPrefs())
        store.saveProfile("Алёна", 7)
        store.journey = purchasedWorld
        store.checkpoint = savedRun()
        val entry = Entry("Музыка 🎵", 1, 25, 1000L, description = "\"План\" \\ " + "[{".repeat(150))
        store.save(listOf(entry))
        val encoded = ("\uFEFF" + store.exportJson(5000L)).toByteArray(Charsets.UTF_8)
        val stream = object : ByteArrayInputStream(encoded) {
            override fun available() = 0
            override fun read(dst: ByteArray, offset: Int, length: Int) =
                super.read(dst, offset, minOf(3, length))
        }
        val valid = ProfileBackup.parseStream(stream) as BackupValidation.Valid
        assertEquals(store.snapshot(5000L), valid.snapshot)
    }

    @Test fun oversizedStreamStopsAfterOneExtraByteEvenWhenAvailableIsZero() {
        val limit = 16 * 1024 * 1024
        var consumed = 0
        val stream = object : InputStream() {
            override fun read(): Int = error("Expected buffered reads")
            override fun read(dst: ByteArray, offset: Int, length: Int): Int {
                check(consumed < limit + 1)
                consumed += length
                return length
            }
        }
        val invalid = ProfileBackup.parseStream(stream) as BackupValidation.Invalid
        assertTrue(invalid.reason.contains("16 МиБ"))
        assertEquals(limit + 1, consumed)
    }

    @Test fun excessiveNestingReturnsInvalidForProfileAndEmbeddedRun() {
        val nested = "[".repeat(10_000) + "0" + "]".repeat(10_000)
        val raw = """{"nested":$nested}"""
        assertTrue(ProfileBackup.parse(raw) is BackupValidation.Invalid)
        assertTrue(ProfileBackup.parseStream(raw.byteInputStream()) is BackupValidation.Invalid)
        val store = ProgressStore(InMemoryPrefs())
        val embedded = JSONObject(store.exportJson()).put("run", raw).toString()
        assertTrue(ProfileBackup.parseStream(embedded.byteInputStream()) is BackupValidation.Invalid)
    }

    @Test fun fullSnapshotRoundTripsEverything() {
        val main = InMemoryPrefs()
        val backup = InMemoryPrefs()
        val store = ProgressStore(main, backup)
        store.saveProfile("Артём", 2)
        store.light = true
        store.accent = Accent.Red
        store.motion = false
        store.bestFloor = 7
        store.markMigrated()
        store.tap("зал")
        store.tap("зал")
        store.tap("учёба")

        val plan = Plan("Диплом", 1, 2, 1800000000000L, "p1", "Глава 2")
        val entry = Entry("Тренировка", 0, 24, 1797395430000L, 60, 2, 0, "Ноги")
        store.save(listOf(entry), listOf(plan))

        val exported = store.exportJson(1799000000000L)
        val parsed = ProfileBackup.parse(exported)
        assertTrue(parsed is BackupValidation.Valid)
        val valid = parsed as BackupValidation.Valid

        assertEquals("Артём", valid.preview.name)
        assertEquals(2, valid.preview.hero)
        assertEquals(24, valid.preview.totalXp)
        assertEquals(1, valid.preview.entryCount)
        assertEquals(1, valid.preview.planCount)
        assertEquals(7, valid.preview.bestFloor)

        val cleanMain = InMemoryPrefs()
        val cleanBackup = InMemoryPrefs()
        val restoredStore = ProgressStore(cleanMain, cleanBackup)
        restoredStore.restoreSnapshot(valid.snapshot, saveCurrentBackupFirst = true)

        assertTrue(restoredStore.ready)
        assertEquals("Артём", restoredStore.name)
        assertEquals(2, restoredStore.hero)
        assertTrue(restoredStore.light)
        assertEquals(Accent.Red, restoredStore.accent)
        assertFalse(restoredStore.motion)
        assertEquals(7, restoredStore.bestFloor)
        assertEquals(2, restoredStore.taps("зал"))
        assertEquals(1, restoredStore.taps("учёба"))
        assertEquals(listOf(plan), restoredStore.plans())
        assertEquals(listOf(entry), restoredStore.load().entries)
    }

    @Test fun invalidBackupFilesAreRejected() {
        assertTrue(ProfileBackup.parse("") is BackupValidation.Invalid)
        assertTrue(ProfileBackup.parse("not json") is BackupValidation.Invalid)
        assertTrue(ProfileBackup.parse("""{"app":"other","formatVersion":1}""") is BackupValidation.Invalid)
        assertTrue(
            ProfileBackup.parse(
                """{"app":"ru.afe.lifequest","formatVersion":99,"profile":{},"settings":{},"plans":[],"log":[]}"""
            ) is BackupValidation.Invalid
        )
        assertTrue(
            ProfileBackup.parse(
                """{"app":"ru.afe.lifequest","formatVersion":1,"profile":{"ready":true,"name":""},"settings":{},"plans":[],"log":[]}"""
            ) is BackupValidation.Invalid
        )
        assertTrue(
            ProfileBackup.parse(
                """{"app":"ru.afe.lifequest","formatVersion":1,"profile":{"ready":true,"name":"А"},"settings":{},"plans":[],"log":[["Дело",99,10,100]]}"""
            ) is BackupValidation.Invalid
        )
    }

    @Test fun corruptedJsonNeverOverwritesStoredDataAndSupportsRollback() {
        val main = InMemoryPrefs()
        val backup = InMemoryPrefs()
        val corruptedRaw = """[["Зал",0,50,1797395430000], BROKEN"""
        val corruptedPlans = """[BROKEN"""
        main.edit()
            .putBoolean("ready", true)
            .putString("name", "Старый")
            .putInt("hero", 0)
            .putString("log", corruptedRaw)
            .putString("plans", corruptedPlans)
            .apply()

        val store = ProgressStore(main, backup)
        assertTrue(store.load().entries.isEmpty())
        assertTrue(store.logCorrupted)
        assertTrue(store.plans().isEmpty())
        assertTrue(store.plansCorrupted)

        // Attempting to save empty or new entries/plans must NOT overwrite corrupted storage.
        store.save(listOf(Entry("Новое", 0, 10, 100L)))
        store.savePlans(listOf(Plan("Задача", 0, 1, 200L, "id1")))
        assertEquals(corruptedRaw, main.getString("log", ""))
        assertEquals(corruptedPlans, main.getString("plans", ""))

        // Restore a valid snapshot -> pre-restore backup is created first.
        val validSnapshot = ProfileSnapshot(
            ready = true,
            name = "Новый",
            hero = 2,
            bestFloor = 3,
            globalStage = true,
            light = false,
            accent = Accent.Green,
            motion = true,
            quickTaps = emptyMap(),
            plans = emptyList(),
            entries = listOf(Entry("Учёба", 1, 40, 500L)),
            exportedAt = 1000L
        )
        store.restoreSnapshot(validSnapshot, saveCurrentBackupFirst = true)
        assertFalse(store.logCorrupted)
        assertFalse(store.plansCorrupted)
        assertTrue(store.hasPreRestoreBackup())
        assertEquals("Новый", store.name)
        assertEquals(40, store.load().total)

        // Rollback brings back the previous profile (and even preserves original corrupted raw data).
        assertTrue(store.rollbackPreRestoreBackup())
        assertEquals("Старый", store.name)
        assertEquals(corruptedRaw, main.getString("log", ""))
        assertEquals(corruptedPlans, main.getString("plans", ""))
    }

    @Test fun exportFreezesTimerButDoesNotStopItAndIncludesRelic() {
        val original = ProgressStore(InMemoryPrefs())
        original.saveProfile("Мая", 6)
        original.equipped = Relic.BLADE
        val task = Plan("Зал", 0, 1, 900_000, repeat = RepeatRule.WEEKLY, elapsed = 4000, started = 10_000)
        original.save(listOf(Entry("Зал", 0, 25, 5000)), listOf(task))
        val copy = ProfileBackup.parse(original.exportJson(70_000)) as BackupValidation.Valid
        val restored = ProgressStore(InMemoryPrefs())
        restored.restoreSnapshot(copy.snapshot)
        assertEquals(Relic.BLADE, restored.equipped)
        assertEquals(task.copy(started = 0, elapsed = 64000), restored.plans().single())
        assertEquals(task, original.plans().single())
        assertEquals(1, restored.load().treasures().active(restored.equipped)?.rank)
    }
}
