package ru.afe.lifequest

import android.animation.ValueAnimator
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.hypot
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private var widgetAction by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        widgetAction = intent.action
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = ProgressStore(
            getSharedPreferences("hero", MODE_PRIVATE),
            getSharedPreferences("hero_backup", MODE_PRIVATE)
        )
        if (savedInstanceState == null) widgetAction = intent.action
        setContent { LifeQuest(store, widgetAction) { widgetAction = null } }
    }

    override fun onResume() {
        super.onResume()
        PlanWidget.refresh(this)
    }
}

internal enum class Screen(val title: String) {
    Welcome("Путь героя"), Name("Имя героя"), Choose("Выбор героя"),
    Home("Путь героя"), Battle("Арена"), Settings("Настройки"),
    Record("Новое дело"), PlanTask("Задача"), EditPlan("Изменить задачу"),
    Finish("Выполнение"), EditEntry("Изменить дело")
}

@Composable
private fun LifeQuest(store: ProgressStore, widgetAction: String?, consume: () -> Unit) {
    val context = LocalContext.current
    var plans by remember { mutableStateOf(store.plans()) }
    var completing by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPlanId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingEntryIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var addAfterSetup by rememberSaveable { mutableStateOf(false) }
    fun updatePlans(list: List<Plan>) {
        if (store.plansCorrupted) {
            Toast.makeText(context, "Список задач повреждён и защищён от перезаписи", Toast.LENGTH_SHORT).show()
            return
        }
        plans = list.sortedBy { it.due }
        store.savePlans(plans)
        PlanWidget.refresh(context)
    }
    var screen by rememberSaveable { mutableStateOf(if (store.ready) Screen.Home else Screen.Welcome) }
    var heroOrigin by rememberSaveable { mutableStateOf(Screen.Settings) }
    var name by rememberSaveable { mutableStateOf(store.name) }
    var hero by rememberSaveable { mutableIntStateOf(store.hero) }
    var light by remember { mutableStateOf(store.light) }
    var accent by remember { mutableStateOf(store.accent) }
    var progress by remember { mutableStateOf(store.load()) }
    var reward by remember { mutableStateOf(store.migrationEffect(progress)) }
    var motion by remember { mutableStateOf(store.motion) }
    var preRestorePreview by remember { mutableStateOf<BackupPreview?>(null) }
    LaunchedEffect(screen) {
        if (screen == Screen.Settings) preRestorePreview = withContext(Dispatchers.IO) { store.preRestorePreview() }
    }
    var pendingImport by remember { mutableStateOf<BackupValidation.Valid?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var confirmRollback by remember { mutableStateOf(false) }
    var showRelics by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filterSkill by rememberSaveable { mutableIntStateOf(-1) }
    var journey by remember { mutableStateOf(store.journey) }
    fun saveWorld(next: Journey) {
        if (store.worldCorrupted) {
            Toast.makeText(context, "Данные мира защищены. Восстанови копию в настройках.", Toast.LENGTH_SHORT).show()
            return
        }
        store.journey = next
        journey = next
    }
    val today = localDue(clockMillis()).toLocalDate()
    val ledger = remember(progress, today) { Ledger(progress,today) }
    LaunchedEffect(ledger, journey.badges) {
        val unlocked = ledger.available(journey)
        if (!store.worldCorrupted && journey.badges != unlocked) saveWorld(journey.copy(badges = unlocked))
    }
    val pager = rememberPagerState(pageCount = { 4 })
    val focus = LocalFocusManager.current
    LaunchedEffect(pager, focus) {
        snapshotFlow { pager.isScrollInProgress }.collect { active ->
            if (active) focus.clearFocus(force = true)
        }
    }
    val planScroll = rememberLazyListState()
    val animateHero = remember(pager, planScroll) {
        { !pager.isScrollInProgress && !planScroll.isScrollInProgress && pager.currentPage == 0 && !showRelics }
    }
    val journalScroll = rememberLazyListState()
    val statsScroll = rememberLazyListState()
    val worldScroll = rememberLazyListState()
    var worldSection by rememberSaveable { mutableIntStateOf(0) }
    val lists = remember { listOf(planScroll, journalScroll, statsScroll, worldScroll) }

    fun reloadFromStore() {
        worldSection = 0
        showRelics = false
        journey = store.journey
        plans = store.plans()
        query = ""
        filterSkill = -1
        progress = store.load()
        name = store.name
        hero = store.hero
        light = store.light
        accent = store.accent
        motion = store.motion
        preRestorePreview = null
        reward = null
        lists.forEach { it.requestScrollToItem(0) }
        pager.requestScrollToPage(0)
        PlanWidget.refresh(context)
    }

    val pageScope = rememberCoroutineScope()
    var readingBackup by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        pageScope.launch {
            try {
                // Capture one consistent version of the profile before leaving the UI thread.
                val snapshot = store.snapshot()
                val omitted = store.omittedSections()
                withContext(Dispatchers.IO) {
                    val payload = ProfileBackup.encode(snapshot, omitted = omitted)
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(payload)
                    } ?: error("Не удалось открыть файл для записи")
                }
                Toast.makeText(context, if (omitted.isNotEmpty()) "Сохранена частичная копия без повреждённых разделов."
                    else "Резервная копия сохранена", Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, "Ошибка экспорта: ${e.message ?: "неизвестно"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || readingBackup) return@rememberLauncherForActivityResult
        pageScope.launch {
            readingBackup = true
            try {
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { ProfileBackup.parseStream(it) }
                        ?: BackupValidation.Invalid("Не удалось прочитать файл")
                }
                when (result) {
                    is BackupValidation.Valid -> pendingImport = result
                    is BackupValidation.Invalid -> importError = result.reason
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                importError = e.message ?: "Не удалось прочитать файл"
            } finally {
                readingBackup = false
            }
        }
    }

    LaunchedEffect(Unit) { store.markMigrated() }
    fun go(next: Screen) {
        showRelics = false
        reward = null
        screen = next
    }
    fun chooseHero() {
        heroOrigin = screen
        go(Screen.Choose)
    }
    LaunchedEffect(widgetAction) {
        if (widgetAction == PlanWidget.ADD || widgetAction == PlanWidget.OPEN) {
            journey = store.journey
            val add = widgetAction == PlanWidget.ADD
            if (store.ready) {
                name = store.name
                hero = store.hero
                planScroll.requestScrollToItem(0)
                pager.requestScrollToPage(0)
                go(if (add) Screen.PlanTask else Screen.Home)
            } else addAfterSetup = add
        }
        consume()
    }
    fun back() {
        when (screen) {
            Screen.Choose -> if (store.ready) {
                hero = store.hero
                go(heroOrigin)
            } else go(Screen.Name)
            Screen.Name -> if (store.ready) {
                name = store.name
                go(Screen.Settings)
            } else go(Screen.Welcome)
            Screen.Record, Screen.PlanTask, Screen.EditPlan, Screen.Finish, Screen.EditEntry, Screen.Settings -> {
                editingPlanId = null
                editingEntryIndex = null
                completing = null
                go(Screen.Home)
            }
            else -> Unit
        }
    }
    // A long jump shouldn't render every intermediate list, calendar and hero scene.
    suspend fun selectPage(index: Int) {
        if (motion && kotlin.math.abs(index - pager.currentPage) == 1) pager.animateScrollToPage(index)
        else pager.scrollToPage(index)
    }
    BackHandler(screen == Screen.Home && pager.currentPage != 0) {
        pageScope.launch { selectPage(0) }
    }
    BackHandler(screen != Screen.Battle && screen != Screen.Home && screen != Screen.Welcome) { back() }

    val corruptedNotice = remember(store.logCorrupted,store.plansCorrupted,store.worldCorrupted,store.runCorrupted) {
        val sections = buildList {
            if (store.logCorrupted) add("журнал")
            if (store.plansCorrupted) add("задачи")
            if (store.worldCorrupted) add("мир")
            if (store.runCorrupted) add("забег")
        }
        if (sections.isEmpty()) null else
            "Не удалось прочитать данные — ${sections.joinToString()}. Перезапись этих разделов приостановлена. " +
                (if (store.runCorrupted || store.worldCorrupted) "Автосохранение забега недоступно. " else "") +
                "Экспорт включает только исправные разделы. Восстанови полную копию в настройках."
    }

    ThemeReveal(light, accent, motion, screen == Screen.Settings, { mode, choice ->
        if (light != mode) {
            store.light = mode
            light = mode
        }
        if (accent != choice) {
            store.accent = choice
            accent = choice
        }
    }) { toggle ->
        val header: @Composable () -> Unit = { Header(screen, ::back, { showRelics = true }) { go(Screen.Settings) } }
        if (showRelics && screen == Screen.Home) {
            val items = remember(progress) { progress.treasures() }
            RelicDialog(items, items.active(store.equipped), { showRelics = false }) {
                store.equipped = it
                Toast.makeText(context, it?.let { relic -> "Выбрано для соло · ${relic.title}" } ?: "Реликвия снята", Toast.LENGTH_SHORT).show()
            }
        }
        key(screen) {
            val padding = PaddingValues(start = 18.dp, end = 18.dp, top = 7.dp, bottom = 32.dp)
            if (screen == Screen.Battle) {
                PlayScreen(name, hero, progress, store) { journey = store.journey; go(Screen.Home) }
            } else if (screen == Screen.Home) {
                val streak = ledger.streak
                val zone = ZoneId.systemDefault()
                val days = remember(progress, zone, query, filterSkill) {
                    val entries = progress.entries
                    val text = query
                    val skill = filterSkill
                    lazy { journalDays(entries, zone, text, skill) }
                }
                val ordered = remember(plans) { plans.sortedByDescending { it.started > 0L } }
                val later = ordered.indexOfFirst { it.started == 0L && localDue(it.due).toLocalDate() > today }
                Column(Modifier.fillMaxSize(),horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                    Box(Modifier.widthIn(max = 680.dp).padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 3.dp)) { header() }
                    GlassPager(pager, Modifier.weight(1f), select = { page ->
                        focus.clearFocus(force = true)
                        pageScope.launch {
                            if (page == pager.currentPage) {
                                if (motion) lists[page].animateScrollToItem(0) else lists[page].scrollToItem(0)
                            } else selectPage(page)
                        }
                    }) { page, bottom ->
                        LazyColumn(
                            Modifier.widthIn(max = 680.dp).fillMaxSize(), state = lists[page],
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottom)
                        ) {
                            when (page) {
                                0 -> {
                                    if (corruptedNotice != null) {
                                        item(key = "corrupted_banner") {
                                            Column(Modifier.padding(top = 14.dp).fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp)).background(colors.card)
                                                .border(1.dp, colors.accents[0], RoundedCornerShape(16.dp))
                                                .padding(14.dp)) {
                                                Label("Защита данных", 15, colors.accents[0])
                                                Gap(4)
                                                Label(corruptedNotice, 13, colors.sub)
                                            }
                                        }
                                    }
                                    item(key = "dashboard") {
                                        DisposableEffect(reward) {
                                            val shown = reward
                                            onDispose { if (shown != null && reward === shown) reward = null }
                                        }
                                        CompositionLocalProvider(LocalIdleAllowed provides animateHero) {
                                            Dashboard(name, hero, progress, reward, streak.current, journey, ledger, ::chooseHero)
                                        }
                                    }
                                    item(key = "plan_actions") {
                                        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(IntrinsicSize.Min)
                                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Action("Играть", Modifier.weight(1f).fillMaxHeight(), primary = true, icon=Mark.PLAY) {
                                                go(Screen.Battle)
                                            }
                                            Action("Записать дело", Modifier.weight(1.25f).fillMaxHeight(), icon=Mark.PLUS) {
                                                editingEntryIndex = null
                                                go(Screen.Record)
                                            }
                                        }
                                        PlanHeader {
                                            editingPlanId = null
                                            go(Screen.PlanTask)
                                        }
                                    }
                                    if (plans.isEmpty()) item(key = "empty_plan") { EmptyPlan() }
                                    items(ordered.size, key = { "plan_${ordered[it].id}" }) { i ->
                                        val plan = ordered[i]
                                        if (i == later) {
                                            Gap(18)
                                            Label("Дальше  ·  ${ordered.size - later}", 17, colors.sub)
                                        }
                                        PlanRow(
                                            plan = plan,
                                            complete = {
                                                if (plan.started > 0L) updatePlans(plans.switchTimer(plan.id, System.currentTimeMillis()))
                                                completing = plan.id
                                                go(Screen.Finish)
                                            },
                                            edit = {
                                                editingPlanId = plan.id
                                                go(Screen.EditPlan)
                                            },
                                            remove = { updatePlans(plans - plan) },
                                            toggle = {
                                                val switching = plan.started == 0L && plans.any { it.started > 0 }
                                                updatePlans(plans.switchTimer(plan.id, System.currentTimeMillis()))
                                                if (switching) Toast.makeText(context, "Предыдущий замер на паузе", Toast.LENGTH_SHORT).show()
                                            },
                                            reset = { updatePlans(plans.map { if (it.id == plan.id) it.copy(elapsed = 0, started = 0) else it }) },
                                            skip = { updatePlans(plans.afterCompletion(plan, System.currentTimeMillis())) }
                                        )
                                    }
                                }
                                1 -> {
                                    journal(
                                        progress = progress, days = days.value, query = query, skill = filterSkill,
                                        search = { text, skill -> query = text; filterSkill = skill; journalScroll.requestScrollToItem(0) },
                                        edit = { index ->
                                            editingEntryIndex = index
                                            go(Screen.EditEntry)
                                        },
                                        remove = { index ->
                                            if (!store.logCorrupted) {
                                                reward = null
                                                progress = store.save(progress.entries.toMutableList().apply { removeAt(index) })
                                            }
                                        }
                                    )
                                }
                                2 -> {
                                    item("calendar") { ActivityCalendar(ledger) }
                                    statistics(progress)
                                }
                                else -> worldPage(ledger, journey, progress, hero, ::saveWorld, worldScroll, worldSection) { worldSection = it }
                            }
                        }
                    }
                }
            } else {
                val scroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(padding)) {
                    header()
                    when (screen) {
                        Screen.Settings -> Settings(
                            light = light,
                            toggle = toggle,
                            name = name,
                            hero = hero,
                            stage = progress.stage,
                            rename = { go(Screen.Name) },
                            chooseHero = ::chooseHero,
                            setMotion = { enabled ->
                                store.motion = enabled
                                motion = enabled
                            },
                            corruptedWarning = corruptedNotice,
                            preRestorePreview = preRestorePreview,
                            onExport = {
                                val stamp = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                                exportLauncher.launch("lifequest-backup-$stamp.json")
                            },
                            onImport = {
                                if (!readingBackup) importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                else Toast.makeText(context, "Проверяю файл…", Toast.LENGTH_SHORT).show()
                            },
                            onRollback = { confirmRollback = true },
                            gameplay = { GameOptions(journey,::saveWorld) }
                        )
                        Screen.Welcome -> Welcome { go(Screen.Name) }
                        Screen.Name -> NameStep(hero, progress.stage, name, store.ready, { name = it }) {
                            name = name.trim()
                            if (store.ready) {
                                store.saveProfile(name, hero)
                                go(Screen.Settings)
                            } else go(Screen.Choose)
                        }
                        Screen.Choose -> Choose(hero, progress.stage, store.ready, journey,
                            onSelect = { hero = it },
                            onPreview = { scope.launch { if (motion) scroll.animateScrollTo(0) else scroll.scrollTo(0) } },
                            onConfirm = {
                                val destination = when {
                                    store.ready -> heroOrigin
                                    addAfterSetup -> Screen.PlanTask
                                    else -> Screen.Home
                                }
                                store.saveProfile(name, hero)
                                go(destination)
                                addAfterSetup = false
                            })
                        Screen.Record, Screen.PlanTask, Screen.EditPlan, Screen.Finish, Screen.EditEntry -> {
                            val plan = plans.firstOrNull { screen == Screen.Finish && it.id == completing }
                            val planToEdit = plans.firstOrNull { screen == Screen.EditPlan && it.id == editingPlanId }
                            val entryIndex = editingEntryIndex
                            val entryToEdit = if (screen == Screen.EditEntry && entryIndex != null) {
                                progress.entries.getOrNull(entryIndex)
                            } else null

                            val missingTarget = (screen == Screen.Finish && plan == null) ||
                                (screen == Screen.EditPlan && planToEdit == null) ||
                                (screen == Screen.EditEntry && entryToEdit == null)

                            if (missingTarget) {
                                LaunchedEffect(Unit) { go(Screen.Home) }
                            } else Record(
                                planning = screen == Screen.PlanTask || screen == Screen.EditPlan,
                                plan = plan,
                                editPlan = planToEdit,
                                editEntry = entryToEdit,
                                history = remember(progress, plans) { shortcuts(progress.entries, plans, store::taps) },
                                tap = store::tap,
                                schedule = { scheduled ->
                                    if (screen == Screen.PlanTask) {
                                        planScroll.requestScrollToItem(0)
                                        updatePlans(plans + scheduled)
                                        go(Screen.Home)
                                    } else if (screen == Screen.EditPlan && planToEdit != null) {
                                        updatePlans(plans.map { if (it.id == planToEdit.id) scheduled else it })
                                        editingPlanId = null
                                        go(Screen.Home)
                                    }
                                }
                            ) { entry ->
                                if (store.logCorrupted) {
                                    Toast.makeText(context, "Журнал повреждён и защищён от перезаписи", Toast.LENGTH_LONG).show()
                                    return@Record
                                }
                                if (screen == Screen.EditEntry && entryToEdit != null && entryIndex != null) {
                                    val updatedList = progress.entries.toMutableList().apply {
                                        set(entryIndex, entry)
                                    }
                                    val beforeStage = progress.stage
                                    progress = store.save(updatedList)
                                    editingEntryIndex = null
                                    if (progress.stage > beforeStage) {
                                        Toast.makeText(context, "Новая форма: ${formsFor(hero)[progress.stage]}!", Toast.LENGTH_SHORT).show()
                                    }
                                    pager.requestScrollToPage(1)
                                    screen = Screen.Home
                                } else if (screen == Screen.Record || (screen == Screen.Finish && plan != null && plan in plans)) {
                                    val remaining = plan?.let { plans.afterCompletion(it, entry.time) }
                                    planScroll.requestScrollToItem(0)
                                    journalScroll.requestScrollToItem(0)
                                    pager.requestScrollToPage(0)
                                    reward = progress.reward(entry)
                                    if (!motion) {
                                        val notice = listOfNotNull("+${entry.points} XP", reward?.message).joinToString(" · ")
                                        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
                                        reward = null
                                    }
                                    val oldRanks = progress.treasures()
                                    progress = store.save(progress.entries + entry, remaining)
                                    val upgrades = progress.treasures().filterIndexed { i, relic -> relic.rank > oldRanks[i].rank }
                                    if (upgrades.isNotEmpty()) {
                                        val message = upgrades.joinToString { "${it.item.title} ${it.tier}" }
                                        Toast.makeText(context, "Реликвии · $message", Toast.LENGTH_LONG).show()
                                    }
                                    query = ""
                                    filterSkill = -1
                                    if (remaining != null) {
                                        plans = remaining
                                        completing = null
                                        PlanWidget.refresh(context)
                                    }
                                    screen = Screen.Home
                                }
                            }
                        }
                        Screen.Home, Screen.Battle -> Unit
                    }
                }
            }
        }

        pendingImport?.let { valid ->
            val p = valid.preview
            val exportDate = if (p.exportedAt > 0L) {
                Instant.ofEpochMilli(p.exportedAt).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
            } else "не указана"
            AlertDialog(
                onDismissRequest = { pendingImport = null },
                containerColor = colors.card,
                title = { Text("Восстановить профиль?") },
                text = {
                    Text(
                        "Герой: ${p.name} (${heroSpec(p.hero).name})\n" +
                            "Уровень: ${p.level} (${p.totalXp} XP)\n" +
                            "Записей в журнале: ${p.entryCount}\n" +
                            "Задач в плане: ${p.planCount}\n" +
                            "Рекорд арены: ${p.bestFloor} эт.\n" +
                            "Дата копии: $exportDate\n\n" +
                            (if (p.omitted.isEmpty()) "" else "Частичная копия. Пустые разделы заменят текущие данные — ${p.omitted.joinToString()}.\n\n") +
                            "Перед импортом текущий профиль будет автоматически сохранён в резервную копию.",
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                dismissButton = {
                    TextButton(onClick = { pendingImport = null }) { Text("Отмена") }
                },
                confirmButton = {
                    TextButton(onClick = {
                        store.restoreSnapshot(valid.snapshot, saveCurrentBackupFirst = true)
                        pendingImport = null
                        reloadFromStore()
                        screen = if (store.ready) Screen.Home else Screen.Welcome
                        Toast.makeText(context, "Профиль восстановлен", Toast.LENGTH_SHORT).show()
                    }) { Text("Импортировать") }
                }
            )
        }

        importError?.let { err ->
            AlertDialog(
                onDismissRequest = { importError = null },
                containerColor = colors.card,
                title = { Text("Некорректный файл") },
                text = { Text(err, Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = {
                    TextButton(onClick = { importError = null }) { Text("Понятно") }
                }
            )
        }

        if (confirmRollback) {
            val preview = preRestorePreview
            AlertDialog(
                onDismissRequest = { confirmRollback = false },
                containerColor = colors.card,
                title = { Text("Откатить импорт?") },
                text = {
                    Text(
                        if (preview != null)
                            "Вернуть профиль «${preview.name}» (ур. ${preview.level}, ${preview.totalXp} XP) до последнего импорта?" +
                                (if (preview.omitted.isEmpty()) "" else "\n\nВернутся и повреждённые разделы — ${preview.omitted.joinToString()}.")
                        else "Вернуть профиль до последнего импорта?",
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                },
                dismissButton = {
                    TextButton(onClick = { confirmRollback = false }) { Text("Отмена") }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRollback = false
                        if (store.rollbackPreRestoreBackup()) {
                            reloadFromStore()
                            screen = if (store.ready) Screen.Home else Screen.Welcome
                            Toast.makeText(context, "Предыдущий профиль восстановлен", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Откатить") }
                }
            )
        }
    }
}

// Capture the old palette once and uncover the live screen without recreating its text fields.
@Composable
private fun ThemeReveal(
    light: Boolean, accent: Accent, motion: Boolean, settingsOpen: Boolean, change: (Boolean, Accent) -> Unit,
    content: @Composable ((Offset, Boolean, Accent) -> Unit) -> Unit
) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    SideEffect {
        val bars = WindowCompat.getInsetsController(window ?: return@SideEffect, view)
        bars.isAppearanceLightStatusBars = light
        bars.isAppearanceLightNavigationBars = light
    }
    val palette = remember(light, accent) { paletteFor(light, accent) }
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val fraction = remember { Animatable(1f) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    var center by remember { mutableStateOf(Offset.Zero) }
    var busy by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalPalette provides palette, LocalMotion provides motion) {
        val scheme = remember(palette, light) {
            (if (light) lightColorScheme() else darkColorScheme()).copy(
                primary = palette.accent,
                onPrimary = if (light) Color.White else palette.bg,
                background = palette.bg, onBackground = palette.ink,
                surface = palette.card, onSurface = palette.ink,
                surfaceVariant = palette.surface2, onSurfaceVariant = palette.sub,
                outline = palette.track
            )
        }
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize().drawWithContent {
                if (!motion || !settingsOpen) {
                    drawContent()
                    return@drawWithContent
                }
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                previous?.let { old ->
                    val radius = hypot(max(center.x, size.width-center.x), max(center.y, size.height-center.y))
                    val hole = Path().apply { addOval(Rect(center, radius * fraction.value)) }
                    clipPath(hole, ClipOp.Difference) { drawImage(old) }
                }
            }.background(palette.bg).safeDrawingPadding().imePadding()) {
                RelicHost {
                    content { origin, mode, choice ->
                        if (!busy) scope.launch {
                            busy = true
                            try {
                                if (motion && ValueAnimator.areAnimatorsEnabled()) {
                                    center = origin
                                    fraction.snapTo(0f)
                                    previous = try { layer.toImageBitmap() }
                                    catch (_: IllegalStateException) { null }
                                }
                                change(mode, choice)
                                if (previous != null) fraction.animateTo(1f, tween(460))
                            } finally {
                                previous = null
                                busy = false
                            }
                        }
                    }
                }
            }
        }
    }
}
