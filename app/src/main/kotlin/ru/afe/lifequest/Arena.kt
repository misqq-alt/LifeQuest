package ru.afe.lifequest

import kotlin.math.*
import kotlin.random.Random

internal enum class Phase { READY, FIGHT, PAUSE, REWARD, DEFEAT }

internal enum class Weapon(val title: String, val reach: Float, val power: Float, val period: Float) {
    FISTS("Боксёрские перчатки", 56f, 20f, .42f),
    BELL("Метательная гантель", 132f, 28f, .56f),
    BAR("Штанга Титана", 68f, 48f, .70f),
    BOOK("Летящие книги", 148f, 21f, .49f),
    FLASK("Взрывные колбы", 161f, 27f, .61f),
    SPELL("Молния формул", 181f, 31f, .48f),
    ARROW("Охотничий лук", 177f, 23f, .51f),
    FAN("Тройной залп", 187f, 25f, .59f),
    STAR("Звёздная стрела", 204f, 38f, .53f),
    HAMMER("Молот", 65f, 34f, .63f),
    QUAKE("Громовой удар", 78f, 43f, .71f),
    LAVA("Разлом", 110f, 56f, .74f);

    val description get() = when (this) {
        FISTS -> "Бьёт перед собой и отталкивает врагов."
        BELL -> "Бросает гантель в ближайшего врага."
        BAR -> "Вращает штангу и бьёт всех вокруг."
        BOOK -> "Атакует издалека летящими книгами."
        FLASK -> "Колбы взрываются и задевают соседние цели."
        SPELL -> "Молния перескакивает между врагами."
        ARROW -> "Быстро стреляет в ближайшую цель издалека."
        FAN -> "Выпускает три стрелы. Если враг один, весь залп летит в него."
        STAR -> "Стрела пробивает цель и летит дальше по прямой."
        HAMMER -> "Удар молотом задевает врагов перед героем."
        QUAKE -> "Бьёт по земле и замедляет врагов вокруг."
        LAVA -> "Огненный разлом поражает врагов впереди и рядом с героем."
    }
}

internal enum class Boon(
    val title: String,
    val effect: String,
    val offensive: Boolean,
    val maxRank: Int = Int.MAX_VALUE
) {
    POWER("Напор", "+25% базового урона", offensive = true),
    HASTE("Ритм", "+18% базовой скорости атаки", offensive = true),
    CRIT("Критический удар", "+12% к шансу крита", offensive = true, maxRank = 4),
    VOLLEY("Залп", "+1 доп. снаряд или волна", offensive = true, maxRank = 3),
    HEART("Второе сердце", "+35 к запасу здоровья", offensive = false),
    REACH("Размах", "+10% базовой дальности", offensive = false),
    SLOW("Оцепенение", "Замедление врагов при ударе", offensive = false, maxRank = 3),
    DRAIN("Вампиризм", "Лечение за убийство или 5 ударов, раз в 2 с", offensive = false),
    BARRIER("Барьер", "Блок на этаже, до 3 блоков всего", offensive = false, maxRank = 3),
    STRIDE("Попутный ветер", "+7% к скорости бега", offensive = false, maxRank = 3),
    HUNTER("Охотник на боссов", "+30% к урону по боссам", offensive = true, maxRank = 3),
    NOVA("Громовой рывок", "Взрыв в конце рывка на 100% урона оружия", offensive = true, maxRank = 3),
    HEAL("Передышка", "Восстановить 40% здоровья", offensive = false)
}

internal class Monster(val kind: Kind, var x: Float, var y: Float, val maxHp: Float, val speed: Float) {
    var elite: Elite? = null
    var ability = 1.25f
    var block = false
    var summoned = false
    var hp = maxHp
    var flash = 0f
    var windup = 0f
    var rest = 0f
    var chase = 0f
    var slow = 0f
    var slowScale = 1f
    var aimX = x
    var aimY = y
    val radius get() = kind.radius
}

internal class Boulder(val x: Float, val y: Float, var remaining: Float) {
    companion object {
        const val RADIUS = 36f
        const val WARNING = 1.3f
    }
}

internal class Shot(
    var x: Float,
    var y: Float,
    val target: Monster,
    val glyph: String,
    val damageScale: Float = 1f,
    val isWave: Boolean = false
) {
    var vx = 0f
    var vy = 0f
    var piercing = false
    var remaining = 0f
    var struck: MutableSet<Monster>? = null
}

internal class Burst(
    val x: Float,
    val y: Float,
    val radius: Float,
    val text: String,
    val danger: Boolean = false,
    val crit: Boolean = false,
    val dash: Boolean = false,
    val shattered: Boolean = false
) {
    var life = .38f
}

