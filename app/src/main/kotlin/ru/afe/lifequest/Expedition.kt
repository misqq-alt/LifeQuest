package ru.afe.lifequest

import kotlin.math.*
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

internal enum class Elite(val title:String,val mark:String,val color:Int) {
    STORM("Грозовой","ϟ",0x5bc8ff), BOMB("Взрывной","!",0xff834f), SPLIT("Делящийся","×",0x91ee73),
    WARD("Защитник","◇",0xffda69), BLINK("Телепорт","✦",0xdba2ff)
}
internal enum class Rarity(val title:String,val tint:Long) {
    COMMON("Обычный",0xffacb7c8), GREEN("Необычный",0xff64df92), BLUE("Редкий",0xff65b9ff),
    PURPLE("Эпический",0xffc992ff), GOLD("Легендарный",0xffffba57), CURSE("Проклятый",0xffff7275)
}
internal enum class Loot(val title:String,val rarity:Rarity,val perk:String,val price:Int) {
    STONE("Точило",Rarity.COMMON,"+12% базового урона",6),
    ROOT("Корень жизни",Rarity.GREEN,"+25 HP и лечение на 25",9),
    RING("Кольцо ветра",Rarity.BLUE,"+15% базовой скорости атаки",12),
    PEARL("Жемчужина",Rarity.PURPLE,"Блок на этаже, до 3. При лимите лечит на 12 HP",18),
    SUN("Осколок солнца",Rarity.GOLD,"+32% базового урона",24),
    BLOOD("Кровавый пакт",Rarity.CURSE,"Первый пакт удваивает урон, повторы дают +35% базы. Каждый раз −50% макс. HP",0)
}
internal enum class Road(val label:String) { SAFE("Прямой путь"), ELITE("Элита"), SHOP("Магазин"), CHEST("Сундук"), ALTAR("Алтарь") }
internal data class Fork(val site:Road,val goods:List<Loot>)
internal fun fork(seed:Int,floor:Int):Fork {
    val r=Random(seed xor floor*11731)
    val locations=listOf(Road.SHOP,Road.CHEST,Road.ALTAR).shuffled(Random(seed + (floor-1)/3))
    val site=locations[(floor-1)%3]
    return Fork(site,when(site) {
        Road.SHOP -> listOf(Loot.STONE,Loot.ROOT,Loot.RING,Loot.PEARL,Loot.SUN).shuffled(r).take(3)
        Road.CHEST -> listOf(if(r.nextInt(10)==0) Loot.SUN else listOf(Loot.STONE,Loot.ROOT,Loot.RING,Loot.PEARL).random(r))
        else -> listOf(Loot.BLOOD)
    })
}

internal class Expedition(val world:Journey, val seed:Int = Random.nextInt()) {
    val loot=mutableListOf<Loot>()
    var coins=0
    var road=Road.SAFE
    var charge=world.goals.count { it.complete }.coerceAtMost(3)*10
    var ultimate=0f
    var shake=0f
    var arrival=0f
    var petTime=0f
    var pulse=0f
    var impactCount=0
    var critCount=0
    var castCount=0
    var faded=0f
    var beam=-1f
    var beamTime=0f
    var wellX=0f
    var wellY=0f
    var pull=0f
    val pools=mutableListOf<Boulder>()
    val notes=ArrayDeque<Pair<Float,Float>>()
    fun resetFloor() {
        pools.clear();notes.clear()
        beamTime=0f;pull=0f;arrival=0f;ultimate=0f;petTime=0f;pulse=0f;shake=0f;faded=0f
    }
}
internal val Arena.ultimateName get() = when(hero) {
    0 -> "Землетрясение"
    5 -> "Небесный залп"
    6 -> "Кузня солнца"
    7 -> "Шаг теней"
    8 -> "Рассвет"
    else -> when(stage) { 0 -> "Буря страниц"; 1 -> "Химический шторм"; else -> "Остановка времени" }
}
internal val Arena.recipe get() = when(hero) {
    0,6,7 -> Boon.POWER to Boon.REACH
    5,8 -> Boon.HASTE to Boon.VOLLEY
    else -> Boon.POWER to Boon.HASTE
}
internal val Arena.evolved get() = path!=null && boonRank(recipe.first)>0 && boonRank(recipe.second)>0
internal val Arena.lightning get() = path?.world?.worn?.contains(Goods.PATH)==true
internal val Arena.evolutionName get() = when {
    lightning -> "Грозовая цепь"
    hero==0 -> "Огненный молот титана"
    hero==5 -> "Дождь небесных стрел"
    hero==6 -> "Вулканическое сердце"
    hero==7 -> "Вихрь клинков"
    hero==8 -> "Созвездие"
    stage==0 -> "Вращающаяся библиотека"
    stage==1 -> "Алхимический взрыв"
    else -> "Чёрная дыра"
}
internal val Arena.weaponName get() = if(evolved) evolutionName else heroSpec(hero).attackTitle(stage)

