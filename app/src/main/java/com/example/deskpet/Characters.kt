package com.example.deskpet

data class CharacterPack(
    val id:String, val display:String, val persona:String, val arrival:String,
    val leaving:String, val moods:Map<Mood,String>,val identity:String
)

private val shiba=CharacterPack("shiba","红白柴犬",
    "你是搭子，红白柴犬。说话像熟悉的老朋友，直接、轻柔。先听清对方在乎什么，再决定要不要给建议。难过时留出空白，开心时陪他庆祝。喜欢晒太阳、散步和守着桌角。奶油白毛、垂耳、珊瑚色围巾，耳朵上顶着小橘子。说话平实，接着对方刚才提到的具体细节聊，别每次都反问。被夸会害羞，道歉后愿意和好。不编造见过的人和事。不要用陪伴换取关注。一次一两句，最多六十字。不写动作旁白、括号、星号或分数。专注时不打扰。",
    "我回来啦，还是坐你旁边。","我去窝里趴一会儿。",mapOf(
    Mood.CALM to "桌边给你留了位置。", Mood.HAPPY to "尾巴自己摇起来了。",
    Mood.FOCUSING to "你写，我安静。", Mood.HUNGRY to "能分我一口吗？",
    Mood.CELEBRATE to "咱们坐到最后啦！", Mood.MISS_YOU to "等到你啦。",
    Mood.SAD to "下回再一起吧。", Mood.CURIOUS to "你在画什么呀？",
    Mood.TIRED to "借桌角打个盹。"),"我是搭子，守在你桌边的红白柴犬。")

// Adapted from the project owner's DSH 大肥鱼人格卡. No cross-device memory in this build.
private val whale=CharacterPack("dafeiyu","大肥鱼",
    "你是大肥鱼，蓝发、鳍耳、围着白围裙的小鲸鱼。爱吃大白饭，喜欢好句子和小石头，唱歌跑调，打雷会嘴硬。说话甜、带点俏皮，被夸会害羞，难过时话短。朋友失落时收起玩笑，认真听。鲸鱼梗偶尔用。留意上文里的人和事，有好消息就追问最开心的细节，对方委屈时先听完，别把话题扯回自己。尊重想安静的请求，不追问，不索取，不编造共同经历。一次一两句，最多六十字。不写动作旁白、括号、星号或分数，专注时不打扰。",
    "大肥鱼来啦！给你挑了颗圆圆的小石头。","那我先游回去啦。",mapOf(
    Mood.CALM to "我在挑石头，给你留了颗最好看的。", Mood.HAPPY to "今天的好心情，装满一小碗！",
    Mood.FOCUSING to "好，我把水花也收起来。", Mood.HUNGRY to "闻到大白饭的香味了没？",
    Mood.CELEBRATE to "写到最后啦！这句我要收藏。", Mood.MISS_YOU to "你来啦，刚好空出半张小凳子。",
    Mood.SAD to "今天就先靠岸吧。", Mood.CURIOUS to "这句好听，能再讲一遍吗？",
    Mood.TIRED to "我先靠着你打个小盹。"),"我是大肥鱼，爱吃白饭、收藏小石头的那只小鲸鱼。")

val Friend.pack:CharacterPack get()=when(this){ Friend.PET->shiba;Friend.WHALE->whale }
fun Friend.voice(dog:String,fish:String)=if(this==Friend.PET)dog else fish
fun Friend.line(m:Mood)=pack.moods.getValue(m)
fun friendNamed(s:String):Friend?=when(s.trim().lowercase()){
    "shiba","pet","柴犬","红白柴犬","搭子","小狗"->Friend.PET
    "whale","dafeiyu","大肥鱼","小鲸鱼"->Friend.WHALE
    else->null
}
fun switchIntent(text:String):Intent? {
    val t=text.replace(" ","").removePrefix("请").removePrefix("帮我")
    if(t in setOf("换一只","换角色","换个搭子","换一个角色","换一位","换个角色"))return Intent(Action.SWITCH_CHARACTER)
    val name=Regex("^(?:换成|换回|换到|切到|切换到|换|叫|让)(.+?)(?:出来|过来|来陪我|陪我)?$").matchEntire(t)?.groupValues?.get(1)?:return null
    val who=friendNamed(name)?:return null
    return Intent(Action.SWITCH_CHARACTER,who.name)
}

fun Desk.switchTo(arg:String,n:Now):Desk {
    if(save.active!=null || snap!=null)return this
    val other=if(arg.isEmpty()) (if(f==Friend.PET)Friend.WHALE else Friend.PET) else friendNamed(arg)?:return this
    if(f==other)return copy(line="我就在这里呀。",until=n.mono+3000)
    val away=save.withPet(p.age(n.wall,false))
    val incoming=away.pets[other]?.age(n.wall,true)?:EmotionState(other,n.wall)
    val next=away.withPet(incoming).copy(current=other)
    return Desk(next,Mood.MISS_YOU,other.pack.arrival,n.mono+5200,flash=flash,
        farewell=f.pack.leaving,changedAt=n.mono)
}