// Fixed world coordinates and seconds keep collision checks independent of screen density.
internal class Arena(val hero: Int, progress: Progress, private val random: Random = Random.Default,
                     val treasure: Treasure? = null, val practice: Zone? = null,
                     val path: Expedition? = null) {
    companion object {
        const val WIDTH = 360f
        const val HEIGHT = 600f
        const val SLAM = 72f
        const val WINDUP = 1.15f
        const val DASH_COOLDOWN = 3.0f
        const val DASH_DURATION = 0.18f
        const val DASH_SPEED = 520f
        private val formulas = listOf("E=mc²", "Σ", "πr²", "√x", "Δ", "H₂O")

        private fun distSq(x1: Float, y1: Float, x2: Float, y2: Float): Float {
            val dx = x1 - x2
            val dy = y1 - y2
            return dx * dx + dy * dy
        }
    }

    private val spec = heroSpec(hero)
    val initialStats = progress.stats.toList()
    val stage = progress.stage
    val weapon = spec.weapons[stage]
    private val ranks = progress.stats.map { level(it) - 1 }
    private fun powerOf(item: Relic) = treasure?.takeIf { it.item == item }?.value ?: 0
    private val ward = powerOf(Relic.WARD)
    private val stride = powerOf(Relic.WING) / 100f
    // Real progress still matters, but late ranks no longer trivialise an entire expedition.
    private fun training(rank:Int):Float {
        val extra = (rank - 10).coerceAtLeast(0)
        return min(rank,10) + 18f * extra / (extra + 18f)
    }
    val legacyHp = 100 + ranks[2] * 6 + powerOf(Relic.HEART)
    val startingHp = 100 + (training(ranks[2]) * 6).roundToInt() + powerOf(Relic.HEART)
    var maxHp = startingHp
    var hp = maxHp
    var damage = weapon.power * (1f + .045f * training(ranks[0])) * (1 + powerOf(Relic.BLADE) / 100f)
    var reach = weapon.reach + min(40f, ranks[1] * 1.8f)
    var period = weapon.period / (1f + .022f * training(ranks[3])) / (1 + powerOf(Relic.GLASS) / 100f)
    private val baseDamage = damage
    private val basePeriod = period
    private val baseReach = reach
    var phase = Phase.READY
    var floor = practice?.firstFloor ?: 1
    var kills = 0
    var totalKills = 0
    val zone get() = if(duo) Zone.entries[(floor/2)%4] else Zone.forFloor(floor)
    var ally: Arena? = null
        private set
    private var guest = false
    private val duo get() = ally != null || guest
    val quota get() = if (duo) 16 + 4 * (floor - 1) else 12 + 3 * (floor - 1)
    val cleared get() = if (practice != null) 0 else if (phase == Phase.REWARD) floor else floor - 1
    var monsters = mutableListOf<Monster>()
        private set
    val shots = mutableListOf<Shot>()
    var rocks = mutableListOf<Boulder>()
        private set
    private var rainDelay = 1.2f
    var effects = mutableListOf<Burst>()
        private set
    var boss: Monster? = null
    var choices = emptyList<Boon>()
    val collectedBoons = linkedMapOf<Boon, Int>()
    val boons: Map<Boon, Int> get() = collectedBoons

    var x = WIDTH / 2
    var y = HEIGHT / 2
    var time = 0f
    var walk = 0f
    var moving = false
    var facing = 1f
    var dashStartX = x
    var dashStartY = y
    var strikeX = x
    var strikeY = y
    var angle = 0f
    var swing = 0f
    var immunity = 0f
    var dashCooldown = 0f
    var dashTime = 0f
    val dashReady get() = hp > 0 && dashCooldown <= 0f
    var shields = ward
    private var dashDirX = 0f
    private var dashDirY = 0f

    var critChance = 0f
    var critMultiplier = 1.75f
    var extraShots = 0
    var slowFactor = 1f
    private val crown = powerOf(Relic.CROWN)
    private var drainReady = 0f
    private var drainRank = 0
    private var hitCounter = 0

    private var cooldown = 0f
    private var spawnDelay = 0f
    private var spawned = 0
    private val difficulty get() = 1f + (floor - 1) * .28f + (floor - 1) * (floor - 1) * .018f
    private val pressure get() = (floor - 2).coerceIn(0, 12)
    private var nextVolley = 0f
    private var furious = false
    private var salvo = 0
    private val eliteRoute get() = path?.road == Road.ELITE
    private val chainSeen = ArrayList<Monster>(4)

    fun boonRank(boon: Boon): Int = collectedBoons[boon] ?: 0

    /** The host advances the world. Players share enemies and hazards but own their projectiles. */
    fun join(partner: Arena) {
        require(path==null && partner.path==null && treasure == null && partner.treasure == null && practice == null && partner.practice == null)
        require(partner !== this && !duo && !partner.duo && phase == Phase.READY && partner.phase == Phase.READY)
        ally = partner
        partner.guest = true
        partner.monsters = monsters
        partner.rocks = rocks
        partner.effects = effects
        x = WIDTH / 2 - 27f
        partner.x = WIDTH / 2 + 27f
    }

    fun start() {
        if (guest) return
        if (phase == Phase.READY) {
            if (practice != null) {
                path?.charge=100
                kills = quota
                spawned = quota
                spawn()
            } else repeat(if (duo) 6 else 4) { spawn() }
            spawnDelay = 1f
            nextVolley = 3.2f
            furious = false
            salvo = 0
            drainReady = 0f
            hitCounter = 0
        } else if (phase != Phase.PAUSE) return
        phase = Phase.FIGHT
        ally?.phase = phase
    }

    fun pause() {
        if (phase == Phase.FIGHT && !guest) {
            phase = Phase.PAUSE
            ally?.phase = phase
        }
    }

    /** With a neutral stick, dodge away from danger and avoid jumping into a wall. */
    fun dash(dx: Float, dy: Float): Boolean {
        if (!dashReady || phase != Phase.FIGHT || !dx.isFinite() || !dy.isFinite()) return false
        if (dx * dx + dy * dy > .01f) return dashTo(x + dx * 100f, y + dy * 100f)
        val enemy = nearestTarget()
        var awayX = if (enemy == null) facing else x - enemy.x
        var awayY = if (enemy == null) 0f else y - enemy.y
        if (boss?.windup?.let { it > 0f } == true) {
            val b = requireNotNull(boss)
            if (distSq(x, y, b.aimX, b.aimY) < SLAM * SLAM) {
                awayX = x - b.aimX
                awayY = y - b.aimY
            }
        }
        // Try eight headings, preferring the escape vector but also open space.
        val len = hypot(awayX, awayY)
        val ux = if (len < .1f) facing else awayX / len
        val uy = if (len < .1f) 0f else awayY / len
        var best = Float.NEGATIVE_INFINITY
        var bestX = x
        var bestY = y
        for (i in 0..7) {
            val a = i * (PI.toFloat() / 4)
            val dirX = ux * cos(a) - uy * sin(a)
            val dirY = uy * cos(a) + ux * sin(a)
            val tx = (x + dirX * DASH_SPEED * DASH_DURATION).coerceIn(18f, WIDTH - 18f)
            val ty = (y + dirY * DASH_SPEED * DASH_DURATION).coerceIn(26f, HEIGHT - 26f)
            var score = (dirX * ux + dirY * uy) * 25f + hypot(tx - x, ty - y)
            for (m in monsters) {
                val gap = hypot(tx - m.x, ty - m.y) - m.radius
                score -= max(0f, 35f - gap) * 2f
                if (m.windup > 0 && distSq(tx, ty, m.aimX, m.aimY) < SLAM * SLAM) score -= 150f
            }
            for (rock in rocks) {
                if (distSq(tx, ty, rock.x, rock.y) < Boulder.RADIUS * Boulder.RADIUS) score -= 120f
            }
            if (score > best) {
                best = score
                bestX = x + dirX * 100f
                bestY = y + dirY * 100f
            }
        }
        return dashTo(bestX, bestY)
    }

    fun dashTo(targetX: Float, targetY: Float): Boolean {
        if (phase != Phase.FIGHT || !dashReady || !targetX.isFinite() || !targetY.isFinite()) return false
        val dx = targetX - x
        val dy = targetY - y
        val d2 = dx * dx + dy * dy
        if (d2 > 64f) {
            val inv = 1f / sqrt(d2)
            dashDirX = dx * inv
            dashDirY = dy * inv
        } else {
            dashDirX = cos(angle)
            dashDirY = sin(angle)
        }
        dashStartX = x
        dashStartY = y
        dashTime = DASH_DURATION
        dashCooldown = DASH_COOLDOWN
        immunity = max(immunity, DASH_DURATION + .12f)
        effects.add(Burst(x, y, 22f, "", dash = true))
        return true
    }

    fun advance(boon: Boon, allyBoon: Boon? = ally?.choices?.firstOrNull()) {
        if (practice != null || guest || phase != Phase.REWARD || boon !in choices) return
        val mate = ally
        if (mate != null) {
            if (allyBoon == null || allyBoon !in mate.choices) return
            mate.nextFloor(allyBoon)
        }
        nextFloor(boon)
        effects.clear()
        start()
    }

    internal fun applyBoon(boon: Boon) {
        val newRank = boonRank(boon) + 1
        collectedBoons[boon] = newRank
        when (boon) {
            Boon.POWER, Boon.HASTE, Boon.REACH -> Unit
            Boon.CRIT -> {
                critChance = min(0.48f, newRank * 0.12f)
                critMultiplier = 1.75f
            }
            Boon.VOLLEY -> extraShots = newRank
            Boon.HEART -> {
                maxHp += 35
                hp += 35
            }
            Boon.SLOW -> slowFactor = max(0.45f, 1f - (0.20f + (newRank - 1) * 0.15f))
            Boon.DRAIN -> drainRank = min(newRank, 3)
            Boon.HEAL -> hp = min(maxHp, hp + maxHp * 2 / 5)
            Boon.BARRIER, Boon.STRIDE, Boon.HUNTER, Boon.NOVA -> Unit
        }
    }

    // Rebuild from the original stats, never from an already multiplied reward.
    internal fun limitStats() {
        val loot = path?.loot.orEmpty()
        val pacts = loot.count { it == Loot.BLOOD }
        val bonus = .25f * boonRank(Boon.POWER) + .12f * loot.count { it == Loot.STONE } +
            .32f * loot.count { it == Loot.SUN } + .35f * (pacts - 1).coerceAtLeast(0)
        damage = baseDamage * (1f + bonus) * (if (pacts > 0) 2f else 1f)
        val speed = .18f * boonRank(Boon.HASTE) + .15f * loot.count { it == Loot.RING }
        period = basePeriod / (1f + speed)
        reach = baseReach * (1f + .1f * boonRank(Boon.REACH).coerceAtMost(3))
        shields = min(3, ward + boonRank(Boon.BARRIER) + loot.count { it == Loot.PEARL })
    }

    private fun nextFloor(boon: Boon) {
        applyBoon(boon)
        limitStats()
        hp = min(maxHp, hp + max(1, maxHp / 12))
        floor++
        kills = 0
        spawned = 0
        x = WIDTH / 2 + if (guest) 27f else if (duo) -27f else 0f
        y = HEIGHT / 2
        time = 0f
        cooldown = 0f
        immunity = 0f
        swing = 0f
        dashTime = 0f
        moving = false
        dashCooldown = 0f
        choices = emptyList()
        phase = Phase.READY
    }

    private fun pickBoons(): List<Boon> {
        val pool = Boon.entries.filter { boon ->
            when (boon) {
                Boon.HEAL -> hp < maxHp
                Boon.DRAIN, Boon.REACH -> boonRank(boon) < 3
                Boon.BARRIER -> ward + boonRank(boon) + (path?.loot?.count { it == Loot.PEARL } ?: 0) < 3
                else -> boonRank(boon) < boon.maxRank
            }
        }
        val offensivePool = pool.filter { it.offensive }
        val picked = ArrayList<Boon>(3)
        if (offensivePool.isNotEmpty()) {
            picked.add(offensivePool[random.nextInt(offensivePool.size)])
        }
        val remaining = pool.filter { it !in picked }.shuffled(random)
        for (b in remaining) {
            if (picked.size >= 3) break
            picked.add(b)
        }
        if(path!=null && !evolved) {
            val goal=if(boonRank(recipe.first)==0) recipe.first else recipe.second
            if(goal !in picked) picked[if(goal.offensive) 0 else 2]=goal
        }
        picked.shuffle(random)
        return picked
    }

    private fun nearestHero(mx: Float, my: Float): Arena {
        val friend = ally
        if (friend == null || friend.hp == 0) return this
        if (hp == 0) return friend
        return if (distSq(mx, my, x, y) <= distSq(mx, my, friend.x, friend.y)) this else friend
    }

    private fun spawn() {
        var sx: Float
        var sy: Float
        var tries = 0
        do {
            tries++
            sx = 22f + random.nextFloat() * (WIDTH - 44)
            sy = 22f + random.nextFloat() * (HEIGHT - 44)
            if (random.nextBoolean()) sx = if (random.nextBoolean()) 22f else WIDTH - 22
            else sy = if (random.nextBoolean()) 22f else HEIGHT - 22
            var tooCloseToMob = false
            if (tries < 24) {
                for (i in 0 until monsters.size) {
                    val m = monsters[i]
                    if (distSq(m.x, m.y, sx, sy) < 62f * 62f) {
                        tooCloseToMob = true
                        break
                    }
                }
            }
            val hero = nearestHero(sx, sy)
        } while (tries < 64 && (distSq(hero.x, hero.y, sx, sy) < 150f * 150f || tooCloseToMob))
        val speed = 1 + min(1.35f, (floor - 1) * .085f + pressure * .055f)
        val type = zone.roster[when {
            kills >= quota -> 3
            spawned % 5 == 3 -> 2
            spawned % 3 == 2 -> 1
            else -> 0
        }]
        val pad = if (type.boss) 55f else 22f
        val scale = if (!duo) 1f else if (type.boss) 1.75f else 1.35f
        val elite = if (path!=null && !type.boss && floor>1 &&
            (if(eliteRoute) spawned%3==1 else spawned%(9-pressure/3)==4))
            Elite.entries.random(random) else null
        val tough = if (type.boss) 1f + .09f * pressure + (if (path != null) stage * .18f else 0f)
            else 1f + .035f * pressure
        val mob = Monster(
            type, sx.coerceIn(pad, WIDTH - pad), sy.coerceIn(pad, HEIGHT - pad),
            type.health * difficulty * scale * tough * (if (eliteRoute) 1.15f else 1f) * (if(elite!=null) 1.7f else 1f), type.pace * speed
        )
        mob.elite=elite
        if (type.boss) {
            path?.arrival=1.34f
            boss = mob
            ally?.boss = mob
            rainDelay = 1.2f
        } else spawned++
        monsters.add(mob)
    }

    // All hazards use a fixed, visible landing site with a reaction window.
    private fun mark(mx: Float, my: Float, delay: Float = 0f) {
        rocks.add(Boulder(mx.coerceIn(18f, WIDTH - 18f), my.coerceIn(26f, HEIGHT - 26f), Boulder.WARNING + delay))
    }

    private fun castRain(caster: Monster) {
        val target = nearestHero(caster.x, caster.y)
        val tx = target.x
        val ty = target.y
        val far = if (target === this) ally else this
        if (far != null && far.hp > 0 && distSq(far.x, far.y, tx, ty) > 85f * 85f) {
            mark(far.x, far.y)
        }
        when (caster.kind.zone) {
            Zone.GRAVE -> {
                mark(tx,ty)
                if(path!=null && path.notes.isEmpty() && monsters.size==1) {
                    path.notes.addLast(48f to 82f)
                    path.notes.addLast(312f to 518f)
                }
                if(path!=null) repeat(min(2,path.notes.size)) {
                    val spot=path.notes.removeFirst()
                    monsters.add(Monster(Kind.SKULL,spot.first,spot.second,20f*difficulty,48f).apply { summoned=true })
                    effects.add(Burst(spot.first,spot.second,20f,"Восстал"))
                }
            }
            Zone.MARSH -> {
                mark(tx,ty)
                mark(tx+60f,ty+48f,.25f)
                mark(tx-60f,ty-48f,.25f)
            }
            Zone.MILL -> {
                path?.beam=tx
                path?.beamTime=1.25f
                for(i in -2..2) mark(tx+i*66,ty,(i+2)*.15f)
            }
            Zone.KEEP -> {
                mark(tx,ty)
                for(s in listOf(-1,1)) mark(tx+75*s,ty-60,.25f)
            }
            Zone.VOID -> for(i in 0..7) {
                val a=i*.785398f
                mark(tx+cos(a)*94,ty+sin(a)*94,.08f*i)
            }
            Zone.FOREST -> {
                val bearing = random.nextFloat() * PI.toFloat()
                mark(tx, ty)
                mark(tx + cos(bearing) * 84, ty + sin(bearing) * 84, .24f)
                mark(tx - cos(bearing) * 84, ty - sin(bearing) * 84, .48f)
            }
            Zone.FROST -> {
                mark(tx, ty)
                for (sign in -1..1 step 2) {
                    mark(tx + sign * 75, ty, .16f)
                    mark(tx, ty + sign * 75, .16f)
                }
            }
            Zone.VOLCANO -> {
                val bearing = atan2(ty - caster.y, tx - caster.x)
                for (i in -2..2) mark(tx + i * 58 * cos(bearing), ty + i * 58 * sin(bearing), (i + 2) * .12f)
            }
            Zone.RUINS -> {
                // A staggered ring closes in, leaving the centre safe after the first hit.
                val bearing = random.nextFloat() * PI.toFloat()
                mark(tx, ty)
                for (i in 0..5) {
                    val a = bearing + i * PI.toFloat() / 3
                    mark(tx + 98 * cos(a), ty + 98 * sin(a), .45f + .12f * i)
                }
            }
        }
        rainDelay = max(2.7f, 5.6f - floor * .19f - if (furious) 1.2f else 0f)
    }

    private fun areaHit(cx: Float, cy: Float, radius: Float, amount: Int) {
        effects.add(Burst(cx, cy, radius, "", danger = true))
        if (distSq(cx, cy, x, y) <= radius * radius) hurt(amount)
        val mate = ally
        if (mate != null && distSq(cx, cy, mate.x, mate.y) <= radius * radius) mate.hurt(amount)
    }

    // Lock the projected impact point at cast time. Changing direction beats the volley.
    private fun intercept(target: Arena, dx: Float, dy: Float) {
        val length = hypot(dx, dy)
        if (length < .25f) {
            mark(target.x, target.y)
            return
        }
        // A short, fixed fan cuts off circular kiting without tracking after the warning.
        val ux = dx / length
        val uy = dy / length
        val ahead = 119f * min(1f, length) * (1f + target.stride + .07f * target.boonRank(Boon.STRIDE))
        val tx = target.x + ux * ahead
        val ty = target.y + uy * ahead
        val spread = if (floor >= 6 || eliteRoute) 1 else 0
        for (i in -spread..spread) {
            val mx = (tx - uy * 48f * i).coerceIn(18f, WIDTH-18f)
            val my = (ty + ux * 48f * i).coerceIn(26f, HEIGHT-26f)
            rocks.add(Boulder(mx, my, .92f))
        }
    }

    private fun hazards(dt: Float, dx:Float, dy:Float, allyDx:Float, allyDy:Float) {
        if (floor >= 3 && practice == null && monsters.any { it.hp > 0 }) {
            nextVolley -= dt
            if (nextVolley <= 0f) {
                salvo++
                // Alternate direct and predictive shots so stopping is also a valid dodge.
                if (salvo % 3 == 0) {
                    if (hp > 0) mark(x,y)
                    ally?.takeIf { it.hp > 0 }?.let { mark(it.x,it.y) }
                } else {
                    if (hp > 0) intercept(this, dx, dy)
                    ally?.takeIf { it.hp > 0 }?.let { intercept(it, allyDx, allyDy) }
                }
                nextVolley = max(2.6f, 5.1f - pressure*.15f - (if (eliteRoute) .65f else 0f))
            }
        }
        val caster = boss
        if (caster != null && caster.hp > 0f) {
            if (!furious && caster.hp <= caster.maxHp * .5f) {
                furious = true
                effects.add(Burst(caster.x, caster.y, 52f, "Ярость", danger = true))
                rainDelay = min(rainDelay, .45f)
            }
            rainDelay -= dt
            if (rainDelay <= 0f) castRain(caster)
        }
        for (i in rocks.lastIndex downTo 0) {
            val rock = rocks[i]
            rock.remaining -= dt
            if (rock.remaining <= 0f) {
                areaHit(rock.x, rock.y, Boulder.RADIUS, 20)
                if (caster?.kind == Kind.FROG) path?.pools?.add(Boulder(rock.x,rock.y,4f))
                rocks.removeAt(i)
            }
        }
    }

    internal fun hurt(n: Int) {
        if (immunity > 0 || hp == 0) return
        immunity = .72f
        if (shields > 0) {
            shields--
            effects.add(Burst(x, y, 22f, "Щит", dash = true))
            return
        }
        val loss = (n + (floor - 1) * 2 + pressure) * (if (duo) 115 else 100) / 100
        hp = max(0, hp - loss)
        path?.shake=.14f
        boss?.takeIf { it.kind==Kind.VAMPIRE && path!=null }?.let {
            it.hp=min(it.maxHp,it.hp+loss*2)
            effects.add(Burst(it.x,it.y,24f,"+${loss*2}"))
        }
        effects.add(Burst(x, y, 16f, "−$loss", true))
        if (hp == 0) {
            shots.clear()
            moving = false
            swing = 0f
        }
    }

    private fun checkDefeat(): Boolean {
        if (hp > 0 || (ally?.hp ?: 0) > 0) return false
        phase = Phase.DEFEAT
        ally?.phase = phase
        return true
    }

    private fun slam(m: Monster) {
        areaHit(m.aimX, m.aimY, SLAM, m.kind.contact)
        m.rest = when (m.kind) {
            Kind.FROST_KING, Kind.DRAGON, Kind.FROG, Kind.VAMPIRE -> {
                m.x = m.aimX.coerceIn(m.radius, WIDTH - m.radius)
                m.y = m.aimY.coerceIn(m.radius, HEIGHT - m.radius)
                if (m.kind == Kind.DRAGON) 1.4f else .9f
            }
            Kind.PHARAOH -> {
                effects.add(Burst(m.x, m.y, m.radius, ""))
                m.x = (WIDTH - m.aimX).coerceIn(m.radius, WIDTH - m.radius)
                m.y = (HEIGHT - m.aimY).coerceIn(m.radius, HEIGHT - m.radius)
                effects.add(Burst(m.x, m.y, m.radius, ""))
                .9f
            }
            else -> .95f
        }
    }

    private fun move(m: Monster, dt: Float) {
        if (m.hp <= 0f) return
        if (m.flash > 0f) m.flash -= dt
        if (m.slow > 0f) {
            m.slow -= dt
            if (m.slow <= 0f) m.slowScale = 1f
        }
        val target = nearestHero(m.x, m.y)
        val dx = target.x - m.x
        val dy = target.y - m.y
        val dSq = dx * dx + dy * dy
        if (m.kind.boss) {
            if (m.windup > 0) {
                m.windup -= dt
                if (m.windup <= 0) slam(m)
                return
            }
            if (m.rest > 0) {
                m.rest -= dt
                return
            }
            m.chase += dt
            if (dSq < 75f * 75f || m.chase >= (if (furious) 1.65f else 2.8f)) {
                m.chase = 0f
                m.aimX = target.x
                m.aimY = target.y
                m.windup = WINDUP
                return
            }
        }
        val touch = m.radius + 10f
        if (dSq <= touch * touch) {
            target.hurt(m.kind.contact)
            return
        }
        val d = sqrt(dSq)
        var step = m.speed * m.slowScale * dt / d
        var side = 0f
        when (m.kind) {
            Kind.GHOST,Kind.FLY,Kind.RAVEN,Kind.COMET,Kind.DRONE -> side=sin(time*5f)*.78f
            Kind.REAPER,Kind.KNIGHT -> if(d<100f) step*=1.45f
            Kind.WOLF -> if (d > 120f) step *= 1.35f
            Kind.WISP -> side = sin(time * 4f) * .8f
            Kind.PHOENIX -> {
                if (m.chase == 0f && d < 145f) {
                    mark(target.x, target.y)
                    m.chase = 1f
                }
            }
            Kind.COBRA -> side = sin(time * 7f) * 1.05f
            Kind.MUMMY -> if (m.hp < m.maxHp / 2) step *= 1.5f
            else -> Unit
        }
        m.x = (m.x + (dx - dy * side) * step).coerceIn(m.radius, WIDTH - m.radius)
        m.y = (m.y + (dy + dx * side) * step).coerceIn(m.radius, HEIGHT - m.radius)
    }

    // Keep silhouettes readable when several enemies approach from the same direction.
    private fun separate() {
        for (i in 0 until monsters.size) {
            val a = monsters[i]
            for (j in 0 until i) {
                val b = monsters[j]
                val dx = a.x - b.x
                val dy = a.y - b.y
                val minGap = a.radius + b.radius + 4f
                val dSq = dx * dx + dy * dy
                if (dSq >= minGap * minGap) continue
                val distance = sqrt(dSq)
                val overlap = minGap - distance
                val pushX = if (distance < .01f) overlap / 2 else dx / distance * overlap / 2
                val pushY = if (distance < .01f) 0f else dy / distance * overlap / 2
                a.x = (a.x + pushX).coerceIn(a.radius, WIDTH - a.radius)
                a.y = (a.y + pushY).coerceIn(a.radius, HEIGHT - a.radius)
                b.x = (b.x - pushX).coerceIn(b.radius, WIDTH - b.radius)
                b.y = (b.y - pushY).coerceIn(b.radius, HEIGHT - b.radius)
            }
        }
    }

    internal fun hit(m: Monster, n: Float) {
        if (m.hp <= 0) return
        if (m.block) {
            m.block=false
            effects.add(Burst(m.x,m.y,18f,"Блок"))
            return
        }
        path?.let { it.impactCount++ }
        val isCrit = critChance > 0f && random.nextFloat() < critChance
        val boosted = if (m.kind.boss) n * (1f + .3f * boonRank(Boon.HUNTER)) else n
        val finalDmg = if (isCrit) boosted * critMultiplier else boosted
        val amount = finalDmg.roundToInt().coerceAtLeast(1)
        m.hp -= amount
        if (isCrit || m.kind.boss && m.hp<=0) path?.let { it.shake=.16f;it.critCount++ }
        if (m.kind.boss && path!=null && path.ultimate <= 0f) {
            val step=ceil((m.hp+amount)/m.maxHp*10).toInt()-ceil(m.hp.coerceAtLeast(0f)/m.maxHp*10).toInt()
            if(step>0) path.charge=(path.charge+step*4).coerceAtMost(100)
        }
        m.flash = .13f
        if (slowFactor < 1f) {
            m.slow = 2.2f
            m.slowScale = min(m.slowScale, slowFactor)
        }
        if (hp > 0 && !m.summoned && time >= drainReady && (drainRank > 0 || crown > 0)) {
            val kill = m.hp <= 0f
            if (drainRank > 0) hitCounter++
            if ((kill && crown + drainRank > 0) || hitCounter >= 5) {
                hp = min(maxHp, hp + drainRank * 2 + if (kill) crown else 0)
                hitCounter = 0
                drainReady = time + 2f
            }
        }
        if (weapon == Weapon.FISTS && !m.kind.boss) {
            val dx = m.x - x
            val dy = m.y - y
            val d = max(1f, sqrt(dx * dx + dy * dy))
            m.x = (m.x + 20f * dx / d).coerceIn(15f, WIDTH - 15f)
            m.y = (m.y + 20f * dy / d).coerceIn(15f, HEIGHT - 15f)
        }
        effects.add(
            Burst(
                m.x, m.y,
                if (isCrit) 15f else 10f,
                if (isCrit) "$amount!" else amount.toString(),
                crit = isCrit
            )
        )
    }

    private fun nearestTarget(): Monster? {
        var best: Monster? = null
        var bestMetric = Float.MAX_VALUE
        for (i in 0 until monsters.size) {
            val m = monsters[i]
            if (m.hp <= 0f) continue
            val metric = sqrt(distSq(x, y, m.x, m.y)) - m.radius
            if (metric < bestMetric) {
                bestMetric = metric
                best = m
            }
        }
        return best
    }

    private fun fireExtraShots(primary: Monster, maxDist: Float, damageScale: Float, isWave: Boolean) {
        if (extraShots <= 0) return
        val targets = ArrayList<Monster>(extraShots)
        for (i in 0 until monsters.size) {
            val m = monsters[i]
            if (m === primary || m.hp <= 0f) continue
            val limit = maxDist + m.radius
            if (distSq(x, y, m.x, m.y) <= limit * limit) {
                targets.add(m)
            }
        }
        for (shotIndex in 0 until extraShots) {
            val target = if (targets.isNotEmpty()) {
                targets[shotIndex % targets.size]
            } else {
                primary
            }
            val ox = (shotIndex - extraShots / 2f) * 6f
            shots.add(Shot(x + ox, y, target, formulas.random(random), if (target === primary) damageScale*.4f else damageScale, isWave))
        }
    }

    private fun attack() {
        val nearest = nearestTarget() ?: return
        val maxReach = reach + nearest.radius
        if (distSq(x, y, nearest.x, nearest.y) > maxReach * maxReach) return
        angle = atan2(nearest.y - y, nearest.x - x)
        strikeX = x
        strikeY = y
        if (abs(cos(angle)) > .05f) facing = if (cos(angle) < 0f) -1f else 1f
        swing = .32f
        cooldown = period
        evolutionStrike(nearest)
        when (weapon) {
            Weapon.HAMMER, Weapon.QUAKE, Weapon.LAVA -> {
                val ux = cos(angle)
                val uy = sin(angle)
                for (m in monsters) {
                    val dx = m.x-x
                    val dy = m.y-y
                    val d = hypot(dx,dy)
                    if (d > reach + m.radius) continue
                    val along = dx*ux + dy*uy
                    val across = abs(dx*uy - dy*ux)
                    val inside = when (weapon) {
                        Weapon.QUAKE -> true
                        Weapon.LAVA -> d < 42f + m.radius || (along > 0 && across < 31f + m.radius)
                        else -> along >= .12f*d
                    }
                    if (inside) {
                        hit(m,damage)
                        if (weapon == Weapon.QUAKE) {
                            m.slow = max(m.slow, .55f)
                            m.slowScale = min(m.slowScale, .55f)
                        }
                    }
                }
                fireExtraShots(nearest,reach*1.3f,.6f,true)
            }
            Weapon.FAN -> {
                shots.add(Shot(x,y,nearest,""))
                val others = monsters.asSequence().filter {
                    it !== nearest && it.hp > 0 && hypot(it.x-x,it.y-y) <= reach + it.radius
                }.sortedBy { distSq(x,y,it.x,it.y) }.take(2).toList()
                for (i in 0..1) {
                    val side = if (i == 0) 12f else -12f
                    val target = others.getOrNull(i) ?: nearest
                    shots.add(Shot(x-sin(angle)*side,y+cos(angle)*side,target,"",if (target === nearest) .22f else .77f))
                }
                fireExtraShots(nearest,reach,.65f,false)
            }
            Weapon.FISTS, Weapon.BAR -> {
                for (i in 0 until monsters.size) {
                    val m = monsters[i]
                    val limit = reach + m.radius
                    if (distSq(x, y, m.x, m.y) <= limit * limit &&
                        (weapon == Weapon.BAR || cos(atan2(m.y - y, m.x - x) - angle) >= .25f)
                    ) {
                        hit(m, damage)
                    }
                }
                fireExtraShots(nearest, reach * 1.4f, 0.60f, isWave = true)
            }
            else -> {
                shots.add(Shot(x, y, nearest, formulas.random(random)))
                fireExtraShots(nearest, reach, 0.65f, isWave = false)
            }
        }
    }

    private fun impact(shot: Shot) {
        val m = shot.target
        val dmg = damage * shot.damageScale
        hit(m, dmg)
        if (shot.isWave) {
            effects.add(Burst(m.x, m.y, 26f, ""))
            return
        }
        when (weapon) {
            Weapon.FLASK -> {
                effects.add(Burst(m.x, m.y, 59f, ""))
                for (i in 0 until monsters.size) {
                    val other = monsters[i]
                    if (other !== m) {
                        val r = 59f + other.radius
                        if (distSq(other.x, other.y, m.x, m.y) <= r * r) hit(other, dmg * .8f)
                    }
                }
            }
            Weapon.SPELL -> {
                var from = m
                chainSeen.clear()
                chainSeen.add(m)
                repeat(3) {
                    var next: Monster? = null
                    var bestSq = 115f * 115f
                    for (i in 0 until monsters.size) {
                        val cand = monsters[i]
                        if (cand.hp <= 0f || cand in chainSeen) continue
                        val dSq = distSq(cand.x, cand.y, from.x, from.y)
                        if (dSq <= bestSq) {
                            bestSq = dSq
                            next = cand
                        }
                    }
                    val target = next ?: return
                    for (j in 1..8) {
                        effects.add(
                            Burst(
                                from.x + (target.x - from.x) * j / 9,
                                from.y + (target.y - from.y) * j / 9,
                                3f, ""
                            )
                        )
                    }
                    hit(target, dmg * .78f)
                    chainSeen.add(target)
                    from = target
                }
            }
            else -> Unit
        }
    }

    private fun dashImpact() {
        val rank = boonRank(Boon.NOVA)
        if (rank == 0) return
        val radius = 68f
        effects.add(Burst(x, y, radius, "", dash = true))
        for (i in monsters.indices) {
            val m = monsters[i]
            val limit = radius + m.radius
            if (distSq(x, y, m.x, m.y) <= limit * limit) hit(m, damage * rank)
        }
    }

    private fun movePlayer(dt: Float, dx: Float, dy: Float) {
        if (hp == 0) return
        moving = dashTime > 0f || dx*dx + dy*dy > .01f
        if (swing <= 0f && abs(dx) > .05f) facing = if (dx < 0) -1f else 1f
        if (dashCooldown > 0f) dashCooldown = max(0f, dashCooldown - dt)
        if (dashTime > 0f) {
            val travel = min(dt, dashTime) * DASH_SPEED
            dashTime = max(0f, dashTime - dt)
            x = (x + dashDirX * travel).coerceIn(18f, WIDTH - 18f)
            y = (y + dashDirY * travel).coerceIn(26f, HEIGHT - 26f)
            walk += dt * 2f
            if (dashTime == 0f) dashImpact()
        } else {
            val length = sqrt(dx * dx + dy * dy)
            val step = 143f * (1f + stride + .07f * boonRank(Boon.STRIDE)) * dt / max(1f, length)
            x = (x + dx * step).coerceIn(18f, WIDTH - 18f)
            y = (y + dy * step).coerceIn(26f, HEIGHT - 26f)
            walk += min(length, 1f) * dt
        }
        if (cooldown > 0f) cooldown -= dt
        if (immunity > 0f) immunity -= dt
        if (swing > 0f) swing -= dt
    }

    private fun fire(dt: Float) {
        if (hp == 0) return
        if (cooldown <= 0f) attack()
        for (i in shots.lastIndex downTo 0) {
            val shot = shots[i]
            val m = shot.target
            if (shot.piercing) {
                val travel = min(shot.remaining, dt*445f)
                shot.remaining -= travel
                shot.x += shot.vx * travel
                shot.y += shot.vy * travel
                for (other in monsters) {
                    val r = other.radius + 5f
                    if (other.hp > 0 && distSq(shot.x,shot.y,other.x,other.y) <= r*r &&
                        checkNotNull(shot.struck).add(other)) hit(other,damage * shot.damageScale)
                }
                if (shot.remaining <= 0 || shot.x !in 0f..WIDTH || shot.y !in 0f..HEIGHT) shots.removeAt(i)
                continue
            }
            if (m.hp <= 0f) {
                shots.removeAt(i)
                continue
            }
            val sdx = m.x - shot.x
            val sdy = m.y - shot.y
            val dSq = sdx * sdx + sdy * sdy
            val len = sqrt(dSq)
            if (len > .001f) {
                shot.vx = sdx / len
                shot.vy = sdy / len
            }
            val stepDist = dt * if (hero == 5) 445f else 345f
            val hitRange = m.radius + stepDist
            if (dSq <= hitRange * hitRange) {
                impact(shot)
                if (weapon == Weapon.STAR && len > .001f) {
                    shot.piercing = true
                    shot.struck = mutableSetOf(m)
                    shot.remaining = 150f
                } else shots.removeAt(i)
            } else {
                shot.x += shot.vx * stepDist
                shot.y += shot.vy * stepDist
            }
        }
    }

    fun tick(dt: Float, dx: Float, dy: Float, allyDx: Float = 0f, allyDy: Float = 0f) {
        if (phase != Phase.FIGHT || guest) return
        time += dt
        val mate = ally
        mate?.time = time
        movePlayer(dt, dx, dy)
        mate?.movePlayer(dt, allyDx, allyDy)
        for (i in effects.lastIndex downTo 0) {
            val e = effects[i]
            e.life -= dt
            if (e.life <= 0f) effects.removeAt(i)
        }
        spawnDelay -= dt
        if (spawnDelay <= 0 && spawned < quota) {
            spawn()
            spawnDelay = max(.31f, 1.15f - .075f * floor - .04f * pressure) * (if (duo || eliteRoute) .85f else 1f)
        }
        specialTick(dt)
        val frozen=path!=null && path.ultimate>0 && hero==2 && stage==2
        if(!frozen) hazards(dt, dx, dy, allyDx, allyDy)
        if (checkDefeat()) return
        if(!frozen) for (i in 0 until monsters.size) {
            move(monsters[i], dt)
            if (checkDefeat()) return
        }
        separate()
        fire(dt)
        mate?.fire(dt)
        for (i in monsters.lastIndex downTo 0) {
            val m = monsters[i]
            if (m.hp > 0f) continue
            effects.add(Burst(m.x, m.y, m.radius + 8f, "", shattered = true))
            totalKills++
            onKill(m)
            if (m === boss) {
                rocks.clear()
                boss = null
                choices = if (practice == null) pickBoons() else emptyList()
                phase = Phase.REWARD
                if (mate != null) {
                    mate.phase = phase
                    mate.choices = mate.pickBoons()
                    mate.boss = null
                }
            } else if (!m.summoned) kills++
            monsters.removeAt(i)
        }
        mate?.kills = kills
        mate?.totalKills = totalKills
        if (phase == Phase.REWARD) {
            monsters.clear()
            shots.clear()
            mate?.shots?.clear()
        } else if (kills >= quota && boss == null && monsters.isEmpty()) spawn()
    }
}
