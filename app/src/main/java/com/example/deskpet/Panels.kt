package com.example.deskpet

import androidx.compose.foundation.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import java.text.SimpleDateFormat
import java.util.*

internal val milk=Color(0xFFFFF3E2)
internal val coral=Color(0xFFFF876A)
internal val night=Color(0xFF29242A)
internal val layer=Color(0xFF43393D)
internal val quiet=Color(0xFFD5C5BD)
internal val ink=Color(0xFF2B2320)
internal val paper=Color(0xFFFFF9F1)

@Composable
internal fun Label(s:String,size:Int=18,color:Color=milk,strong:Boolean=false,lines:Int=1) {
    BasicText(s,style=TextStyle(color=color,fontSize=size.sp,lineHeight=(size*1.32).sp,
        fontWeight=if(strong) FontWeight.Bold else FontWeight.Medium),
        maxLines=lines,overflow=TextOverflow.Ellipsis)
}

@Composable
internal fun Key(text:String,mod:Modifier=Modifier,fill:Color=layer,fg:Color=milk,
                size:Int=17,click:()->Unit) {
    Box(mod.height(52.dp).clip(RoundedCornerShape(18.dp)).background(fill)
        .spatialHoverEffect().clickable(onClick=click).padding(horizontal=10.dp),contentAlignment=Alignment.Center) {
        Label(text,size,fg,true)
    }
}

@Composable
internal fun Face(size:Int,who:Friend=Friend.PET) {
    Canvas(Modifier.size(size.dp)) {
        val w=this.size.width
        fun dot(x:Float,y:Float,r:Float,c:Color)=drawCircle(c,w*r,Offset(w*x,w*y))
        if(who==Friend.WHALE){
            val blue=Color(0xFF70CFFA)
            dot(.5f,.46f,.42f,blue)
            dot(.12f,.42f,.11f,blue);dot(.88f,.42f,.11f,blue)
            dot(.5f,.56f,.32f,milk)
            dot(.72f,.24f,.11f,Color(who.accent))
        }else{
            dot(.18f,.52f,.17f,coral);dot(.82f,.52f,.17f,coral)
            dot(.5f,.52f,.36f,milk)
        }
        for(x in listOf(.37f,.63f)) dot(x,.52f,.047f,ink)
        dot(.50f,.62f,.034f,coral)
    }
}

