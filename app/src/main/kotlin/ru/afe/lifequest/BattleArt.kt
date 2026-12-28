package ru.afe.lifequest

import android.content.res.AssetManager
import android.graphics.*
import kotlin.math.*

internal class BattleArt(assets: AssetManager, hero: Int, allyHero: Int? = null, outfit: Outfit = Outfit()) {
    companion object {
        private val cache = mutableMapOf<String, Bitmap>()
        private fun load(assets: AssetManager, name: String) = cache.getOrPut(name) {
            assets.open(name).use {
                checkNotNull(
                    BitmapFactory.decodeStream(
                        it,
                        null,
                        BitmapFactory.Options().apply { inSampleSize = 2 }
                    )
                )
            }
        }
    }

    private val actor = HeroArt(assets, hero, outfit)
    private val fox by lazy { petImage(true) }
    private val owl by lazy { petImage(false) }
    private val partner = allyHero?.let { HeroArt(assets, it) }
    private val forest = load(assets, "arena.png")
    private val regions = load(assets, "zones.png")
    private val enemies = load(assets, "guardians.png")
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private val pixels = Paint()
    private val src = Rect()
    private val dst = RectF()
    private val field = RectF(0f, 0f, Arena.WIDTH, Arena.HEIGHT)
    private val mint = 0xff72ffcc.toInt()
    private val frost = 0xff7cd9ff.toInt()
    private val gold = 0xffffda73.toInt()
    private val violet = 0xffc7a5ff.toInt()
    private val red = 0xffff625a.toInt()
    private val outline = 0xff0b1121.toInt()

    private fun paint(color: Int, width: Float = 0f): Paint {
        brush.color = color
        brush.style = if (width == 0f) Paint.Style.FILL else Paint.Style.STROKE
        brush.strokeWidth = width
        return brush
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, color: Int, size: Float) {
        brush.textSize = size
        c.drawText(s, x, y, paint(outline, 2.5f))
        c.drawText(s, x, y, paint(color))
    }

    private fun mob(c: Canvas, m: Monster, time: Float, motion: Boolean) {
        val boss = m.kind.boss
        val legacy = m.kind.zone == Zone.FOREST
        val frame = when {
            m.windup > 0 -> 2
            !motion || m.rest > 0 -> if (legacy) 0 else 1
            boss -> (time * 3).toInt() % 2
            else -> abs(((time * 7 + m.x * .015f).toInt() % 4) - 2)
        }
        // Crops in the half-resolution 543 × 724 sheet, centered on each pose.
        val col = frame * 171
        val side = when (m.kind) {
            Kind.SLIME -> { src.set(col + 40, 36, col + 156, 152); 16f }
            Kind.BAT -> { src.set(col + 24, 172, col + 174, 322); 22f }
            Kind.GUARD -> { src.set(col + 29, 340, col + 167, 478); 24f }
            Kind.GOLEM -> { src.set(col + 8, 504, col + 179, 675); 60f }
            else -> m.radius * if (boss) 1.24f else 1.32f
        }
        val leap = motion && m.windup > 0f && (m.kind == Kind.FROST_KING || m.kind == Kind.DRAGON)
        val hover = m.kind == Kind.PHOENIX || m.kind == Kind.WISP || m.kind == Kind.PHARAOH
        val lift = when {
            leap -> sin(PI.toFloat() * (1f - m.windup / Arena.WINDUP)) * 20f
            motion && hover -> sin(time * 5f + m.x * .02f) * 2.5f
            else -> 0f
        }
        val y = m.y - lift - if (boss) 6f else 0f
        dst.set(m.x - side, y - side, m.x + side, y + side)
        c.drawOval(m.x - side * .73f, m.y + side * .47f, m.x + side * .73f, m.y + side * .86f, paint(0x70061019))
        if (m.slow > 0f) {
            c.drawOval(m.x - side * .78f, m.y + side * .44f, m.x + side * .78f, m.y + side * .89f, paint(frost, 1.5f))
        }
        pixels.alpha = if (m.flash > 0) 165 else 255
        if (legacy) c.drawBitmap(enemies, src, dst, pixels)
        else c.drawBitmap(Bestiary.sprite(m.kind, frame), null, dst, pixels)
        if(m.block) c.drawCircle(m.x,m.y,side+2,paint(frost,1.8f))
        m.elite?.let {
            val tint=it.color or -0x1000000
            c.drawCircle(m.x,m.y,side,paint(tint,1.4f))
            text(c,it.mark,m.x,m.y-side-3,tint,16f)
        }
        if (m.hp < m.maxHp && !boss) {
            c.drawRect(m.x - 12, m.y - side, m.x + 12, m.y - side + 3, paint(outline))
            c.drawRect(m.x - 12, m.y - side, m.x - 12 + 24 * m.hp / m.maxHp, m.y - side + 2, paint(red))
        }
    }

