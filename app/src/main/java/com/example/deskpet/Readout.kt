package com.example.deskpet

import android.app.Application
import android.media.*
import android.os.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import java.security.MessageDigest

/** Device-only speech. User-entered text never goes to network voices. */
object Readout {
    private lateinit var app:Application
    private val main=Handler(Looper.getMainLooper())
    private var engine:TextToSpeech?=null
    private var player:MediaPlayer?=null
    private var ready=false
    private var serial=0L
    private var voices=emptyList<android.speech.tts.Voice>()
    private var lastText=""
    private var lastAt=0L
    var enabled by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf("可使用随包中文语音")
        private set
    var mic:Voice?=null
    private val prefs get()=app.getSharedPreferences("talk35",0)
    fun setup(a:Application){ app=a;enabled=prefs.getBoolean("read",true);if(enabled)init() }
    fun toggle(){
        enabled=!enabled
        prefs.edit().putBoolean("read",enabled).apply()
        if(enabled){
            init()
            say("中文朗读已开启。")
        }else close()
    }
    private fun init(){
        if(engine!=null)return
        status="正在检查本机中文语音"
        runCatching {
            engine=TextToSpeech(app){ result-> main.post {
                val t=engine?:return@post
                voices=runCatching { if(result==TextToSpeech.SUCCESS)
                    t.voices.orEmpty().filter { it.locale.language=="zh" && !it.isNetworkConnectionRequired &&
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                        .sortedWith(compareByDescending<android.speech.tts.Voice>{ it.locale.country=="CN" }.thenByDescending{it.quality})
                    else emptyList() }.getOrDefault(emptyList())
                ready=voices.isNotEmpty()
                status=if(ready)"本机中文朗读就绪" else "使用随包语音，动态内容显示文字"
                android.util.Log.i("DeskPet","readout init result="+result+" voices="+voices.size+" ready="+ready)
                t.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                    override fun onStart(id:String?){
                        main.post{ if(id==serial.toString()) android.util.Log.i("DeskPet","readout tts start") }
                    }
                    override fun onDone(id:String?){ main.post{ end(id) } }
                    @Deprecated("Android compatibility")
                    override fun onError(id:String?){ main.post{ if(id==serial.toString())fallback(id,"error") } }
                    override fun onError(id:String?, errorCode:Int){ main.post{ if(id==serial.toString())fallback(id,"error="+errorCode) } }
                })
            }}
        }.onFailure{status="使用随包语音";android.util.Log.w("DeskPet","readout init failed",it)}
    }
    private var fallbackText=""
    private var who=Friend.PET
    private fun end(id:String?){
        if(id!=serial.toString())return
        player?.release();player=null;busy=false;fallbackText=""
    }
    fun hush(){
        serial++
        busy=false
        fallbackText=""
        player?.release();player=null
        runCatching{engine?.stop()}
    }
    fun close(){
        hush()
        runCatching{engine?.shutdown()}
        engine=null;ready=false;voices=emptyList();status="可使用随包中文语音"
    }
    fun say(text:String,force:Boolean=false){
        if((!enabled && !force) || text.isBlank() || Home.desk.save.active!=null || Home.desk.care?.quiet==true)return
        val phrase=text.trim().take(88)
        val now=SystemClock.elapsedRealtime()
        if(!force && phrase==lastText && now-lastAt<1500L)return
        init();hush()
        val token=serial.toString()
        who=Home.desk.f
        lastText=phrase;lastAt=now
        fallbackText=phrase.removePrefix(Home.desk.save.name+"，")
        busy=true
        mic?.pauseForSpeech()
        main.postDelayed({end(token)},30000L)
        val sent=runCatching{
            val t=engine
            if(!ready || t==null)false else{
                val voice=voices[if(who==Friend.WHALE && voices.size>1)1 else 0]
                val picked=t.setVoice(voice)==TextToSpeech.SUCCESS
                t.setSpeechRate(if(who==Friend.PET).95f else 1.02f)
                t.setPitch(if(who==Friend.WHALE)1.13f else .99f)
                picked && t.speak(phrase,TextToSpeech.QUEUE_FLUSH,null,token)==TextToSpeech.SUCCESS
            }
        }.getOrDefault(false)
        android.util.Log.i("DeskPet","readout say len="+phrase.length+" tts="+sent+" ready="+ready)
        if(!sent)fallback(token,"no-tts")
    }
    private fun fallback(token:String?,why:String){
        if(token!=serial.toString() || player!=null || !busy)return
        fun clip(s:String):Int {
            val h=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(8).joinToString(""){"%02x".format(it.toInt() and 255)}
            return app.resources.getIdentifier("say_"+h,"raw",app.packageName)
        }
        val exact=clip(fallbackText)
        val mapped=clip(when{
            fallbackText.startsWith("到时间")->"有件待办到时间了。"
            fallbackText.startsWith("已记下")->"好，帮你记下了。"
            Home.desk.mood==Mood.CELEBRATE->"专注结束啦。"
            else->who.voice("我在听。","好呀，我在听。")
        })
        val key=listOf(exact,mapped,clip(who.voice("我在听。","你慢慢讲。"))).firstOrNull{it!=0}
        android.util.Log.i("DeskPet","readout clip why="+why+" exact="+(exact!=0)+" key="+key?.let{runCatching{app.resources.getResourceEntryName(it)}.getOrDefault("?")})
        if(key==null){end(token);status="未能播放语音，可继续看文字";return}
        runCatching{
            val p=checkNotNull(MediaPlayer.create(app,key))
            player=p
            p.setOnCompletionListener{end(token)}
            p.setOnErrorListener{_,_,_->android.util.Log.w("DeskPet","readout clip error");end(token);true}
            runCatching{p.playbackParams=PlaybackParams().setPitch(if(who==Friend.WHALE)1.12f else .97f).setSpeed(if(who==Friend.WHALE)1.02f else .97f)}
            p.start()
        }.onFailure{android.util.Log.w("DeskPet","readout clip fail",it);end(token);status="未能播放语音，可继续看文字"}
    }
}
