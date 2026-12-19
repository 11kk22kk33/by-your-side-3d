package com.example.deskpet

import kotlin.math.pow

enum class Friend(val title: String, val accent: Long, val joyBase: Double, val curiosity: Double) {
    PET("搭子", 0xFFFF7A59, 50.0, 40.0),
    WHALE("大肥鱼",0xFFFF9DB5,55.0,40.0)
}

enum class Mood(val title: String) {
    CALM("陪着你"), HAPPY("开心"), FOCUSING("专注中"), HUNGRY("肚子饿了"),
    CELEBRATE("完成啦"), MISS_YOU("想你了"), SAD("有点委屈"), CURIOUS("好奇"), TIRED("犯困")
}
enum class Action { NONE, PET, FEED, START_FOCUS, STOP_FOCUS,
    SET_NAME, REMEMBER, GET_STATUS, TAKE_PHOTO, SWITCH_CHARACTER }
data class Intent(val action: Action, val arg: String = "")
data class Now(val wall: Long, val mono: Long, val boot: Int)
data class Contract(val id: Long, val minutes: Int, val result: String = "active")
data class Session(val id: Long, val owner: Friend, val minutes: Int, val start: Now) {
    fun remaining(now: Now): Long {
        val span = minutes * 60000L
        val age = if (start.boot >= 0 && start.boot == now.boot) now.mono - start.mono
                  else now.wall - start.wall
        return span - age.coerceIn(0L, span)
    }
}
data class Card(val date: Long, val owner: Friend, val mood: Mood, val caption: String)

private val halves = listOf(6.0, 8.0, 12.0, 20.0, 30.0, 10.0, 24.0, 12.0, 0.5)
private fun base(f: Friend) = listOf(f.curiosity, f.joyBase, 15.0, 10.0, 12.0, 25.0, 5.0, 5.0, 8.0)
private fun Double.percent() = coerceIn(0.0, 100.0)
data class EmotionState(
    val who: Friend, val tick: Long, val seen: Long = tick,
    val dims: List<Double> = base(who), val trust: Int = 50, val intimacy: Double = 0.0,
    val satiety: Double = 60.0, val count: Int = 0, val lastMinutes: Int = 0,
    val ledger: List<Contract> = emptyList(), val impressions: List<String> = emptyList()
) {
    val stage get() = when { count < 3 -> "幼体"; count < 6 -> "少年"; else -> "成体" }
    val bond get() = when { intimacy > 0.45 -> "黏人"; intimacy < -0.35 -> "生疏"; else -> "熟悉" }
    fun age(wall: Long, offline: Boolean): EmotionState {
        val hours = (wall - tick).coerceAtLeast(0L) / 3600000.0
        val b = base(who)
        val d = dims.mapIndexed { i,v -> (b[i] + (v-b[i])*0.5.pow(hours/halves[i])).percent() }
        return copy(tick = wall, seen = wall, dims = d,
            satiety = if (offline) (satiety - 5 * hours).percent() else satiety)
    }
    fun change(joy: Int=0, curious: Int=0, worry: Int=0, sad: Int=0, gloom: Int=0,
               tired: Int=0, jealous: Int=0, anger: Int=0, surprise: Int=0,
               relation: Int=0, food: Int=0): EmotionState {
        val delta = listOf(curious,joy,worry,sad,gloom,tired,jealous,anger,surprise)
        return copy(dims=dims.mapIndexed { i,v -> (v+delta[i]).percent() },
            trust=(trust+relation).coerceIn(0,100), satiety=(satiety+food).percent())
    }
    fun bondStep(): EmotionState {
        val target = ((trust-50)/50.0*0.8+(dims[1]-50)/250.0).coerceIn(-1.0,1.0)
        return copy(intimacy=(intimacy+(target-intimacy)*0.12).coerceIn(-1.0,1.0))
    }
    fun observe(t: String) = when {
        listOf("不喜欢你","不讨厌你","不可爱").any(t::contains) -> this
        listOf("乖","贴心","懂事","厉害","喜欢你","想你","抱抱","爱你","好看","真棒","可爱").any(t::contains) ->
            change(joy=6,jealous=-2,gloom=-3,sad=-2,relation=1)
        listOf("笨","烦人","讨厌","别闹","闭嘴","没用").any(t::contains) || t=="滚" ->
            change(anger=10,sad=6,joy=-8,gloom=4,relation=-2)
        listOf("对不起","抱歉","我错了","别生气").any(t::contains) -> change(anger=-8,sad=-3,worry=-2)
        listOf("早安","早上好","早呀","午安","晚安","回来啦","在吗").any(t::contains) -> change(joy=3,surprise=1)
        t in setOf("哦","嗯","随便","算了","没事") -> change(gloom=3,worry=2,joy=-2)
        else -> this
    }
}
data class Save(
    val name: String="", val current: Friend=Friend.PET,
    val pets: Map<Friend, EmotionState> = emptyMap(), val facts: List<String> = emptyList(),
    val cards: List<Card> = emptyList(), val serial: Long=0, val active: Session?=null
) {
    val pet get() = pets.getValue(current)
    val total get() = pets.values.sumOf { it.count }
    fun withPet(p: EmotionState) = copy(pets=pets+(p.who to p))
}