    private fun weight(c: Canvas, x: Float, scale: Float) {
        c.save()
        c.translate(x, 0f)
        c.scale(scale, scale)
        c.drawRoundRect(-5f, -12f, 5f, 12f, 2f, 2f, paint(outline))
        c.drawRect(-3.5f, -10f, 3.5f, 10f, paint(0xff456480.toInt()))
        c.drawRect(-3f, -9f, -1f, 9f, paint(0xffa6e5fa.toInt()))
        c.drawRect(-3f, -2f, 3f, 2f, paint(gold))
        c.restore()
    }

    private fun titanBar(c: Canvas, length: Float) {
        c.save()
        c.translate(length - 2f, 0f)
        val handle = -length - 4f
        c.drawRect(handle, -3f, 2f, 3f, paint(outline))
        c.drawRect(handle + 1, -1.7f, 1f, 1.7f, paint(0xff879aaf.toInt()))
        c.drawRect(handle + 1, -1.7f, -3f, -.5f, paint(Color.WHITE))
        c.drawRect(handle + 1, -2f, handle + 17, 2f, paint(0xff382636.toInt()))
        for (j in 0..3) c.drawRect(handle + 2 + j * 4, -2f, handle + 4 + j * 4, 2f, paint(0xffa4603e.toInt()))
        for (i in 0..2) {
            val x = -23f + 7 * i
            val h = 13f - 2 * i
            c.drawRoundRect(x, -h, x + 8, h, 2f, 2f, paint(outline))
            c.drawRect(x + 1, -h + 2, x + 7, h - 2, paint(0xff34455a.toInt()))
            c.drawRect(x + 2, -h + 2, x + 4, h - 2, paint(0xff708095.toInt()))
            c.drawRect(x + 1, -h + 2, x + 7, -h + 4, paint(0xffdce5e9.toInt()))
            c.drawRect(x + 1, -3f, x + 7, 3f, paint(0xffbf6025.toInt()))
            c.drawRect(x + 1, -2f, x + 7, 0f, paint(gold))
        }
        c.drawRect(-26f, -5f, -23f, 5f, paint(gold))
        c.drawRect(-2f, -4f, 1f, 4f, paint(gold))
        c.restore()
    }

    private fun background(c: Canvas, zone: Zone, time: Float, motion: Boolean) {
        if(zone.ordinal>=4) {
            c.drawBitmap(frontier(zone),null,field,null)
            if(motion) for(i in 0..26) {
                val x=(i*133f+sin(time+i)*6f)%360f
                val y=600-(time*11+i*37)%600
                c.drawRect(x,y,x+1.5f,y+1.5f,paint(0x89fff9c5.toInt()))
            }
            return
        }
        if (zone == Zone.FOREST) {
            c.drawBitmap(forest, null, field, null)
        } else {
            val w = regions.width / 3
            val left = (zone.ordinal - 1) * w
            src.set(left + 1, 0, left + w - 1, regions.height)
            c.drawBitmap(regions, src, field, null)
        }
        if (!motion) return
        val count = if (zone == Zone.FOREST) 16 else 36
        for (i in 0 until count) {
            val t = (time * (.19f + .035f * (i % 5)) + i * .38f) % 1f
            val cx = (i * 137f) % Arena.WIDTH
            val cy = (i * 233f) % Arena.HEIGHT
            val sway = sin(t * 6f + i) * 6f
            val opacity = sin(t * PI.toFloat()).coerceIn(0f, 1f)
            when (zone) {
                Zone.FROST -> {
                    val x = cx + sway + t * 9f
                    val y = cy + 78f * t - 32f
                    val p = paint(if (i % 3 == 0) frost else Color.WHITE)
                    p.alpha = (176 * opacity).toInt()
                    c.drawRect(x, y, x + 2, y + 2, p)
                    if (i % 4 == 0) {
                        c.drawRect(x - 1, y, x + 3, y + 2, p)
                        c.drawRect(x, y - 1, x + 2, y + 3, p)
                    }
                }
                Zone.VOLCANO -> {
                    val x = cx + sway * 1.7f
                    val y = cy - 94f * t + 47f
                    val p = paint(if (i % 3 == 0) gold else 0xffff7435.toInt())
                    p.alpha = (200 * opacity).toInt()
                    c.drawRect(x, y, x + 1.8f, y + 3f, p)
                }
                Zone.RUINS -> {
                    val x = cx + 136f * t - 68f
                    val y = cy + sway
                    val p = paint(gold)
                    p.alpha = (138 * opacity).toInt()
                    c.drawRect(x, y, x + 3 + i % 4, y + 1.4f, p)
                }
                else -> {
                    val x = cx + sway
                    val y = cy - 34f * t
                    val p = paint(gold)
                    p.alpha = (135 * opacity).toInt()
                    c.drawRect(x, y, x + 1.8f, y + 1.8f, p)
                }
            }
        }
    }

