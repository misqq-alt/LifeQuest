package ru.afe.lifequest

import android.graphics.Bitmap
import kotlin.math.*
import kotlin.random.Random

private val scenes = mutableMapOf<Zone,Bitmap>()
private fun palette(zone: Zone) = when(zone) {
    Zone.GRAVE -> intArrayOf(0x112037,0x243953,0x39506b,0x246789,0x47e3c5,0xd2fff2)
    Zone.MARSH -> intArrayOf(0x10252c,0x254843,0x316052,0x44935c,0xc5ef50,0xfdfab9)
    Zone.MILL -> intArrayOf(0x211e32,0x413446,0x5c505b,0xb45830,0xffae39,0xffef97)
    Zone.KEEP -> intArrayOf(0x240f2d,0x40223d,0x5a3656,0xa42144,0xfe4556,0xffdec9)
    else -> intArrayOf(0x0c0f2e,0x191844,0x323172,0x7738c4,0xdc73ff,0xbafcff)
}

internal fun frontier(zone:Zone):Bitmap = scenes.getOrPut(zone) {
    with(Pixels(180,300)) {
        val t=palette(zone)
        val rng=Random(76+zone.ordinal)
        rect(0,0,w,h,t[0])
        if(zone!=Zone.VOID) {
            for(i in 0..30) for(k in -1..12) {
                val x=k*17+i%2*8
                val y=i*10
                if(zone!=Zone.MARSH) {
                    rect(x,y,16,9,t[1])
                    rect(x,y,16,1,t[2])
                    if(rng.nextBoolean()) rect(x+1,y+1,2,1,t[2])
                } else oval(x,y,12,8,t[1])
            }
        } else {
            repeat(26) { i ->
                oval(50+i*4,i*13,42,20,t[1])
            }
            oval(144,23,16,16,t[3]);oval(139,20,16,16,t[1])
            line(119,39,48,-25,t[5])
        }
        for(i in 0..1000) {
            val x=rng.nextInt(w);val y=rng.nextInt(h)
            dot(x,y,if(zone==Zone.VOID && i%6==0) t[5] else t[rng.nextInt(3)])
        }
        if(zone==Zone.KEEP) {
            rect(49,0,82,h,0x501c3b)
            for(x in listOf(50,55,124,129)) {
                rect(x,0,1,h,0x8b4a42)
                for(i in 0..15) gem(x,i*21,1,0xa05547)
            }
        }
        for(a in 0..719) {
            val r=a*.00872665
            for(d in listOf(48,51,60)) dot(90+(cos(r)*d).roundToInt(),150+(sin(r)*d).roundToInt(),t[2])
            if(a%90==0) gem(90+(cos(r)*55).roundToInt(),150+(sin(r)*55).roundToInt(),2,t[3])
        }
        for(s in listOf(-1,1)) {
            for(i in 0..12) {
                val x=90+81*s
                val y=i*26+6
                when(zone) {
                    Zone.GRAVE -> {
                        oval(x,y+10,12,7,t[0])
                        frame(x-3,y-7,7,15,0x475476,0x8290a8)
                        frame(x-6,y-4,13,4,0x525f77,0x8391ae)
                        gem(x,y-2,1,t[4])
                    }
                    Zone.MARSH -> repeat(8) {
                        val a=x+rng.nextInt(-6,7);val b=y+rng.nextInt(23)
                        oval(a,b,6,4,t[0]);oval(a-1,b-1,4,3,t[3])
                        rect(a-4,b-2,4,1,t[4])
                        if (it%3==0) gem(a,b,2,0xff83b9)
                    }
                    Zone.MILL -> {
                        frame(x-6,y-9,13,27,0x6e4850,0xcc8246);frame(x-4,y,9,16,ink,t[2])
                        for(d in 0..3) rect(x-2,y+3+3*d,5,1,t[4])
                    }
                    Zone.KEEP -> {
                        frame(x-6,y-9,13,27,0x403350,0x755471)
                        frame(x-7,y+10,15,4,0x251833,0xb88b70)
                        rect(x-2,y-6,5,10,t[3]);gem(x,y-5,3,sun)
                    }
                    else -> {
                        oval(x,y,6,10,t[2]);gem(x,y,5,t[3])
                        gem(x,y,2,t[4])
                    }
                }
            }
        }
        for(k in 0..2) {
            val x=35+55*k
            frame(x-9,0,18,13,t[0],t[3])
            frame(x-6,2,12,6,t[3],t[4])
            gem(x,11,4,t[4])
        }
        bitmap()
    }
}

