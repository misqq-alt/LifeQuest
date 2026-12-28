package ru.afe.lifequest

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.*
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

private data class Hud(
    val hp: Int, val maxHp: Int, val shields: Int, val kills: Int, val floor: Int,
    val boss: Int?, val warning: Boolean, val rain: Boolean, val dashTenths: Int,
    val charge:Int,val charged:Boolean,val otherHp: Int?, val localPick: Int, val remotePick: Int
)

private fun Arena.local(guest: Boolean) = if (guest) checkNotNull(ally) else this

private fun Arena.hud(duo: Duo?): Hud {
    val guest = duo?.link?.guest == true
    val me = local(guest)
    return Hud(me.hp, me.maxHp, me.shields, kills, floor, boss?.hp?.roundToInt(),
        (boss?.windup ?: 0f) > 0, rocks.isNotEmpty(), ceil(me.dashCooldown * 10f).toInt().coerceAtLeast(0),
        path?.charge ?: 0,path?.let { it.charge==100 && it.ultimate<=0 } == true,
        if (guest) hp else ally?.hp, duo?.localPick ?: -1, duo?.remotePick ?: -1)
}

@Composable
internal fun BattleScreen(
    hero: Int, progress: Progress, store: ProgressStore, holder: RunHolder, duo: Duo?,
    friendButton: @Composable () -> Unit, exit: () -> Unit, practice: Zone? = null
) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val guest = duo?.link?.guest == true
    val world=remember { store.journey }
    val audio=remember { CombatSound(activity,world) }
    var finale by remember { mutableStateOf(false) }
    var game by remember { mutableStateOf(duo?.game ?: holder.run ?: soloArena(hero, progress, store.equipped, practice, world)) }
    val art = remember(game) { BattleArt(activity.assets, game.hero, game.ally?.hero,game.path?.world?.outfit() ?: Outfit()) }
    var phase by remember { mutableStateOf(game.phase) }
    var hud by remember { mutableStateOf(game.hud(duo)) }
    val frame = remember { mutableIntStateOf(0) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var stick by remember { mutableStateOf(Offset.Zero) }
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    val motion = LocalMotion.current

    fun stopInput() {
        origin = null
        stick = Offset.Zero
    }
    fun sync() {
        if (duo != null) game = duo.game
        if(phase!=game.phase && game.phase==Phase.REWARD) {
            if(practice==null) {
                store.bestFloor=game.cleared
                if(duo==null) {
                    val saved=store.journey
                    store.journey=saved.copy(trophies=saved.trophies+game.zone)
                    store.checkpoint=game.checkpoint()
                }
            }
            finale=motion && duo==null
        }
        if(duo==null && practice==null && phase!=game.phase && game.phase==Phase.DEFEAT && store.checkpoint!=null) store.checkpoint=null
        game.path?.let { audio.sync(it) }
        phase = game.phase
        hud = game.hud(duo)
        if (phase != Phase.FIGHT || hud.hp == 0) stopInput()
        frame.intValue++
    }
    fun pause() {
        stopInput()
        if (duo != null) duo.action(Duo.PAUSE) else game.pause()
        sync()
    }
    fun start() {
        if (duo != null) duo.action(0)
        else {
            if (phase == Phase.DEFEAT || phase == Phase.REWARD) game = soloArena(hero, progress, store.equipped, practice, world)
            if(practice==null && game.phase==Phase.READY) store.checkpoint=null
            holder.run = game
            game.start()
        }
        sync()
    }
    fun dash() {
        if (duo == null) game.dash(stick.x, stick.y)
        else duo.action(Duo.DASH, stick.x, stick.y)
        sync()
    }
    BackHandler {
        when (phase) {
            Phase.FIGHT -> pause()
            Phase.PAUSE -> start()
            else -> exit()
        }
    }
    DisposableEffect(duo) {
        if (duo == null) holder.run = game
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) pause()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(phase,game,finale) {
        if (duo==null && (phase==Phase.FIGHT || finale)) {
            withContext(Dispatchers.Default) {
                if(world.sound) { Score.strike; Score.crash }
                if(world.music) Score.loop
            }
            if(!finale) audio.start(checkNotNull(game.path))
            try { awaitCancellation() } finally { audio.release() }
        }
    }
    LaunchedEffect(finale) {
        if(!finale) return@LaunchedEffect
        val start=withFrameNanos { it }
        var last=start
        while(last-start<580000000L) {
            val now=withFrameNanos { it }
            val dt=(now-last)*.00000000042f
            last=now
            game.time+=dt
            game.effects.forEach { it.life=(it.life-dt).coerceAtLeast(0f) }
            game.path?.let { it.shake=(it.shake-dt).coerceAtLeast(0f) }
            frame.intValue++
        }
        finale=false
    }
    LaunchedEffect(duo, if (duo == null) phase else null) {
        if (duo == null && phase != Phase.FIGHT) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (duo != null || game.phase == Phase.FIGHT) {
            val now = withFrameNanos { it }
            var delta = ((now - last) / 1e9f).coerceIn(0f, .1f)
            last = now
            if (duo != null) {
                try {
                    if (duo.update(delta, stick.x, stick.y)) sync()
                } catch (_: Exception) {
                    duo.link.fail("Не удалось синхронизировать бой. Проверьте версии игры и создайте комнату заново.")
                    return@LaunchedEffect
                }
            } else {
                while (delta > 0f) {
                    val step = min(delta, 1f / 60f)
                    game.tick(step, stick.x, stick.y)
                    delta -= step
                }
                sync()
            }
        }
    }
    if (duo != null && phase == Phase.READY) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
            Label("Лобби  ·  2 / 2", 25)
            Gap(6)
            Label("Совместный забег", 16, colors.accent)
            Gap(18)
            RosterCard(duo.link.self, if (hud.localPick >= 0) "Ты  ·  Готов" else "Ты")
            Gap(9)
            RosterCard(duo.peer, if (hud.remotePick >= 0) "Напарник  ·  Готов" else "Напарник")
            Gap(8)
            friendButton()
            Gap(20)
            Label("Сложность группы", 18)
            Gap(6)
            Label("Врагов на треть больше, у боссов на 75% больше здоровья. Если один герой падёт, второй сможет вернуть его, пройдя этаж.", 15, colors.sub)
            Gap(20)
            Action(if (hud.localPick >= 0) "Готов  ·  отменить" else "Готов", primary = true) {
                if (hud.localPick >= 0) pause() else start()
            }
            Gap(10)
            Action("Покинуть комнату", onClick = exit)
            Gap(12)
            Label("Бой начнётся, когда оба будут готовы. Веди пальцем для движения и жми «Рывок» для уклонения.", 14, colors.sub)
        }
        return
    }

    val me = game.local(guest)
    Column(Modifier.fillMaxSize().background(Color(0xff0e1423))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Label(if (practice != null) "Тренировка  ·  ${game.zone.bossName}" else "${game.zone.title}  ·  ${hud.floor}", 16, Color.White)
                Gap(2)
                Label(when {
                    hud.hp == 0 && phase == Phase.FIGHT -> "Напарник продолжает бой"
                    practice != null && hud.boss == null -> game.zone.title
                    hud.rain && hud.boss == null -> "Смени направление!"
                    hud.boss == null -> "Побеждено  ${hud.kills} / ${game.quota}"
                    hud.rain || hud.warning -> "Уходи из красной зоны!"
                    game.boss?.let { it.hp <= it.maxHp * .5f } == true -> "Ярость  ·  ${game.zone.bossName}"
                    else -> game.zone.bossName
                }, 14, if (hud.warning || hud.rain) Color(0xffff957f) else Color(0xffb4c7e1))
            }
            if (phase == Phase.FIGHT) Action("Ⅱ", Modifier.width(48.dp), height = 48,
                description = "Пауза", onClick = ::pause)
        }
        HealthBar("♥  ${hud.hp} / ${hud.maxHp}" + if (hud.shields > 0) "  ◈ ${hud.shields}" else "",
            hud.hp, hud.maxHp, Color(0xff72ffcc))
        if (duo != null) {
            val other = game.local(!guest)
            HealthBar("${duo.peer.name.take(10)}   ${hud.otherHp}", other.hp, other.maxHp, Color(0xff7cd9ff))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val control = if (phase == Phase.FIGHT && hud.hp > 0) Modifier.pointerInput(game) {
                val radius = 48.dp.toPx()
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        origin = down.position
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val diff = change.position - (origin ?: down.position)
                            val length = diff.getDistance()
                            stick = diff / maxOf(radius, length)
                            if (length > radius) origin = change.position - stick * radius
                            change.consume()
                        }
                        stopInput()
                    }
                } finally { stopInput() }
            } else Modifier
            Canvas(Modifier.fillMaxSize().onSizeChanged { fieldSize = it }.then(control)) {
                frame.intValue
                val scale = min(size.width / Arena.WIDTH, size.height / Arena.HEIGHT)
                drawIntoCanvas {
                    val c = it.nativeCanvas
                    c.save()
                    c.translate((size.width - Arena.WIDTH * scale) / 2, (size.height - Arena.HEIGHT * scale) / 2)
                    c.scale(scale, scale)
                    c.clipRect(0f, 0f, Arena.WIDTH, Arena.HEIGHT)
                    if(motion && world.shake) game.path?.let { p ->
                        if(p.shake>0) c.translate(kotlin.math.sin(game.time*152)*p.shake*17,kotlin.math.cos(game.time*107)*p.shake*15)
                    }
                    art.draw(c, game, motion, guest)
                    c.restore()
                }
                origin?.let { base ->
                    val r = 48.dp.toPx()
                    drawCircle(Color(0x42162736), r, base)
                    drawCircle(Color(0x99ffffff), r, base, style = Stroke(2.dp.toPx()))
                    drawCircle(Color(0xb4ffffff), r * .35f, base + stick * r)
                }
            }
            if (hud.boss != null) {
                val boss = game.boss
                if (boss != null) Box(Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 6.dp)
                    .fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xff401b27))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((boss.hp / boss.maxHp).coerceIn(0f, 1f))
                        .background(Color(0xffff725d)))
                }
            }
            if (phase == Phase.FIGHT && hud.hp > 0) {
                if(duo==null) UltimateControl(game,hud.charge,hud.charged,Modifier.align(Alignment.BottomEnd)
                    .padding(end=20.dp,bottom=104.dp).graphicsLayer {
                        frame.intValue
                        val s=min(fieldSize.width/Arena.WIDTH,fieldSize.height/Arena.HEIGHT)
                        if(s>0) alpha=if(game.dashOverlap(180+(fieldSize.width/2f-54.dp.toPx())/s,300+(fieldSize.height/2f-138.dp.toPx())/s,34.dp.toPx()/s)) .38f else 1f
                    }) { game.ultimate();sync() }
                DashControl(hud.dashTenths, Modifier.align(Alignment.BottomEnd)
                    .padding(end = 15.dp, bottom = 17.dp).graphicsLayer {
                        // Keep the touch target fixed, even when a player or danger marker passes under it.
                        frame.intValue
                        val scale = min(fieldSize.width / Arena.WIDTH, fieldSize.height / Arena.HEIGHT)
                        if (scale > 0) {
                            val x = Arena.WIDTH / 2 + (fieldSize.width / 2f - 54.dp.toPx()) / scale
                            val y = Arena.HEIGHT / 2 + (fieldSize.height / 2f - 56.dp.toPx()) / scale
                            alpha = if (game.dashOverlap(x, y, 39.dp.toPx() / scale)) .35f else 1f
                        }
                    }, ::dash)
            }
            if (phase != Phase.FIGHT && !finale) {
                Box(Modifier.fillMaxSize().background(Color(0x77071120)), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(18.dp).widthIn(max = 410.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp)).background(colors.bg)
                        .verticalScroll(rememberScrollState()).padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Label(when (phase) {
                            Phase.READY -> game.zone.title
                            Phase.REWARD -> if (practice == null) "Этаж ${game.floor} пройден!" else "Босс побеждён!"
                            Phase.DEFEAT -> if (practice == null) "Забег окончен" else "Тренировка окончена"
                            else -> "Пауза"
                        }, 23, center = true)
                        Gap(8)
                        Label("${formsFor(hero)[me.stage]}  ·  ${me.weaponName}", 15, colors.accent, center = true)
                        Gap(12)
                        game.treasure?.let { relic ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                RelicIcon(relic.item, Modifier.size(38.dp))
                                Column {
                                    Label("${relic.item.title}  ${relic.tier}", 15, colors.ink, bold = true)
                                    Label(relic.item.effect(relic.rank), 14, colors.sub)
                                }
                            }
                            Gap(12)
                        }
                        if (duo==null && practice==null && (store.worldCorrupted || store.runCorrupted)) {
                            Label("Автосохранение недоступно. Восстанови копию в настройках.",14,colors.accents[0])
                            Gap(8)
                        }
                        if(phase==Phase.REWARD && practice==null && duo==null) {
                            Crossroads(game, !store.worldCorrupted && !store.runCorrupted) { boon,road,item ->
                                if(game.travel(boon,road,item)) sync()
                            }
                        } else if (phase == Phase.REWARD && practice == null) {
                            val next = Zone.forFloor(game.floor + 1)
                            Label("Дальше  ·  ${next.title}", 17, center = true)
                            Gap(4)
                            Label("${next.bossName}. ${next.hint}", 14, colors.sub, center = true)
                            Gap(10)
                            Label("Выбери усиление. На новом этаже восстановится 1/12 здоровья.", 14, colors.sub, center = true)
                            me.choices.forEachIndexed { index, boon ->
                                Gap(9)
                                val rank = me.boonRank(boon)
                                val badge = if (rank > 0) " (ур. ${rank + 1})" else ""
                                Action("${boon.title}$badge  ·  ${boon.effect}", size = 15,
                                    active = if (duo == null) null else hud.localPick == index) {
                                    if (duo == null) game.advance(boon) else duo.action(index)
                                    sync()
                                }
                            }
                        } else {
                            if (practice != null && (phase == Phase.DEFEAT || phase == Phase.REWARD)) {
                                Label("${game.zone.bossName}  ·  ${game.time.toInt()} с", 16, center = true)
                                Gap(8)
                                Label(if (phase == Phase.REWARD) "Осталось HP  ·  ${me.hp} / ${me.maxHp}" else game.zone.hint, 15, colors.sub, center = true)
                            } else if (phase == Phase.DEFEAT) {
                                Label("Пройдено этажей  ${game.cleared}  ·  Убито  ${game.totalKills}", 15, center = true)
                            } else {
                                Loadout(game)
                                Label("Веди пальцем для движения. Рывок уводит от опасности или следует за джойстиком. Атака автоматическая.",
                                    15, colors.sub, center = true)
                                Gap(14)
                                Label("Урон ${me.damage.roundToInt()}   ·   Здоровье ${me.maxHp}", 15, center = true)
                                Label("Дальность ${me.reach.roundToInt()}   ·   ${(10 / me.period).roundToInt() / 10f} атак/с",
                                    14, colors.sub, center = true)
                                Gap(12)
                                Label(game.zone.bossName, 17)
                                Label(game.zone.hint, 14, colors.sub, center = true)
                            }
                            if (me.boons.isNotEmpty()) {
                                Gap(14)
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(colors.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Label("Собранные усиления", 14)
                                    me.boons.forEach { (boon, count) ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Label(boon.title, 13, colors.accent, Modifier.weight(1f), bold = false)
                                            Label("×$count", 13)
                                        }
                                    }
                                }
                            }
                            Gap(12)
                            Label(if (practice != null) "Тренировка не влияет на рекорд и XP" else "Рекорд по этажам  ·  ${store.bestFloor}", 14, colors.accent, center = true)
                            Gap(14)
                            Action(when {
                                hud.localPick >= 0 -> "Отменить готовность"
                                phase == Phase.READY -> "Начать бой"
                                phase == Phase.DEFEAT || phase == Phase.REWARD -> "Ещё раз"
                                else -> "Продолжить"
                            }, primary = true) { if (hud.localPick >= 0) pause() else start() }
                        }
                        if (duo != null) {
                            Gap(10)
                            Label(if (hud.remotePick >= 0) "Напарник готов" else "Ждём напарника", 14, colors.accent)
                        }
                        Gap(9)
                        Action(if (duo != null) "Покинуть комнату" else if (practice != null) "К выбору режима" else if (phase == Phase.PAUSE || phase == Phase.REWARD)
                            if(game.cleared>0 && !store.worldCorrupted && !store.runCorrupted) "Выйти  ·  пройдено этажей ${game.cleared}" else "Завершить забег" else "К выбору режима", height = 48, onClick = exit)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthBar(label: String, hp: Int, limit: Int, tint: Color) {
    Row(Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Label(label, 14, tint, bold = true)
        Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(Color(0xff324059))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((hp.toFloat() / limit).coerceIn(0f, 1f)).background(tint))
        }
    }
}

