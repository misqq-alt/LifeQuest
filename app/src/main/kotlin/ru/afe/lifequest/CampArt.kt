package ru.afe.lifequest

import android.graphics.*
import kotlin.math.*
import kotlin.random.Random

internal data class Outfit(val ice:Boolean=false, val gold:Boolean=false,val aura:Boolean=false,val night:Boolean=false)
internal fun Journey.outfit() = Outfit(Goods.ICE in worn,3 in badges && title==3,1 in badges,4 in badges)

// Integer coordinates, one-pixel outlines and no sampling between texels.
internal class Pixels(val w:Int,val h:Int) {
    val data = IntArray(w*h)
    val ink = 0x11132b
    val sun = 0xffce67
    val shine = 0xfff6d1
    fun dot(x:Int,y:Int,color:Int) {
        if(x in 0 until w && y in 0 until h) data[y*w+x] = color or -0x1000000
    }
    fun rect(x:Int,y:Int,width:Int,height:Int,color:Int) {
        for(i in y until y+height) for(k in x until x+width) dot(k,i,color)
    }
    fun oval(x:Int,y:Int,a:Int,b:Int,color:Int) {
        for(i in -b..b) {
            val r = (a*sqrt(1.0-i*i/(b*b).coerceAtLeast(1).toDouble())).roundToInt()
            rect(x-r,y+i,r*2+1,1,color)
        }
    }
    fun gem(x:Int,y:Int,s:Int,c:Int) {
        for(i in -s..s) rect(x-s+abs(i),y+i,(s-abs(i))*2+1,1,if (i<0) shine else c)
    }
    fun line(x:Int,y:Int,dx:Int,dy:Int,color:Int) {
        val n = max(abs(dx),abs(dy)).coerceAtLeast(1)
        for(i in 0..n) dot(x+dx*i/n,y+dy*i/n,color)
    }
    fun frame(x:Int,y:Int,a:Int,b:Int,base:Int,light:Int) {
        rect(x-1,y-1,a+2,b+2,ink)
        rect(x,y,a,b,base)
        rect(x,y,a,1,light)
        rect(x,y,1,b,light)
    }
    fun bitmap() = Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888)
}

