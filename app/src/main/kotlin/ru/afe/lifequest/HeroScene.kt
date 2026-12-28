package ru.afe.lifequest

import android.graphics.*
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlin.math.*

internal val LocalIdleAllowed = staticCompositionLocalOf<() -> Boolean> { { true } }

private const val ACTION_MS = 1650
private const val LEVEL_MS = 1800

@Composable
internal fun HeroScene(
    hero: Int,
    stage: Int,
    modifier: Modifier,
    side: Boolean = false,
    portrait: Boolean = false,
    reward: Reward? = null,
    preview: Int = 0, outfit: Outfit = Outfit()
) {
    val assets = LocalContext.current.assets
    var ready by remember(hero, portrait) { mutableStateOf(HeroArt.ready(hero, portrait)) }
    if (!ready) {
        LaunchedEffect(hero, portrait) {
            withContext(Dispatchers.IO) { HeroArt.prepare(assets, hero, portrait) }
            ready = true
        }
        Box(modifier)
        return
    }
    val actor = remember(hero, outfit) { HeroArt(assets, hero, outfit) }
    val art = remember(actor, side, portrait) {
        PixelArt(side, portrait, actor)
    }
    val idleAllowed = LocalIdleAllowed.current
    val animated = LocalMotion.current && !portrait && android.animation.ValueAnimator.areAnimatorsEnabled()
    val idle = remember(hero, stage, animated) { mutableIntStateOf(0) }
    var taps by remember(hero, stage, animated) { mutableIntStateOf(0) }
    val transformation = reward?.evolves == true || (preview > 0 && stage > 0)
    val evolutionStart = if (reward == null || reward.points == 0) 0 else ACTION_MS
    val levelStart = evolutionStart + if (transformation) EVOLUTION_MS else 0
    val duration = levelStart + if (reward?.message != null) LEVEL_MS else 0
    val elapsed = remember(reward, preview, stage) { Animatable(0f) }
    LaunchedEffect(elapsed, animated) {
        if (animated && duration > 0) elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
    }
    if (animated) LaunchedEffect(idle, taps, elapsed) {
        val spec = heroSpec(hero)
        val magic = spec.constantMagicAura && stage == 2
        if (magic) {
            var last = withFrameMillis { it }
            while (true) {
                val now = withFrameMillis { it }
                if (!idleAllowed()) {
                    last = now
                    delay(90)
                } else {
                    idle.intValue = (idle.intValue + (now - last).coerceAtMost(80).toInt()) % 3000
                    last = now
                    delay(34L)
                }
            }
        }
        if (spec.sceneAsset == "lands.png") {
            if (taps == 0) delay(duration.toLong() + 15_000L)
            while (true) {
                while (!idleAllowed()) delay(100)
                val start = withFrameMillis { it }
                do {
                    val ms = withFrameMillis { it - start }.toInt()
                    idle.intValue = ms + 900
                    delay(45L)
                } while (ms < 1080)
                idle.intValue = 0
                delay(kotlin.random.Random.nextLong(18_000L, 30_001L))
            }
        }
        val student = hero == 2 && stage == 0
        val first = if (student) 1200 else 900
        val end = if (student) 4700 else if (stage == 2) 3450 else 2150
        idle.intValue = 0
        if (taps == 0) delay(duration.toLong() + 15_000L)
        while (true) {
            val start = withFrameMillis { it }
            var tick = first
            while (tick < end) {
                if (idleAllowed() && poseFor(hero, stage, tick) != poseFor(hero, stage, idle.intValue)) {
                    idle.intValue = tick
                }
                delay(90L)
                tick = first + (withFrameMillis { it } - start).toInt()
            }
            idle.intValue = 0
            delay(kotlin.random.Random.nextLong(18_000L, 30_001L))
        }
    }
    val interactive = if (animated) modifier.clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        role = Role.Button, onClickLabel = "Показать анимацию"
    ) { taps++ } else modifier
    Box(interactive.semantics { contentDescription = heroNames.getValue(hero) }) {
        if (!portrait) ComposeCanvas(Modifier.matchParentSize()) {
            drawIntoCanvas { actor.backdrop(it.nativeCanvas, size.width.roundToInt(), size.height.roundToInt()) }
        }
        val foreground = Modifier.matchParentSize()
        ComposeCanvas(if (animated) foreground.graphicsLayer() else foreground) {
            val ms = if (animated) elapsed.value else duration.toFloat()
            val progress = if (transformation) ((ms - evolutionStart) / EVOLUTION_MS).coerceIn(0f, 1f) else 1f
            val up = reward?.message != null && ms >= levelStart && ms < duration
            val action = when {
                up -> 4
                reward != null && ms < evolutionStart -> reward.skill
                else -> -1
            }
            val t = if (up) (ms - levelStart) / LEVEL_MS else ms / ACTION_MS
            val label = if (up) reward?.message else "+${reward?.points} XP"
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                canvas.save()
                canvas.clipRect(0f, 0f, size.width, size.height)
                art.draw(canvas, size.width.roundToInt(), size.height.roundToInt(), stage, progress,
                    action, t, label.orEmpty(), idle.intValue, reward?.previousStage ?: (stage - 1))
                canvas.restore()
            }
        }
    }
}