    private fun fallingStone(c: Canvas, rock: Boulder, zone: Zone, motion: Boolean) {
        val p = (1f - rock.remaining / Boulder.WARNING).coerceIn(0f, 1f)
        val r = Boulder.RADIUS
        c.drawCircle(rock.x, rock.y, r, paint(0x77ed5114))
        c.drawCircle(rock.x, rock.y, r, paint(gold, 1.5f))
        c.drawCircle(rock.x, rock.y, p * r, paint(red, 3f))
        c.save()
        c.translate(rock.x, rock.y - (1 - p * p) * 67f)
        when (zone) {
            Zone.FOREST -> {
                if (motion) c.rotate(p * 160f)
                c.drawCircle(0f, 0f, 11f, paint(outline))
                c.drawRect(-8f, -7f, 8f, 7f, paint(0xff534b59.toInt()))
                c.drawRect(-6f, -9f, 5f, 1f, paint(0xffa39886.toInt()))
                c.drawRect(-8f, -6f, -3f, 4f, paint(0xff837b76.toInt()))
                c.drawRect(-3f, 1f, 4f, 3f, paint(gold))
                c.drawRect(2f, 3f, 4f, 8f, paint(0xffff7626.toInt()))
            }
            Zone.FROST -> {
                // A stepped icicle with a bright bevel.
                for (i in 0..4) {
                    val top = -11f + i * 5
                    val width = 9f - 2 * i
                    c.drawRect(-width - 1, top, width + 1, top + 6, paint(outline))
                    c.drawRect(-width, top, width, top + 5, paint(frost))
                    c.drawRect(-width, top, -width + 2, top + 5, paint(Color.WHITE))
                    c.drawRect(1f, top, width, top + 5, paint(0xff1366d4.toInt()))
                }
            }
            Zone.VOLCANO -> {
                c.drawRect(-6f, -21f, 5f, 2f, paint(0x88fa5220.toInt()))
                c.drawRect(-2f, -27f, 2f, -6f, paint(gold))
                c.drawCircle(0f, 0f, 11f, paint(0xffef3621.toInt()))
                c.drawCircle(0f, 1f, 8f, paint(gold))
                c.drawRect(-3f, -2f, 4f, 6f, paint(Color.WHITE))
            }
            else -> {
                if (motion) c.rotate(p * 240f)
                for (i in 0..2) {
                    val width = 11f - 2f * i
                    val y = i * 7f - 8f
                    c.drawArc(-width, y - 3, width, y + 3, i * 60f, 285f, false, paint(gold, 3f))
                }
                c.drawRect(-2f, -3f, 2f, 3f, paint(frost))
            }
        }
        c.restore()
    }

    private fun trail(c: Canvas, color: Int, length: Float) {
        for (i in 1..6) {
            val p = paint(color, (7 - i) * .8f)
            p.alpha = 185 - i * 27
            c.drawLine(-length * (i - 1) / 6f, 0f, -length * i / 6f, 0f, p)
        }
    }

