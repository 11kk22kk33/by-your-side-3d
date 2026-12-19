package com.example.deskpet

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import kotlin.math.roundToInt

@Composable
private fun Tile(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF19171E).copy(alpha=.63f),RoundedCornerShape(19.dp))
        .padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp),content=content)
}

@Composable
private fun Level(title:String,value:Double,tint:Color) {
    val percent=value.roundToInt().coerceIn(0,100)
    Row(verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.width(58.dp)){Label(title,15,quiet)}
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(8.dp)).background(layer)){
            if(percent>0)Box(Modifier.fillMaxHeight().fillMaxWidth(percent/100f).background(tint))
        }
        Box(Modifier.width(42.dp),contentAlignment=Alignment.CenterEnd){Label(percent.toString(),15,milk,true)}
    }
}

@Composable
internal fun Emotions(d:Desk,tint:Color) {
    val p=d.p
    val active=d.save.active
    val care=d.care
    Tile {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            Face(66,d.f)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Label(d.f.pack.display+" 的心情",20,tint,true)
                Label(d.mood.title+"  ·  "+d.f.line(d.mood),18,milk,true,3)
            }
        }
        Label(when {
            active!=null -> "专注中，我在安静陪你，结束后再一起玩。"
            care!=null && care.quiet -> "安静陪伴中，我先不出声，也不打扰你。"
            care!=null -> "正在「"+care.how.title+"」陪着你。"
            else -> "心情会跟着摸头、喂食、一起专注和每天想你慢慢变化。"
        },15,quiet,false,3)
        Label(p.stage+"  ·  "+p.bond+"  ·  一起完成了 "+p.count+" 次专注",15,quiet)
    }
    Tile {
        Label("心情成分",18,milk,true)
        val metrics=listOf("好奇","开心","担心","难过","低落","疲惫","吃醋","生气","惊喜")
        for(i in listOf(1,0,2,5,3,4,6,7,8)) Level(metrics[i],p.dims[i],tint)
    }
    Tile {
        Label("身体与信任",18,milk,true)
        Level("饱腹",p.satiety,Color(0xFFFFC882))
        Level("信任",p.trust.toDouble(),Color(0xFF97E4D0))
        Label(when {
            p.satiety<35 -> "有点饿了，喂一口会开心起来。"
            p.trust<40 -> "还得多相处一会儿，才会更信任你。"
            else -> "吃得好、被温柔回应时，心情会更松弛。"
        },15,quiet,false,2)
    }
    val memories=p.impressions.filterNot{it.startsWith("陪伴偏好·")}.takeLast(3)
    if(memories.isNotEmpty())Tile {
        Label("最近记住的事",18,milk,true)
        for(m in memories.asReversed())Label("·  "+m,16,milk,false,2)
        Label("两只搭子各自记住自己的心情、成长和生活点滴。",14,quiet,false,2)
    }
}

internal class TaskDraft {
    val text=mutableStateOf("")
    val minutes=mutableIntStateOf(10)
}

