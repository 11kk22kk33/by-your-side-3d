package com.example.deskpet

enum class Company(val title:String,val request:String) {
    LISTEN("听我说","听我说说"), QUIET("安静陪我","静静陪我"), CHEER("给我打气","给我打气")
}
enum class Feeling { TIRED, SAD, SCARED, ALONE, UPSET, DOUBT, HOMESICK, SUCCESS, OPEN }
data class Care(val feeling:Feeling,val how:Company,val turn:Int,val expires:Long) {
    val quiet get()=how==Company.QUIET
}

// The owner may choose a response style. No transcript or inferred feeling is written.
// One bounded, typed entry shares the existing per-character impression storage.
private const val MARK="陪伴偏好·"
val EmotionState.preference get()=Company.entries.firstOrNull{ MARK+it.title in impressions }
fun EmotionState.choose(how:Company?):EmotionState {
    val rest=impressions.filterNot{it.startsWith(MARK)}
    return copy(impressions=if(how==null) rest else rest.takeLast(4)+(MARK+how.title))
}
fun EmotionState.rememberSession(event:String):EmotionState {
    val rest=impressions.filterNot{it.startsWith(MARK)}+event
    return copy(impressions=rest.takeLast(5)).choose(preference)
}
private fun String.hasAny(vararg terms:String)=terms.any(::contains)
internal fun requested(t:String):Company?=when {
    t.hasAny("安静陪伴","静静地待着","不说话","安静点","不用安慰","安静陪","安静地陪","静静陪","想静静","想安静","静一静","别说话","别出声","先别问","不想说","陪我坐","不想聊","安静一点","静静地陪","就坐一会","陪我发呆","静静待") -> Company.QUIET
    t.hasAny("先听我","别给我建议","不想听建议","别给建议","别急着给建议","不需要建议","倾听","听我倾诉","不用给建议","别讲道理","听我说","听我讲","听我聊","想倾诉","说说话","陪我聊","我想说说","想找人说","听我吐槽","听我唠","听我讲讲","只听","陪我说话","听我倾诉") -> Company.LISTEN
    t.hasAny("打打气","给我打气","帮我打气","多鼓励","夸我","想听鼓励","鼓励我","夸夸我","给我加油","给我鼓劲","给我鼓励","给我点鼓励","加加油","哄哄我","鼓鼓劲") -> Company.CHEER
    else->null
}
private fun feeling(t:String):Feeling?=when {
    t.hasAny("不累","没那么累","不紧张","不难过","不孤单","不焦虑","不生气","没压力","不害怕") -> null
    t.hasAny("我没用","自己没用","什么都做不好","我好没用","我没什么用","我就是个废物","我好没用","我真没用","不够好","我很差","我好笨","我真笨","我好差","自我怀疑","我是不是很笨","我太笨","我太差","我做不好","拖后腿","没做好","我不行") -> Feeling.DOUBT
    t.hasAny("被否定","被批评","被拒绝","委屈","难过","想哭","不开心","不高兴","好失落","很失落","伤心","低落","心情不好","搞砸","失败","搞坏","做砸","分手","好难受","很难受") -> Feeling.SAD
    t.hasAny("焦虑","紧张","压力","害怕","担心","来不及","慌","没底","怕做不好","睡不着","好怕") -> Feeling.SCARED
    t.hasAny("有点烦","真烦","太烦","烦透","很烦","好烦","烦死","烦躁","生气","气死","气炸","火大","糟心","心烦") -> Feeling.UPSET
    t.hasAny("孤独","孤单","寂寞","没人理","没人听","没人懂","只有我一个","想有人陪","陪陪我","想你了") -> Feeling.ALONE
    t.hasAny("想家","想妈妈","想爸爸") -> Feeling.HOMESICK
    t.hasAny("累","好困","疲惫","加班","没力气","不想动","好倦","撑不住","没精神","没劲","好疲倦") -> Feeling.TIRED
    t.hasAny("我做到了","终于做完","终于写完","成功了","我好开心","我很开心","今天很开心","好消息","通过了","搞定了","被夸","我完成了","拿奖","好高兴") -> Feeling.SUCCESS
    else->null
}
private fun Friend.hear(kind:Feeling,t:String):String = when(kind) {
    Feeling.TIRED -> if(t.hasAny("再撑","坚持","还想","得做","做完","还要","没写完"))
        voice("很累了，还惦记着收尾啊。想歇会儿，还是我陪你再做一点？","明明累了还舍不得放下呀。歇会儿，还是咱们一起收个尾？")
        else voice("今天已经很费力了吧。先歇会儿，我在这儿。","今天像游了好远啊。先靠岸歇会儿吧。")
    Feeling.SAD -> if(t.hasAny("被否定","被批评","被拒绝"))
        voice("花了心思却没得到认可，确实会委屈。","那句话听着真扎心，尤其是你这么在乎。")
        else voice("听起来今天挺难熬的。你可以慢慢说。","听着心里有点酸。今天借你半边小毯子。")
    Feeling.DOUBT -> voice("这次没做好，也不能说明你很差。我还想听听你做过的努力。","今天这件事，可没资格给你整个人下结论。")
    Feeling.SCARED -> if(t.hasAny("明天","面试","答辩","考试","汇报"))
        voice("事情还没开始，心已经悬起来了。哪一段最让你没底？","还没上场，心里已经演了好多遍吧。你最担心哪一幕？")
        else voice("你绷得很紧啊。要是想说，我在听。","心里像有好多声音挤在一起吧。慢慢说，我听得见。")
    Feeling.ALONE -> voice("我在。想说点什么都行，坐在一起也好。","给你挪了个位置，靠过来一点吧。")
    Feeling.UPSET -> voice("这事真让人憋气。你说，我先听着。","气得冒泡了吧。今天我只听，不抢话。")
    Feeling.HOMESICK -> voice("想家了啊。你最想念家里的什么？","有时候一口熟悉的饭就会让人想家。你想起什么了？")
    Feeling.SUCCESS -> voice("做到了！这下我的尾巴可停不住了。","快讲讲最得意的那一刻，我要把这句好消息收藏起来！")
    Feeling.OPEN -> voice("我在听，从你最想讲的地方开始吧。","好，今天的故事你来讲。")
}
private fun Friend.support(k:Feeling):String=when(k) {
    Feeling.TIRED->voice("歇会儿也算照顾自己。等你想继续，我陪你收尾。","先歇会儿，把最后那点力气留给最想做的事吧。")
    Feeling.SCARED->voice("先挑最熟悉的那一小段试试。没说好也能重来。","咱们先试一句开场白，卡住了也算排练过啦。")
    Feeling.SAD,Feeling.DOUBT->voice("今天的结果盖不住你的认真。先给自己留点余地吧。","要是今天给努力颁奖，我会把那颗亮晶晶的小石头送给你。")
    Feeling.ALONE,Feeling.HOMESICK->voice("你愿意把这份想念说出来，已经很勇敢了。","隔着很远，也可以给惦记的人留一句小小的问候。")
    Feeling.UPSET->voice("先给自己留一点时间。等气消些再决定也来得及。","先把让你生气的那句话搁岸上，咱们不急着回。")
    else->voice("不必一次做完。先做眼前那一点，我陪你。","第一步哪怕小得像粒米，也算出发啦！")
}
private fun Friend.nextLine(k:Feeling,t:String,i:Int):String=when {
    t.hasAny("不是","你没懂","你不懂","不对","理解错") -> voice("是我听偏了。你刚才最想让我听见什么？","刚才我猜错啦，先不猜了。你继续。")
    t.hasAny("反复改","改了好多","改了好几","返工","重来","又要改","推翻","重做","白做","又被打回") ->
        voice("反复做了那么久，又要从头来，难怪会泄气。","好不容易堆好的沙堡又被冲掉了，真叫人泄气。")
    t.hasAny("同事","朋友","老板","老师","主管","家人","领导") ->
        voice("听起来那个人的话对你很重要。哪一句留在你心里了？","那句让你一直惦记的话，愿意讲给我听吗？")
    t.hasAny("赶不完","没时间","做不完","堆在一起","好多事","时间不够") ->
        voice("事情都挤到一块儿了。你最不想耽误哪件？","这么多事一起涌上来，光想想就喘不过气了。")
    t.hasAny("怎么办","从哪","建议","第一步","陪我收尾","再做一点","再做一会","想继续","继续做") ->
        if(k==Feeling.TIRED) voice("挑一件做完就能收工的小事吧。要我帮你看一会儿时间吗？","给今天留个小句号就好。要一起专注一小会儿吗？") else support(k)
    t.hasAny("嗯","唉","没事","算了","不知道","说不清") ->
        voice("不急着组织好语言，我在。","说不清也没关系，先在这里靠一会儿。")
    k==Feeling.SUCCESS -> voice("原来你最开心的是这一段呀。","就这一幕，值得多高兴一会儿！")
    i%3==0 -> voice("刚才说到这里，你最在意的是什么？","那一刻，你心里最想说哪句话？")
    i%3==1 -> voice("嗯，我听着呢。后来怎么样了？","然后呢？我还在听。")
    else -> voice("我听到了，你可以照自己的节奏讲。","嗯，这段我跟上了。你慢慢讲。")
}