    private fun arrow(c: Canvas, star: Boolean, motion: Boolean) {
        val color = if (star) frost else mint
        if (motion) {
            trail(c, color, if (star) 57f else 31f)
            if (star) for (i in 1..4) {
                val x = -i * 10f
                val y = if (i % 2 == 0) 4f else -4f
                c.drawRect(x, y, x + 2, y + 2, paint(Color.WHITE))
            }
        }
        c.drawLine(-11f, 0f, 9f, 0f, paint(outline, 4f))
        c.drawLine(-11f, 0f, 9f, 0f, paint(if (star) Color.WHITE else gold, 2f))
        for (sign in -1..1 step 2) {
            c.drawLine(4f, sign * 4f, 11f, 0f, paint(color, 3f))
            c.drawLine(-12f, sign * 3f, -7f, 0f, paint(color, 2f))
        }
        c.drawRect(7f, -1f, 11f, 1f, paint(Color.WHITE))
    }

    private fun impact(c: Canvas, effect: Burst, t: Float, color: Int) {
        val debris = effect.danger && effect.radius >= Boulder.RADIUS
        val count = when {
            debris -> 16
            effect.shattered -> 12
            effect.crit -> 9
            else -> 5
        }
        val spread = if (debris) effect.radius else if (effect.shattered) 29f else 16f
        for (i in 0 until count) {
            val angle = i * 2.4f + effect.x
            val r = spread * (.4f + .2f * (i % 4)) * (1f - (1f - t) * (1f - t))
            val x = effect.x + r * cos(angle)
            val y = effect.y + r * sin(angle) - (if (debris) 68f else 33f) * t * (1 - t)
            val size = (if (debris) 4f else if (effect.shattered) 2.6f else 1.7f) * (1 - t)
            if (debris) c.drawRect(x - size, y - size, x + size, y + size, paint(outline))
            val spark = if (debris) 0xffc3926b.toInt() else if (i % 3 == 0) Color.WHITE else color
            c.drawRect(x - size, y - size, x + size, y + if (debris) 0f else size, paint(spark))
        }
    }

    private fun forge(c: Canvas, a: Arena, motion: Boolean) {
        val t = if (motion) 1 - a.swing / .32f else .65f
        val r = a.reach * (1f - (1f - t).pow(4))
        c.save()
        c.translate(a.strikeX, a.strikeY)
        c.rotate(a.angle * 57.296f)
        val glow = paint(0xffff7626.toInt(), 6f)
        glow.alpha = (175 * (1 - t)).toInt()
        when (a.weapon) {
            Weapon.LAVA -> {
                c.drawCircle(0f, 0f, min(r, 42f), glow)
                for (branch in -1..1) {
                    var x = 0f
                    var y = 0f
                    for (i in 1..9) {
                        val nx = min(r, i * a.reach / 9f)
                        val ny = branch * nx * .24f + if ((i + branch) % 2 == 0) 5f else -5f
                        for (layer in 0..2) {
                            val p = when (layer) {
                                0 -> paint(red, 12f)
                                1 -> paint(0xffff7626.toInt(), 5f)
                                else -> paint(0xfffff7b0.toInt(), 1.8f)
                            }
                            p.alpha = ((if (layer == 0) 85 else 255) * (1 - t*t)).toInt()
                            c.drawLine(x, y, nx, ny, p)
                        }
                        if (nx >= r) break
                        x = nx
                        y = ny
                    }
                }
            }
            Weapon.QUAKE -> {
                c.drawCircle(0f, 0f, r, glow)
                c.drawCircle(0f, 0f, r, paint(gold, 2f))
                for (i in 0..7) {
                    c.rotate(45f)
                    c.drawLine(r * .62f, 0f, r * .8f, 4f, paint(red, 2f))
                    c.drawLine(r * .8f, 4f, r, 0f, paint(gold, 2f))
                }
            }
            else -> {
                c.drawArc(-r, -r, r, r, -82f, 164f, false, glow)
                c.drawArc(-r, -r, r, r, -82f, 164f, false, paint(gold, 2f))
            }
        }
        c.restore()
    }