@Composable
internal fun Tasks(tint:Color,draft:TaskDraft,toggle:()->Unit) {
    var title by draft.text
    var delay by draft.minutes
    var history by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf<Long?>(null)}
    var message by remember {mutableStateOf("")}
    val all=Reminders.items
    val left=Reminders.pending
    val due=all.count{it.notified && !it.done}
    val done=all.size-left
    val rows=all.filter{ it.done==history }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Label("剩余 "+left+" 项",19,milk,true)
        if(due>0)Label("到期 "+due,16,coral,true)
        Spacer(Modifier.weight(1f))
        Key(if(history)"返回待办" else "已完成 "+done,size=16){history=!history;confirm=null}
    }
    if(!history){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            BasicTextField(title,{title=it.take(60)},Modifier.weight(1f).height(54.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xFF19161B)).spatialHoverEffect().padding(horizontal=14.dp),
                singleLine=true,textStyle=TextStyle(color=milk,fontSize=17.sp),cursorBrush=SolidColor(tint),
                decorationBox={ inner -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.CenterStart){
                    if(title.isEmpty())Label("喝水，或输入「明天 15:00 开会」",16,quiet)
                    inner()
                }})
            Key("添加",Modifier.width(92.dp),tint,ink){
                val now=System.currentTimeMillis()
                val text=title.trim()
                val order=parseTodo(text,now)?:parseTodo("添加待办"+text,now)
                if(order is TodoOrder.Add){
                    val time=if(order.due>0)order.due else if(delay>0)now+delay*60000L else 0L
                    if(Reminders.add(order.title,time)){
                        message="已添加  ·  "+order.title+"  ·  "+dueText(time)
                        title=""
                    }else message=""
                } else message=if(text.isBlank())"请先输入待办" else "请检查时间，例如「明天 15:00 开会」"
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            for((n,titleText) in listOf(0 to "无提醒",1 to "1 分钟",10 to "10 分钟",60 to "1 小时"))
                Key(titleText,Modifier.weight(1f),if(n==delay)tint else layer,if(n==delay)ink else milk,15){ delay=n }
        }
        Label("写明时间时优先按输入提醒。两个角色共用清单。",14,quiet,false,2)
    }
    if(Home.hasNote)Label(Home.caption(),16,tint,true,2)
    else if(message.isNotBlank())Label(message,16,tint,false,2)
    if(Reminders.warning.isNotEmpty())Label(Reminders.warning,15,coral,false,2)
    if(!history){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            val bg=Reminders.background
            Key(if(bg)"后台通知已开" else "开启后台通知",fill=if(bg)tint else layer,fg=if(bg)ink else milk,size=15,click=toggle)
            Box(Modifier.weight(1f)){Label(if(bg)"关窗后由系统通知，可能延后。" else "当前仅在应用内提醒。",15,quiet,false,2)}
        }
    }
    if(rows.isEmpty())Tile {Label(if(history)"还没有完成记录。" else "清单是空的，先给自己留点时间。",16,quiet)}
    for(task in rows)key(task.id){
        Tile {
            Label(task.title,19,milk,true,3)
            val late=task.notified && !task.done
            Label(if(task.done)"已完成" else (if(late)"已到期   ·   " else "")+dueText(task.due),15,if(late)coral else quiet,true)
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                if(confirm==task.id){
                    Key("取消",Modifier.weight(1f)){confirm=null}
                    Key("确定删除",Modifier.weight(1f),coral,ink){Reminders.remove(task.id);confirm=null;message=""}
                }else{
                    Key(if(task.done)"恢复待办" else "完成",Modifier.weight(1f),tint,ink,16){
                        Reminders.done(task.id);message=if(task.done)"已恢复待办" else "完成了一件事。"
                    }
                    if(!task.done)Key("10 分钟后提醒",Modifier.weight(1.6f),size=15){
                        Reminders.snooze(task.id);message="已改为 10 分钟后提醒"
                    }
                    Key("删除",Modifier.weight(1f),size=15){confirm=task.id}
                }
            }
        }
    }
}

@Composable
internal fun SpeechPanel(d:Desk,tint:Color,voice:Voice,listen:()->Unit) {
    Tile {
        Label("说给"+d.f.title+"听",20,tint,true)
        Label(voice.hint.ifBlank{"点击后听写普通话，最长 90 秒。收起面板或切换角色会停止。"},16,quiet,false,3)
        Key(if(voice.listening)"关闭麦克风" else "开始说话",Modifier.fillMaxWidth(),tint,ink,17,listen)
        Label("内置普通话离线听写，不保存录音。AI 开启时仅向对话服务发送识别文字及对话上下文。",14,quiet,false,2)
    }
    val silent=d.save.active!=null || d.care?.quiet==true
    Tile {
        Label("听"+d.f.title+"说话",20,tint,true)
        Label(if(silent)"正在安静陪伴，结束后再出声。" else Readout.status,16,quiet,false,2)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Key(if(Readout.enabled)"关闭朗读" else "开启朗读",Modifier.weight(1f),if(Readout.enabled)tint else layer,if(Readout.enabled)ink else milk){ Readout.toggle() }
            if(!silent)Key(if(Readout.busy)"停止播放" else "试听声音",Modifier.weight(1f)){
                if(Readout.busy)Readout.hush() else Readout.say(d.f.pack.arrival,true)
            }
        }
        Label("柴犬清亮，大肥鱼轻柔。动态回复用本机其他中文音色朗读。无法朗读时，播放角色短句并显示文字。",14,quiet,false,3)
    }
    if(Home.hasNote || d.until!=0L)Label(Home.caption(),17,milk,true,4)
    Label("可以这样说",18,milk,true)
    Label("「换一只」  「握手」  「击掌」  「点点头」  「转一圈」\n「十分钟后提醒我喝水」  「完成待办喝水」\n「提醒我明天下午三点开会」  「查看待办」",16,quiet,false,6)
}