internal fun frontierSprite(kind: Kind, step: Int):IntArray {
    val n=if(kind.boss)64 else 32
    return with(Pixels(n,n)) {
        val t=palette(kind.zone)
        val x=n/2;val y=x+step
        val a=t[3];val b=t[4];val c=t[5]
        fun orb(u:Int,v:Int,r:Int,q:Int=r,base:Int=a) {
            oval(u,v,r,q,ink);oval(u,v-1,r-1,q-1,base)
            oval(u-r/3,v-q/3,r/2,q/3,b)
            rect(u-r/3,v-q/2,2,1,c)
        }
        fun eye(u:Int,v:Int,r:Int) {
            oval(u,v,r+1,r+1,ink);oval(u,v,r,r,c)
            oval(u,v,1,r-1,0xdd2557);dot(u,v-1,shine)
        }
        fun wing(s:Int,dist:Int) {
            for(i in 0..dist) {
                val top=y-3-i*(step+2)/3
                val h=dist-i+2+i%4
                rect(x+(dist/2+i)*s,top,1,h,ink)
                rect(x+(dist/2+i)*s,top+1,1,h-2,if(i%4==0)b else a)
            }
        }
        for (s in listOf(-1,1)) {
            val u=x+s*(if(kind.boss)17 else 7)
            when(kind) {
                Kind.VAMPIRE,Kind.RAVEN,Kind.FLY,Kind.GHOST,Kind.SCAMP -> wing(s,if(kind.boss)20 else 10)
                Kind.FROG,Kind.TOAD -> orb(u,y+n/5,n/6,n/7)
                Kind.COLOSSUS,Kind.TANK,Kind.KNIGHT,Kind.REAPER -> {
                    frame(u-n/10,y+n/5+s*step,n/5,n/5,t[2],c)
                    orb(u+s*(n/10),y+step*s*4,n/8,n/6)
                }
                Kind.NECRO -> {
                    frame(u-2,y-15,4,36,t[2],sun)
                    orb(u,y-16-step*s*3,6)
                    gem(u,y-16-step*s*3,3,c)
                }
                Kind.DEVOURER,Kind.ORBIT,Kind.EYE,Kind.COMET -> {
                    for(i in 0..n/2-2) orb(x+s*i,y+(sin(i*.32+step)*i*.53).toInt(),max(2,n/11))
                }
                Kind.DRONE -> frame(u-5,y-6+s*step,10,6,0x736478,sun)
                Kind.GEAR,Kind.SPORE -> for(i in 0..4) orb(x+(cos(i*1.25+step*.4)*10).toInt(),y+(sin(i*1.25+step*.4)*10).toInt(),4)
                else -> orb(u,y+6+s*step,4)
            }
        }
        when(kind) {
            Kind.DEVOURER,Kind.EYE,Kind.ORBIT,Kind.COMET -> {
                val r = if(kind==Kind.ORBIT) 12 else n/3
                orb(x,y,r)
                for(i in 0..7) {
                    val f=i*PI/4+step*.1
                    gem(x+(cos(f)*r).toInt(),y+(sin(f)*r).toInt(),n/14,if(i%2==0)b else 0x57bfea)
                }
                eye(x,y,r/2)
                if(kind.boss) { oval(x,y,8,12,0x34529f);oval(x,y,6,10,ink);gem(x,y,4,b);dot(x,y,0xfffffe) }
            }
            Kind.FROG,Kind.TOAD -> {
                val r=n/3
                orb(x,y,r,r*3/4);oval(x,y+r/3,r-4,r/3,0xeacc86)
                for(s in listOf(-1,1)) {
                    orb(x+s*r/2,y-r/2,r/2)
                    eye(x+s*r/2,y-r/2,r/4)
                }
                oval(x,y+3,r*3/4,2+step+1,ink)
                rect(x-2,y+4,5,3+step*2,0xfa5576)
            }
            Kind.DRONE,Kind.COLOSSUS,Kind.GEAR,Kind.TANK -> {
                val r=n/4
                frame(x-r,y-r,r*2,r*2,t[2],0xcdb6a5)
                for(i in 0..2) frame(x-r+i,y+3*i,r*2-i*2,3,a,b)
                frame(x-r+2,y-r+2,r*2-4,r-3,ink,b)
                rect(x-r+4,y-r/2,2*r-8,2,c);gem(x,y+r/3,r/3,b)
                if(kind.boss) for(s in listOf(-1,1)) {
                    frame(x+s*12-4,y-23,7,14,t[2],b)
                    for(i in 0..2) oval(x+s*12+i*step,y-23-i*3,3,2,0xacadb6)
                    frame(x+s*22-6,y+6+step*s*4,12,11,t[2],sun)
                    gem(x+s*22,y+10+step*s*4,3,b)
                }
            }
            else -> {
                val r=n/4
                val skull=kind in listOf(Kind.SKULL,Kind.REAPER,Kind.NECRO)
                val face=if(skull)0xb4caca else if(kind==Kind.VAMPIRE)0xf2bcc2 else a
                for(i in 0..r+3) {
                    val k=r/2+i/2
                    rect(x-k,y+i,2*k,1,ink)
                    rect(x-k+1,y+i,2*k-2,1,if(i%5==0)t[3] else t[2])
                    rect(x-1,y+i,2,1,b)
                }
                orb(x,y-3,r+2,r+3)
                if(kind==Kind.SPORE) {oval(x,y-6,12,6,b);oval(x-5,y-8,2,2,shine)}
                oval(x,y-2,r,r-1,face)
                for(s in listOf(-1,1)) {
                    val u=x+s*r/2
                    eye(u,y-3,max(1,r/4))
                    if(kind==Kind.VAMPIRE || kind==Kind.SCAMP || kind==Kind.KNIGHT || kind==Kind.NECRO)
                        for(i in 0..r) rect(x+s*(r/2+i/2)-1,y-r-i,3,2,if(skull) sun else t[2])
                    line(u-2,y-6,4,-s*2,ink)
                }
                rect(x-r/2,y+2,r,3,ink)
                if(skull) for(i in 0..2) rect(x-3+i*3,y+2,2,3,c)
                if(kind==Kind.VAMPIRE) {
                    for(s in listOf(-1,1)) rect(x+s*5,y+2,2,5,shine)
                    for(i in 0..10) rect(x-i,y-10-i,2*i+1,1,ink)
                }
                if(kind==Kind.RAVEN) gem(x,y+1,3,sun)
                if(kind==Kind.KNIGHT) frame(x-8,y-2,16,3,t[2],c)
                gem(x,y+r/2+3,r/3,if(skull) b else sun)
            }
        }
        data
    }
}