    private fun fighter(c: Canvas, a: Arena, motion: Boolean, actor: HeroArt) {
        val x = a.x
        val y = a.y
        val step = if (motion && a.moving) abs(sin(a.walk * 12f)) else 0f
        val age = Arena.DASH_COOLDOWN - a.dashCooldown
        if (motion && age < .32f) {
            val fade = min(1f, (.32f - age) / .16f)
            for (i in 1..4) {
                val k = i * .21f * fade
                val tx = x + (a.dashStartX - x) * k
                val ty = y + (a.dashStartY - y) * k
                val p = paint(mint, 1.5f)
                p.alpha = (fade * 105).toInt()
                c.drawLine(tx, ty + i * 6 - 13, x, y + i * 6 - 13, p)
                c.save()
                c.scale(a.facing, 1f, tx, ty)
                actor.fighter(c, a.stage, 0, tx, ty, ((130 - i * 25) * fade).toInt())
                c.restore()
            }
        }
        if (motion && a.moving) for (i in 0..2) {
            val t = (a.walk * 4f + i / 3f) % 1f
            val px = x - a.facing * (6 + t * 10f)
            val py = y + 19 - t * 6
            val size = 3 * (1 - t)
            c.drawRect(px, py, px + size, py + size, paint(0x99ffdf9c.toInt()))
        }
        val pose = when {
            !motion -> 0
            a.swing > .23f -> 1
            a.swing > .04f -> 2
            else -> 0
        }
        val impulse = if (motion && a.swing > 0) sin(a.swing * 9.817f) else 0f
        val lunge = impulse * if (a.hero == 5 || a.hero == 2) -3f else 5f
        c.save()
        c.translate(cos(a.angle) * lunge, sin(a.angle) * lunge - step * 3f)
        c.scale(a.facing, 1f, x, y)
        if (motion) c.rotate(if (a.dashTime > 0) 14f else step * 5 + lunge, x, y + 17)
        actor.fighter(c, a.stage, pose, x, y)
        c.restore()
    }

    private fun shot(c: Canvas, shot: Shot, a: Arena, motion: Boolean) {
        c.save()
        c.translate(shot.x, shot.y)
        c.drawCircle(0f, 0f, if (shot.isWave) 11f else 13f, paint(0x4843fff6))
        if (shot.isWave) {
            if (motion) c.rotate(a.time * 540f)
            c.drawArc(-9f, -9f, 9f, 9f, -65f, 130f, false, paint(gold, 3f))
            c.drawArc(-6f, -6f, 6f, 6f, -50f, 100f, false, paint(mint, 2f))
            c.restore()
            return
        }
        c.save()
        c.rotate(atan2(shot.vy, shot.vx) * 57.296f)
        if(a.hero==8) {
            if(motion) trail(c,violet,30f)
            c.drawCircle(0f,0f,6f,paint(violet))
            if(motion) c.rotate(a.time*165)
            for(i in 0..3) {
                c.drawRect(-1.4f,-9f,1.4f,0f,paint(Color.WHITE))
                c.rotate(90f)
            }
            c.restore();c.restore()
            return
        }
        if (a.hero == 5) {
            arrow(c, a.weapon == Weapon.STAR, motion)
            c.restore()
            c.restore()
            return
        }
        if (motion) trail(c, when (a.weapon) {
            Weapon.FLASK -> violet
            Weapon.BOOK -> gold
            Weapon.SPELL -> mint
            else -> frost
        }, 29f)
        c.restore()
        if (motion && a.weapon != Weapon.SPELL) c.rotate(a.time * 480f)
        when (a.weapon) {
            Weapon.BELL -> {
                c.drawRect(-12f, -2f, 12f, 2f, paint(Color.LTGRAY))
                weight(c, -8f, .74f)
                weight(c, 8f, .74f)
            }
            Weapon.BOOK -> {
                c.drawRect(-9f, -11f, 9f, 11f, paint(outline))
                c.drawRect(-8f, -10f, 8f, 10f, paint(0xffac3446.toInt()))
                c.drawRect(-7f, -10f, -5f, 10f, paint(gold))
                text(c, "✦", 1f, 4f, gold, 12f)
            }
            Weapon.FLASK -> {
                c.drawRect(-3f, -12f, 3f, 0f, paint(Color.WHITE))
                c.drawCircle(0f, 2f, 8f, paint(Color.WHITE))
                c.drawCircle(0f, 3f, 6f, paint(0xff942cff.toInt()))
                c.drawCircle(-2f, 1f, 2f, paint(violet))
            }
            else -> text(c, shot.glyph, 0f, 5f, mint, 16f)
        }
        c.restore()
    }