@Composable
fun Journal() {
    val d=Home.desk
    val nav=LocalSpatialNavigator.current
    val tint=Color(d.f.accent)
    var album by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var input by remember(d.f) { mutableStateOf("") }

    val context=LocalContext.current
    val voice=remember(context) { Voice(context,Home::send) }
    DisposableEffect(d.f){ onDispose { voice.stop() } }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if(ok) voice.start() else voice.stop("未获麦克风授权，可以打字或点按钮。")
    }
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle,voice) {
        val watcher=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) voice.stop()
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher); voice.stop() }
    }
    var page by remember { mutableIntStateOf(if(Reminders.overdue!=null) 2 else 0) }
    val draft=remember { TaskDraft() }
    val requestHands=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ ok->
        Room.handMode=ok && Room.active
        Room.handHint=if(ok)"" else "未获手部权限，可收起面板后点角色。"
    }
    val notify=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ Reminders.toggle(true) }
    fun listen() {
        if(voice.listening) voice.stop()
        else if(context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            request.launch(android.Manifest.permission.RECORD_AUDIO)
        else voice.start()
    }
    val tintTop=if(d.f==Friend.WHALE)Color(0xFF263D52) else Color(0xFF473136)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(32.dp)).background(
        Brush.linearGradient(listOf(tintTop,night,Color(0xFF211E26))))) {
        Column(Modifier.fillMaxSize().padding(horizontal=21.dp,vertical=18.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Face(42,d.f)
                Column(Modifier.weight(1f)) {
                    Label(if(album) "合影手记" else d.f.pack.display,22,milk,true)
                    Label(if(album) "仅保存在这台设备" else d.p.bond+"  ·  "+(d.care?.how?.title?:d.mood.title),15,tint)
                }
                if(!album && d.save.active==null && d.snap==null)
                    Key("换一只",fill=tint,fg=ink,size=16) { voice.stop();Home.send("换一只") }
                Key(if(album) "返回" else "相册 "+d.save.cards.size,size=16) { voice.stop(); album=!album; clear=false }
                Key("收起面板",size=16) { voice.stop(); nav.closeWindowContainer(LEFT,tag=LEFT) }
            }
            if(!album) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                val count=Reminders.pending
                val tasks=if(count==0)"待办" else "待办 "+count
                for((i,title) in listOf("陪伴","情绪",tasks,"语音","角色","AI","专注").withIndex()){
                    val glow=if(i==2 && Reminders.overdue!=null || i==6 && d.save.active!=null)coral else milk
                    Key(title,Modifier.weight(if(i==2)1.24f else if(i==5).77f else 1f),if(i==page)tint else layer,if(i==page)ink else glow,15){ if(i!=0 && i!=3)voice.stop();page=i }
                }
            }
            if(voice.listening && page!=0 && page!=3)
                Key("正在听写   ·   点击关闭麦克风",Modifier.fillMaxWidth(),coral,ink,16){voice.stop()}
            key(page,album){
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(!album && page!=2 && Reminders.overdue!=null && d.save.active==null && d.care?.quiet!=true){
                Key("到期  ·  "+Reminders.overdue!!.title.take(16)+"   ›",Modifier.fillMaxWidth(),milk,ink,16){ page=2 }
            }
            if(album) {
                if(d.save.cards.isEmpty()) Label("还没有合影。一起说声「茄子」吧。",17,quiet,false,2)
                for(card in d.save.cards.reversed()) {
                    Row(Modifier.fillMaxWidth().background(layer,RoundedCornerShape(20.dp)).padding(14.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Face(50,card.owner)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Label(SimpleDateFormat("MM 月 dd 日   HH:mm",Locale.CHINA).format(Date(card.date))+"  ·  "+card.owner.title+" · "+card.mood.title,14,Color(card.owner.accent))
                            Label(card.caption,17,milk,true,2)
                        }
                    }
                }
                if(d.save.cards.isNotEmpty()) Key(if(clear) "再次点击确认清空" else "清空合影卡",Modifier.fillMaxWidth()) {
                    if(clear) Home.clearAlbum()
                    clear=!clear
                }
            } else when(page){
              0 -> {
                Column(Modifier.fillMaxWidth().background(milk,RoundedCornerShape(21.dp)).padding(18.dp)) {
                    Label(Home.caption().ifBlank { "安静陪伴中" },20,ink,true,4)
                    if(Home.configured && !Home.manual && !Home.thinking && Home.replySource.isNotEmpty())
                        Label(Home.replySource,14,Color(0xFF805449),true,2)
                    Spacer(Modifier.height(8.dp))
                    val chosen=d.p.preference
                    Label(if(chosen==null) "点「以后也这样」可保存此刻的陪伴方式" else d.f.title+"记住了「"+chosen.title+"」",15,Color(0xFF805449))
                }
                if(d.mood==Mood.CELEBRATE && d.snap==null)
                    Key("和"+d.f.title+"合影",Modifier.fillMaxWidth(),tint,ink,17){Home.send("拍照")}
                if(d.save.active==null){
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for(style in Company.entries) {
                            val on=d.care?.how==style
                            Key(style.title,Modifier.weight(1f),if(on)tint else layer,if(on)ink else milk,16){
                                Home.send(style.request)
                            }
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                    BasicTextField(input,{input=it.take(120)},Modifier.weight(1f).height(56.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Color(0xFF18151B)).spatialHoverEffect().padding(horizontal=14.dp),
                        singleLine=true,textStyle=TextStyle(color=milk,fontSize=17.sp),cursorBrush=SolidColor(coral),
                        decorationBox={ inner -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.CenterStart) {
                            if(input.isEmpty()) Label("今天过得怎么样？",16,quiet)
                            inner()
                        } })
                    Key("发送",fill=tint,fg=ink) { if(input.isNotBlank()) { Home.send(input); input="" } }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    Key(if(voice.listening) "停止听写" else "开始说话",Modifier.weight(1f),
                        if(voice.listening) coral else layer,if(voice.listening) ink else milk,16) { listen() }
                    Key(Home.chatMode,Modifier.weight(1f),if(Home.configured && !Home.manual)tint else layer,
                        if(Home.configured && !Home.manual)ink else milk,15){voice.stop();page=5}
                    Key(if(d.save.active==null)"专注钟" else "专注中",size=16) { voice.stop();page=6 }
                }
                Label(when {
                    Home.storageWarning -> "存档异常，请检查设备空间"
                    voice.hint.isNotBlank() -> voice.hint
                    Home.autoOffline && !Home.manual && Home.retrySeconds>0 -> "网络不太顺，我先离线陪着你。"+Home.retrySeconds+" 秒后可重试。"
                    Home.replySource.isNotEmpty() && !Home.manual -> "点「AI」可查看对话或切回本地。"
                    Home.configured && !Home.manual -> "自由聊天使用 AI，操作指令由本机处理。"
                    else -> "试试「今天有点累，但还想再撑一会儿」"
                },14,quiet,false,2)
                if(d.save.active==null && (d.care!=null || d.p.preference!=null)){
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        val here=d.care?.how
                        if(here!=null && here!=d.p.preference)
                            Key("以后也这样",Modifier.weight(1f),tint,ink,15){ Home.send("以后请"+here.request) }
                        if(d.p.preference!=null)
                            Key("忘记偏好",Modifier.weight(1f),size=15){ Home.send("忘掉陪伴偏好") }
                        if(here!=null)
                            Key("结束陪伴",Modifier.weight(1f),size=15){ Home.send("结束陪伴") }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    for((label,cmd) in listOf("摸摸" to "摸头","喂一口" to "喂食","合影卡" to "拍照"))
                        Key(label,Modifier.weight(1f)) { Home.send(cmd) }
                }
                if(d.save.active==null && d.snap==null && d.care?.quiet!=true) {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        for(trick in Trick.entries) Key(trick.title,Modifier.weight(1f),size=17){Home.send(trick.title)}
                    }
                }
                if(!Room.active) {
                    Row(horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                        Key(if(Home.roaming) "待在这里" else "自由活动",Modifier.weight(1f)) { Home.send(if(Home.roaming) "待在这里" else "自由活动") }
                        if(Home.prop)Key("收起玩偶",Modifier.weight(1f)){Home.putAway()}
                        else if(d.save.active==null && d.snap==null && d.care?.quiet!=true)
                            Key("放出玩偶",Modifier.weight(1f)){Home.playWithToy()}
                    }
                    Label("收起面板后可以摸头、拖动。向下拖可拉近，向上拖可推远。",14,quiet,false,2)
                }
                else {
                    Key(if(Room.handMode)"关闭手势互动" else "开启手势互动",Modifier.fillMaxWidth()) {
                        Room.handHint=""
                        if(Room.handMode)Room.handMode=false
                        else if(context.checkSelfPermission(HAND_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED)Room.handMode=true
                        else requestHands.launch(HAND_PERMISSION)
                    }
                    Label(if(Room.handMode)"收起面板后可用裸手：食指碰头顶是摸头，手到身前是握手，手到面前是击掌，快速捏指松开来个响指叫我到面前或跟到身后。直接拖住我可放到桌面上；拖到别处松手会回到地面。回桌面自动关闭。" else Room.handHint.ifBlank{"手势只用来判断动作，不保存手部位置。也可以收起面板后直接点角色或拖动。"},14,quiet,false,6)
                }
                if(Home.promised) Key("取消约定",Modifier.fillMaxWidth()) { Home.send("取消约定") }
              }
              1 -> Emotions(d,tint)
              2 -> Tasks(tint,draft) {
                if(Reminders.background)Reminders.toggle(false)
                else if(android.os.Build.VERSION.SDK_INT>=33 && !Reminders.granted())
                    notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                else Reminders.toggle(true)
              }
              3 -> SpeechPanel(d,tint,voice){ listen() }
              4 -> CharacterPanel(d,tint){ voice.stop();Home.send(it) }
              5 -> AiPanel(d,tint){page=0}
              6 -> TimerFace()
            }
            }
            }
        }
        if(d.flash>Home.now.mono) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha=.88f)))
    }
}

