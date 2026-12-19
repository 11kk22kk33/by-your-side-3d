package com.example.deskpet

data class Turn(val id:Long,val start:Long,val input:String,val messages:List<Message>,val owner:Friend)
data class ResultLine(val raw:RawReply?=null,val failure:String="badjson")
interface Call {
    fun execute():ResultLine
    fun cancel()
}
fun interface Transport { fun newCall(messages:List<Message>):Call }

internal class RoleService(val transport:Transport,val label:String)
internal class ServiceSet(val roles:Map<Friend,RoleService> = emptyMap(),val status:String="")

class Conversation(val transport:Transport?,private var shareMemory:Boolean=false) {
    private fun fallback(who:Friend)=if(who==Friend.PET)lines[index] else whaleLines[index]
    private val whaleLines=listOf("等一下，这段我没跟上。你愿意换个说法吗？","这件事我还不太懂，我先听你讲。","我有点迷糊，能再讲讲吗？")
    var lastAction=Action.NONE
        private set
    var filtered=false
        private set
    var manual=false
        private set
    var retryAt=0L
        private set
    private var failures=0
    private var serial=0L
    private var index=0
    private var history=emptyList<Message>()
    private var lastFriend:Friend?=null
    fun forgetContext(){cancel();history=emptyList();index=0}
    fun consentToMemory(enabled:Boolean){
        if(shareMemory!=enabled){forgetContext();shareMemory=enabled}
    }
    fun transcript():List<Message> = history.toList()
    var pending:Turn?=null
        private set
    private val lines=listOf("唔……我没太听懂，能再说一遍吗？","这个我还不会。陪你坐着，我还是会的。","嗯？你再讲讲看，我听着呢。")
    val available get()=transport!=null
    fun canRequest(now:Long)=available && !manual && now>=retryAt
    fun offline(value:Boolean) {
        cancel()
        manual=value
        history=emptyList()
    }
    fun cancel() { pending=null }
    fun submit(d:Desk,input:String,n:Now):Desk {
        cancel()
        if(lastFriend!=d.f){forgetContext();lastFriend=d.f}
        val t=input.trim().take(120)
        if(t.isEmpty()) return d
        val intent=route(t)
        val free=intent==Intent(Action.NONE) && d.save.active==null && d.snap==null
        val fallback=fallback(d.f)
        // Compute and retain a local response immediately. This is the only observation.
        val next=d.send(t,n,if(free) fallback else null)
        if(next.f!=d.f){forgetContext();return next}
        // A listening or cheering session should continue online across multiple turns.
        // Its controls and quiet mode, including the turn that ends it, stay local.
        val localCare=next.care?.quiet==true || d.care?.quiet==true || d.p.preference!=next.p.preference ||
            requested(t)!=null || t.contains("陪伴偏好") || (d.care!=null && next.care==null) ||
            t.trimEnd('。','！','？') in setOf("结束陪伴","结束安静","恢复平常","结束倾听","先到这里","可以说话了")
        if(!free || localCare || spatialOrder(t)!=null || parseTodo(t,n.wall)!=null || plannedMinutes(t)!=null) return next
        if(next.line==fallback) index=(index+1)%lines.size
        if(canRequest(n.mono)) {
            val messages=listOf(Message("system",prompt(next,t,shareMemory=shareMemory)))+history+Message("user",t)
            pending=Turn(++serial,n.mono,t,messages,d.f)
        }
        return next
    }
    fun finish(turn:Turn,result:ResultLine,d:Desk,n:Now):Desk {
        if(turn!==pending) return d
        lastAction=Action.NONE;filtered=false
        pending=null
        if(turn.owner!=d.f){forgetContext();return d}
        val raw=result.raw
        if(raw==null || n.mono-turn.start>=6000L) {
            failures++
            if(failures>=2) retryAt=n.mono+60000
            return d.copy(until=n.mono+5000)
        }
        failures=0
        retryAt=0
        val validated=validate(raw,d,n,"")
        val allowed=allowRequestedAction(turn.input,validated.intent)
        val rejected=validated.intent.action!=Action.NONE && !allowed ||
            raw.op!="none" && validated.intent.action==Action.NONE && raw.op in Action.entries.map{it.name.lowercase()}
        filtered=validated.say.isBlank() && (raw.say.isNotBlank() || validated.intent.action==Action.NONE) || rejected
        // Never let a rejected operation change memory or claim it has been executed.
        if(filtered)return d.copy(until=n.mono+5500)
        lastAction=validated.intent.action
        val next=d.applyReply(validated,n)
        if(next.f!=d.f){forgetContext();return next}
        if(validated.say.isNotBlank())
            history=historyWindow(history+Message("user",turn.input)+Message("assistant",validated.say))
        return next
    }
}

// Extra grounding is applied only to model replies. Explicit controls use Engine directly.
internal fun allowRequestedAction(input:String,action:Intent):Boolean{
    val t=input.trim().trimEnd('。','？','！','?','!')
    if(action.action==Action.NONE)return true
    if(listOf("别","不要","不想","不用","不许","无需","不准","先不","没有说要","假如","如果").any(t::contains))return false
    return when(action.action){
        Action.SET_NAME -> Regex("^(?:请|以后|你可以|今后)*(?:叫我|称呼我|喊我|我叫|我的名字是)").containsMatchIn(t) &&
            t.endsWith(action.arg)
        Action.REMEMBER -> Regex("^(?:请|帮我|麻烦你|请你|替我)*(?:记下|记着|记住|记一下|记一记)").containsMatchIn(t) &&
            t.substringAfter("记").contains(action.arg)
        Action.TAKE_PHOTO -> listOf("拍张","拍个","来张","合个影","拍照","合影","照相").any(t::contains)
        Action.START_FOCUS -> (t.contains("专注") || t.contains("专心") || t.contains("计时") || t.contains("番茄钟")) &&
            Regex("(?:开始|开个|来个|计时|设个|陪我|帮我|一起)").containsMatchIn(t) &&
            Regex("(?<![0-9一二三四五六七八九十])(?:${action.arg}|${when(action.arg){"1"->"一";"5"->"五";else->"二十五"}}) *分").containsMatchIn(t)
        Action.STOP_FOCUS -> t.contains("停止") || t.contains("结束")
        Action.FEED -> listOf("吃点","给你吃","尝一","喂","吃一口","吃一块","来一口").any(t::contains)
        Action.PET -> listOf("摸","挠挠","揉","抱一","蹭蹭","贴贴").any(t::contains)
        Action.GET_STATUS -> true
        Action.SWITCH_CHARACTER -> false
        Action.NONE->true
    }
}

class TouchFeedback {
    private val taps=ArrayDeque<Long>()
    fun tap(n:Long,quiet:Boolean,cooling:Boolean):String {
        while(taps.isNotEmpty() && n-taps.first()>=10000) taps.removeFirst()
        if(quiet) { taps.clear(); return "嘘，我还在陪你。" }
        taps.addLast(n)
        if(taps.size>=3) { taps.clear(); return "轻一点呀。" }
        return if(cooling) "痒痒的，再轻一点。" else ""
    }
}

internal fun failureHint(reason:String):String=when(reason){
    "timeout"->"服务响应超时"
    "http_401","http_403"->"服务授权失败，请核对配置"
    "http_402","http_429"->"服务额度或请求频率受限"
    "http_400","http_404","http_422"->"请检查模型与接口配置"
    "badjson"->"没有收到可用的对话格式"
    else->"暂时连不上服务"
}

internal fun chatEnabled(hasProfile:Boolean, preference:Boolean=true)=hasProfile && preference
