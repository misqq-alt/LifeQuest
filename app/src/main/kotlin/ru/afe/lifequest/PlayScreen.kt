package ru.afe.lifequest

import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import java.util.UUID

private enum class Mode { CHOOSE, TEAM, JOIN, SOLO, ROOM }
internal class RunHolder : ViewModel() {
    var run: Arena? = null
    var link by mutableStateOf<PartyLink?>(null)
    var duo: Duo? = null
    fun clearSession() {
        link?.close()
        link = null
        run = null
        duo = null
    }
    override fun onCleared() = clearSession()
}

// Contacts belong to this installation, outside the user's journal and its backups.
private class Friends(context: Context) {
    private val prefs = context.getSharedPreferences("party", Context.MODE_PRIVATE)
    val id = prefs.getString("id", null) ?: UUID.randomUUID().toString().take(8).uppercase().also {
        prefs.edit().putString("id", it).apply()
    }
    val names = mutableStateMapOf<String,String>().apply {
        for ((key, name) in prefs.all) if (key.startsWith("contact/") && name is String)
            put(key.substringAfter('/'), name)
    }

    fun save(other: String, name: String) {
        names[other] = name
        prefs.edit().putString("contact/$other", name).apply()
    }
    fun remove(other: String) {
        names.remove(other)
        prefs.edit().remove("contact/$other").apply()
    }
}