@Composable
fun TimerFace() {
    val desk=Home.desk
    val a=desk.save.active
    var selected by remember { mutableIntStateOf(a?.minutes?:25) }
    var confirm by remember(a?.id) { mutableStateOf(false) }
    LaunchedEffect(a?.id) { if(a!=null) selected=a.minutes }
    val seconds=if(a==null) selected*60 else ((a.remaining(Home.now)+999)/1000).toInt()
    val progress=seconds.toFloat()/((a?.minutes?:selected)*60)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(paper).padding(18.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Label("专注钟",22,ink,true)
        Box(Modifier.size(196.dp),contentAlignment=Alignment.Center) {
            Canvas(Modifier.size(182.dp)) {
                val stroke=Stroke(width=10.dp.toPx(),cap=StrokeCap.Round)
                drawCircle(Color(0xFFF3E3D7),style=stroke)
                drawArc(Color(0xFFF66A49),-90f,360f*progress,false,style=stroke)
            }
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Label(if(desk.mood==Mood.CELEBRATE) "00:00" else "%02d:%02d".format(Locale.ROOT,seconds/60,seconds%60),43,ink,true)
                Label(if(desk.mood==Mood.CELEBRATE) "一起完成啦" else if(a==null) "选择时长" else "安静陪伴中",16,Color(0xFF865642))
            }
        }
        if(a==null) {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                for(n in listOf(1,5,25)) Key("$n 分钟",Modifier.weight(1f),
                    if(selected==n) ink else milk,if(selected==n) milk else ink,16) { selected=n }
            }
            Key("一起专注",Modifier.fillMaxWidth(),coral,ink,20) { Home.send("专注"+selected+"分钟") }
        } else {
            Label("你忙你的，我来守着时间。",17,ink)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(confirm) Key("继续",Modifier.weight(1f),milk,ink) { confirm=false }
                Key(if(confirm) "确认结束" else "提前结束",Modifier.weight(1f),ink) {
                    if(confirm) Home.send("结束专注") else confirm=true
                }
            }
        }
        Label("已完成 "+desk.p.count+" 次"+(desk.p.impressions.lastOrNull()?.let { "   ·   $it" }?:""),15,Color(0xFF825743))
    }
}


