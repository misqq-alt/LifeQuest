package ru.afe.lifequest

import org.json.JSONArray
import org.json.JSONObject

// Only complete floors are saved. Projectiles, enemies, timers and pending taps are never deserialised.
internal fun Arena.checkpoint(): String {
    val expedition=checkNotNull(path)
    require(phase==Phase.REWARD && practice==null && ally==null)
    return JSONObject().apply {
        put("hero",hero);put("stats",JSONArray(initialStats));put("floor",floor)
        put("hp",hp);put("max",maxHp);put("kills",totalKills)
        put("seed",expedition.seed);put("charge",expedition.charge);put("coins",expedition.coins)
        put("wear",JSONArray(expedition.world.worn.map { it.name }))
        put("loot",JSONArray(expedition.loot.map { it.name }))
        put("relic",treasure?.item?.name.orEmpty());put("score",treasure?.score ?: 0)
        put("choices",JSONArray(choices.map { it.name }))
        put("ranks",JSONObject().also { o -> boons.forEach { (k,v) -> o.put(k.name,v) } })
    }.toString()
}

internal fun restoreRun(raw:String?,world:Journey):Arena? {
    if (raw==null) return null
    return runCatching {
        val o=JSONObject(raw)
        fun strings(key:String,limit:Int)=o.getJSONArray(key).run {
            require(length()<=limit)
            List(length()) { getString(it) }
        }
        val hero=o.getInt("hero")
        val floor=o.getInt("floor")
        require(world.unlocked(hero) && floor in 1..4096)
        val stats=o.getJSONArray("stats")
        require(stats.length()==4)
        val entries=List(4) { i -> Entry("Старт",i,stats.getInt(i).also { require(it>=0) },0) }
        require(entries.sumOf { it.points.toLong() }<=Int.MAX_VALUE)
        val worn=strings("wear",Goods.entries.size).map { Goods.valueOf(it) }.toSet()
        require(worn.all { it in world.bought })
        val p=Expedition(world.copy(worn=worn),o.getInt("seed"))
        p.coins=o.getInt("coins").also { require(it>=0) }
        p.charge=o.getInt("charge").also { require(it in 0..100) }
        val relic=o.getString("relic").takeIf { it.isNotEmpty() }?.let {
            Treasure(Relic.valueOf(it),o.getInt("score")).also { t -> require(t.rank>0) }
        }
        val game=Arena(hero,Progress(entries),treasure=relic,path=p)
        val ranks=o.getJSONObject("ranks")
        val levels=Boon.entries.map { boon -> ranks.optInt(boon.name,0).also { require(it in 0..minOf(floor,boon.maxRank)) } }
        require(levels.sum()==floor-1)
        levels.forEachIndexed { i,n -> repeat(n) { game.applyBoon(Boon.entries[i]) } }
        strings("loot",floor*2).forEach { game.equip(Loot.valueOf(it)) }
        game.limitStats()
        // Heart and Root can be taken before or after the pact. Their order affects the final cap.
        val gains=game.boonRank(Boon.HEART)*35+p.loot.count { it==Loot.ROOT }*25
        val upper=game.legacyHp + gains
        val savedMax=o.getInt("max").also { require(it in 1..upper) }
        val savedHp=o.getInt("hp").also { require(it in 1..savedMax) }
        game.maxHp=minOf(savedMax, game.startingHp + gains)
        game.hp=minOf(savedHp, game.maxHp)
        game.floor=floor
        game.kills=game.quota
        game.totalKills=o.getInt("kills").also { require(it>=0) }
        game.choices=strings("choices",3).map { Boon.valueOf(it) }
        require(game.choices.distinct().size==3)
        game.phase=Phase.REWARD
        game
    }.getOrNull()
}
