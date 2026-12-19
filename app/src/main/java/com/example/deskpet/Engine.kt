package com.example.deskpet

private fun EmotionState.rest() = when {
    satiety < 30 -> Mood.HUNGRY
    dims[3]+0.5*dims[4] >= 55 -> Mood.SAD
    dims[1] >= 60 -> Mood.HAPPY
    dims[5] >= 60 -> Mood.TIRED
    dims[0] >= 55 -> Mood.CURIOUS
    else -> Mood.CALM
}

data class Desk(
    val save: Save, val mood: Mood, val line: String, val until: Long=0,
    val snap: Long?=null, val flash: Long=0,
    val pats: List<Long> = emptyList(), val feedAfter: Long=0, val snapAfter: Long=0,
    val care:Care?=null,val farewell:String="",val changedAt:Long?=null
) {
    val f get() = save.current
    val p get() = save.pet
    private val address get() = if(save.name.isEmpty()) "" else save.name+"，"
    private fun say(n: Now, s: String, m: Mood=mood, ms: Long=3500) =
        copy(mood=m, line=s, until=n.mono+ms)

    private fun settle(n: Now, ok: Boolean): Desk {
        val a=save.active ?: return this
        check(a.owner==f && p.ledger.last().id==a.id && p.ledger.last().result=="active")
        val closed=p.ledger.last().copy(result=if(ok) "done" else "aborted")
        val log=if(ok) "陪伴完成 "+a.minutes+" 分钟" else "提前结束 "+a.minutes+" 分钟的约定"
        val old=p.age(n.wall,false)
        val next=if(ok) old.change(joy=10,relation=3).copy(count=p.count+1,lastMinutes=a.minutes)
                 else old.change(sad=2,gloom=1)
        val pet=next.bondStep().copy(ledger=p.ledger.dropLast(1)+closed).rememberSession(log)
        val m=if(ok) Mood.CELEBRATE else Mood.SAD
        val words=if(ok)f.line(m) else f.voice("好，先停在这里。想继续时再叫我。","先靠岸歇一会儿，今天做过的也算数。")
        return copy(save=save.withPet(pet).copy(active=null)).say(n,address+words,m,if(ok) 5000 else 4800)
    }

    fun advance(n: Now): Desk {
        if(save.active?.remaining(n)==0L) return settle(n,true)
        if(snap!=null && n.mono>=snap) {
            val title=address+"又靠近了一点。"
            val photo=Card(n.wall,f,mood,title)
            val next=save.withPet(p.age(n.wall,false).change(joy=5,surprise=2).bondStep())
            return copy(save=next.copy(cards=(save.cards+photo).takeLast(9)),
                snap=null,flash=n.mono+220,snapAfter=n.mono+3000).say(n,title,Mood.HAPPY,5000)
        }
        if(snap!=null) return this
        if(n.wall-p.tick>=60000L) return copy(save=save.withPet(p.age(n.wall,false))).advance(n)
        if(care!=null && save.active==null){
            if(!care.quiet && n.mono>=care.expires)return copy(care=null,until=0,line=f.line(p.rest()),mood=p.rest())
            if(n.mono>=until && until!=0L) {
                val wait=if(care.quiet) "" else if(care.how==Company.CHEER)
                    f.voice("我还在这儿。","我在旁边给你撑腰。") else f.voice("我在听。","你慢慢讲。")
                return copy(line=wait,mood=Mood.CALM,until=0)
            }
            return this
        }
        val m=if(save.active!=null) Mood.FOCUSING else p.rest()
        return if(n.mono>=until && (until!=0L || m!=mood)) copy(mood=m,line=f.line(m),until=0) else this
    }

    fun send(input: String,n: Now,unknown:String?=null): Desk {
        val d=advance(n)
        val t=input.trim().take(120)
        if(t.isEmpty() || d.snap!=null) return d
        if(save.active!=null && d.save.active==null) return d
        val intent=route(t)
        if(d.save.active!=null) {
            if(intent.action==Action.STOP_FOCUS) return d.settle(n,false)
            return d.say(n,"嘘，我还在陪你。")
        }
        if(intent.action==Action.NONE || intent.action==Action.REMEMBER || intent.action==Action.GET_STATUS && t.contains("心情")) {
            d.companion(t,n)?.let{return it}
        }
        return d.copy(changedAt=null).act(t,intent,n,unknown)
    }

    fun applyReply(reply:Reply,n:Now):Desk {
        val d=advance(n)
        if(d.snap!=null || save.active!=null && d.save.active==null) return d
        if(d.save.active!=null) return if(reply.intent.action==Action.STOP_FOCUS)
            d.settle(n,false) else d.say(n,"嘘，我还在陪你。")
        // The input has already been observed. Never score generated words.
        val next=if(reply.intent.action==Action.NONE) d else d.act("",reply.intent,n,null)
        return if(reply.say.isBlank() || next.f!=d.f) next else next.say(n,reply.say,next.mood,5500)
    }

    private fun act(t: String,i: Intent,n: Now,unknown:String?): Desk {
        val a=p.age(n.wall,false)
        fun edit(b: EmotionState)=copy(save=save.withPet(b.bondStep()))
        val happy=if(a.satiety<30) Mood.HUNGRY else Mood.HAPPY
        return when(i.action) {
            Action.SWITCH_CHARACTER -> switchTo(i.arg,n)
            Action.PET -> {
                val recent=pats.filter { n.mono-it<10000 }
                if(recent.isNotEmpty() && n.mono-recent.last()<1500) return this
                if(recent.size>=2) edit(a.change(anger=6,surprise=4)).copy(pats=emptyList())
                    .say(n,f.voice("轻一点呀。","再轻一点，鳍耳怕痒。"),Mood.CURIOUS)
                else edit(a.change(joy=6,curious=2,relation=1)).copy(pats=recent+n.mono)
                    .say(n,f.voice("这儿摸着好舒服。","咳，耳朵有点烫……再摸一下？"),happy,5000)
            }
            Action.FEED -> {
                if(n.mono<feedAfter) return say(n,f.voice("等我嚼完这一口。","嘴里还有饭呢，等一下。"))
                val b=a.change(joy=4,food=25)
                edit(b).copy(feedAfter=n.mono+1000).say(n,f.voice("给我留的呀！","哇，有大白饭吗？"),
                    if(b.satiety<30) Mood.HUNGRY else Mood.HAPPY,5000)
            }
            Action.START_FOCUS -> {
                val minutes=i.arg.toIntOrNull()
                if(minutes==null || minutes !in listOf(1,5,25)) return say(n,"可以选 1、5 或 25 分钟。")
                val id=save.serial+1
                val b=a.copy(ledger=(a.ledger+Contract(id,minutes)).takeLast(8))
                copy(save=save.withPet(b).copy(serial=id,active=Session(id,f,minutes,n)),
                    mood=Mood.FOCUSING,line=f.line(Mood.FOCUSING),until=0,care=null)
            }
            Action.STOP_FOCUS -> say(n,"现在没有在计时呀。")
            Action.SET_NAME -> if(i.arg.isBlank()) say(n,"想让我怎么称呼你？")
                else copy(save=save.copy(name=i.arg)).say(n,i.arg+"，记住啦！")
            Action.REMEMBER -> if(i.arg.isBlank()) say(n,"要记下什么呢？")
                else copy(save=save.copy(facts=rememberFact(save.facts,i.arg.take(30)))).say(n,"记在这台设备里啦。")
            Action.GET_STATUS -> say(n,address+"我们一起完成了 "+p.count+" 次专注。")
            Action.TAKE_PHOTO -> if(n.mono<snapAfter) say(n,"等我摆好下一次姿势。") else copy(snap=n.mono+3000)
                .say(n,f.voice("我歪头啦，拍吧！","我把小围裙理好啦。"),Mood.HAPPY)
            Action.NONE -> {
                if(i.arg=="negated") return say(n,"好，听你的。")
                val b=a.observe(t)
                val response=when {
                    f==Friend.WHALE && t.contains("小石头") -> "最圆的那颗我特意放在了口袋里。"
                    f==Friend.WHALE && t.contains("白饭") -> "你怎么知道我最喜欢大白饭！"
                    f==Friend.WHALE && t.contains("打雷") -> "我才不怕……借我靠一下。"
                    t.contains("你喜欢什么") -> f.voice("晒太阳，散步，还有你挠我耳朵。","大白饭、小石头，还有读起来很好听的句子。")
                    t.contains("不累") -> f.voice("那就照你的节奏来。","好，今天还有劲儿呢。")
                    t.contains("晚安") -> f.voice("今天辛苦啦，桌角交给我守着。","晚安，我把今天最好的句子留给你。")
                    t.contains("你好") || t.contains("早安") -> address+f.voice("来啦。今天想先忙哪件事？","来啦，今天想和我聊点什么？")
                    t.contains("谢谢") -> f.voice("那就再借我一点桌角吧。","嘿嘿，就当分过我一口白饭了。")
                    t.contains("你是谁") || t.contains("你叫什么") -> f.pack.identity
                    t.contains("我叫什么") || t.contains("我叫啥") || t.contains("我叫什麼") -> save.name.ifBlank { "还没告诉我呢。" }
                    t.contains("记得") -> save.facts.lastOrNull() ?: "还没记下什么。"
                    b.dims[1]>a.dims[1] -> address+f.line(Mood.HAPPY)
                    b.dims[3]>a.dims[3] -> f.line(Mood.SAD)
                    t.contains("拖延") || t.contains("不想动") -> "先打开那一页，我陪你坐一小会儿。"
                    t.contains("加油") -> f.voice("好，我在这边给你摇尾巴打气。","好，我来当你的啦啦队。")
                    t.contains("对不起") -> f.voice("没关系，坐回我旁边吧。","和好啦，小石头分你一半。")
                    else -> unknown ?: address+f.line(b.rest())
                }
                if(b==a) say(n,response) else edit(b).say(n,response,when {
                    b.satiety<30 -> Mood.HUNGRY
                    b.dims[1]>a.dims[1] -> Mood.HAPPY
                    b.dims[3]>a.dims[3] -> Mood.SAD
                    else -> b.rest()
                })
            }
        }
    }
}

fun restore(save: Save,n: Now): Desk {
    val f=save.current
    val old=save.pets[f] ?: EmotionState(f,n.wall)
    val away=n.wall-old.seen>=7200000L && save.active==null
    var p=old.age(n.wall,true)
    if(away) p=p.change(joy=3,surprise=2).bondStep()
    val m=when {
        save.active!=null -> Mood.FOCUSING
        p.satiety<30 -> Mood.HUNGRY
        away -> Mood.MISS_YOU
        else -> p.rest()
    }
    val name=if(save.name.isEmpty()) "" else save.name+"，"
    val reunion=save.active==null && p.count>0
    val line=if(reunion) "上次陪你坐了 "+p.lastMinutes+" 分钟，还记得吗？" else f.line(m)
    return Desk(save.withPet(p),m,name+line,if(away || reunion) n.mono+5000 else 0).advance(n)
}