@Composable
private fun DashControl(tenths: Int, modifier: Modifier, dash: () -> Unit) {
    val ready = tenths == 0
    val mint = Color(0xff72ffcc)
    val color = if (ready) mint else Color(0xffacd0ff)
    Box(modifier.size(78.dp).clip(CircleShape).background(Color(0xde0b192b))
        .semantics {
            contentDescription = "Рывок"
            role = Role.Button
            if (ready) onClick { dash(); true } else disabled()
        }.pointerInput(ready) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                if (ready) dash()
            }
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().padding(3.dp)) {
            drawCircle(Color(0xff324458), style = Stroke(3.dp.toPx()))
            drawArc(color, -90f, 360f * (1f - tenths / (Arena.DASH_COOLDOWN * 10)).coerceIn(0f, 1f),
                false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            if (ready) {
                val d = 8.dp.toPx()
                for (i in -1..1) {
                    val tip = center + Offset((i + .5f) * d, -d)
                    for (side in listOf(-1f, 1f)) drawLine(mint, tip - Offset(.65f * d, side * .8f * d),
                        tip, 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        if (ready) Label("Рывок", 13, mint, Modifier.padding(top = 22.dp), bold = true)
        else Label("${tenths / 10f} с", 16, color)
    }
}

private fun Arena.dashOverlap(cx: Float, cy: Float, radius: Float): Boolean {
    fun near(px: Float, py: Float, r: Float): Boolean {
        val dx = cx - px
        val dy = cy - py
        return dx * dx + dy * dy < (radius + r) * (radius + r)
    }
    if (near(x, y, 24f) || ally?.let { near(it.x, it.y, 24f) } == true) return true
    for (m in monsters) {
        if (near(m.x, m.y, m.radius) || m.windup > 0 && near(m.aimX, m.aimY, Arena.SLAM)) return true
    }
    return rocks.any { near(it.x, it.y, Boulder.RADIUS) }
}