    private fun player(c: Canvas, a: Arena, actor: HeroArt, motion: Boolean, local: Boolean) {
        val x = a.x
        val y = a.y
        if (a.hp <= 0) {
            c.drawOval(x - 10, y + 5, x + 10, y + 11, paint(0x88000000.toInt()))
            c.drawRoundRect(x - 8, y - 10, x + 8, y + 8, 3f, 3f, paint(outline))
            c.drawRoundRect(x - 6, y - 8, x + 6, y + 6, 2f, 2f, paint(0xff596274.toInt()))
            c.drawRect(x - 1, y - 6, x + 1, y + 4, paint(Color.WHITE))
            c.drawRect(x - 4, y - 3, x + 4, y - 1, paint(Color.WHITE))
            return
        }
        c.drawOval(x - 16, y + 13, x + 16, y + 22, paint(0x88000000.toInt()))
        val ringColor = when {
            a.dashTime > 0f -> Color.WHITE
            a.immunity > 0f -> red
            a.dashReady -> if (local) mint else frost
            else -> 0xff6b829e.toInt()
        }
        c.drawOval(x - 16, y + 13, x + 16, y + 22, paint(ringColor, if (a.dashTime > 0f) 2.4f else 1.6f))
        if (a.dashTime > 0f) {
            c.drawCircle(x, y, 22f, paint(0x4572ffcc))
        }
        if (a.shields > 0) {
            c.drawCircle(x, y, 24f, paint(0x2685ffff))
            c.drawCircle(x, y, 24f, paint(0xaa85ffff.toInt(), 1.3f))
            for (i in 0 until a.shields.coerceAtMost(3)) {
                val angle = -90f + (i - (a.shields - 1) * .5f) * 21f
                c.drawArc(x - 24, y - 24, x + 24, y + 24, angle - 7, 14f, false, paint(mint, 3f))
            }
        }
        if (local && (a.weapon == Weapon.FISTS || a.weapon == Weapon.BAR)) {
            c.drawCircle(x, y, a.reach, paint(0x4241ffff, 1f))
        }
        fighter(c, a, motion, actor)
        if(a.hero==7) {
            c.save()
            c.translate(x,y);c.rotate(a.angle*57.2958f)
            if(a.swing>0) {
                val reach=a.reach
                c.drawArc(-reach,-reach,reach,reach,-75f,if(a.stage==0) 160f else 358f,false,paint(red,3f))
                c.drawLine(4f,0f,reach,0f,paint(Color.WHITE,2f))
            }
            c.restore()
        } else if (a.weapon == Weapon.BAR || a.weapon == Weapon.FISTS && a.swing > 0) {
            val sweep = (1f - a.swing / .32f).coerceIn(0f, 1f)
            val bar = a.weapon == Weapon.BAR
            c.save()
            c.translate(x, y)
            c.rotate(if (bar && a.swing <= 0) -32f else a.angle * 57.296f + if (bar) sweep * 360 else 0f)
            if (a.swing > 0) {
                val r = a.reach
                c.drawArc(-r, -r, r, r, if (bar) -120f else -74f, if (bar) 120f else 148f, false, paint(gold, 3f))
            }
            if (bar) {
                val compactLen = min(a.reach, 68f)
                val extend = if (a.swing > 0f) max(0f, a.reach - compactLen) else 0f
                if (extend > 0f) {
                    c.drawLine(0f, 0f, extend, 0f, paint(0x8872ffcc.toInt(), 3f))
                    c.translate(extend, 0f)
                }
                if(a.evolved && !a.lightning) {
                    c.drawRect(0f,-3f,compactLen-9,3f,paint(gold))
                    c.drawRect(compactLen-22,-17f,compactLen,17f,paint(outline))
                    c.drawRect(compactLen-20,-15f,compactLen-2,15f,paint(red))
                    c.drawRect(compactLen-18,-12f,compactLen-6,12f,paint(gold))
                } else titanBar(c, compactLen)
            } else {
                val d = 13 + (a.reach - 13) * sin(sweep * PI).toFloat()
                c.drawLine(6f, 0f, d, 0f, paint(0xffed9963.toInt(), 6f))
                c.drawCircle(d, 0f, 9f, paint(outline))
                c.drawCircle(d, 0f, 7f, paint(red))
                c.drawRect(d - 4, -5f, d + 2, -3f, paint(Color.WHITE))
            }
            c.restore()
        }
    }

