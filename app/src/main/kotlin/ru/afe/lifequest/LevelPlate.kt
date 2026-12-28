package ru.afe.lifequest

import android.graphics.*
import androidx.compose.foundation.Canvas as PlateCanvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.*

private data class PlateKey(val name:String, val role:String, val total:Int, val emerald:Boolean)
private val plateCache = android.util.LruCache<PlateKey, androidx.compose.ui.graphics.ImageBitmap>(3)

@Composable
internal fun LevelPlate(name: String, role: String, total: Int, emerald: Boolean = false) {
    val number = level(total)
    val image = remember(name, role, total, emerald) {
        val key = PlateKey(name, role, total, emerald)
        plateCache.get(key) ?: plate(name, role, number, total%100, emerald).asImageBitmap()
            .also { plateCache.put(key, it) }
    }
    PlateCanvas(Modifier.height(121.dp).aspectRatio(image.width.toFloat()/image.height)
        .clearAndSetSemantics { contentDescription = "$name, $role, уровень $number, ${total%100} из 100 XP" }) {
        drawImage(image, dstSize = IntSize(size.width.roundToInt(),size.height.roundToInt()),
            filterQuality = FilterQuality.None)
    }
}

// Keep edges on a whole-pixel grid. Widen the frame for longer names.
private fun plate(name: String, role: String, number: Int, xp: Int, emerald: Boolean): Bitmap {
    val paint = Paint().apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        textSize = 18f
    }
    val mid = (ceil(paint.measureText(name)/2).toInt()+10).coerceIn(43,118)
    val bitmap = Bitmap.createBitmap(mid*2,112,Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)
    val dark = 0xff111623.toInt()
    val gold = if (emerald) 0xff89ffce.toInt() else 0xffffdc86.toInt()
    val amber = if (emerald) 0xff32ad99.toInt() else 0xffc78940.toInt()
    val brass = 0xff865431.toInt()
    fun block(x: Int,y: Int,w: Int,h: Int,color: Int) {
        paint.color = color
        c.drawRect(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat(),paint)
    }
    for (x in 0 until mid*2) {
        val edge = min(x,mid*2-1-x)
        val end = 101 + (edge*10/mid)
        val rim = if (edge < 2 || x%13 < 2) amber else gold
        block(x,9,1,end-8,dark)
        block(x,9,1,end-9,rim)
        if (edge >= 2) block(x,11,1,end-13,0xff333e56.toInt())
        if (edge >= 4) block(x,13,1,end-17,0xff1e2538.toInt())
    }
    for (side in listOf(0,mid*2-1)) {
        val dir = if (side == 0) 1 else -1
        for(i in 0..8) {
            block(side+i*dir,10,1,9-i,if(i%3==0) gold else amber)
            block(side+i*dir,92+i,1,9-i,amber)
        }
        for(y in listOf(12,97)) block(side+3*dir,y,2,2,brass)
    }
    for (y in 0..57) for (x in mid-29 until mid+29) {
        val dx = x-mid+.5
        val dy = y-29+.5
        val r = hypot(dx,dy)
        val angle = (atan2(dy,dx) / (PI*2) + 1.25) % 1
        val color = when {
            r > 29 -> continue
            r > 28 -> dark
            r > 27 -> if (y < 31) gold else amber
            r > 25 -> dark
            r > 22 -> if (angle < xp/100.0) gold else 0xff665245.toInt()
            r > 21 -> dark
            r > 20 -> if (y < 29) amber else brass
            else -> Color.rgb(48-y/3,60-y/3,80-y/3)
        }
        block(x,y,1,1,color)
    }
    fun title(value: String, baseline: Int, fontSize: Float, width: Int, color: Int) {
        paint.textSize = fontSize
        paint.textSize *= min(1f,width/paint.measureText(value).coerceAtLeast(1f))
        paint.color = dark
        c.drawText(value,mid.toFloat(),baseline+2f,paint)
        paint.color = color
        c.drawText(value,mid.toFloat(),baseline.toFloat(),paint)
    }
    title(number.toString(),38,25f,35,gold)
    title(name,79,18f,mid*2-16,Color.WHITE)
    title(role,95,13f,mid*2-14,0xff9caec9.toInt())
    return bitmap
}