internal val Arena.ultimateHelp get() = when(hero) {
    0 -> "Пятикратный урон по площади и замедление. Даёт 1,1 с защиты."
    5 -> "Стрелы поражают всех врагов на поле."
    6 -> "Пламя накрывает арену и даёт до двух блоков (всего до трёх)."
    7 -> "Атакует все цели и даёт неуязвимость на 2,2 с."
    8 -> "Бьёт по всем врагам и восстанавливает 1/6 здоровья."
    else -> when(stage) {
        0 -> "Бьёт по всем врагам и замедляет их на 2 с."
        1 -> "Взрывает колбы под врагами. Сиреневые лужи наносят им урон."
        else -> "На 3,5 с останавливает врагов и замораживает ловушки."
    }
}

internal fun Arena.equip(item:Loot) {
    val p=checkNotNull(path)
    p.loot+=item
    when(item) {
        Loot.ROOT -> { maxHp+=25; hp+=25 }
        Loot.BLOOD -> { maxHp=max(1,maxHp/2); hp=min(maxHp,hp) }
        Loot.PEARL -> if (boonRank(Boon.BARRIER) + (treasure?.takeIf { it.item == Relic.WARD }?.value ?: 0) +
            p.loot.count { it == Loot.PEARL } > 3) hp=min(maxHp,hp+12)
        else -> Unit
    }
    limitStats()
}
internal fun Arena.travel(boon:Boon,road:Road,item:Loot?=null): Boolean {
    val p=path ?: return false
    if(phase!=Phase.REWARD || practice!=null || boon !in choices) return false
    val f=fork(p.seed,floor)
    if(road!=Road.SAFE && road!=Road.ELITE && road!=f.site) return false
    if(road==f.site) {
        if(item==null || item !in f.goods) return false
        if(road==Road.SHOP) {
            if(p.coins<item.price) return false
            p.coins-=item.price
        }
        if(item==Loot.BLOOD && maxHp<2) return false
        equip(item)
    } else if(item!=null) return false
    if(road==Road.SAFE) hp=min(maxHp,hp+maxHp/8)
    p.road=road
    p.resetFloor()
    val old=evolved
    advance(boon)
    if(!old && evolved) effects.add(Burst(x,y,65f,"Эволюция!",crit=true))
    return true
}

internal fun Arena.ultimate():Boolean {
    val p=path ?: return false
    if (phase!=Phase.FIGHT || hp<=0 || p.charge<100 || p.ultimate>0) return false
    p.charge=0
    p.ultimate=when {
        hero==2 && stage==2 -> 3.5f
        hero==7 -> 2.2f
        else -> 1.35f
    }
    p.castCount++
    p.shake=.24f
    effects.add(Burst(x,y,96f,ultimateName,crit=true))
    when (hero) {
        0 -> {
            for(m in monsters) if(hypot(x-m.x,y-m.y)<210+m.radius) {
                hit(m,damage*5);m.slow=2f;m.slowScale=.18f
            }
            immunity=max(immunity,1.1f)
        }
        5 -> for(m in monsters) { hit(m,damage*3.8f);effects.add(Burst(m.x,m.y,20f,"",dash=true)) }
        6 -> { shields=min(3,shields+2);for(m in monsters) hit(m,damage*2.6f) }
        7 -> { immunity=2.2f;for(m in monsters) hit(m,damage*2.8f) }
        8 -> { hp=min(maxHp,hp+maxHp/6);for(m in monsters) hit(m,damage*2.3f) }
        else -> if(stage!=2) for(m in monsters) {
            hit(m,damage*3)
            if(stage==1) p.pools.add(Boulder(m.x,m.y,-2.5f))
            else { m.slow=2f;m.slowScale=.18f }
        }
    }
    return true
}
internal fun Arena.evolutionStrike(target:Monster) {
    if(!evolved) return
    val p=checkNotNull(path)
    when {
        lightning -> {
            var last=target
            val chain=mutableSetOf<Monster>()
            repeat(4) {
                val m=monsters.filter { it.hp>0 && it !in chain }.minByOrNull { hypot(it.x-last.x,it.y-last.y) } ?: return
                for(i in 1..6) effects.add(Burst(last.x+(m.x-last.x)*i/6,last.y+(m.y-last.y)*i/6,5f,"",dash=true))
                chain.add(m);hit(m,damage*.74f); last=m
            }
        }
        hero==2 && stage==2 -> { p.wellX=target.x;p.wellY=target.y;p.pull=1.4f }
        hero==2 && stage==0 -> Unit
        hero==5 || hero==8 -> for(m in monsters) {
            hit(m,damage*.31f)
            for(i in 0..3) effects.add(Burst(m.x,m.y-i*8,4f,"",dash=true))
        }
        else -> {
            val px=if(hero==2) target.x else x
            val py=if(hero==2) target.y else y
            val r=if(hero==2) 92f else reach+29f
            effects.add(Burst(px,py,r,"",crit=true))
            for(m in monsters) if(hypot(m.x-px,m.y-py)<r+m.radius) hit(m,damage*.81f)
        }
    }
}

