package com.example.deskpet

import android.app.Application
import android.media.MediaActionSound
import android.os.SystemClock
import android.provider.Settings
import android.util.AtomicFile
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.*
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.Executors

object Home {
    val play=Play()
    private val plan=PromisePlan()
    var promised by mutableStateOf(false)
        private set
    fun cancelPlan() {
        plan.cancel()
        promised=false
    }
    var sleeping by mutableStateOf(false)
    var roaming by mutableStateOf(true)
    var prop by mutableStateOf(false)
        private set
    fun putAway(){
        cancelPlan()
        play.hideToy()
        prop=false
    }
    fun playWithToy(){
        if(Room.active || desk.save.active!=null || desk.snap!=null || desk.care?.quiet==true)return
        if(play.asleep)send("小熊醒了")
        send("和小熊玩")
    }
    private lateinit var prefs:android.content.SharedPreferences
    private var note by mutableStateOf("")
    private var noteUntil by mutableLongStateOf(0)
    fun notifyPlay(line:String) {
        note=line
        noteUntil=clock().mono+2600
        Readout.say(line)
    }
    private lateinit var file: AtomicFile
    private var boot = -1
    private val io = Executors.newSingleThreadExecutor()
    private val sound by lazy { MediaActionSound() }
    fun clock() = Now(System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot)
    var desk by mutableStateOf(restore(Save(),clock()))
        private set
    var storageWarning by mutableStateOf(false)
    var now by mutableStateOf(clock())
        private set
    private lateinit var application:Application
    fun start(app: Application) {
        application=app
        prefs=app.getSharedPreferences("play",0)
        sleeping=prefs.getBoolean("asleep",false)
        roaming=prefs.getBoolean("roam",true)
        play.asleep=sleeping
        play.roam=roaming
        boot = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT,-1)
        file = AtomicFile(File(app.noBackupFilesDir,"desk.v1"))
        val saved = if(file.baseFile.exists()) runCatching { file.openRead().use(Codec::read) }
            .getOrElse {
                file.baseFile.renameTo(File(app.noBackupFilesDir,"unreadable-"+System.currentTimeMillis()))
                storageWarning=true
                Save()
            } else Save()
        now=clock()
        Readout.setup(app)
        Reminders.start(app)
        applyDesk(restore(saved,now),true)
        if(BuildConfig.LLM_ENABLED){
            refreshServices()
            // Only check for the first import while the app is visible. No network probe.
            scope.launch {
                while(services.roles.isEmpty()){
                    delay(2800)
                    if(visible && !connecting && withContext(Dispatchers.IO){
                        File(application.noBackupFilesDir,"deskpet.service").isFile
                    }){
                        refreshServices()
                        break
                    }
                }
            }
        }
    }
    var modelReady by mutableStateOf(true)
        private set
    fun appearance(ready:Boolean){
        if(ready && visible && !modelReady && desk.f==Friend.WHALE && desk.changedAt!=null && now.mono<desk.until) Readout.say(desk.line)
        modelReady=ready
    }
    fun modelUnavailable(){
        modelReady=true
        if(desk.f!=Friend.WHALE)return
        if(desk.save.active==null && desk.snap==null){
            applyDesk(desk.switchTo("PET",clock()).copy(changedAt=null))
        }
        notifyPlay("大肥鱼模型未能载入，暂时显示柴犬。")
    }
    private fun applyDesk(next:Desk,force:Boolean=false) {
        val prev=desk
        if(prev===next && !force) return
        if(prev.f!=next.f){
            modelReady=next.f==Friend.PET
            abortTurn()
            agents.values.forEach { it.forgetContext() }
            trick=null;pulse=Action.NONE;hint="";touch=TouchFeedback()
            autoOffline=agentFor(next.f).retryAt>now.mono
            conversationLog=emptyList()
            replySource=""
            play.drop();putAway()
        }
        if(next.care!=null && next.care!=prev.care)play.stop()
        desk=next
        if((next.save.active!=null || next.care?.quiet==true) && Readout.busy || prev.f!=next.f) Readout.hush()
        if(!force && visible && next.until>now.mono && next.line.isNotBlank() &&
            (next.line!=prev.line || next.until!=prev.until) && !thinking && modelReady){
            Readout.say(next.line)
        }
        val follow=plan.finish(next.save,play.asleep)
        promised=plan.id!=null
        if(follow!=null){ play.order(follow,false);prop=play.toy }
        if(next.flash>prev.flash) runCatching { sound.play(MediaActionSound.SHUTTER_CLICK) }
        if(prev.mood!=next.mood || force) Log.i("DeskPet","mood="+next.mood+" active="+(next.save.active!=null))
        if(force || prev.save!=next.save) io.execute {
            try {
                val out=file.startWrite()
                try { Codec.write(next.save,out); file.finishWrite(out) }
                catch(e:Exception) { file.failWrite(out); throw e }
            } catch(e:Exception) { storageWarning=true }
        }
    }
    private val scope=MainScope()
    private var viewers=0
    val visible get()=viewers>0
    private var ticker:Job?=null
    fun enter() {
        if(++viewers==1) ticker=scope.launch {
            Mandarin.verify(application)
            while(true) {
                tick()
                delay(if(desk.snap!=null || desk.flash>now.mono) 60 else 250)
            }
        }
    }
    fun leave() {
        if(--viewers==0) {
            ticker?.cancel()
            ticker=null
            abortTurn()
            Readout.close()
            agents.values.forEach {it.forgetContext();it.consentToMemory(false)}
            putAway()
            shareMemory=false
            conversationLog=emptyList()
            replySource=""
        }
    }
    private fun tick() {
        prop=play.toy
        now=clock()
        applyDesk(desk.advance(now))
        Reminders.check(now.wall,true)
    }
    // Roles have independent contexts and circuit breakers even on a shared service.
    private var services by mutableStateOf(ServiceSet())
    private fun newAgents(local:Boolean=true)=Friend.entries.associateWith { who ->
        Conversation(services.roles[who]?.transport,false).apply{offline(local)}
    }
    private var agents by mutableStateOf(newAgents())
    var connecting by mutableStateOf(false)
        private set
    val serviceStatus get()=services.status
    fun refreshServices(){
        if(!BuildConfig.LLM_ENABLED || connecting)return
        connecting=true
        abortTurn()
        agents.values.forEach { it.offline(true) }
        scope.launch{
            try {
                val fresh=withContext(Dispatchers.IO){loadServices(application)}
                services=fresh
                manual=!chatEnabled(fresh.roles.isNotEmpty(),prefs.getBoolean("aiChatOn",true))
                agents=newAgents(manual)
                Log.i("DeskPet","service profile roles="+fresh.roles.size+" enabled="+!manual)
                autoOffline=false
                shareMemory=false
                conversationLog=emptyList()
                replySource=""
            }finally {connecting=false}
        }
    }
    private fun agentFor(who:Friend)=agents.getValue(who)
    private val agent get()=agentFor(desk.f)
    var conversationLog by mutableStateOf(emptyList<Message>())
        private set
    var replySource by mutableStateOf("")
        private set
    var shareMemory by mutableStateOf(false)
        private set
    val service get()=services.roles[desk.f]?.label.orEmpty()
    val chatMode get()=when {
        connecting -> "读取配置中"
        !configured -> if(BuildConfig.LLM_ENABLED)"待配置" else "本地陪伴"
        manual -> "本地对话"
        thinking -> "正在回复"
        autoOffline && now.mono<agent.retryAt -> "自动离线"
        autoOffline -> "下句重试"
        else -> "AI 对话已开"
    }
    val retrySeconds get()=((agent.retryAt-now.mono+999)/1000).coerceAtLeast(0L)
    private val worker=Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private var inflight:Call?=null
    private var deadline:Job?=null
    private var touch=TouchFeedback()
    var thinking by mutableStateOf(false)
        private set
    var autoOffline by mutableStateOf(false)
        private set
    var manual by mutableStateOf(true)
        private set
    val configured get()=agent.available
    private var trick:Trick?=null
    private var trickStart=-3000L
    internal fun pose(at:Long)=trick?.pose(at-trickStart)
    private fun perform(move:Trick,n:Now,line:String?=null):Boolean{
        val d=desk
        if(d.save.active!=null || d.care?.quiet==true || d.snap!=null || play.held || thinking){
            notifyPlay("等忙完再一起玩吧。");return false
        }
        if(pose(n.mono)!=null)return false
        play.stop(3f);cancelPlan()
        pulse=Action.NONE;hint=""
        trick=move;trickStart=n.mono
        val pet=d.p.change(joy=5,relation=1,curious=if(move==Trick.SPIN)2 else 0).bondStep()
        applyDesk(d.copy(save=d.save.withPet(pet),mood=Mood.HAPPY,line=line?:move.reply(d.f),until=n.mono+3400,changedAt=null))
        return true
    }
    var pulse by mutableStateOf(Action.NONE)
        private set
    var motion by mutableLongStateOf(0L)
        private set
    internal fun syncMotion(time:Float){ motion=(time*1000f).toLong() }
    internal fun tryTrick(move:Trick,line:String?=null):Boolean=perform(move,clock(),line)
    var pulseAt by mutableLongStateOf(-10000L)
        private set
    private var hint by mutableStateOf("")
    val hasNote get()=now.mono<noteUntil
    fun caption():String {
        val d=desk
        val ms=now.mono
        return when {
            d.snap!=null -> "看镜头   "+((d.snap-ms+999)/1000).coerceIn(1,3)
            d.changedAt?.let { ms-it in 0L..920L }==true -> d.farewell
            !modelReady -> "大肥鱼正在过来…"
            thinking -> d.f.title+"在想…"
            ms<noteUntil -> note
            hint.isNotEmpty() && ms-pulseAt<1500 && d.mood!=Mood.CELEBRATE -> hint
            else -> d.line
        }
    }
    private fun react(action:Action,n:Now) {
        if(action!=Action.NONE)trick=null
        pulse=action
        pulseAt=n.mono
        hint=if(action==Action.PET)
            touch.tap(n.mono,desk.save.active!=null,desk.pats.lastOrNull()?.let { n.mono-it<1500 }?:false)
        else ""
    }
    private fun abortTurn() {
        if(thinking) Log.i("DeskPet","llm stale")
        agent.cancel()
        thinking=false
        deadline?.cancel()
        inflight?.let { call -> scope.launch(Dispatchers.IO) { call.cancel() } }
        inflight=null
    }
    fun clearChat(){
        abortTurn()
        agents.values.forEach { it.forgetContext() }
        conversationLog=emptyList()
        replySource=""
        Readout.hush()
        val d=desk
        if(d.save.active==null && d.snap==null && d.care?.quiet!=true){
            applyDesk(d.copy(line=d.f.line(Mood.CALM),mood=Mood.CALM,care=null,until=0,changedAt=null))
        }
    }
    fun setMemorySharing(enable:Boolean){
        clearChat()
        shareMemory=enable
        agents.values.forEach{it.consentToMemory(enable)}
    }
    fun toggleOffline() {
        if(connecting || (!configured && manual)) return
        clearChat()
        manual=!manual
        prefs.edit().putBoolean("aiChatOn",!manual).apply()
        agents.values.forEach { it.offline(manual) }
        autoOffline=agent.retryAt>0
        notifyPlay(if(manual)"已切回本地，近期对话已清除。" else "AI 对话已开启，可以说说今天的事。")
    }
    fun send(text:String) {
        val input=text.trim().take(120)
        val short=input.trimEnd('！','!','。','?','？')
        if(!modelReady && route(input).action !in setOf(Action.SWITCH_CHARACTER,Action.STOP_FOCUS)){
            notifyPlay("大肥鱼正在过来…");return
        }
        if(input.isEmpty()) return
        abortTurn()
        val n=clock()
        now=n
        noteUntil=0
        replySource=""
        if(short in setOf("切回本地","关闭在线对话","关闭智能对话","切换离线","关闭AI对话")){
            if(!manual)toggleOffline() else notifyPlay("当前为本地对话。")
            return
        }
        if(short in setOf("清空本轮对话","清除本轮对话")){
            clearChat();notifyPlay("近期对话已清除。");return
        }
        if(short in listOf("停止朗读","别念了","先别念了","关闭朗读","语音关")){
            if(Readout.enabled)Readout.toggle() else Readout.hush()
            if(short=="语音关")Readout.mic?.stop()
            notifyPlay("朗读已关闭");return
        }
        if(short in listOf("开启朗读","打开朗读")){
            if(!Readout.enabled)Readout.toggle()
            notifyPlay("朗读已开启");return
        }
        trickCommand(input)?.let{perform(it,n);return}
        parseTodo(input,n.wall)?.let {
            val response=Reminders.command(it)
            notifyPlay(response)
            Readout.say(response)
            return
        }
        if(short in setOf("收起小熊","收起玩偶","把小熊收起来")){
            putAway();notifyPlay("玩偶收好啦。");return
        }
        if(input=="取消约定" || input=="取消找小熊") {
            cancelPlan()
            play.stop()
            notifyPlay("好，先不去找小熊了。")
            return
        }
        if(!Room.active) plannedMinutes(input.replace(" ",""))?.let { minutes ->
            if(desk.save.active==null && desk.snap==null) {
                applyDesk(desk.send("专注"+minutes+"分钟",n))
                if(!play.asleep) desk.save.active?.let { plan.schedule(it); promised=true }
            }
            return
        }
        if(Room.active){
            when(spatialOrder(input)){
                Order.COME->{Room.place(true);return}
                Order.STAY->{Room.paused=true;return}
                Order.ROAM->{Room.place(false);return}
                Order.VISIT->{ notifyPlay("回到桌边就能见到小熊。");return }
                else -> Unit
            }
        }
        spatialOrder(input)?.let {
            if(it==Order.SLEEP || it==Order.STAY || it==Order.COME) cancelPlan()
            if(desk.snap==null) {
                notifyPlay(play.order(it,desk.save.active!=null || desk.care?.quiet==true))
                prop=play.toy
                if(sleeping!=play.asleep || roaming!=play.roam) {
                    sleeping=play.asleep
                    roaming=play.roam
                    prefs.edit().putBoolean("asleep",sleeping).putBoolean("roam",roaming).apply()
                }
            }
            return
        }
        val intent=route(input)
        if(intent.action==Action.PET || intent.action==Action.FEED)play.stop(2.6f)
        react(intent.action,n)
        val brain=agent
        val next=brain.submit(desk,input,n)
        val turn=brain.pending
        // Set thinking before applying the local fallback: never speak two answers.
        thinking=turn!=null
        if(thinking)Readout.hush()
        applyDesk(if(turn==null) next else next.copy(until=n.mono+12000))
        if(turn==null) {
            if(intent==Intent(Action.NONE) && desk.save.active==null && desk.snap==null) {
                replySource=if(!manual && autoOffline)"本地回应 · 等待重连" else "本地回应"
            }
            return
        }
        val call=runCatching { brain.transport!!.newCall(turn.messages) }.getOrNull()
        inflight=call
        fun finish(response:ResultLine) {
            if(agent!==brain || brain.pending!==turn || desk.f!=turn.owner) return
            val at=clock()
            val elapsed=at.mono-turn.start
            val result=if(elapsed>=6000) ResultLine(failure="timeout") else response
            val old=desk
            val updated=agent.finish(turn,result,old,at)
            conversationLog=brain.transcript()
            if(result.raw!=null) {
                val accepted=brain.lastAction
                if(accepted!=Action.NONE)react(accepted,at)
                replySource=if(brain.filtered)"本地回应 · 回复未通过校验" else "AI 回复 · "+elapsed+" 毫秒"
                Log.i("DeskPet","llm ok do="+accepted.name+" ms="+elapsed+" fallback="+brain.filtered)
            } else {
                replySource="本地回应 · "+failureHint(result.failure)
                Log.i("DeskPet","llm fail reason="+result.failure+" ms="+elapsed)
                Log.i("DeskPet","llm fallback")
            }
            thinking=false
            autoOffline=brain.retryAt>0
            now=at
            deadline?.cancel()
            deadline=null
            inflight=null
            applyDesk(updated)
        }
        if(call==null){finish(ResultLine(failure="offline"));return}
        deadline=scope.launch {
            delay((6000-(clock().mono-turn.start)).coerceAtLeast(0L))
            if(agent===brain && brain.pending?.id==turn.id && desk.f==turn.owner) {
                scope.launch(Dispatchers.IO) { call.cancel() }
                finish(ResultLine(failure="timeout"))
            }
        }
        scope.launch {
            val response=withContext(worker) {
                if(clock().mono-turn.start>=6000) ResultLine(failure="timeout")
                else runCatching { call.execute() }.getOrDefault(ResultLine(failure="offline"))
            }
            finish(response)
        }
    }
    fun clearAlbum() { applyDesk(desk.copy(save=desk.save.copy(cards=emptyList()))) }
}

const val LEFT="PetJournal"


@Composable
private fun Tick() {
    DisposableEffect(Unit) {
        Home.enter()
        onDispose { Home.leave() }
    }
}

fun mainApp(scope:SpatialAppScope) = with(scope) {
    Stage(id=WALK_STAGE) { Tick(); PicoTheme { FloorCompanion() } }
    DefaultWindowContainer {
        Tick()
        PicoTheme { PetHome() }
    }
    WindowContainer(id=LEFT,form=Form.Planar,
        defaultSize=WindowContainerSize(646.dp,684.dp),
        placement={
            val root=containers.firstOrNull { it.id=="DeskPetHome" }
            if(root==null) Placement.none() else Placement.placement(root,Placement.Orientation.Left,52.dp)
        }) { Tick(); Monitor(LEFT); PicoTheme { Journal() } }

}



internal val panels=mutableStateMapOf<String,Boolean>()
@Composable
private fun Monitor(id:String) {
    DisposableEffect(id) {
        panels[id]=true
        Log.i("DeskPet","opened "+id)
        onDispose {
            panels.remove(id)
            Log.i("DeskPet","closed "+id)
        }
    }
}