private val nameRule=Regex("""^(?:请?记住[，, ]*)?(?:我叫|叫我)([^，,。！？！? ]{1,12}?)(?:[，, ]*记住[哦啦啊]?)?$""")
private val amount=Regex("""([0-9]+|[零一二两三四五六七八九十百]+)\s*(?:分钟|分)""")
fun route(input: String): Intent {
    val t=input.trim().trimEnd('。','！','!','～','？','?')
    fun has(vararg words: String) = words.any(t::contains)
    if(has("别拍","别停","别换","不要","不用","别开始","不想","取消拍照","别结束","别摸","别喂","不拍","不喂","不摸","不专注","不结束")) return Intent(Action.NONE,"negated")
    switchIntent(t)?.let { return it }
    if(has("我叫什么","我叫啥","我叫什麼","记得")) return Intent(Action.NONE,"recall")
    nameRule.matchEntire(t)?.let { return Intent(Action.SET_NAME,it.groupValues[1]) }
    if(t.startsWith("我叫") || t.startsWith("叫我") || t.startsWith("记住我叫")) return Intent(Action.SET_NAME)
    if(t.startsWith("记住")) return Intent(Action.REMEMBER,t.drop(2).trim(' ','，',',','。'))
    if(t in listOf("停","结束","取消","放弃","不做了") || has("结束专注","停止专注","取消专注","放弃专注"))
        return Intent(Action.STOP_FOCUS)
    if(has("专注了几次","专注多久","专注几次","专注记录")) return Intent(Action.GET_STATUS)
    if(has("专注","专心") || t=="开始") {
        val raw=amount.find(t)?.groupValues?.get(1) ?: Regex("""(?:专注|专心)\s*([0-9]+)$""").find(t)?.groupValues?.get(1)
        val n=when(raw) { "一","1" -> "1"; "五","5" -> "5"; "二十五","25" -> "25"
            null -> if(has("分钟","小时","秒")) "?" else "25"; else -> "?" }
        if(has("开始","陪我","专心") || t.startsWith("专注")) return Intent(Action.START_FOCUS,n)
    }
    if(has("茄子","拍照","合影","来一张","拍一张")) return Intent(Action.TAKE_PHOTO)
    if(has("摸摸","摸头","抱抱","揉揉","rua")) return Intent(Action.PET)
    if(has("喂一口","喂食","喂它","给你吃","喂我","喂你")) return Intent(Action.FEED)
    if(has("状态","怎么样","开心吗","在干嘛")) return Intent(Action.GET_STATUS)
    return Intent(Action.NONE)
}

fun rememberFact(existing: List<String>, fact: String): List<String> {
    fun clean(s:String)=s.replace(Regex("""[\s，,。!！?？]"""),"")
    val x=clean(fact)
    val grams=x.windowed(2).toSet()
    val rest=existing.filterNot {
        val y=clean(it)
        val other=y.windowed(2).toSet()
        val differentPolarity=listOf("不","没","无").any { n -> x.contains(n)!=y.contains(n) }
        x==y || (!differentPolarity && grams.isNotEmpty() && other.isNotEmpty() &&
            grams.intersect(other).size.toDouble()/minOf(grams.size,other.size)>0.8)
    }
    return (rest+fact).takeLast(20)
}

