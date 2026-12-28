package ru.afe.lifequest

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal enum class Mark { PLAN, JOURNAL, STATS, WORLD, SETTINGS, BACK, NEXT, PLAY, PLUS, CHECK, CLOCK, REPEAT, MORE, MOON, SUN, EDIT, CLOSE, DATE, PAUSE, RESET, PROFILE, UP, DOWN, SOUND, SHIELD }

@Composable internal fun LineIcon(icon:Mark, tint:Color, modifier:Modifier=Modifier.size(22.dp), filled:Boolean=false) {
    Canvas(modifier) {
        val factor=size.minDimension/24f
        val stroke=Stroke(width=1.85f,cap=StrokeCap.Round,join=StrokeJoin.Round)
        withTransform({ scale(factor,factor,Offset.Zero) }) {
            fun seg(x:Float,y:Float,ex:Float,ey:Float) = drawLine(tint,Offset(x,y),Offset(ex,ey),stroke.width,StrokeCap.Round)
            fun dot(x:Float,y:Float,r:Float=1.4f) = drawCircle(tint,r,Offset(x,y))
            fun ring(x:Float,y:Float,r:Float)=drawCircle(tint,r,Offset(x,y),style=stroke)
            fun box(x:Float,y:Float,w:Float,h:Float,r:Float) = drawRoundRect(tint,Offset(x,y),Size(w,h),CornerRadius(r),style=stroke)
            fun outline(path: Path, fill:Boolean=false) = drawPath(path,tint,style=if(fill) Fill else stroke)
            fun check(x:Float,y:Float,s:Float) {
                seg(x,y,x+s*.36f,y+s*.34f)
                seg(x+s*.36f,y+s*.34f,x+s,y-s*.36f)
            }
            when(icon) {
                Mark.PLAN, Mark.DATE -> {
                    box(3f,4.5f,18f,16.5f,4f)
                    seg(7.5f,2.5f,7.5f,6f);seg(16.5f,2.5f,16.5f,6f)
                    seg(3.5f,9f,20.5f,9f)
                    if(icon==Mark.PLAN) check(8.5f,14.7f,7f)
                    else for(x in listOf(8f,12f,16f)) dot(x,14.5f,1f)
                }
                Mark.JOURNAL -> {
                    box(5f,3f,15f,18f,3f)
                    for(y in listOf(7f,12f,17f)) seg(3.2f,y,6.5f,y)
                    seg(10f,8f,16f,8f);seg(10f,12f,14f,12f)
                }
                Mark.STATS -> {
                    for(i in 0..2) {
                        val x=3f+i*7f
                        val y=when(i) {0->12f;1->4f;else->8f}
                        if(filled) drawRoundRect(tint,Offset(x-.5f,y),Size(5f,21-y),CornerRadius(2f))
                        else box(x,y,4f,21-y,1.8f)
                    }
                }
                Mark.WORLD -> {
                    ring(12f,12f,9.5f)
                    outline(Path().apply {
                        moveTo(16.5f,7.5f);lineTo(14f,14f);lineTo(7.5f,16.5f);lineTo(10f,10f);close()
                    },filled)
                }
                Mark.SETTINGS -> {
                    val path=Path()
                    for(i in 0 until 8) for(j in 0..3) {
                        val a=(i*45-11+j*7.333)*PI/180
                        val r=if(j==0 || j==3) 8.15f else 10f
                        val x=12f+r*cos(a).toFloat()
                        val y=12f+r*sin(a).toFloat()
                        if(i==0 && j==0) path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    path.close();outline(path);ring(12f,12f,3.35f)
                }
                Mark.BACK,Mark.NEXT,Mark.UP,Mark.DOWN -> rotate(when(icon) {
                    Mark.BACK->0f; Mark.UP->90f; Mark.DOWN->-90f;else->180f
                },Offset(12f,12f)) {
                    seg(15.5f,4.5f,8f,12f);seg(8f,12f,15.5f,19.5f)
                }
                Mark.PLAY -> outline(Path().apply {
                    moveTo(6f,4.9f);quadraticTo(6f,2.8f,8f,4f)
                    lineTo(20f,10.8f);quadraticTo(22f,12f,20f,13.2f)
                    lineTo(8f,20f);quadraticTo(6f,21.2f,6f,19.1f);close()
                },true)
                Mark.PLUS -> {seg(4f,12f,20f,12f);seg(12f,4f,12f,20f)}
                Mark.CHECK -> check(4.5f,12f,15f)
                Mark.CLOCK -> {ring(12f,12f,9.5f);seg(12f,6.8f,12f,12f);seg(12f,12f,15.5f,14.2f)}
                Mark.REPEAT -> repeat(2) { i -> rotate(180f*i,Offset(12f,12f)){
                    outline(Path().apply { moveTo(3f,11f);quadraticTo(3f,6f,8f,6f);lineTo(20f,6f) })
                    seg(20f,6f,16.5f,2.5f);seg(20f,6f,16.5f,9.5f)
                }}
                Mark.MORE -> for(x in listOf(5f,12f,19f)) dot(x,12f,1.7f)
                Mark.MOON -> outline(Path().apply {
                    moveTo(9f,3f);cubicTo(-3f,8f,4f,27f,17f,20f);quadraticTo(20f,18f,21f,15f)
                    cubicTo(12f,18f,6f,10f,9f,3f);close()
                })
                Mark.SUN -> { ring(12f,12f,4.5f)
                    repeat(8) { i ->rotate(45f*i,Offset(12f,12f)){ seg(12f,2f,12f,4.5f) } } }
                Mark.EDIT -> { outline(Path().apply {moveTo(4f,16f);lineTo(16.5f,3.5f)
                    lineTo(20.5f,7.5f);lineTo(8f,20f);lineTo(3f,21f);close()})
                    seg(14f,6f,18f,10f) }
                Mark.CLOSE -> {seg(6f,6f,18f,18f);seg(6f,18f,18f,6f)}
                Mark.PAUSE -> for(x in listOf(8f,16f)) drawRoundRect(tint,Offset(x-2f,4f),Size(4f,16f),CornerRadius(1.5f))
                Mark.RESET -> {
                    drawArc(tint,214f,290f,false,Offset(3f,3f),Size(18f,18f),style=stroke)
                    seg(4.5f,2.5f,4.5f,8.5f);seg(4.5f,8.5f,10f,8.5f)
                }
                Mark.PROFILE -> { ring(12f,7f,4f)
                    outline(Path().apply {moveTo(4f,21f);cubicTo(4f,11f,20f,11f,20f,21f)}) }
                Mark.SOUND -> repeat(5) {i-> val d=listOf(2f,6f,10f,5f,2f)[i];seg(4f+i*4,12-d,4f+i*4,12+d)}
                Mark.SHIELD -> { outline(Path().apply { moveTo(12f,2f);lineTo(20f,5f);quadraticTo(21f,17f,12f,22f)
                    quadraticTo(3f,17f,4f,5f);close() });check(8f,11.5f,8f) }
            }
        }
    }
}

@Composable internal fun RoundControl(title:String, icon:Mark, onClick:()->Unit) {
    val shape=CircleShape
    Box(Modifier.size(46.dp).clip(shape).clickable(role=Role.Button,onClick=onClick)
        .semantics { contentDescription=title },contentAlignment=Alignment.Center) {
        LineIcon(icon,colors.ink,Modifier.size(40.dp).background(colors.card,shape)
            .border(.8.dp,colors.hairline,shape).padding(9.dp))
    }
}
