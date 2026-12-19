package com.example.deskpet

import kotlin.math.*

internal enum class Trick(val title:String,val clip:String,val ms:Long) {
    SHAKE("握手","shake",1800),
    HIGH("击掌","highfive",1500),
    NOD("点头","nod",1550),
    SPIN("转圈","spin",1850);

    fun reply(who:Friend)=when(this){
        SHAKE->who.voice("爪爪给你。","握个手，今天也请多关照。")
        HIGH->who.voice("啪！接住啦。","来，击掌！")
        NOD->who.voice("嗯嗯，我在听。","听到啦。")
        SPIN->who.voice("转一圈，尾巴也跟上了！","看，我转回来啦。")
    }
    fun pose(age:Long):TrickPose? {
        if(age !in 0L until ms)return null
        val t=age.toFloat()/ms
        val k=(min(t,1f-t)/.23f).coerceIn(0f,1f)
        val a=k*k*(3-2*k)
        return TrickPose(this,a,sin(t*5*PI.toFloat())*a,
            if(this==SPIN)360f*t*t*(3-2*t) else 0f)
    }
}
internal data class TrickPose(val kind:Trick,val strength:Float,val wave:Float,val turn:Float)
internal fun trickCommand(input:String):Trick? {
    val s=input.trim().trimEnd('。','！','!','吧','呀','啦').removePrefix("请").removePrefix("和我")
    return when(s) {
        "握手","握握手","握个手","来握手","伸爪","握爪"->Trick.SHAKE
        "击掌","击个掌","拍个手","来击掌","高五"->Trick.HIGH
        "点头","点点头","点个头"->Trick.NOD
        "转圈","转一圈","转个圈","转圈圈"->Trick.SPIN
        else->null
    }
}
internal class HandContact(private val enter:Float=.105f,private val exit:Float=.16f) {
    private var since=-1L
    private var last=-3000L
    private var latched=false
    fun reset(){latched=false;since=-1L}
    fun approach(distance:Float,time:Long):Boolean {
        if(!distance.isFinite() || distance>exit){
            latched=false
            since=-1L
            return false
        }
        if(distance>enter){since=-1L;return false}
        if(since<0L)since=time
        if(latched || time-since<110 || time-last<1800)return false
        latched=true
        last=time
        return true
    }
}
