package ru.afe.lifequest

import android.media.*
import android.os.*
import android.content.Context
import kotlin.math.*
import kotlin.random.Random

// Original eight-bar chiptune. Only PCM samples are cached, never a Context or AudioTrack.
internal object Score {
    const val RATE=22050
    val loop by lazy {
        val notes = intArrayOf(64,67,71,74,76,71,67,62,60,64,67,71,72,67,64,59,
            57,60,64,69,72,76,74,69,59,63,66,69,71,74,78,75)
        val bass=intArrayOf(40,36,33,35)
        fun hz(n:Int) = 440.0*2.0.pow((n-69)/12.0)
        val beat=RATE/5
        val low=bass.map { hz(it) }
        val high=notes.map { hz(it) }
        ShortArray(beat*64) { i ->
            val n=i/beat
            val t=i%beat/RATE.toDouble()
            val part=(i%(beat*4))/RATE.toDouble()
            val f=high[n%32]*if(n>=32 && n%4==2) 2 else 1
            val line=(sin(t*f*2*PI)+.24*sin(t*f*4*PI))*sin(5*PI*t)*exp(-6*t)
            val root=low[n%32/8]
            val pad=sin(part*root*2*PI)*sin(1.25*PI*part)
            val drum=sin(PI*(185*part-95*part*part))*exp(-23*part)
            ((line*.64+pad*.47+drum*.62)*3700).toInt().toShort()
        }
    }
    val strike by lazy { effect(false) }
    val crash by lazy { effect(true) }
    private fun effect(large:Boolean):ShortArray {
        val random=Random(12)
        return ShortArray(if(large) 5550 else 1710) { i ->
            val t=i/RATE.toDouble()
            val tone=sin(2*PI*(if(large) 131 else 345)*t*exp(-6*t))
            ((tone+.55*random.nextDouble(-1.0,1.0))*exp(-(if(large) 18 else 53)*t)*6000).toInt().toShort()
        }
    }
}

internal class CombatSound(private val context:Context,private val options:Journey) {
    private var music:AudioTrack?=null
    private var hit:AudioTrack?=null
    private var heavy:AudioTrack?=null
    private var last=0L
    private var hits=0
    private var big=0
    private var cast=0
    private fun track(data:ShortArray,repeat:Boolean=false):AudioTrack? {
        var result:AudioTrack?=null
        return try {
            val a=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(if(repeat) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Score.RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size*2).build()
            result=a
            check(a.write(data,0,data.size)==data.size)
            if(repeat) { a.setLoopPoints(0,data.size,-1);a.play() }
            a
        } catch(_:Exception) { result?.release();null }
    }
    fun start(p:Expedition) {
        hits=p.impactCount;big=p.critCount;cast=p.castCount
        if(options.sound) {hit=track(Score.strike);heavy=track(Score.crash)}
        if(options.music) music=track(Score.loop,true)
    }
    @Suppress("DEPRECATION")
    fun sync(p:Expedition) {
        val boom=big!=p.critCount || cast!=p.castCount
        if(hits==p.impactCount && !boom) return
        hits=p.impactCount;big=p.critCount;cast=p.castCount
        val now=SystemClock.uptimeMillis()
        if(now-last<(if(boom) 65 else 110)) return
        last=now
        runCatching {
            (if(boom) heavy else hit)?.apply { stop();reloadStaticData();play() }
            if(boom && options.haptic) context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createOneShot(36,108))
        }
    }
    fun release() {
        music?.release();hit?.release();heavy?.release()
        music=null;hit=null;heavy=null
    }
}