@Composable
internal fun CharacterPanel(d:Desk,tint:Color,switch:(String)->Unit) {
    Label("今天想和谁一起？",20,milk,true)
    val locked=d.save.active!=null || d.snap!=null
    if(locked)Label("专注或拍照结束后可以切换。",16,quiet)
    else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        for(who in Friend.entries){
            val active=who==d.f
            Key((if(active)"当前  ·  " else "")+who.pack.display,Modifier.weight(1f),
                if(active)tint else layer,if(active)ink else milk,16){ if(!active)switch("换成"+who.pack.display) }
        }
    }
    Tile {
        Label(d.f.pack.identity,18,milk,true,3)
        Label(d.f.voice("喜欢晒太阳和散步。你说得慢一点，我就多等一会儿。","白饭、小石头，还有你说过的好句子，都是我的宝贝。"),16,quiet,false,3)
        Label("偏好   ·   "+(d.p.preference?.title?:"还没指定"),17,tint,true)
        Label("已完成 "+d.p.count+" 次专注   ·   信任 "+d.p.trust+"   ·   "+d.p.bond,16,milk)
        Label("每次只有一位搭子在场。分别记住相处方式、成长和专注记录。",15,quiet,false,2)
    }
    if(d.f==Friend.WHALE)Tile {
        Label("DeepSeek-Maid 1.0   ·   KayaThyia",16,tint,true)
        Label("原设 © ZipZipPipe   ·   CC BY-NC-SA 4.0\n本地改编包含材质合并、骨骼与动作。限个人非商用体验。完整署名见随包说明。",15,quiet,false,4)
    }
}

@Composable
internal fun AiPanel(d:Desk,tint:Color,back:()->Unit){
    val enabled=Home.configured && !Home.manual
    Tile {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(d.f.pack.display+"  ·  "+Home.chatMode,19,tint,true)
            Spacer(Modifier.weight(1f))
            Key("去聊天",fill=tint,fg=ink,size=15,click=back)
        }
        if(Home.configured) {
            Label("对话服务   "+Home.service,15,milk,true,2)
            Label("两位搭子共用并记住此开关。AI 开启时会发送本轮文字、角色状态和最多八条近期对话，可能产生费用。切换角色清空对话。",15,quiet,false,4)
            Label("语音只发送识别后的文字。麦克风录音、待办清单和合影不会传给对话服务。",15,quiet,false,3)
            if(d.save.active!=null || d.care?.quiet==true)
                Label("专注或安静陪伴期间暂停请求。",15,tint,true)
            if(Home.autoOffline && !Home.manual)
                Label(if(Home.retrySeconds>0)"暂时使用本地回应，"+Home.retrySeconds+" 秒后可重试。" else "下一句自由对话会自动重试。",15,tint,true,2)
            if(Home.replySource.isNotBlank())Label(Home.replySource,15,quiet,false,2)
            Key(if(enabled)"关闭 AI 并记住" else "开启 AI 并记住",Modifier.fillMaxWidth(),tint,ink,17){Home.toggleOffline()}
        }else if(BuildConfig.LLM_ENABLED){
            Label(if(Home.connecting)"正在读取设备配置…" else Home.serviceStatus.ifBlank{"当前角色未配置对话服务。"},16,quiet,false,4)
            if(!Home.connecting)Key("重新读取配置",Modifier.fillMaxWidth(),size=16){Home.refreshServices()}
            if(!Home.manual)Key("全部切回本地",Modifier.fillMaxWidth(),size=16){Home.toggleOffline()}
        }else{
            Label("此版本仅使用本地陪伴。可以打字、说话、选择心情或使用专注钟。",16,quiet,false,3)
        }
    }
    if(Home.configured)Tile {
        Label("长期记忆   ·   "+if(Home.shareMemory)"允许摘要" else "仅本机",17,tint,true)
        Label("允许后，对话服务还会收到称呼、主动记下的事实和当前角色的印象摘要。改变设置会清除近期对话。",15,quiet,false,4)
        Key(if(Home.shareMemory)"停止共享摘要" else "允许共享记忆摘要",Modifier.fillMaxWidth(),size=16){
            Home.setMemorySharing(!Home.shareMemory)
        }
    }
    if(Home.configured && !enabled && !Home.connecting)
        Key("重新读取配置",Modifier.fillMaxWidth(),size=16){Home.refreshServices()}
    if(enabled){
        Tile {
            Label("和"+d.f.title+"的近期对话",18,tint,true)
            Label("只在内存中保留。切换角色或切回本地会清除。",14,quiet,false,2)
            if(Home.conversationLog.isEmpty())Label("还没有在线对话。",16,quiet)
            else {
                for(m in Home.conversationLog.asReversed()){
                    val mine=m.role=="user"
                    Label((if(mine)"我" else d.f.title)+"  ·  "+m.content,16,if(mine)quiet else milk,false,7)
                }
                Key("清除近期对话",Modifier.fillMaxWidth(),size=16){Home.clearChat()}
            }
        }
    }
}
