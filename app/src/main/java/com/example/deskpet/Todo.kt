package com.example.deskpet

import java.time.*

data class Todo(val id:Long,val title:String,val due:Long=0L,val done:Boolean=false,val notified:Boolean=false)
sealed interface TodoOrder{
    data class Add(val title:String,val due:Long):TodoOrder
    data class Finish(val title:String):TodoOrder
    data object ListOpen:TodoOrder
    data object Invalid:TodoOrder
}

fun parseTodo(input:String,wall:Long,zone:ZoneId=ZoneId.systemDefault()):TodoOrder?{
    val t=input.trim().trimEnd('。','？','!','！','?').removePrefix("请").removePrefix("帮我").replace("，"," ").trim()
    fun clean(txt:String)=txt.trim(' ',':','：',',').removePrefix("要").trim().take(48)
    if(t in setOf("查看待办","我的待办","还有什么待办","待办列表","查看提醒","有哪些待办","我还有什么要做","我的提醒"))return TodoOrder.ListOpen
    for(first in listOf("完成待办","完成提醒","做完待办")){
        if(t.startsWith(first)){
            val title=clean(t.removePrefix(first))
            return if(title.isEmpty())TodoOrder.Invalid else TodoOrder.Finish(title)
        }
    }
    val marker=listOf("新增待办","添加待办","记个待办","加个待办","新建待办","添加提醒","定个提醒","提醒我","待办").firstOrNull(t::startsWith)
    val timed=Regex("""^(.{1,22}?)\s*提醒我\s*(.+)$""").matchEntire(t)
    if(marker==null && (timed==null || !timed.groupValues[1].contains(Regex("[分时点后天:：]"))))return null
    if(t.startsWith("别") || t.startsWith("不要") || t.startsWith("不用") || t.startsWith("取消"))return null
    val body=if(marker!=null)t.removePrefix(marker).trimStart(' ',':','：') else timed!!.groupValues[1]+" "+timed.groupValues[2]
    fun number(v:String):Int?{
        v.toIntOrNull()?.let{return it}
        val digits="零一二三四五六七八九"
        fun digit(d:String)=if(d=="两")2 else if(d.length==1)digits.indexOf(d[0]).takeIf{it>=0} else null
        if("十" !in v) return if(v.startsWith("零") && v.length==2)digit(v.takeLast(1)) else digit(v)
        val a=v.substringBefore("十"); val b=v.substringAfter("十")
        return (if(a.isEmpty())1 else digit(a)?:return null)*10+(if(b.isEmpty())0 else digit(b)?:return null)
    }
    fun add(text:String,due:Long):TodoOrder{
        val name=clean(text)
        return if(name.isBlank() || name.any(Char::isISOControl)) TodoOrder.Invalid else TodoOrder.Add(name,due)
    }
    val num="[零一二两三四五六七八九十0-9]{1,4}"
    val after=Regex("""^($num|半)\s*(分钟|分|小时|天)(?:以后|之后|后)\s*(.*)$""").matchEntire(body)
    if(after!=null){
        val (v,unit,title)=after.destructured
        val minutes=when {
            v=="半" && unit=="小时"->30
            v=="半"->return TodoOrder.Invalid
            else->(number(v)?:return TodoOrder.Invalid)*when(unit){"小时"->60;"天"->1440;else->1}
        }
        if(minutes !in 1..43200)return TodoOrder.Invalid
        return add(title,wall+minutes*60000L)
    }
    val exact=Regex("""^(今天|明天|后天)?\s*(早上|上午|中午|下午|晚上)?\s*($num)(点|时|:|：)(半|$num)?分?\s*(.*)$""").matchEntire(body)
    if(exact!=null){
        val (day,period,hh,sep,mm,title)=exact.destructured
        var h=number(hh)?:return TodoOrder.Invalid
        if(mm.isEmpty() && sep in listOf(":","："))return TodoOrder.Invalid
        val m=when(mm){""->0;"半"->30;else->number(mm)?:return TodoOrder.Invalid}
        if(period in listOf("下午","晚上") && h in 1..11)h+=12
        if(period=="中午" && h in 1..5)h+=12
        if(period in listOf("早上","上午") && h==12)h=0
        if(h !in 0..23 || m !in 0..59)return TodoOrder.Invalid
        val now=Instant.ofEpochMilli(wall).atZone(zone)
        var date=now.toLocalDate().plusDays(when(day){"明天"->1L;"后天"->2L;else->0L}).atTime(h,m).atZone(zone)
        if(!date.isAfter(now)){
            if(day=="今天")return TodoOrder.Invalid
            date=date.plusDays(1)
        }
        return add(title,date.toInstant().toEpochMilli())
    }
    if(marker in listOf("提醒我","添加提醒","定个提醒") || timed!=null ||
        Regex("""^(?:今天|明天|后天|上午|下午|晚上|早上|下周|星期|周[一二三四五六日]|$num\s*(分钟|小时|天|点|分|[:：]))""").containsMatchIn(body))return TodoOrder.Invalid
    return add(body,0)
}

class TaskBoard(initial:List<Todo> = emptyList()) {
    var rows=initial
        private set
    fun add(title:String,due:Long,wall:Long):Todo?{
        val clean=title.trim().take(48)
        if(clean.isBlank() || rows.size>=80 || due<0 || rows.any { !it.done && it.title==clean && it.due==due })return null
        val id=maxOf(wall,(rows.maxOfOrNull{it.id}?:0L)+1)
        return Todo(id,clean,due).also{rows=rows+it}
    }
    fun ordered()=rows.sortedWith(compareBy<Todo>({it.done},{if(it.due==0L) Long.MAX_VALUE else it.due},{it.id}))
    fun update(id:Long,fn:(Todo)->Todo) {rows=rows.map { if(it.id==id)fn(it)else it }}
    fun remove(id:Long){rows=rows.filterNot{it.id==id}}
    fun claim(now:Long):List<Todo>{
        val due=rows.filter { !it.done && !it.notified && it.due in 1L..now }.sortedBy{it.due}
        if(due.isNotEmpty())rows=rows.map { if(it in due) it.copy(notified=true) else it }
        return due
    }
    fun next()=rows.filter { !it.done && !it.notified && it.due>0 }.minOfOrNull{it.due}
}