@Composable
internal fun PlayScreen(name: String, hero: Int, progress: Progress, store: ProgressStore, exit: () -> Unit) {
    val context = LocalActivity.current as? ComponentActivity ?: return
    val holder = remember { ViewModelProvider(context)[RunHolder::class.java] }
    val friends = remember { Friends(context) }
    val me = remember {
        val safeName = name.filterNot { it.isISOControl() }.trim().take(18).ifBlank { "Герой" }
        PlayerCard(friends.id, safeName, hero, progress.stats.map { it.coerceIn(0, 10_000_000) })
    }
    var mode by rememberSaveable { mutableStateOf(if (holder.run == null) Mode.CHOOSE else Mode.SOLO) }
    var training by rememberSaveable { mutableStateOf<Zone?>(null) }
    val link = holder.link
    val status = link?.status?.collectAsState()?.value
    var address by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var expected by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun back() {
        error = null
        when (mode) {
            Mode.CHOOSE -> exit()
            Mode.SOLO -> { holder.clearSession(); training = null; mode = Mode.CHOOSE }
            Mode.TEAM -> mode = Mode.CHOOSE
            Mode.JOIN, Mode.ROOM -> { holder.clearSession(); pin = ""; mode = Mode.TEAM }
        }
    }

    DisposableEffect(holder) {
        onDispose { if (!context.isChangingConfigurations) holder.clearSession() }
    }
    if (mode == Mode.SOLO) {
        if(holder.run==null && training==null && store.checkpoint!=null) {
            holder.run=restoreRun(store.checkpoint,store.journey)
        }
        BattleScreen(holder.run?.hero ?: hero, progress, store, holder, null, {}, ::back, training)
        return
    }
    if (mode == Mode.ROOM && link != null && status?.peer != null) {
        val peer = status.peer
        val duo = remember(link) { holder.duo ?: Duo(link, peer).also { holder.duo = it } }
        BattleScreen(hero, progress, store, holder, duo, {
            if (peer.id in friends.names) {
                Label("✓  В друзьях", 14, colors.accent)
            } else Action("Добавить в друзья", size = 14, height = 43) { friends.save(peer.id, peer.name) }
        }, ::back)
        return
    }

    BackHandler { back() }
    val rooms = rememberRooms(if (status?.listening == true) friends.id else null, mode == Mode.TEAM)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundControl("Назад", Mark.BACK, ::back)
            Spacer(Modifier.width(14.dp))
            Label(when (mode) {
                Mode.TEAM -> "Вдвоём"
                Mode.ROOM -> "Лобби"
                Mode.JOIN -> "Вход в комнату"
                else -> "Арена"
            }, 24, modifier = Modifier.weight(1f))
            if (mode == Mode.CHOOSE) Label("Рекорд  ·  ${store.bestFloor}", 14, colors.accent)
        }
        Gap(18)
        key(mode) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 26.dp)) {
                when (mode) {
                    Mode.CHOOSE -> {
                        val items = remember(progress) { progress.treasures() }
                        var selected by remember { mutableStateOf(store.equipped) }
                        var open by rememberSaveable { mutableStateOf(false) }
                        val active = items.active(selected)
                        val resume = remember { restoreRun(store.checkpoint,store.journey) }
                        var confirm by rememberSaveable { mutableStateOf(false) }
                        if(confirm) Dialog(onDismissRequest={ confirm=false }) {
                            Column(Modifier.fillMaxWidth().background(colors.bg,RoundedCornerShape(20.dp))
                                .verticalScroll(rememberScrollState()).padding(18.dp),
                                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                                Label("Начать заново?",20)
                                Label("При старте нового боя прежнее сохранение будет заменено.",15,colors.sub)
                                Action("Новый забег",primary=true) { confirm=false;holder.run=soloArena(hero,progress,store.equipped,world=store.journey);mode=Mode.SOLO }
                                Action("Отмена") { confirm=false }
                            }
                        }
                        if(resume!=null) {
                            Action("Продолжить  ·  этаж ${resume.floor+1}",primary=true) {
                                holder.run=resume;training=null;mode=Mode.SOLO
                            }
                            Gap(6)
                            Label("${heroSpec(resume.hero).name}  ·  ${resume.hp} HP  ·  ${resume.path?.coins} мон.",14,colors.sub)
                            Gap(12)
                        }
                        RosterCard(me, "Твой герой")
                        Gap(9)
                        RelicSlot(items, active) { open = true }
                        if (open) RelicDialog(items, active, { open = false }) {
                            selected = it
                            store.equipped = it
                        }
                        Gap(15)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Action(if(resume==null) "В одиночку" else "Новый забег", Modifier.weight(1f), primary = resume==null) { if(resume!=null) confirm=true else mode=Mode.SOLO }
                            Action("Вдвоём", Modifier.weight(1f), active = true) { mode = Mode.TEAM }
                        }
                        Gap(10)
                        var help by rememberSaveable { mutableStateOf(false) }
                        Action("Правила забега и метки элиты",height=42,size=14) { help=true }
                        if(help) ArenaGuide { help=false }
                        Gap(18)
                        Label("Путь по этажам", 20)
                        Gap(6)
                        Label("На каждом чётном этаже новая арена. Нажми на локацию, чтобы увидеть врагов.", 14, colors.sub)
                        Gap(14)
                        RouteMap(store.bestFloor, hero) { zone -> training = zone; mode = Mode.SOLO }
                    }
                    Mode.TEAM -> {
                        RosterCard(me, "Мой ID  ·  ${friends.id}")
                        Gap(12)
                        Label("Подключитесь к одной сети Wi-Fi. Один игрок создаёт комнату, второй выбирает её ниже или вводит адрес и код.", 15, colors.sub)
                        Gap(15)
                        Action("Создать комнату", primary = true) {
                            holder.link = PartyLink(me).also { it.start() }
                            mode = Mode.ROOM
                        }
                        Gap(9)
                        Action("Войти по адресу") { address = ""; expected = null; mode = Mode.JOIN }
                        Gap(22)
                        RoomList(friends, rooms) { id, ip ->
                            expected = id
                            address = ip
                            mode = Mode.JOIN
                        }
                    }
                    Mode.JOIN -> {
                        val target = expected
                        Label(if (target != null) "Комната  ·  ${friends.names[target] ?: target}" else "Адрес ведущего", 17)
                        Gap(8)
                        Input(address, "Например, 192.168.1.15", 15, null, { address = it.trim(); error = null })
                        Gap(18)
                        Label("Код комнаты", 17)
                        Gap(8)
                        Input(pin, "6 цифр", 6, error, { pin = it.filter { ch -> ch in '0'..'9' }; error = null })
                        Gap(18)
                        Action("Подключиться", primary = true) {
                            val ip = lanAddress(address)
                            when {
                                ip == null -> error = "Введи локальный IPv4-адрес с экрана ведущего."
                                pin.length != 6 -> error = "Нужны все шесть цифр."
                                else -> {
                                    holder.link = PartyLink(me, ip, pin, expected).also { it.start() }
                                    mode = Mode.ROOM
                                }
                            }
                        }
                        Gap(14)
                        Label("Адрес и код видны на экране создателя комнаты. Используйте одинаковую версию игры.", 14, colors.sub)
                    }
                    Mode.ROOM -> {
                        if (link == null || status?.error != null) {
                            Label(status?.error ?: "Комната закрыта. Создай новую или войди к другу.", 16)
                            Gap(16)
                            Action("К списку комнат", primary = true, onClick = ::back)
                        } else {
                            RosterCard(me, if (link.guest) "Участник" else "Ведущий  ·  ${friends.id}")
                            Gap(16)
                            if (status?.listening == true) {
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card)
                                    .padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Label("Код комнаты", 15, colors.sub)
                                    Label(link.pin, 38, colors.accent)
                                    Gap(8)
                                    Label("Адрес для входа", 14, colors.sub)
                                    for (ip in status.addresses) Label(ip, 18)
                                    if (status.addresses.isEmpty()) Label("Проверь подключение к Wi-Fi", 14)
                                }
                                Gap(16)
                                Label("1 / 2   ·   Ждём второго игрока", 17)
                                Gap(6)
                                Label("Покажи код другу. На втором телефоне нужно открыть «Играть» → «Вдвоём» и выбрать твою комнату.", 15, colors.sub)
                            } else Label(if (link.guest) "Подключаемся…" else "Открываем комнату…", 16)
                            Gap(20)
                            Action(if (link.guest) "Отмена" else "Закрыть комнату", onClick = ::back)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
internal fun RosterCard(card: PlayerCard, role: String) {
    val p = card.progress
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        HeroScene(card.hero, p.stage, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(colors.bg), portrait = true)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Label(role, 12, colors.accent, bold = true)
            Label(card.name, 18)
            Label("${formsFor(card.hero)[p.stage]}  ·  Ур. ${level(p.total)}", 14, colors.sub)
        }
    }
}

