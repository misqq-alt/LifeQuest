package ru.afe.lifequest

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable internal fun UltimateControl(game:Arena,charge:Int,ready:Boolean,modifier:Modifier,fire:()->Unit) {
    val color=if(ready) Color(0xffffdc7d) else Color(0xffcdb4ff)
    Box(modifier.size(68.dp).clip(CircleShape).background(Color(0xe4121631))
        .border(3.dp,color,CircleShape).semantics { contentDescription="${game.ultimateName}, $charge%" }
        .clickable(enabled=ready,role=Role.Button,onClick=fire),contentAlignment=Alignment.Center) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(charge/100f).align(Alignment.BottomCenter)
            .background(color.copy(alpha=.18f)))
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Label("✦",20,color)
            Label(if(ready) "Ульта" else "$charge%",13,color,bold=true)
        }
    }
}

@Composable internal fun Loadout(game:Arena) {
    val path=game.path ?:return
    val pair=game.recipe
    fun need(b:Boon)= (if(game.boonRank(b)>0) "✓ " else "")+b.title
    Column(Modifier.fillMaxWidth().background(colors.card,RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Label("✦  ${game.ultimateName}  ·  ${path.charge}%",15,colors.accent,bold=true)
        Label(game.ultimateHelp,14)
        Label("Заряд за убийства и урон по боссу. При 100% нажми ✦ над рывком. Пока ульта действует, заряд не копится.",13,colors.sub)
        if(game.practice==null) {
            HorizontalRule()
            Label(if(game.evolved) "✓  ${game.evolutionName}" else "Эволюция  ·  ${game.evolutionName}",15,bold=true)
            Label("${need(pair.first)} + ${need(pair.second)}",14,colors.sub)
            if(path.loot.isNotEmpty()) Label(path.loot.groupingBy { it }.eachCount().entries.joinToString { "${it.key.title} ×${it.value}" },13,colors.sub)
        }
    }
    Gap(10)
}
@Composable private fun HorizontalRule() = Box(Modifier.fillMaxWidth().height(1.dp).background(colors.track))

@Composable internal fun Crossroads(game:Arena, saved:Boolean, travel:(Boon,Road,Loot?)->Unit) {
    val p=checkNotNull(game.path)
    val fork=remember(game,game.floor) { fork(p.seed,game.floor) }
    var boon by rememberSaveable(game.floor) { mutableStateOf<Boon?>(null) }
    var road by rememberSaveable(game.floor) { mutableStateOf(Road.SAFE) }
    var goods by rememberSaveable(game.floor) { mutableStateOf<Loot?>(null) }
    val next=Zone.forFloor(game.floor+1)
    Label("${next.title}   ·   ${p.coins} мон.",16,colors.accent)
    Gap(8)
    if(boon==null) {
        Label("1 из 2  ·  Усиление",18)
        Gap(4)
        Label(if(game.evolved) "✓  ${game.evolutionName}" else
            "${game.evolutionName}  ·  ${game.recipe.first.title} + ${game.recipe.second.title}",14,colors.sub,center=true)
        for(b in game.choices) {
            val part=!game.evolved && (b==game.recipe.first || b==game.recipe.second) && game.boonRank(b)==0
            Gap(8)
            Action((if(part)"✦  " else "")+b.title+"   ·   "+b.effect,size=15,active=part) { boon=b }
        }
    } else {
        Label("2 из 2  ·  Маршрут",18)
        Gap(4)
        Label("${boon?.title}  ·  На следующем этаже +1/12 HP",14,colors.sub,center=true)
        val options=listOf(Road.SAFE,fork.site,Road.ELITE)
        val accent=colors.accent
        val track=colors.track
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            options.forEachIndexed { i,r ->
                val pt=Offset((i+.5f)*size.width/3,size.height*.8f)
                val color=if(r==road) accent else track
                drawLine(color,Offset(size.width/2,4f),pt,2.dp.toPx())
                drawCircle(color,4.dp.toPx(),pt)
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            for(r in options) Action(r.label,Modifier.weight(1f),size=13,height=44,active=r==road) {
                road=r
                goods=if(r==fork.site && r!=Road.SHOP) fork.goods.single() else null
            }
        }
        Gap(9)
        when(road) {
            Road.SAFE -> Label("Ещё +1/8 здоровья перед боем.",14,colors.sub)
            Road.ELITE -> Label("Больше элитных врагов. За победу — ${if(game.floor%2==1) Loot.SUN.title else Loot.PEARL.title}.",14,colors.sub)
            else -> for(item in fork.goods) {
                val can=road!=Road.SHOP || p.coins>=item.price
                val selected=goods==item
                val tint=Color(item.rarity.tint)
                Column(Modifier.padding(vertical=3.dp).fillMaxWidth().background(Color(0xff181e32),RoundedCornerShape(12.dp))
                    .border(if(selected) 2.dp else 1.dp,if(selected)tint else Color(0xff38405f),RoundedCornerShape(12.dp))
                    .clickable(can) { goods=item }.padding(10.dp)) {
                    Label((if(selected)"✓  " else "")+item.title+"  ·  "+item.rarity.title,14,tint,bold=true)
                    Label(item.perk+(if(road==Road.SHOP) "  ·  ${item.price} мон." else ""),13,Color.White)
                    if(!can) Label("Не хватает ${item.price-p.coins} мон.",12,Color(0xffffb491))
                }
            }
        }
        Gap(9)
        val disabled=(road==Road.SHOP && goods==null) || (road==Road.ALTAR && game.maxHp<2)
        if(disabled) Label(if(road==Road.SHOP) "Выбери товар или другой путь" else "Мало здоровья для пакта",14,colors.sub)
        else Action("На этаж ${game.floor+1}  →",primary=true) { boon?.let { travel(it,road,goods) } }
        Gap(6)
        Action("Сменить усиление",size=14,height=42) { boon=null }
    }
    Gap(7)
    Label((if(saved) "Сохранено после босса. " else "")+"Монеты и предметы действуют до поражения.",12,colors.sub,center=true)
}

@Composable internal fun ArenaGuide(close:()->Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest=close) {
        Column(Modifier.fillMaxWidth().background(colors.bg,RoundedCornerShape(22.dp))
            .verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Label("Одиночный забег",21)
            Label("Победи волну врагов и босса. После каждого босса выбирай усиление и маршрут. Для эволюции собери пару, отмеченную ✦.",14,colors.sub)
            Label("С третьего этажа враги бьют на опережение. Меняй направление после появления метки. Босс в ярости атакует чаще, когда теряет половину здоровья.",14,colors.sub)
            Label("Развилки",17)
            Label("Прямой путь даёт лечение, элитный — больше противников с особыми силами и ценный предмет после победы. Третий путь меняется. В магазине трать монеты за убийства, из сундука бери подарок, у алтаря решай, стоит ли принимать проклятие.",14,colors.sub)
            Label("Элитные противники",17)
            Column(Modifier.fillMaxWidth().background(Color(0xff151e32),RoundedCornerShape(14.dp)).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Elite.entries.forEach { e ->
                    val effect=when(e) {
                        Elite.STORM->"бьёт молнией по метке"
                        Elite.BOMB->"взрывается после смерти"
                        Elite.SPLIT->"распадается на двух врагов"
                        Elite.WARD->"прикрывает соседей щитом"
                        Elite.BLINK->"прыгает к герою"
                    }
                    Label("${e.mark}  ${e.title} — $effect",14,Color(e.color or -0x1000000))
                }
            }
            Label("Сохранение",17)
            Label("При выходе продолжаешь с выбора награды за последнего побеждённого босса. Поражение или старт нового забега сбрасывают сохранение. Тренировка оставляет его на месте.",14,colors.sub)
            Action("Понятно",primary=true,onClick=close)
        }
    }
}
