package voicesim

import java.security.MessageDigest
import java.util.Locale
import kotlin.properties.Delegates
import org.junit.Test
import org.junit.Assert.*
import com.example.deskpet.Friend
import com.example.deskpet.Mood
import com.example.deskpet.pack
import com.example.deskpet.voice
fun <T> mutableStateOf(v:T)=Delegates.observable(v){_,_,_->}
object Log {
    fun i(a:String,b:String){}
    fun w(a:String,b:String,c:Throwable?=null){}
}
object Looper { fun getMainLooper()=this }
object SystemClock { var time=5000L;fun elapsedRealtime()=time }
class Handler(x:Looper){
    companion object{
        val immediate=mutableListOf<()->Unit>()
        val later=mutableListOf<Pair<Long,()->Unit>>()
        fun drain(){while(immediate.isNotEmpty()) immediate.removeAt(0).invoke()}
        fun advance(ms:Long){SystemClock.time+=ms;val due=later.filter{it.first<=SystemClock.time};later.removeAll(due);due.forEach{it.second()};drain()}
    }
    fun post(f:()->Unit){immediate.add(f)}
    fun postDelayed(f:()->Unit,ms:Long){later.add((ms+SystemClock.time) to f)}
}
class Voice{fun pauseForSpeech(){}}
class Prefs{
    var read=true
    fun getBoolean(k:String,d:Boolean)=read
    fun putBoolean(k:String,b:Boolean)=apply{read=b}
    fun edit()=this
    fun apply(){}
}
class Application {
    val prefs=Prefs()
    val resources=Resources()
    val packageName="com.example.deskpet.cel"
    fun getSharedPreferences(key:String,mode:Int)=prefs
}
class Resources{
    private val entries="fish_061dc3a2e5c7e436,fish_082a2c1d562bc264,fish_0dcf6ce553b2c37a,fish_18ee53ac93c59433,fish_19c343029d99a637,fish_1c321367f97ba917,fish_1ca05c22e7e5bb46,fish_1f02593872af6b51,fish_22b2e4ef74675ce3,fish_23783d6b8ca3f5d7,fish_23f7b68302f00f86,fish_2dbd41478fe0e85d,fish_2fc29ecc24f83c79,fish_38a58e481a78df5a,fish_3e125362bc6f2320,fish_4807fbb47fc8728b,fish_4d4680a812b80ff9,fish_4eab7680332839e8,fish_53860005f55d1e7b,fish_55524347baa8d942,fish_56d577db10c2e410,fish_64a76dcda7c9cb80,fish_65acc327948874e4,fish_6e41952f9f319ace,fish_708736d9645bd379,fish_7219777c9ef821c0,fish_778698456f55e2d3,fish_7960e3bd122c055e,fish_7c240c22919547a8,fish_7c75ebd245dc1a48,fish_831aab33b4cd11e7,fish_84d9718c80363001,fish_8638f7f5c7e6dc31,fish_8eef1858749023d1,fish_964f3fef20968c83,fish_a07e3db03b2a1396,fish_abca9efe8fd8f5a7,fish_ad29ad4f5c9ff37b,fish_b4f0000525a9f6d1,fish_b51d8e42576dde42,fish_bf99e5de85bdbab2,fish_c0d5be6239fcebc7,fish_c439e4f6e6c4aa42,fish_c4c5d5ce01c69070,fish_c792009dacd746f9,fish_cb2008a86995a884,fish_d6f7a53d4bf633ff,fish_d9c5f1d70d1f251c,fish_dd37e39a37642e0b,fish_e07837552a065757,fish_e6b97ff37800d06d,fish_e957843c3e971e6c,fish_efff650c82d27596,fish_f7231e534afed7f1,fish_f7cff00b14d7879e,pet_061dc3a2e5c7e436,pet_082a2c1d562bc264,pet_0a43fe4e89023783,pet_0dcf6ce553b2c37a,pet_18ee53ac93c59433,pet_19c343029d99a637,pet_1c321367f97ba917,pet_1ca05c22e7e5bb46,pet_1f02593872af6b51,pet_22b2e4ef74675ce3,pet_23783d6b8ca3f5d7,pet_23f7b68302f00f86,pet_2dbd41478fe0e85d,pet_2fc29ecc24f83c79,pet_38a58e481a78df5a,pet_3c66a41c68dd0d5f,pet_3e125362bc6f2320,pet_4d4680a812b80ff9,pet_4eab7680332839e8,pet_53860005f55d1e7b,pet_56d577db10c2e410,pet_64a76dcda7c9cb80,pet_65acc327948874e4,pet_6e41952f9f319ace,pet_708736d9645bd379,pet_7219777c9ef821c0,pet_778698456f55e2d3,pet_7960e3bd122c055e,pet_7c240c22919547a8,pet_7c75ebd245dc1a48,pet_831aab33b4cd11e7,pet_8638f7f5c7e6dc31,pet_8eef1858749023d1,pet_964f3fef20968c83,pet_9760e948074e8aa5,pet_a07e3db03b2a1396,pet_abca9efe8fd8f5a7,pet_ad29ad4f5c9ff37b,pet_b4f0000525a9f6d1,pet_b51d8e42576dde42,pet_bb5d89224b1195ac,pet_bf99e5de85bdbab2,pet_c0102170866c3a27,pet_c0d5be6239fcebc7,pet_c439e4f6e6c4aa42,pet_c4c5d5ce01c69070,pet_c792009dacd746f9,pet_ca363600bbb08fe1,pet_cb2008a86995a884,pet_d1b7e79af1a18249,pet_d4b426645ff86e2d,pet_d6f7a53d4bf633ff,pet_d9c5f1d70d1f251c,pet_dd37e39a37642e0b,pet_e07837552a065757,pet_e6b97ff37800d06d,pet_e957843c3e971e6c,pet_efff650c82d27596,pet_f7cff00b14d7879e".split(",")
    fun getIdentifier(key:String,type:String,pkg:String)=if(type=="raw" && pkg=="com.example.deskpet.cel")entries.indexOf(key)+1 else 0
    fun getResourceEntryName(key:Int)=entries[key-1]
}
object Home {val desk=Desk()}
class Care(var quiet:Boolean=true)
class Save{var active:Any?=null;var name=""}
class Desk{val save=Save();var f=Friend.PET;var mood=Mood.CALM;var care:Care?=null}
class SynthVoice(val name:String){
    val locale=Locale.CHINA
    val isNetworkConnectionRequired=false
    val features=emptySet<String>()
    val quality=1
}
abstract class UtteranceProgressListener{
    abstract fun onStart(id:String?)
    abstract fun onDone(id:String?)
    @Deprecated("legacy") abstract fun onError(id:String?)
    abstract fun onError(id:String?, errorCode:Int)
}
class TextToSpeech(a:Application,cb:(Int)->Unit){
    companion object{const val SUCCESS=0;const val QUEUE_FLUSH=0;var accept=true;var selected="";var onlyDefault=false;var calls=0;var last="";lateinit var progress:UtteranceProgressListener}
    object Engine{const val KEY_FEATURE_NOT_INSTALLED="notInstalled"}
    val defaultVoice=SynthVoice("a-default")
    val voices=if(onlyDefault)listOf(defaultVoice) else listOf(defaultVoice,SynthVoice("b"),SynthVoice("c"))
    init{cb(SUCCESS)}
    fun stop(){}
    fun shutdown(){}
    fun setVoice(voice:SynthVoice):Int{selected=voice.name;return 0}
    fun setSpeechRate(v:Float){}
    fun setPitch(v:Float){}
    fun setOnUtteranceProgressListener(l:UtteranceProgressListener){progress=l}
    fun speak(s:String,mode:Int,b:Any?,id:String):Int{last=id;calls++;return if(accept)0 else -1}
}
class PlaybackParams{fun setPitch(v:Float)=this;fun setSpeed(v:Float)=this}
class MediaPlayer(val name:String){
    companion object{
        val played=mutableListOf<String>()
        fun create(a:Application,key:Int)=MediaPlayer(a.resources.getResourceEntryName(key))
    }
    var playbackParams=PlaybackParams()
    fun release(){}
    fun start(){played+=name}
    fun setOnCompletionListener(f:(MediaPlayer)->Unit){}
    fun setOnErrorListener(f:(MediaPlayer,Int,Int)->Boolean){}
}
object Readout {
    private lateinit var app:Application
    private val main=Handler(Looper.getMainLooper())
    private var engine:TextToSpeech?=null
    private var player:MediaPlayer?=null
    private var ready=false
    private var serial=0L
    private var initGeneration=0L
    private var speakingId:String?=null
    private var started=false
    private const val START_TIMEOUT_MS=1600L
    private const val FINISH_TIMEOUT_MS=30000L
    private var voices=emptyList<SynthVoice>()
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
        val gen=++initGeneration
        status="正在检查本机中文语音"
        runCatching {
            engine=TextToSpeech(app){ result-> main.post {
                if(gen!=initGeneration)return@post
                val t=engine?:return@post
                voices=runCatching { if(result==TextToSpeech.SUCCESS) {
                    val systemDefault=t.defaultVoice?.name
                    t.voices.orEmpty().filter { it.name!=systemDefault && it.locale.language=="zh" && !it.isNetworkConnectionRequired &&
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                        .sortedWith(compareByDescending<SynthVoice>{ it.locale.country=="CN" }.thenByDescending{it.quality}.thenBy{it.name})
                }
                    else emptyList() }.getOrDefault(emptyList())
                ready=voices.isNotEmpty()
                status=if(ready)"角色语音与本机朗读已就绪" else "已启用角色短句，动态回复请看文字"
                Log.i("DeskPet","readout init result="+result+" voices="+voices.size+" ready="+ready)
                t.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                    override fun onStart(id:String?){
                        main.post{ if(id!=null && id==speakingId)started=true }
                    }
                    override fun onDone(id:String?){
                        main.post{
                            if(id!=null && id==speakingId){
                                if(started)end(id) else recover(id,"no-start")
                            }
                        }
                    }
                    @Deprecated("Android compatibility")
                    override fun onError(id:String?){ main.post{recover(id,"error")} }
                    override fun onError(id:String?, errorCode:Int){ main.post{recover(id,"error="+errorCode)} }
                })
            }}
        }.onFailure{status="使用随包语音";Log.w("DeskPet","readout init failed",it)}
    }
    private var fallbackText=""
    private var who=Friend.PET
    private fun end(id:String?){
        if(id!=serial.toString())return
        speakingId=null
        player?.release();player=null;busy=false;fallbackText=""
    }
    fun hush(){
        serial++
        speakingId=null
        started=false
        busy=false
        fallbackText=""
        player?.release();player=null
        runCatching{engine?.stop()}
    }
    fun close(){
        initGeneration++
        hush()
        runCatching{engine?.shutdown()}
        engine=null;ready=false;voices=emptyList();status="可使用随包中文语音"
    }
    fun say(text:String,force:Boolean=false){
        if((!enabled && !force) || text.isBlank() || Home.desk.save.active!=null || Home.desk.care?.quiet==true)return
        val phrase=text.trim().take(88)
        val now=SystemClock.elapsedRealtime()
        if(!force && who==Home.desk.f && phrase==lastText && now-lastAt<1500L)return
        init();hush()
        val token=serial.toString()
        who=Home.desk.f
        lastText=phrase;lastAt=now
        fallbackText=phrase.removePrefix(Home.desk.save.name+"，")
        busy=true
        mic?.pauseForSpeech()
        if(clip(fallbackText)!=0){
            fallback(token,"role")
            return
        }
        speakingId=token
        val sent=runCatching{
            val t=engine
            if(!ready || t==null)false else{
                val voice=voices[if(who==Friend.WHALE && voices.size>1)1 else 0]
                val picked=t.setVoice(voice)==TextToSpeech.SUCCESS
                t.setSpeechRate(if(who==Friend.PET)1.04f else .96f)
                t.setPitch(if(who==Friend.WHALE)1.01f else 1.06f)
                picked && t.speak(phrase,TextToSpeech.QUEUE_FLUSH,null,token)==TextToSpeech.SUCCESS
            }
        }.getOrDefault(false)
        Log.i("DeskPet","readout say len="+phrase.length+" tts="+sent+" ready="+ready)
        if(!sent){
            recover(token,"no-tts")
            return
        }
        // SUCCESS means queued. A stalled engine may never send any callbacks.
        main.postDelayed({
            if(speakingId==token && !started)recover(token,"start-timeout")
        },START_TIMEOUT_MS)
        main.postDelayed({
            if(speakingId==token)hush()
        },FINISH_TIMEOUT_MS)
    }
    private fun recover(token:String?,why:String){
        if(token==null || token!=speakingId)return
        // Revoke the engine's ownership before stop() can deliver a late callback.
        speakingId=null
        runCatching{engine?.stop()}
        fallback(token,why)
    }
    private fun clip(s:String):Int {
        val h=MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(8).joinToString(""){"%02x".format(it.toInt() and 255)}
        return app.resources.getIdentifier(who.voice("pet_","fish_")+h,"raw",app.packageName)
    }
    private fun fallback(token:String?,why:String){
        if(token!=serial.toString() || player!=null || !busy)return
        if(who!=Home.desk.f || Home.desk.save.active!=null || Home.desk.care?.quiet==true){
            end(token)
            return
        }
        val exact=clip(fallbackText)
        val mapped=clip(when{
            fallbackText.startsWith("到时间")->"有件待办到时间了。"
            fallbackText.startsWith("已记下")->"好，帮你记下了。"
            Home.desk.mood==Mood.CELEBRATE->"专注结束啦。"
            else->who.voice("我在听。","好呀，我在听。")
        })
        val key=listOf(exact,mapped,clip(who.voice("我在听。","你慢慢讲。"))).firstOrNull{it!=0}
        Log.i("DeskPet","readout clip why="+why+" exact="+(exact!=0)+" key="+key?.let{runCatching{app.resources.getResourceEntryName(it)}.getOrDefault("?")})
        if(key==null){end(token);status="未能播放语音，可继续看文字";return}
        runCatching{
            val p=checkNotNull(MediaPlayer.create(app,key))
            player=p
            p.setOnCompletionListener{end(token)}
            p.setOnErrorListener{_,_,_->Log.w("DeskPet","readout clip error");end(token);true}
            p.start()
            main.postDelayed({if(player===p)end(token)},12000L)
        }.onFailure{Log.w("DeskPet","readout clip fail",it);end(token);status="未能播放语音，可继续看文字"}
    }
}