    private fun tag(c: Canvas, a: Arena, local: Boolean) {
        if (a.hp <= 0) return
        val x = a.x
        val y = if (a.y < 38f) a.y + 26f else a.y - 35f
        val tint = if (local) mint else frost
        c.drawRoundRect(x - 15, y - 1, x + 15, y + 5, 2f, 2f, paint(outline))
        c.drawRect(x - 14, y, x + 14, y + 4, paint(0xff3d465d.toInt()))
        val ratio = (a.hp.toFloat() / a.maxHp.coerceAtLeast(1)).coerceIn(0f, 1f)
        c.drawRect(x - 14, y, x - 14 + 28 * ratio, y + 4, paint(tint))
        if (local) {
            // A chevron points to this device's hero, even when both heroes match.
            val dir = if (y < a.y) 1f else -1f
            val top = if (dir > 0) y + 5 else y - 1
            for (i in 0..2) {
                val half = 6f - 2 * i
                val row = top + dir * (i * 2 + 1)
                c.drawRect(x - half - 1, row - 1.5f, x + half + 1, row + 1.5f, paint(outline))
                c.drawRect(x - half, row - 1, x + half, row + 1, paint(tint))
            }
        }
    }

    private fun nova(c: Canvas, e: Burst, t: Float) {
        c.save()
        c.translate(e.x, e.y)
        val r = e.radius * (.4f + .6f * t)
        for (i in 0..7) {
            c.rotate(45f)
            val p = paint(if (i % 2 == 0) mint else Color.WHITE, 2f)
            p.alpha = ((1 - t) * 225).toInt()
            c.drawLine(.35f * r, 0f, .65f * r, 4f, p)
            c.drawLine(.65f * r, 4f, .7f * r, -5f, p)
            c.drawLine(.7f * r, -5f, r, 0f, p)
        }
        c.restore()
    }

    // Same sprites and poses as the fight. The field guide never starts a simulation.
    private fun specials(c:Canvas,a:Arena,motion:Boolean) {
        val p=a.path?:return
        val t=if(motion) a.time else 0f
        if (p.arrival>0) text(c,a.zone.bossName,180f,52f,gold,20f)
        if (p.beamTime>0) {
            c.drawRect(p.beam-15,0f,p.beam+15,600f,paint(0x77ff3b32))
            c.drawLine(p.beam,0f,p.beam,600f,paint(gold,2f))
        }
        for(pool in p.pools) {
            val r=if(pool.remaining<0) 52f else 29f
            c.drawCircle(pool.x,pool.y,r,paint(if(pool.remaining<0) 0x778930fb else 0x7776ed1b))
            c.drawCircle(pool.x,pool.y,r,paint(if(pool.remaining<0) violet else red,2f))
        }
        if(p.pull>0) {
            c.drawCircle(p.wellX,p.wellY,43f,paint(0xdc100623.toInt()))
            for(i in 1..3) { val r=26f+10*i
                c.drawArc(p.wellX-r,p.wellY-r,p.wellX+r,p.wellY+r,t*160+i*55,235f,false,paint(violet,2f)) }
        }
        if(a.boss?.kind==Kind.DEVOURER) {
            val b=checkNotNull(a.boss)
            for(i in 0..2) {
                val d=(t*50+i*42)%126
                c.drawCircle(b.x,b.y,60+(if(a.time%6<3) 126-d else d),paint(0x999944ff.toInt(),2f))
            }
        }
        if(a.evolved && a.weapon==Weapon.BOOK && !a.lightning) for(i in 0..3) {
            val f=t*3+i*1.571f
            val x=a.x+cos(f)*68; val y=a.y+sin(f)*68
            c.drawRect(x-9,y-6,x+9,y+6,paint(gold))
            c.drawRect(x-7,y-5,x+7,y+4,paint(Color.WHITE))
            c.drawLine(x,y-6,x,y+6,paint(outline,1f))
        }
        if(p.ultimate>0) {
            if(a.hero==2 && a.stage==2) c.drawColor(0x556750ce)
            val tint=when(a.hero) {0,6->gold;7->red;else->violet}
            for(i in 0..3) {
                val r=(t*154+55*i)%220f
                c.drawCircle(a.x,a.y,r,paint(tint,1.3f))
            }
            if(a.hero==5) repeat(24) { i ->
                val x=i*97%360f;val y=(t*550+i*139)%600
                c.drawLine(x,y,x+5,y-40,paint(frost,2f))
            }
        }
        if(Goods.FOX in p.world.worn || Goods.OWL in p.world.worn) {
            val flying=Goods.OWL in p.world.worn
            val x=(a.x+if(a.x>310) -34 else 16).coerceIn(1f,341f)
            val y=a.y+(if(flying) -28f else 1f)+sin(t*6)*3
            c.drawBitmap(if(flying) owl else fox,x,y,null)
        }
    }