@Composable
private fun RoomList(friends: Friends, rooms: Map<String, String>, connect: (String, String) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var nick by rememberSaveable { mutableStateOf("") }
    var id by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Label("Комнаты рядом", 19)
    Gap(8)
    if (rooms.isEmpty()) Label("Ищем открытые комнаты в сети…", 14, colors.sub)
    for ((other, ip) in rooms) {
        Action("${friends.names[other] ?: other}   ·   Войти", active = true) { connect(other, ip) }
        Gap(6)
    }
    Gap(18)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Друзья  ·  ${friends.names.size}", 19, modifier = Modifier.weight(1f))
        Action(if (adding) "Отмена" else "＋ По ID", Modifier.width(102.dp), height = 44, size = 14) {
            adding = !adding
        }
    }
    Gap(10)
    if (adding) {
        Input(nick, "Имя друга", 18, null, { nick = it; error = null })
        Gap(8)
        Input(id, "ID из 8 символов", 8, error, { id = it.trim().uppercase(); error = null })
        Gap(8)
        Action("Добавить в друзья", primary = true) {
            when {
                nick.isBlank() -> error = "Введи имя друга."
                id == friends.id -> error = "Это твой ID. Попроси друга назвать свой."
                !id.matches(Regex("[A-F0-9]{8}")) -> error = "Проверь ID на экране «Вдвоём» у друга."
                else -> { friends.save(id, nick.trim()); adding = false; nick = ""; id = "" }
            }
        }
        Gap(14)
    }
    if (friends.names.isEmpty() && !adding)
        Label("Сохрани напарника в лобби или добавь по ID. Когда друг создаст комнату в этой сети, рядом с его именем появится кнопка входа.", 14, colors.sub)
    for ((other, name) in friends.names) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(name, 16)
                Label(other, 13, colors.sub)
            }
            rooms[other]?.let { ip ->
                Action("Войти", Modifier.width(76.dp), height = 45, active = true) { connect(other, ip) }
                Spacer(Modifier.width(6.dp))
            }
            Action("×", Modifier.width(46.dp), height = 46, size = 22, description = "Удалить из друзей") { friends.remove(other) }
        }
    }
}

