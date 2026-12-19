package com.example.deskpet

import android.app.*
import android.content.*
import android.content.Intent as AndroidIntent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.*
import org.json.*
import java.time.*
import java.time.format.DateTimeFormatter

fun dueText(millis:Long):String {
    if(millis<=0)return "无定时"
    val local=Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val prefix=when(local.toLocalDate()){
        LocalDate.now()->"今天 "
        LocalDate.now().plusDays(1)->"明天 "
        else->local.format(DateTimeFormatter.ofPattern("M 月 d 日 "))
    }
    return prefix+local.format(DateTimeFormatter.ofPattern("HH:mm"))
}

object Reminders {
    private lateinit var ctx:Application
    private lateinit var board:TaskBoard
    private const val CH="dazi.reminder"
    private val prefs get()=ctx.getSharedPreferences("todos.v1",Context.MODE_PRIVATE)
    private val manager get()=ctx.getSystemService(NotificationManager::class.java)!!
    private val alarms get()=ctx.getSystemService(AlarmManager::class.java)!!
    private fun alarm()=PendingIntent.getBroadcast(ctx,723,AndroidIntent(ctx,ReminderReceiver::class.java).setAction("deskpet.DUE"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    var items by mutableStateOf<List<Todo>>(emptyList())
        private set
    var background by mutableStateOf(false)
        private set
    var warning by mutableStateOf("")
        private set
    val pending get()=items.count{!it.done}
    val overdue get()=items.firstOrNull{!it.done && it.notified}
    private var latest:Long?=null
    private var nextAt:Long?=null
    fun start(app:Application) {
        ctx=app
        val saved=runCatching {
            val list=JSONArray(prefs.getString("tasks","[]")?:"[]")
            List(list.length().coerceAtMost(80)){i->
                val v=list.getJSONObject(i)
                Todo(v.getLong("id"),v.getString("title"),v.getLong("due"),v.getBoolean("done"),v.getBoolean("notified"))
            }
        }.getOrElse { warning="未能读取待办";emptyList() }
        board=TaskBoard(saved)
        items=board.ordered()
        nextAt=board.next()
        background=prefs.getBoolean("background",false) && granted()
        if(background)reschedule()
    }
    fun granted()=ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED && manager.areNotificationsEnabled()
    fun toggle(allow:Boolean){
        background=allow && granted()
        prefs.edit().putBoolean("background",background).apply()
        warning=if(allow && !background)"系统通知未开启，仍可在应用内提醒" else ""
        if(!background)manager.cancel(723)
        reschedule()
    }
    fun reschedule(){
        runCatching{
            alarms.cancel(alarm())
            if(background)nextAt?.let{alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,it,alarm())}
        }.onFailure{warning="后台提醒不可用，打开应用可查看到期事项"}
    }
    private fun save(){
        items=board.ordered()
        nextAt=board.next()
        val json=JSONArray()
        for(t in items)json.put(JSONObject().put("id",t.id).put("title",t.title).put("due",t.due)
            .put("done",t.done).put("notified",t.notified))
        prefs.edit().putString("tasks",json.toString()).apply()
        if(overdue==null)manager.cancel(723)
        reschedule()
    }
    fun check(now:Long,visible:Boolean){
        val quiet=Home.desk.save.active!=null || Home.desk.care?.quiet==true
        if(nextAt?.let{it<=now}==true){
            val due=board.claim(now)
            if(due.isNotEmpty()){
                save()
                latest=due.first().id
                if(!visible && !quiet && background && granted())post()
            }
        }
        if(visible && !quiet && latest!=null){
            val item=items.firstOrNull{it.id==latest && it.notified && !it.done}
            latest=null
            if(item!=null){
                val line="到时间啦，"+item.title
                Home.notifyPlay(line)
                Readout.say(line)
            }
        }
    }
    private fun post(){
        runCatching{
            manager.createNotificationChannel(NotificationChannel(CH,"待办提醒",NotificationManager.IMPORTANCE_DEFAULT))
            val enter=ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?:return
            val open=PendingIntent.getActivity(ctx,724,enter,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val alarm=Notification.Builder(ctx,CH).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(ctx.getString(R.string.app_name)).setContentText("有待办到时间了，打开控制面板查看。")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(open)
                .setCategory(Notification.CATEGORY_REMINDER).build()
            manager.notify(723,alarm)
        }.onFailure{warning="系统通知不可用，请在待办里查看"}
    }
    fun add(name:String,time:Long):Boolean{
        val now=System.currentTimeMillis()
        val v=board.add(name,time,now)
        if(v==null){
            warning=when{ name.isBlank()->"请先写下待办";items.size>=80->"待办已满，请删除不再需要的事项";else->"已有相同待办" }
            return false
        }
        warning="";save()
        return true
    }
    fun done(id:Long){
        board.update(id){it.copy(done=!it.done,notified=false)}
        save()
    }
    fun remove(id:Long){board.remove(id);save()}
    fun snooze(id:Long,minutes:Int=10){
        board.update(id){it.copy(done=false,due=System.currentTimeMillis()+minutes*60000L,notified=false)}
        save()
    }
    fun command(order:TodoOrder):String=when(order){
        TodoOrder.ListOpen -> items.firstOrNull{!it.done}?.let{"还有 "+pending+" 项，下一件是"+it.title} ?:"今天的待办都完成了。"
        is TodoOrder.Finish->{
            val choices=items.filter{!it.done && it.title==order.title}
            when(choices.size){
                1->{done(choices.first().id);"收到，这件事完成啦。"}
                0->"没有找到同名的待办。"
                else->"有同名事项，请在待办里选一下。"
            }
        }
        TodoOrder.Invalid->"试试「十分钟后提醒我喝水」。"
        is TodoOrder.Add->if(add(order.title,order.due))"已记下"+order.title+(if(order.due>0)" · "+dueText(order.due) else "") else warning
    }
}
class ReminderReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:AndroidIntent){
        if(intent.action in listOf(AndroidIntent.ACTION_BOOT_COMPLETED,AndroidIntent.ACTION_TIME_CHANGED,AndroidIntent.ACTION_MY_PACKAGE_REPLACED))
            Reminders.reschedule()
        Reminders.check(System.currentTimeMillis(),Home.visible)
    }
}
