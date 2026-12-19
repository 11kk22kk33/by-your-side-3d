package com.example.deskpet

internal fun dictated(text:String):String {
    val normalized=text.trim().replace(Regex("""(?<=[\p{IsHan}0-9])\s+(?=[\p{IsHan}0-9])"""),"")
    return when(normalized) {
        "换一支","换一只","换一枝","换一知" -> "换一只"
        "摸摸头","摸摸我的头" -> "摸头"
        "喂一口","喂一扣" -> "喂一口"
        else -> normalized.take(120)
    }
}

internal class VoiceWindow {
    private var sequence=0L
    private var end=0L
    fun begin(deadline:Long):Long {end=deadline;return ++sequence}
    fun stop(){ sequence++;end=0L }
    fun valid(token:Long,now:Long)=token==sequence && now<end
}