class SpeechOutputAuditTest{
    private val dynamic="这是一句临时生成的动态测试回复。"
    @org.junit.Before fun reset(){
        Readout.close()
        Handler.drain()
        Handler.advance(40000)
        Home.desk.f=Friend.PET
        Home.desk.care=null
        Home.desk.save.active=null
        TextToSpeech.calls=0
        TextToSpeech.accept=true
        TextToSpeech.onlyDefault=false
        MediaPlayer.played.clear()
        Readout.setup(Application())
        Handler.drain()
    }
    @Test fun roleSpecificClipsHavePriority(){
        Readout.say(Friend.PET.pack.arrival,true)
        Home.desk.f=Friend.WHALE
        Readout.say(Friend.WHALE.pack.arrival,true)
        assertEquals(listOf("pet_778698456f55e2d3","fish_18ee53ac93c59433"),MediaPlayer.played)
        assertEquals(0,TextToSpeech.calls)
    }
    @Test fun startedSpeechDoesNotTriggerBackup(){
        Readout.say(dynamic,true)
        assertEquals("b",TextToSpeech.selected)
        TextToSpeech.progress.onStart(TextToSpeech.last)
        Handler.drain()
        Handler.advance(1601)
        assertTrue(Readout.busy)
        TextToSpeech.progress.onDone(TextToSpeech.last)
        Handler.drain()
        assertFalse(Readout.busy)
        assertTrue(MediaPlayer.played.isEmpty())
        Home.desk.f=Friend.WHALE
        Readout.say(dynamic,true)
        assertEquals("c",TextToSpeech.selected)
    }
    @Test fun noCallbackThenLateErrorOrDone(){
        Readout.say(dynamic,true)
        val id=TextToSpeech.last
        Handler.advance(1599)
        assertTrue(MediaPlayer.played.isEmpty())
        Handler.advance(1)
        assertEquals(listOf("pet_ad29ad4f5c9ff37b"),MediaPlayer.played)
        TextToSpeech.progress.onStart(id)
        TextToSpeech.progress.onError(id,1)
        TextToSpeech.progress.onDone(id)
        Handler.drain()
        assertTrue(Readout.busy)
        assertEquals(1,MediaPlayer.played.size)
        Handler.advance(12001)
        assertFalse(Readout.busy)
    }
    @Test fun staleTimeoutCannotInterruptNewRole(){
        Readout.say(dynamic,true)
        val old=TextToSpeech.last
        Handler.advance(1400)
        Home.desk.f=Friend.WHALE
        Readout.say(dynamic,true)
        TextToSpeech.progress.onError(old,1)
        Handler.drain()
        Handler.advance(200)
        assertTrue(MediaPlayer.played.isEmpty())
        Handler.advance(1400)
        assertEquals(listOf("fish_22b2e4ef74675ce3"),MediaPlayer.played)
    }
    @Test fun hushCancelsFallback(){
        Readout.say(dynamic,true)
        Readout.hush()
        Handler.advance(31000)
        assertFalse(Readout.busy)
        assertTrue(MediaPlayer.played.isEmpty())
    }
    @Test fun quietFocusAndExplicitPreview(){
        Readout.toggle()
        Readout.say(dynamic)
        assertEquals(0,TextToSpeech.calls)
        Home.desk.save.active=Any()
        Readout.say(Friend.PET.pack.arrival,true)
        Home.desk.save.active=null
        Home.desk.care=Care()
        Readout.say(Friend.PET.pack.arrival,true)
        assertTrue(MediaPlayer.played.isEmpty())
        Home.desk.care=null
        Readout.say(Friend.PET.pack.arrival,true)
        assertEquals(1,MediaPlayer.played.size)
    }
    @Test fun rejectsDefaultOnlyEngine(){
        Readout.close()
        TextToSpeech.onlyDefault=true
        Readout.setup(Application())
        Handler.drain()
        Readout.say(dynamic,true)
        assertEquals(0,TextToSpeech.calls)
        assertEquals(1,MediaPlayer.played.size)
    }
    @Test fun errorOrRejectedUsesBackupOnlyOnce(){
        TextToSpeech.accept=false
        Readout.say(dynamic,true)
        TextToSpeech.accept=true
        Readout.say(dynamic,true)
        TextToSpeech.progress.onError(TextToSpeech.last,42)
        Handler.drain()
        Handler.advance(1700)
        assertEquals(2,MediaPlayer.played.size)
    }
    @Test fun stuckAfterStartIsReleased(){
        Readout.say(dynamic,true)
        TextToSpeech.progress.onStart(TextToSpeech.last)
        Handler.drain()
        Handler.advance(30001)
        assertFalse(Readout.busy)
        assertTrue(MediaPlayer.played.isEmpty())
    }
}
