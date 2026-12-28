package ru.afe.lifequest

import android.content.res.AssetManager
import android.graphics.*
import kotlin.math.*

internal const val EVOLUTION_MS = 3100

internal class HeroArt(assets: AssetManager, private val hero: Int, private val outfit: Outfit = Outfit()) {
    companion object {
        // HeroSpec crop coordinates were authored at 1/4 scale. Keep the original pixels.
        private val cache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
        private fun load(assets: AssetManager, name: String, sample: Int) = cache.computeIfAbsent(name) {
            assets.open(name).use { stream ->
                checkNotNull(BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply {
                    inSampleSize = sample
                })).also { it.prepareToDraw() }
            }
        }

        fun ready(hero: Int, portrait: Boolean): Boolean {
            val spec = heroSpec(hero)
            return (hero >= 7 || cache.containsKey(spec.sheetAsset)) &&
                (portrait || cache.containsKey(spec.sceneAsset))
        }

        fun prepare(assets: AssetManager, hero: Int, portrait: Boolean) {
            val spec = heroSpec(hero)
            if (hero < 7) load(assets, spec.sheetAsset, 1)
            if (!portrait) load(assets, spec.sceneAsset, 2)
        }
    }

    private val spec = heroSpec(hero)
    private val sheet by lazy(LazyThreadSafetyMode.NONE) { load(assets, spec.sheetAsset, 1) }
    private val scenes by lazy(LazyThreadSafetyMode.NONE) { load(assets, spec.sceneAsset, 2) }
    private val brush = Paint()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bounds = RectF()
    private val src = Rect()
    private val dst = RectF()
    private val page = Path()
    private val spritePaint = Paint().apply {
        isFilterBitmap = hero < 7
        if(outfit.ice || outfit.gold) colorFilter = LightingColorFilter(
            if(outfit.ice) 0xff80dbff.toInt() else 0xffffc547.toInt(), if(outfit.ice) 0x10254b else 0x382000)
    }

    private fun sprite(c: Canvas, stage: Int, pose: Int, x: Float, h: Float, portrait: Boolean) {
        if(hero>=7) {
            val image=cache.computeIfAbsent("traveler-$hero-$stage-$pose") { traveler(hero,stage,pose) }
            if(portrait) {
                src.set(22,2,86,66)
                dst.set(x-h/2,0f,x+h/2,h)
            } else {
                src.set(0,0,112,128)
                dst.set(x-h*.4375f,bounds.top,x+h*.4375f,bounds.top+h)
            }
            c.drawBitmap(image,src,dst,spritePaint)
            return
        }
        val cx = spec.spriteCenterX(pose, sheet.width / 4) * 4
        fun edge(row: Int) = if (hero == 6 && row in 1..2) row * 512 - 12 else sheet.height * row / 3
        val y = edge(stage)
        val next = edge(stage + 1)
        if (portrait) {
            val radius = spec.portraitRadius * 4
            val eye = y + spec.portraitEyeY * 4
            src.set(cx-radius, max(y, eye-radius), cx+radius, eye+radius)
            dst.set(x-h/2, 0f, x+h/2, h)
        } else {
            val half = spec.spriteHalfWidth * 4
            // The released arrow is rendered independently of the archer.
            val right = if (hero == 5 && pose == 2) 128 else half
            src.set(cx-half, y, cx+right, next)
            val unit = h / src.height()
            val top = bounds.top + h * spec.spriteTopOffsetFactor
            dst.set(x-half*unit, top, x+right*unit, top+h)
        }
        c.drawBitmap(sheet, src, dst, spritePaint)
    }

    fun fighter(c: Canvas, stage: Int, pose: Int, x: Float, y: Float, alpha: Int = 255) {
        spritePaint.alpha = alpha
        bounds.top = y - 26f
        if(outfit.aura) {
            brush.color=0x409686ff
            c.drawCircle(x,y,23f,brush)
        }
        sprite(c, stage, pose, x, 52f, false)
        spritePaint.alpha = 255
    }

    private fun actor(c: Canvas, stage: Int, x: Float, h: Float, ms: Int) {
        val pose = poseFor(hero, stage, ms)
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = h*.009f
        brush.color = 0xcc78ffe6.toInt()
        val floor = bounds.top + h*.93f
        c.drawOval(x-h*.29f, floor-h*.04f, x+h*.29f, floor+h*.04f, brush)
        brush.style = Paint.Style.FILL
        c.save()
        if (spec.centers != null) c.scale(-1f, 1f, x, bounds.top)
        sprite(c, stage, pose, x, h, false)
        if (spec.centers != null && ms in 1320..1920) {
            val p = (ms-1320)/600f
            c.translate(x,bounds.top)
            c.scale(h/100,h/100)
            val tint = if (hero == 5) 0xff85ffdb.toInt() else 0xffffb54d.toInt()
            brush.color = tint
            brush.alpha = (255*(1-p)).toInt()
            if (hero == 5) {
                val end = 31+47*p
                c.drawRect(end-16,31f,end,32.5f,brush)
                c.drawRect(end-2,30f,end+1,34f,brush)
            }
            repeat(10) { i ->
                val px = 26f + cos(i*2.4f)*p*21f
                val py = (if (hero == 5) 32f else 84f) - sin(p*2.7f)*(6+i*2)
                c.drawRect(px,py,px+1.6f,py+1.6f,brush)
            }
        }
        c.restore()
        if (spec.constantMagicAura && stage == 2) magic(c, x, h, ms)
    }

    private fun magic(c: Canvas, x: Float, h: Float, ms: Int) {
        c.save()
        c.translate(x, bounds.top)
        c.scale(h/100, h/100)
        val angle = (ms * PI / 1500).toFloat()
        for (i in 0..17) {
            val a = angle + i * 2.4f
            val sx = (sin(a) * 24).roundToInt().toFloat()
            val sy = 9f + 4.5f*i + cos(a)*3
            val d = 1.3f + sin(a*3)*.8f
            brush.color = if (i%2 == 0) 0xff7cffff.toInt() else 0xffd7aaff.toInt()
            brush.alpha = (165 + cos(a*2)*85).toInt()
            c.drawRect(sx-d, sy-.45f, sx+d, sy+.45f, brush)
            c.drawRect(sx-.45f, sy-d, sx+.45f, sy+d, brush)
        }
        c.translate(-21f, 23f + sin(angle)*3)
        brush.color = 0x356effff
        for (j in 1..4) c.drawCircle(0f, 0f, 7f+j, brush)
        // Burgundy covers, gilded edges and a leaf crossing the spine.
        for (sign in -1..1 step 2) {
            c.save()
            c.scale(sign.toFloat(), 1f)
            for (i in 0..7) {
                val y = -i/3f
                brush.color = 0xff31132e.toInt()
                c.drawRect(i.toFloat(), y-2, i+1f, y+7, brush)
                brush.color = 0xff972d43.toInt()
                c.drawRect(i.toFloat(), y, i+1f, y+5, brush)
                brush.color = 0xffffe7a4.toInt()
                c.drawRect(i.toFloat(), y-2, i+1f, y, brush)
            }
            c.restore()
        }
        val p = (ms % 1500 / 850f).coerceAtMost(1f)
        val edge = cos(PI*p).toFloat()*7
        val top = -4f-5f*sin(PI*p).toFloat()
        page.rewind()
        page.moveTo(0f,0f)
        page.lineTo(edge,top+2)
        page.lineTo(edge,top)
        page.lineTo(0f,-2f)
        page.close()
        brush.color = 0xfffffff1.toInt()
        c.drawPath(page, brush)
        c.restore()
    }

    fun backdrop(c: Canvas, width: Int, height: Int) {
        val split = scenes.height/2
        src.set(0, if (spec.sceneSlot == 0) 0 else split+1, scenes.width, if (spec.sceneSlot == 0) split-1 else scenes.height)
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawBitmap(scenes, src, bounds, null)
        if(outfit.night || hero >= 7) {
            c.drawColor(if(hero==7 && !outfit.night) 0x99b93728.toInt() else 0xb0171a5e.toInt())
            brush.color=0xffffebb2.toInt()
            c.drawCircle(width*.58f,height*.18f,height*.08f,brush)
            repeat(42) { i -> val sx=width*((i*71)%99)/100f; val sy=height*((i*29)%51)/100f
                c.drawRect(sx,sy,sx+height*.007f,sy+height*.007f,brush) }
        }
    }

    fun draw(c: Canvas, width: Int, height: Int, portrait: Boolean, side: Boolean, stage: Int, progress: Float, idle: Int, previousStage: Int) {
        if (portrait) {
            val sideLength = min(width,height).toFloat()
            c.save()
            c.translate(0f,(height-sideLength)/2f)
            sprite(c, stage, 0, width/2f, sideLength, true)
            c.restore()
            return
        }
        val h = min(height*.91f, width * if (side) .71f else 1.1f)
        val x = width * if (side) .76f else .72f
        if(outfit.aura) {
            brush.color=0x55b048ff
            c.drawCircle(x,height*.5f,h*.48f,brush)
            brush.color=0xffd7caff.toInt()
            repeat(10) { i -> val a=i*.628f+idle*.001f
                c.drawCircle(x+cos(a)*h*.31f,height*.5f+sin(a)*h*.44f,h*.011f,brush) }
        }
        bounds.set(0f, height*.91f - h*.93f, width.toFloat(), height*.91f + h*.07f)
        if (progress >= 1 || stage == 0) {
            actor(c, stage, x, h, idle)
            return
        }

        val u = ((progress - .18f) / .44f).coerceIn(0f, 1f)
        val sweep = bounds.bottom - h * u * u * (3 - 2*u)
        if (u < 1) {
            c.save()
            c.clipRect(0f, 0f, width.toFloat(), sweep)
            actor(c, previousStage, x, h, 0)
            c.restore()
        }
        if (u > 0) {
            c.save()
            c.clipRect(0f, sweep, width.toFloat(), height.toFloat())
            actor(c, stage, x, h, 0)
            c.restore()
        }
        val glow = if (stage == 2) 0xffffdf78.toInt() else 0xff76ffe0.toInt()
        val pulse = sin(PI * progress).toFloat()
        val unit = h / 100
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = 1.3f * unit
        brush.color = glow
        brush.alpha = (220*pulse).toInt()
        c.drawOval(x-h*.34f, bounds.bottom-h*.17f, x+h*.34f, bounds.bottom-h*.09f, brush)
        brush.style = Paint.Style.FILL
        if (u > 0 && u < 1) {
            for (j in 5 downTo 1) {
                brush.alpha = 100 / j
                c.drawRect(x-h*.35f, sweep-j*unit, x+h*.35f, sweep+j*unit, brush)
            }
            brush.color = Color.WHITE
            c.drawRect(x-h*.35f, sweep-unit*.6f, x+h*.35f, sweep+unit*.6f, brush)
        }
        repeat(38) { i ->
            val t = (progress*1.7f + i*.618f) % 1
            val px = x + (if (i%2 == 0) 1 else -1)*h*(.12f+.21f*((i*17)%31)/31f)
            val py = bounds.bottom - h*(.10f+t*.84f)
            val d = unit * (if (i%4 == 0) 1.7f else .85f)
            brush.color = if (i%3 == 0) Color.WHITE else glow
            brush.alpha = (255*pulse*sin(t*PI)).toInt()
            c.drawRect(px-d, py-d, px+d, py+d, brush)
        }
        val title = if (progress < .45f) "Новая форма" else formsFor(hero)[stage] + "!"
        text.textSize = 6.2f * unit
        val half = text.measureText(title)/2 + unit*3
        val top = max(0f, bounds.top) + unit
        brush.color = 0xee0a1a34.toInt()
        c.drawRoundRect(x-half, top, x+half, top+10*unit, 3*unit, 3*unit, brush)
        text.color = glow
        c.drawText(title, x, top+7*unit, text)
    }
}

internal fun poseFor(hero: Int, stage: Int, ms: Int): Int {
    if (hero >= 5) return when (ms) {
        in 900..1319 -> 1
        in 1320..1749 -> 2
        else -> 0
    }
    if (hero == 2 && stage == 0) return when (ms) {
        in 1200..2199 -> 1
        in 3700..4699 -> 2
        else -> 0
    }
    if (hero == 2 && stage == 2) return when (ms % 3000) {
        in 250..1249 -> 0
        in 1750..2749 -> 2
        else -> 1
    }
    val cycle = ms % (if (stage == 2) 6000 else 3000)
    return when {
        cycle < 900 -> 0
        cycle < 1150 -> 1
        cycle < 1490 && hero == 2 -> 2
        hero == 2 -> 0
        cycle < (if (stage == 2) 3150 else 1850) -> 2
        cycle < (if (stage == 2) 3450 else 2150) -> 1
        else -> 0
    }
}