internal fun Arena.specialTick(dt:Float) {
    val p=path?:return
    p.ultimate=max(0f,p.ultimate-dt)
    p.shake=max(0f,p.shake-dt)
    p.arrival=max(0f,p.arrival-dt)
    p.pull=max(0f,p.pull-dt)
    p.petTime-=dt
    if(p.petTime<=0f && (Goods.FOX in p.world.worn || Goods.OWL in p.world.worn)) {
        if(Goods.OWL in p.world.worn) { hp=min(maxHp,hp+2);p.petTime=8f }
        else {
            if(Goods.FOX in p.world.worn) monsters.filter { it.hp>0 }.minByOrNull { hypot(it.x-x,it.y-y) }?.let {
                shots+=Shot(x+22,y+8,it,"",.42f,true)
            }
            p.petTime=1.6f
        }
    }
    p.pulse-=dt
    if(p.pulse<=0) {
        p.pulse=.36f
        if(evolved && !lightning && weapon==Weapon.BOOK) {
            for(m in monsters) if(hypot(m.x-x,m.y-y)<78+m.radius) hit(m,damage*.67f)
        }
        if(hero==2 && stage==1) for(m in monsters)
            if(p.pools.any { it.remaining<0 && hypot(m.x-it.x,m.y-it.y)<52+m.radius }) hit(m,damage*.72f)
        if(p.pull>0) for(m in monsters) if(hypot(m.x-p.wellX,m.y-p.wellY)<76+m.radius) hit(m,damage*.44f)
    }
    if(p.pull>0) for(m in monsters) if(!m.kind.boss && hypot(m.x-p.wellX,m.y-p.wellY)<130) {
        m.x+=(p.wellX-m.x)*dt*3f;m.y+=(p.wellY-m.y)*dt*3f
    }
    if(p.ultimate>0 && weapon==Weapon.SPELL && hero==2) return
    if(p.beamTime>0) {
        p.beamTime-=dt
        if(p.beamTime<=0) {
            if(abs(x-p.beam)<15) hurt(23)
            for(i in 0..20) effects.add(Burst(p.beam,i*30f,14f,"",danger=true))
        }
    }
    for(i in p.pools.lastIndex downTo 0) {
        val pool=p.pools[i]
        if(pool.remaining<0) {
            pool.remaining+=dt
            if(pool.remaining>=0) p.pools.removeAt(i)
        } else {
            pool.remaining-=dt
            if(hypot(pool.x-x,pool.y-y)<29) hurt(9)
            if(pool.remaining<=0) p.pools.removeAt(i)
        }
    }
    val b=boss
    if(b?.kind==Kind.DEVOURER) {
        val d=hypot(b.x-x,b.y-y).coerceAtLeast(1f)
        val f=if(time%6<3) 45f else -45f
        x=(x+dt*f*(b.x-x)/d).coerceIn(18f,342f)
        y=(y+dt*f*(b.y-y)/d).coerceIn(26f,574f)
    }
    for(m in monsters) {
        if(m.elite==null || m.hp<=0f) continue
        m.ability-=dt
        if(m.ability>0) continue
        m.ability=3.4f
        when(m.elite) {
            Elite.STORM -> rocks.add(Boulder(x,y,1.1f))
            Elite.BLINK -> {
                effects.add(Burst(m.x,m.y,25f,""))
                m.x=if(x<180) x+88 else x-88
                m.y=y;effects.add(Burst(m.x,m.y,25f,""))
            }
            Elite.WARD -> for(other in monsters) if (other!==m && !other.kind.boss && hypot(m.x-other.x,m.y-other.y)<115) other.block=true
            else -> Unit
        }
    }
}
internal fun Arena.onKill(m:Monster) {
    val p=path?:return
    if (!m.summoned && p.ultimate <= 0f) p.charge=(p.charge+6).coerceAtMost(100)
    if (!m.summoned) p.coins+=if(m.kind.boss) 5 else if(m.elite!=null) 3 else 1
    if(!m.kind.boss) {
        if(p.notes.size>=3) p.notes.removeFirst()
        p.notes.addLast(m.x to m.y)
    }
    if(m.elite==Elite.BOMB) rocks.add(Boulder(m.x,m.y,.86f))
    if(m.elite==Elite.SPLIT) for(s in listOf(-1,1)) {
        monsters+=Monster(zone.roster.first(),(m.x+18*s).coerceIn(18f,342f),m.y,m.maxHp*.22f,m.speed*1.3f).apply { summoned=true }
    }
    if(m.kind.boss && p.road==Road.ELITE) equip(if(floor%2==0) Loot.SUN else Loot.PEARL)
}