@Composable
private fun AbovePet(shiftX:Float,shiftY:Float,content:@Composable ()->Unit) {
    Layout(content) { measurables, constraints ->
        val room=(constraints.maxWidth-16.dp.roundToPx()).coerceAtLeast(1)
        val placeable=measurables.first().measure(Constraints(maxWidth=minOf(438.dp.roundToPx(),room)))
        layout(constraints.maxWidth,constraints.maxHeight) {
            val margin=8.dp.roundToPx()
            val x=((constraints.maxWidth-placeable.width)/2f+shiftX).roundToInt()
                .coerceIn(margin,(constraints.maxWidth-placeable.width-margin).coerceAtLeast(margin))
            val y=(constraints.maxHeight/2f-shiftY-placeable.height).roundToInt()
                .coerceIn(margin,(constraints.maxHeight-placeable.height-margin).coerceAtLeast(margin))
            placeable.place(x,y)
        }
    }
}

@Composable
fun WindowContainerScope.PetHome() {
    val nav=LocalSpatialNavigator.current
    val d=Home.desk
    val p=Home.play
    Box(Modifier.fillMaxSize().windowConstraints(minWidth=880.dp,minHeight=660.dp,minDepth=780.dp)) {
        val switch=roomToggle()
        // Dedicated stage and non-overlapping control bands, even at the smallest size.
        Box(Modifier.fillMaxSize().padding(top=104.dp,bottom=104.dp)){
            if(!Room.onFloor) PetVolume()
        }
        val left=d.save.active?.remaining(Home.now)
        val caption=if(!Home.hasNote && left!=null && d.until==0L) {
            val sec=(left+999)/1000
            "安静陪你   %02d:%02d".format(Locale.ROOT,sec/60,sec%60)
        } else if(Room.active && !Home.hasNote && (!Room.onFloor || d.care==null && d.until==0L)) Room.status else Home.caption()
        if(left==null && d.snap==null)Key("换一只",Modifier.align(Alignment.TopEnd).padding(top=14.dp,end=14.dp).width(112.dp),Color(d.f.accent),ink,16) { Home.send("换一只") }
        if(caption.isNotBlank() && !Room.onFloor){
            if(Room.active){
                // Waiting for the floor: the companion is not drawn in the window yet.
                Box(Modifier.align(Alignment.TopCenter).padding(top=14.dp).widthIn(max=438.dp)
                    .background(if(d.mood==Mood.CELEBRATE) coral else milk,RoundedCornerShape(24.dp))
                    .padding(horizontal=20.dp,vertical=11.dp)) {
                    Label(caption,if(caption.length>35) 17 else 20,ink,true,3)
                }
            }else{
                val frame=Home.motion
                val density=LocalDensity.current
                // The bubble is attached above the companion's head and follows it while it moves.
                val shiftX=with(density){ (p.x*Play.SCALE_DP).dp.toPx() }
                val shiftY=with(density){ ((p.y+(if(d.f==Friend.WHALE) .20f else .145f))*Play.SCALE_DP).dp.toPx() }
                AbovePet(shiftX,shiftY) {
                    Box(Modifier.widthIn(max=438.dp)
                        .background(if(d.mood==Mood.CELEBRATE) coral else milk,RoundedCornerShape(24.dp))
                        .padding(horizontal=20.dp,vertical=11.dp)) {
                        Label(caption,if(caption.length>35) 17 else 20,ink,true,3)
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom=14.dp)
            .background(night,RoundedCornerShape(25.dp)).padding(7.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Key(if(Room.active) "回桌面" else if(Room.pending) "进入中" else "地面跟随",Modifier.width(116.dp),coral,ink) { switch() }
            if(Room.active){
                Key(if(Room.here) "跟身后" else "到面前",Modifier.width(106.dp)) { Room.place(!Room.here) }
                Key(if(Room.paused) "继续" else "停下",Modifier.width(90.dp)) {Room.paused=!Room.paused}
            } else Key("靠近点",Modifier.width(108.dp),coral,ink) { Home.send("靠近点") }
            val open=panels[LEFT]==true
            Key(if(open) "收起面板" else "控制面板",Modifier.width(146.dp),
                if(open) layer else Color(d.f.accent),if(open) milk else ink,18) {
                if(open)nav.closeWindowContainer(LEFT,tag=LEFT) else nav.openWindowContainer(LEFT,tag=LEFT)
            }
        }
        if(d.flash>Home.now.mono) Box(Modifier.fillMaxSize().background(milk.copy(alpha=.65f)))
    }
}