    fun preview(c: Canvas, zone: Zone, actors: List<Monster>, time: Float, motion: Boolean) {
        background(c, zone, time, motion)
        for (m in actors) {
            if (m.kind.boss) m.windup = if (motion && time % 4f > 3.2f) 4f - time % 4f else 0f
            mob(c, m, time, motion)
        }
    }

    fun draw(c: Canvas, a: Arena, motion: Boolean, guest: Boolean = false) {
        background(c, a.zone, a.time, motion)
        specials(c,a,motion)
        val boss = a.boss
        val mate = a.ally
        if (boss != null && boss.windup > 0) {
            val t = (1f - boss.windup / Arena.WINDUP).coerceIn(0f, 1f)
            c.drawCircle(boss.aimX, boss.aimY, Arena.SLAM, paint(0x56ff2014))
            c.drawCircle(boss.aimX, boss.aimY, Arena.SLAM, paint(red, 2f))
            c.drawCircle(boss.aimX, boss.aimY, Arena.SLAM * t, paint(0xffffaf64.toInt(), 3f))
        }
        if (a.hp > 0 && a.hero == 6 && a.swing > 0) forge(c, a, motion)
        if (mate != null && mate.hp > 0 && mate.hero == 6 && mate.swing > 0) forge(c, mate, motion)
        for (i in a.rocks.indices) fallingStone(c, a.rocks[i], a.zone, motion)
        for (i in a.monsters.indices) {
            val m=a.monsters[i]
            val spawn=if(motion && m.kind.boss) (a.path?.arrival ?: 0f) else 0f
            if(spawn>.72f) {
                val t=((1.34f-spawn)/.62f).coerceIn(.02f,1f)
                c.save()
                c.drawCircle(m.x,m.y,60f*t,paint(violet,3f))
                c.scale(t,t,m.x,m.y)
                mob(c,m,a.time,motion)
                c.restore()
            } else mob(c,m,a.time,motion)
        }
        if (!guest && mate != null && partner != null) player(c, mate, partner, motion, false)
        player(c, a, actor, motion, !guest)
        if (guest && mate != null && partner != null) player(c, mate, partner, motion, true)
        for (i in a.shots.indices) shot(c, a.shots[i], a, motion)
        if (mate != null) {
            for (i in mate.shots.indices) shot(c, mate.shots[i], mate, motion)
        }
        for (i in 0 until a.effects.size) {
            val effect = a.effects[i]
            val t = (1 - effect.life / .38f).coerceIn(0f, 1f)
            val color = when {
                effect.danger -> red
                effect.dash -> mint
                effect.crit -> gold
                a.path?.world?.worn?.contains(Goods.FLAME)==true -> 0xffff7436.toInt()
                a.weapon == Weapon.FLASK -> violet
                else -> gold
            }
            if (motion || effect.radius > 20) {
                val pen = paint(color, 2.4f)
                pen.alpha = (240 * (1 - t)).toInt().coerceIn(0, 255)
                c.drawCircle(effect.x, effect.y, effect.radius * (.4f + .6f * t), pen)
            }
            if (motion && !effect.dash) impact(c, effect, t, color)
            if(motion && effect.shattered && effect.radius>46f) {
                for(i in 0..25) {
                    val d=t*(54+3*i)
                    val x=effect.x+cos(i*2.4f)*d
                    val y=effect.y+sin(i*2.4f)*d+28*t*t
                    val r=(1-t)*4f
                    c.drawRect(x-r,y-r,x+r,y+r,paint(if(i%3==0) Color.WHITE else gold))
                }
            }
            if (motion && !effect.danger && a.path?.world?.worn?.contains(Goods.FLAME)==true) {
                for(i in -2..2) { val px=effect.x+6*i*t;val py=effect.y-(30-abs(i)*6)*t
                    c.drawRect(px,py,px+3,py+5,paint(if(i%2==0) red else gold)) }
            }
            if (motion && effect.dash && effect.radius > 30f) nova(c, effect, t)
            if (effect.text.isNotEmpty()) {
                text(c, effect.text, effect.x, effect.y - 13 - 18 * t, color, if (effect.crit) 16f else 13f)
            }
        }
        if (mate != null) {
            tag(c, if (guest) a else mate, false)
            tag(c, if (guest) mate else a, true)
        }
        if (boss != null && boss.windup > 0) text(c, "!", boss.aimX, boss.aimY + 6, Color.WHITE, 22f)
    }
}