fun Desk.companion(t:String,n:Now):Desk? {
    val old=care?.takeIf{it.quiet || n.mono<it.expires}
    val pref=p.preference
    val addr=save.name.takeIf{it.isNotBlank()}?.plus("，").orEmpty()
    val raw=t.trim().trimEnd('。','！','!','？','?')
    val style=requested(raw)
    fun respond(text:String,session:Care?,m:Mood=Mood.CALM,pet:EmotionState=p,ms:Long=10500L):Desk =
        copy(save=save.withPet(pet),care=session,mood=m,line=text.take(60),until=n.mono+ms,changedAt=null)
    if(raw in listOf("忘掉陪伴偏好","忘记陪伴偏好","清除陪伴偏好","忘掉我的偏好","清除偏好","重置陪伴方式"))
        return respond(f.voice("好，下次再问你想怎么陪。","好，把这条小约定擦掉啦。"),null,pet=p.choose(null))
    if(raw in listOf("你记得怎么陪我吗","你记得我喜欢怎么陪吗","我的陪伴偏好","怎么陪我","我喜欢怎么被陪","你记得我的偏好吗"))
        return respond(if(pref==null)"还没约定过。你可以告诉我喜欢哪种陪伴。" else
            f.voice("咱们约好的是「"+pref.title+"」。","咱俩的小约定是「"+pref.title+"」。"),old)
    val saveChoice=raw.hasAny("记住","记下","以后","下次","我喜欢","我希望你总是","我更喜欢","默认")
    val decline=raw.hasAny("别记","不要记","不用记","不喜欢","不想你","不希望","别再","不要再","别给我打气","不想安静","不想听鼓励","不想要")
    if(style!=null && decline)return respond(f.voice("好，这次不记。","好，我没记下来。"),old)
    if(style!=null && saveChoice){
        val message=when(style){
            Company.LISTEN->f.voice("记住了，往后先听你说完。","下次先当你的听众，保证不抢话。")
            Company.QUIET->f.voice("记住了，下次我就安静挨着你。","知道啦，下次连小水花都收起来。")
            Company.CHEER->f.voice("记住了，下次我给你打气。","收到，以后我就是你的小小啦啦队。")
        }
        return respond(message,old,pet=p.choose(style))
    }
    if(raw.hasAny("别记","不用记","不要记","不喜欢你","别给我打气","不要鼓励","不要安静","不想安静"))return null
    if(raw.startsWith("我叫")||raw.startsWith("叫我")||raw.startsWith("记住")||raw.startsWith("请记下")||raw.hasAny("你记得","你是谁","你喜欢什么","你叫什么","晚安","早安"))return null
    if(raw in listOf("先到这","先到这里","结束陪伴","可以说话了","不用陪了","结束倾听","恢复平常","结束安静","恢复活动"))
        return respond(f.voice("好，想找我的时候再叫我。","好，我去旁边晃晃。"),null)
    if(raw.hasAny("好多了","好些了","好一点了","舒服多了","缓过来","心情好了","没那么难受","不难过了","不紧张了","不累了","放心了") ||
        (old!=null && raw in listOf("谢谢你","谢谢","谢谢你听我说"))){
        return respond(f.voice("那就好，咱们慢慢来。","呼，我也跟着松了口气。"),null,Mood.HAPPY,p.change(joy=2))
    }
    val felt=feeling(raw)
    if(old!=null && raw.hasAny("听我解释","有人否定","被否定","改了好多","推翻","重做","返工","又要改","重来","又被打回") && !old.quiet && style==null) {
        val answer=if(raw.hasAny("有人否定","被否定"))f.hear(Feeling.SAD,"被否定") else f.nextLine(old.feeling,raw,old.turn+1)
        return respond(answer,old.copy(turn=old.turn+1,expires=n.mono+600000L))
    }
    if(old!=null && felt==null && style==null && raw.hasAny("歇会","休息一下","想歇","想休息","先歇","先坐坐","歇一会"))
        return respond(f.voice("好，我就趴在旁边。","好，把这会儿留给你。"),Care(old.feeling,Company.QUIET,0,Long.MAX_VALUE),ms=4500)
    if(old?.quiet==true && style==null) return copy(until=0,line="",changedAt=null)
    if(style==null && felt==null && old==null)return null
    if(style==null && felt==null && route(raw)!=Intent(Action.NONE))return null
    val k=felt?:old?.feeling?:Feeling.OPEN
    val how=style?:when {
        k==Feeling.SUCCESS->Company.LISTEN
        old!=null && !old.quiet->old.how
        else->pref?:Company.LISTEN
    }
    val turn=if(old?.feeling==k) old.turn+1 else 0
    val state=Care(k,how,turn,n.mono+600000L)
    val nextMood=when {
        how==Company.QUIET->Mood.CALM
        k==Feeling.SUCCESS || how==Company.CHEER->Mood.HAPPY
        else->Mood.CALM
    }
    val text=when {
        how==Company.QUIET->if(k==Feeling.TIRED) f.voice("歇会儿吧，我就安静趴在这里。","先歇会儿，我陪你静静靠岸。")
            else f.voice("好，我陪你坐一会儿。","好，我把水花收起来，静静陪你。")
        style==Company.LISTEN->f.voice("好，这会儿我只听你说。","好，今天的话筒交给你。")
        how==Company.CHEER && (turn==0 || style!=null)->f.support(k)
        turn>0->f.nextLine(k,raw,turn)
        pref==Company.LISTEN && k!=Feeling.SUCCESS -> when(k){
            Feeling.TIRED->f.voice("今天撑得挺累吧。歇会儿，我听你说。","游了这么久，先歇会儿。今天我来听你讲。")
            Feeling.SAD,Feeling.DOUBT->f.voice("这件事让你很不好受吧。我听着。","今天我不逗你了，想从哪句讲都好。")
            Feeling.SCARED->f.voice("嗯，听得出你很紧张。先说你最担心的那件事吧。","先不用想怎么解决，慢慢说给我听。")
            else->f.voice("我在，等你把话说完。","这回换我当听众，你慢慢说。")
        }
        else->f.hear(k,raw)
    }
    val who=if(turn==0 && style==null)addr else ""
    val pet=if(turn!=0)p else when {
        k==Feeling.SUCCESS->p.change(joy=5)
        k in listOf(Feeling.SAD,Feeling.TIRED,Feeling.DOUBT,Feeling.SCARED)->p.change(worry=1)
        else->p
    }
    return respond(who+text,state,nextMood,pet,if(how==Company.QUIET)4500L else 12500L)
}