private val INK = 0xff211c36.toInt()
private val WHITE = 0xfffff5df.toInt()
private class PixelArt(
    private val side: Boolean,
    private val portrait: Boolean,
    private val actors: HeroArt
) {
    private val paint = Paint()
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    private fun r(c: Canvas, x: Int, y: Int, w: Int, h: Int, color: Int) {
        paint.color = color
        c.drawRect(x.toFloat(), y.toFloat(), (x+w).toFloat(), (y+h).toFloat(), paint)
    }

    private fun star(c: Canvas, x: Int, y: Int, color: Int) {
        r(c, x-1, y, 3, 1, color)
        r(c, x, y-1, 1, 3, color)
    }

    private fun drawSkillEffect(c: Canvas, center: Int, scale: Float, action: Int, phase: Float) {
        c.save()
        c.scale(scale, scale)
        c.translate(center.toFloat(), 0f)
        for (sign in intArrayOf(-1, 1)) {
            c.save()
            c.scale(sign.toFloat(), 1f)
            c.translate(17f, 40-13*phase)
            if (action==0) {
                r(c, -5, -1, 10, 3, INK); r(c, -4, 0, 8, 1, WHITE)
                for (x in intArrayOf(-4, 2)) {
                    r(c, x, -3, 3, 7, INK); r(c, x, -2, 2, 5, 0xff77ffe0.toInt())
                }
            } else if (action==1) {
                r(c, -4, -3, 9, 7, INK); r(c, -3, -2, 3, 5, WHITE); r(c, 1, -2, 3, 5, WHITE)
                star(c, 1, -6, 0xffffed84.toInt())
            } else if (action==2) {
                for (j in 0 until 3) r(c, -3+j, -j*3, 7-j, 1, WHITE)
            } else {
                r(c, -4, -4, 9, 9, INK); r(c, -3, -3, 7, 7, WHITE)
                for (j in 0 until 5) r(c, j-2, if (j<2) j else 3-j, 1, 2, 0xff008469.toInt())
            }
            c.restore()
        }
        c.restore()
    }


    fun draw(c: Canvas, width: Int, height: Int, stage: Int, progress: Float, action: Int, t: Float, label: String, idle: Int, previousStage: Int) {
        if (width <= 0 || height <= 0) return
        val scale = if (portrait) min(width / 26f, height / 24f) else height / 64f
        val w = ceil(width / scale).toInt()
        val center = if (side) w * 3 / 4 else w / 2
        val up = action == 4
        val phase = abs(sin(t * PI * 2)).toFloat()
        actors.draw(c, width, height, portrait, side, stage, progress, idle, previousStage)
        if (action in 0..3) drawSkillEffect(c, center, scale, action, phase)
        if (action < 0) return
        if (up) {
            repeat(20) { i ->
                val angle = 2 * PI * i / 20
                val radius = (12 + 18*t) * scale
                val x = center * scale + cos(angle).toFloat() * radius
                val y = 34 * scale + sin(angle).toFloat() * radius
                paint.color = if (i % 2 == 0) 0xffffdb61.toInt() else WHITE
                c.drawRect(x, y, x + scale, y + 2*scale, paint)
            }
        }
        text.textSize = 4.4f * scale
        val cx = (center * scale).roundToInt().toFloat()
        val limit = min(cx, width - cx) * 1.85f
        if (text.measureText(label) > limit) text.textSize *= limit / text.measureText(label)
        val half = text.measureText(label) / 2 + scale
        val y = (if (up) 8f else 10 - 3*t) * scale
        text.color = INK
        c.drawRoundRect(cx-half, y-5*scale, cx+half, y+2*scale, scale, scale, text)
        text.color = if (up) 0xffffdf75.toInt() else WHITE
        c.drawText(label, cx, y, text)
    }
}