@Composable
private fun RouteMap(best: Int, hero: Int, train: (Zone) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    if (selected >= 0) Dialog(onDismissRequest = { selected = -1 }) {
        FieldGuide(Zone.entries[selected], hero, train, { delta ->
            selected = (selected + delta + Zone.entries.size) % Zone.entries.size
        }) { selected = -1 }
    }
    val assets = LocalContext.current.assets
    val images = remember {
        listOf("arena.png", "zones.png").map { file ->
            assets.open(file).use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })!!.asImageBitmap()
            }
        }
    }
    Zone.entries.forEachIndexed { index, zone ->
        val start = zone.firstFloor
        val bitmap = remember(zone) { when(index) {
            0 -> images[0]
            in 1..3 -> images[1]
            else -> frontier(zone).asImageBitmap()
        } }
        val w = if (index in 1..3) bitmap.width / 3 else bitmap.width
        val left = if(index in 1..3) (index - 1) * w else 0
        Box(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(17.dp)).clickable { selected = index }) {
            Canvas(Modifier.matchParentSize()) {
                drawImage(bitmap, IntOffset(left, 0), IntSize(w, (w * size.height / size.width).toInt().coerceIn(1, bitmap.height)),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                drawRect(Brush.horizontalGradient(listOf(Color(0xf2091121), Color(0x9a091121), Color(0x35091121))))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(zone.title, 17, Color.White)
                    Gap(3)
                    Label(zone.bossName, 14, Color(0xffc7d5e9))
                }
                Label(if (best >= start) "✓  $start" else "Этаж  $start  ›", 14, Color(0xff96f8cf),
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xdb131f31)).padding(8.dp), bold = true)
            }
        }
        Gap(9)
    }
}

@Composable
private fun FieldGuide(zone: Zone, hero: Int, train: (Zone) -> Unit, move: (Int) -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val art = remember { BattleArt(context.assets, hero) }
    val motion = LocalMotion.current
    val actors = remember(zone) {
        zone.roster.mapIndexed { i, kind ->
            Monster(kind, if (kind.boss) 180f else 90f + 90f * i,
                if (kind.boss) 104f else 178f, kind.health, 0f)
        }
    }
    val time = remember(zone) { mutableFloatStateOf(0f) }
    LaunchedEffect(zone, motion) {
        if (motion) {
            val start = withFrameMillis { it }
            while (true) {
                time.floatValue = withFrameMillis { (it - start) % 120000 / 1000f }
                delay(65L)
            }
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.bg)
        .verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(360f / 216f).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))) {
            drawIntoCanvas {
                val c = it.nativeCanvas
                c.save()
                c.scale(size.width / 360f, size.height / 216f)
                c.clipRect(0f, 0f, 360f, 216f)
                art.preview(c, zone, actors, time.floatValue, motion)
                c.restore()
            }
        }
        Column(Modifier.padding(16.dp)) {
            Label(zone.title, 14, colors.accent)
            Gap(3)
            Label(zone.bossName, 22)
            Gap(8)
            Label(zone.hint, 15, colors.ink)
            Gap(10)
            Label(when (zone) {
                Zone.FOREST -> "Слизни, летучие мыши и малые големы"
                Zone.FROST -> "Волки, ледяные огоньки и йети"
                Zone.VOLCANO -> "Бесы, фениксы и великаны"
                Zone.RUINS -> "Скарабеи, кобры и мумии"
                Zone.GRAVE -> "Черепа, призраки и жнецы"
                Zone.MARSH -> "Споры, мухи и жабы"
                Zone.MILL -> "Шестерни, дроны и танки"
                Zone.KEEP -> "Бесенята, вороны и рыцари"
                Zone.VOID -> "Очи, кометы и орбитальные стражи"
            }, 14, colors.sub)
            Gap(16)
            Action("Тренировка с боссом", primary = true, height = 48) { train(zone) }
            Gap(9)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("←", Modifier.width(48.dp), height = 48, size = 21, description = "Предыдущая арена") { move(-1) }
                Action("Закрыть", Modifier.weight(1f), height = 48, onClick = close)
                Action("→", Modifier.width(48.dp), height = 48, size = 21, description = "Следующая арена") { move(1) }
            }
        }
    }
}