internal fun traveler(hero:Int, stage:Int, pose:Int) = with(Pixels(56,64)) {
    val sword = hero==7
    val cloth = if(sword) 0xb93144 else 0x7146c3
    val shade = if(sword) 0x55253b else 0x302968
    val glow = if(sword) 0xff674c else 0x68ecff
    val trim = if(stage==0) 0x7e92ad else sun
    val lean = when(pose) {1->-1;2->2;else->0}
    val x = 27+lean
    for(i in 0..26) {
        val a = 8+i*(stage+2)/11
        rect(x-a,27+i,a*2,1,ink)
        rect(x-a+1,27+i,a*2-2,1,shade)
        if(i%4==0) dot(x-a+2,27+i,trim)
    }
    for(s in listOf(-1,1)) {
        val p = 24+6*s
        frame(p,43,7,16,0x202641,0x464b68)
        frame(p+s,55,8,5,0x372338,0x99534a)
        rect(p,51,7,2,trim)
        if(stage>0) {
            frame(x+s*12-5,26,10,7,shade,trim)
            rect(x+s*12-5,30,10,1,cloth)
        }
        val arm = x+12*s
        frame(arm-3,32,6,10,0x28304a,0x565774)
        frame(arm-3,40,6,4,0xb26d52,0xffca8d)
        if(stage==2) {
            for(i in 0..8) rect(x+s*(11+i)-1,26-i,3,10-i,if(i%3==0) glow else trim)
            gem(x+s*19,14+pose*2,2,glow)
        }
    }
    frame(x-9,26,18,19,cloth,glow)
    rect(x,27,8,17,shade)
    for(i in 0..3) line(x-9,27+i,16,12,if(i==0) trim else ink)
    frame(x-10,40,20,4,ink,trim)
    gem(x,42,3,trim)
    oval(x,17,12,13,ink)
    oval(x,17,11,12,if(sword) 0x25213a else 0x9c80de)
    oval(x,18,9,9,0xbc725f)
    oval(x-1,18,8,8,0xffca9a)
    for(s in listOf(-1,1)) {
        val e=x+s*4
        rect(e-2,16,5,1,ink)
        rect(e-1,17,3,3,ink)
        dot(e-1,17,shine)
        dot(e,19,glow)
        if(!sword) {
            rect(x+s*10-1,12,3,18,0xcda4ef)
            rect(x+s*10-1,13,1,15,shine)
            gem(x+9*s,25,2,sun)
        }
    }
    if(sword) {
        rect(x-9,21,19,5,shade)
        rect(x-8,21,16,2,cloth)
        for(i in 0..9) rect(x-2-i*2,4+i,5+i*4,1,if(i%3==0) 0xe7ac59 else 0x975037)
        rect(x-20,14,41,2,ink)
        rect(x-13,13,26,1,trim)
        val dx = intArrayOf(7,-11,14)[pose]
        val dy = if(pose==2) -15 else -30
        for(i in -2..2) line(x+12+i,38,dx,dy,when(i) {-2,2->ink; -1 -> shine;else -> if(stage>0) glow else 0xacc6e4 })
        rect(x+7,38,12,2,sun)
        for(i in 0..9) rect(x-10-i,24+pose*2+i/4,2,3,cloth)
    } else {
        for(i in 0..9) rect(x-i,4+i,i*2+1,1,if(i<8) shade else trim)
        gem(x,12,3,glow)
        rect(x+14,19,2,38,0x9d6535)
        rect(x+14,19,1,37,sun)
        oval(x+15,17,5,6,sun)
        oval(x+15,15,4,5,shade)
        gem(x+15,14-pose*2,3,glow)
        gem(x-15,34-pose*4,3+stage,glow)
        rect(x-2,23,4,1,0xb25469)
    }
    if(stage==2) {
        gem(x,31,3,glow)
        for(s in listOf(-1,1)) for(i in 0..5) rect(x+s*(9+i),44+i,2,5,if(i%2==0) trim else cloth)
    }
    // Retain the block silhouette. Use a second grid for stitching, eyes and metal highlights.
    val body=this
    with(Pixels(112,128)) {
        fun light(c:Int, delta:Int):Int {
            fun channel(shift:Int)=(((c shr shift) and 255)+delta).coerceIn(0,255)
            return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
        val cx=x*2+1
        for(row in 0 until body.h) for(col in 0 until body.w) {
            val i=row*body.w+col
            val c=body.data[i]
            if(c==0) continue
            val tone=if(c and 0xffffff == ink) 0 else (cx-col*2)/4
            rect(col*2,row*2,2,2,light(c,tone))
            if(row>0 && body.data[i-body.w]!=c && c and 0xffffff != ink) {
                rect(col*2,row*2,2,1,light(c,tone+18))
            }
            if(col>0 && body.data[i-1]==0) rect(col*2,row*2,1,2,ink)
        }
        val brass = if(stage>0) 0xb36a37 else 0x4a5578
        for(s in listOf(-1,1)) {
            val eye=cx+s*8
            line(eye-5*s,34,10*s,if(sword) -3 else -1,ink)
            rect(eye-4,35,9,5,0xffeed3)
            rect(eye-3,34,6,6,ink)
            rect(eye-2,37,4,3,if(sword) 0xa62b27 else 0x315997)
            rect(eye-1,39,3,1,glow)
            rect(eye-2,35,2,2,0xffffff)
            rect(eye-4,40,9,1,0xc37866)
            val arm=cx+s*24
            if(stage>0) {
                for(r in 0..2) {
                    val y=55+r*4
                    val ax=arm+s*r-8
                    rect(ax,y,16,4,ink)
                    rect(ax+1,y,14,2,if(r==0) trim else cloth)
                    rect(ax+2,y,4,1,shine)
                    dot(ax+12,y+1,sun)
                }
            }
            for(r in 0..2) {
                val y=68+4*r
                line(arm-5,y,9,2,if(r==1) trim else 0x696886)
                line(arm-5,y+1,9,2,ink)
            }
            rect(arm-5,80,10,2,brass)
            rect(arm-4,81,6,1,shine)
            val boot=55+12*s
            for(r in 0..2) line(boot-5,96+r*4,10,-2,if(r==2) trim else 0x454667)
            rect(boot-4,113,8,2,0x71463b)
            rect(boot-4,113,4,1,0xc88154)
            if(stage==2) {
                for(i in 0..6) {
                    val px=cx+s*(22+2*i)
                    val py=55-i*2
                    line(px,py,0,9-i,brass)
                    line(px-s,py,0,8-i,shine)
                }
                line(cx+s*3,67,13*s,-8,trim)
                line(cx+s*3,70,12*s,-7,brass)
            }
            for(r in 0..2) {
                rect(cx+s*(9+3*r),84,1,3,brass)
                dot(cx+s*(9+3*r),84,shine)
            }
        }
        if(sword) {
            for(i in -4..4) {
                line(cx+i,10,8*i,16,0x73402b)
                line(cx+i,11,8*i,15,0xe5a44c)
            }
            rect(cx-38,27,77,2,0x7d4230)
            rect(cx-37,27,62,1,0xffda73)
            rect(cx-4,8,9,3,ink)
            rect(cx-3,8,7,1,trim)
            for(i in 0..2) line(cx-16,43+i*3,31,2,if(i==1)0x9b2434 else 0xe94b3f)
            line(cx-22,49+pose*4,-16,3,glow)
            val dx=intArrayOf(14,-22,28)[pose]
            val dy=if(pose==2) -30 else -60
            line(cx+22,75,dx,dy,0xffffff)
            line(cx+25,75,dx,dy,0x8bc4e2)
            gem(cx+23+dx/2,75+dy/2,2,shine)
            rect(cx+15,78,19,1,brass)
        } else {
            for(s in listOf(-1,1)) {
                val t=cx+19*s
                for(i in 0..2) line(t+s*i*2,28,2*s,20+i*4,if(i==1) 0xfbe9ff else 0xa283df)
                line(t,36,-4*s,12,0xffe6ff)
                line(cx+2*s,22,12*s,-7,sun)
                line(cx+2*s,20,11*s,-6,0xc99661)
                gem(cx+16*s,51,2,glow)
            }
            rect(cx-2,45,5,1,0xf8928c)
            rect(cx-1,48,3,1,0xffddb4)
            gem(cx,24,4,0x277ccc)
            gem(cx,23,2,glow)
            line(cx+29,45,0,64,shine)
            for(i in 0..8) line(cx+27,49+7*i,5,-3,brass)
            for(i in 0..7) {
                val a=.7854*i+pose*.29
                val px=cx-30+(cos(a)*(10+stage*3)).roundToInt()
                val py=69-pose*8+(sin(a)*(9+stage*2)).roundToInt()
                gem(px,py,1,glow)
            }
        }
        gem(cx,84,5,brass)
        gem(cx,84,3,glow)
        bitmap()
    }
}

internal fun petImage(fox:Boolean) = with(Pixels(18,16)) {
    val coat = if(fox) 0xf17735 else 0xb7d9fc
    if(fox) { oval(14,11,3,4,coat); rect(14,6,3,3,shine) }
    for(i in 0..4) {
        rect(2,i+1,i+1,1,coat)
        rect(12-i,i+1,i+1,1,coat)
    }
    oval(7,9,6,6,ink)
    oval(7,9,5,5,coat)
    oval(7,11,4,3,shine)
    for(x in listOf(4,10)) {
        if(!fox) oval(x,8,3,3,shine)
        oval(x,8,if(fox) 1 else 2,2,ink)
        dot(x,7,shine)
        rect(x-1,14,3,1,sun)
    }
    dot(7,10,if(fox) ink else 0xcb591b)
    bitmap()
}

internal fun refuge(p:Progress, j:Journey):Bitmap = with(Pixels(224,110)) {
    val rng=Random(121)
    val night = Goods.NIGHT in j.worn || 4 in j.badges
    val wall = if(night) 0x26244b else 0x344060
    rect(0,0,w,h,wall)
    for(y in 0..8) for(x in -1..10) frame(x*23+y%2*11,y*8,22,7,wall,if(night) 0x37345e else 0x475172)
    for(i in 0..6) for(k in -1..8) frame(k*33+i%2*13,70+i*7,32,6,0x542f40,0x855044)
    for(i in listOf(0,75,147,216)) frame(i,0,8,76,0x412636,0xb47148)
    for(i in 0..2) frame(0,3+i*4,224,4,0x4c2e42,0x965446)
    frame(86,17,58,44,0x35244a,sun)
    for(i in 0..38) rect(88,19+i,54,1,if(night) 0x181e58+i*0x010102 else 0x446bb4+i*0x040101)
    oval(125,30,7,7,shine)
    if(night) { oval(128,28,6,6,0x272d76);repeat(30){dot(89+rng.nextInt(51),20+rng.nextInt(30),shine)} }
    for(i in 0..53) {
        val y=41+(sin(i*.35f)*5).toInt()+rng.nextInt(3)
        rect(88+i,y,1,58-y,0x423d74)
        rect(88+i,52+(cos(i*.27)*4).toInt(),1,6,0x213759)
    }
    rect(114,18,2,41,ink)
    rect(88,36,54,2,ink)
    frame(12,21,49,46,0x251932,0xb2784a)
    repeat(3){ r ->
        frame(12,33+14*r,49,3,0x75413f,0xe5a660)
        repeat(12) { i ->
            if(r*12+i<min(36,p.stats[1]/8)) {
                val ht = rng.nextInt(6,12)
                val x=14+i*4
                rect(x,33+14*r-ht,3,ht,listOf(0xc45451,0x338e94,0x6f66cd,0xd99448).random(rng))
                rect(x,30+14*r,3,1,sun)
            }
        }
    }
    frame(16,73,5,16,0x5d3740,0xb1684f);frame(64,73,5,16,0x5d3740,0xb1684f)
    frame(12,68,62,6,0x864b45,0xefad60)
    if(p.stats[1]>=75) {
        frame(32,60,6,8,ink,0x586382);frame(21,44,29,19,ink,0x7792ae)
        rect(23,46,25,14,0x144262)
        repeat(5){rect(25,48+it*2,4+rng.nextInt(14),1,0x5cf7ca)}
    }
    for(i in 0 until min(3,level(p.stats[0]))) if(p.stats[0]>0) {
        val y=73+i*10
        rect(163,y,33,2,0xd2edff)
        for(x in listOf(162,166,189,193)) frame(x,y-3,4,9,0x303555,0x7580a2)
    }
    if(Goods.RUG in j.worn) {
        frame(56,86,112,18,0x8b3155,sun);rect(60,89,104,12,0x492450)
        repeat(13) { gem(64+it*8,95,2,sun) }
    }
    if(Goods.TREE in j.worn || p.stats[2]>0) {
        val bloom=Goods.TREE in j.worn
        frame(198,68,13,12,0xad5040,sun);rect(203,50,3,19,0x60313c)
        repeat(if (bloom) 26 else min(20,4+p.stats[2]/15)){
            oval(204+rng.nextInt(-8,9),rng.nextInt(46,63),5,4,
                if(bloom) listOf(0xde5382,0xff9bba,0x954477).random(rng) else listOf(0x327063,0x6ac680).random(rng))
        }
    }
    for(i in 0 until min(4,p.stats[3]/10)) {
        val x=listOf(78,151,5,219)[i]
        rect(x,4,1,23,ink)
        frame(x-3,26,7,12,0xe58230,sun)
        rect(x-1,28,3,8,shine)
    }
    for(i in 0 until min(9,j.goals.count { it.complete })) gem(91+i*6,9,2,sun)
    val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
    bitmap.setPixels(data,0,w,0,0,w,h)
    val c=Canvas(bitmap)
    if(Goods.FOX in j.worn || Goods.OWL in j.worn) c.drawBitmap(petImage(Goods.FOX in j.worn),137f,79f,null)
    j.trophies.sortedBy { it.ordinal }.forEachIndexed { i,zone ->
        val x=158+i%3*16
        val y=21+i/3*15
        val paint=Paint().apply { color=0xffe3a854.toInt() }
        c.drawRect(x.toFloat(),y+13f,x+14f,y+15f,paint)
        if(zone!=Zone.FOREST) c.drawBitmap(Bestiary.sprite(zone.roster.last(),1),null,Rect(x,y,x+14,y+14),null)
        else {
            c.drawRect(x+3f,y+2f,x+12f,y+12f,paint)
            paint.color=0xff6d3825.toInt()
            c.drawRect(x+4f,y+5f,x+11f,y+8f,paint)
        }
    }
    bitmap
}
