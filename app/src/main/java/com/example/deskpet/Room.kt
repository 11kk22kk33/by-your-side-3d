package com.example.deskpet

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.attachmentPanelComponent
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.toMeters
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.math.*
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.plane.*
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hand.HandJoint
import kotlinx.coroutines.*
import kotlin.math.*

const val WALK_STAGE="DaziFloor"
internal const val HAND_PERMISSION="com.picovr.permission.HAND_TRACKING"
internal const val DRAG_LIFT=.055f
private const val SPATIAL="com.picovr.permission.SPATIAL_DATA"
private fun Context.authorized()=checkSelfPermission(SPATIAL)==PackageManager.PERMISSION_GRANTED
private val FURNITURE=setOf(SemanticLabelType.TABLE,SemanticLabelType.SOFA,SemanticLabelType.CHAIR,
    SemanticLabelType.CABINET,SemanticLabelType.BED)

internal class ManualSpot(val x:Float,val z:Float,val elevation:Float,val table:Boolean)
internal class Carry(var x:Float,var z:Float,var elev:Float,val prev:ManualSpot?)

internal val presence=Presence<PetRig>{rig,visible->
    rig.root.e.enabled=visible
    android.util.Log.i("DeskPet","rig floor="+rig.room+" visible="+visible)
}
object Room {
    var onFloor by mutableStateOf(false)
        private set
    internal var owner:Any?=null
    internal fun sync(){onFloor=presence.onFloor}

    var active by mutableStateOf(false)
    var pending by mutableStateOf(false)
    var status by mutableStateOf("")
    private var spokenStatus=""
    internal fun resetSpeech(){spokenStatus=""}
    internal fun speakStatus(){
        val s=status
        if(Readout.busy || s.isBlank() || s==spokenStatus || Home.hasNote || Home.desk.care!=null || Home.desk.until!=0L || Home.thinking)return
        spokenStatus=s
        Readout.say(s)
    }
    var here by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var handMode by mutableStateOf(false)
    var handHint by mutableStateOf("")
    var headPoint:Vector3?=null
    internal var follow:Follow?=null
    internal var manual:ManualSpot?=null
    internal var carry:Carry?=null
    var dropping=false
    var floorY=0f
    var faceX=0f
    var faceZ=1f
    var tried=false
    var call=0
    fun place(inFront:Boolean) {
        manual=null;carry=null;dropping=false
        here=inFront;paused=false;call++
    }
    fun startDrag():Boolean {
        if(carry!=null)return false
        val m=manual
        if(m!=null){carry=Carry(m.x,m.z,m.elevation,m);dropping=false;return true}
        val at=follow?.position?:return false
        carry=Carry(at.x,at.z,floorY,null);dropping=false
        return true
    }
    fun dragBy(dx:Float,dy:Float,dz:Float) {
        val c=carry?:return
        if(!dx.isFinite() || !dy.isFinite() || !dz.isFinite())return
        val base=follow?.floor ?: floorY
        c.x=(c.x+dx).coerceIn(-5f,5f)
        c.z=(c.z+dz).coerceIn(-5f,5f)
        c.elev=(c.elev-dy).coerceIn(base-.04f,base+2.4f)
    }
    fun cancelDrag(){
        val c=carry?:return
        manual=c.prev;carry=null;dropping=false
    }
}

@Composable
fun roomToggle():()->Unit {
    val context=LocalContext.current
    val nav=LocalSpatialNavigator.current
    val scope=rememberCoroutineScope()
    val settings=remember(context){context.getSharedPreferences("play",0)}
    fun enter() {
        if(Room.active || Room.pending)return
        Room.pending=true
        scope.launch {
            try {
                val result=nav.openStage(WALK_STAGE,StageStyle.Mixed)
                if(result is OpenStageResult.Allowed) {
                    settings.edit().putBoolean("follow",true).apply()
                } else Home.notifyPlay("未能打开跟随空间，继续在桌边陪你。")
            } catch(e:CancellationException){throw e}
            catch(e:Exception){Home.notifyPlay("当前无法跟随，已保留桌宠。")}
            finally {Room.pending=false}
        }
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) enter() else Home.notifyPlay("没有空间权限，保留桌宠模式。")
    }
    LaunchedEffect(Unit) {
        if(!Room.tried) {
            Room.tried=true
            if(context.authorized() && settings.getBoolean("follow",true)) {
                delay(600)
                enter()
            }
        }
    }
    return {
        if(Room.active) {
            settings.edit().putBoolean("follow",false).apply()
            scope.launch { nav.closeStage() }
        } else if(context.authorized()) enter()
        else request.launch(SPATIAL)
    }
}

private fun PlaneAnchor.patch():FloorPatch? {
    if(semantics!=SemanticLabelType.FLOOR || planeOrientation!=PlaneOrientation.HORIZONTAL_UPWARD) return null
    val t=transform
    val c=t.position
    val along=t.quaternion.rotateVector(Vector3(1f,0f,0f))
    val right=GroundPoint(along.x,along.z).normalized()
    val points=vertices.map { p->
        val v=t.quaternion.rotateVector(p)
        GroundPoint(c.x+v.x,c.z+v.z)
    }
    val tri=indices
    val faces=if(tri.isNotEmpty() && tri.size%3==0 && tri.all{it in points.indices}) tri.map {points[it]} else emptyList()
    val shape=FloorPatch(anchorUUID.toString(),GroundPoint(c.x,c.z),c.y,right,boundingBoxSize.x,boundingBoxSize.y,faces)
    return shape.takeIf { it.valid }
}

// Table tops and similar upward furniture planes can carry the companion too.
private fun PlaneAnchor.surface():SurfacePatch? {
    if(semantics !in FURNITURE || planeOrientation!=PlaneOrientation.HORIZONTAL_UPWARD) return null
    val t=transform
    val c=t.position
    val along=t.quaternion.rotateVector(Vector3(1f,0f,0f))
    val right=GroundPoint(along.x,along.z).normalized()
    val points=vertices.map { p->
        val v=t.quaternion.rotateVector(p)
        GroundPoint(c.x+v.x,c.z+v.z)
    }
    val tri=indices
    val faces=if(tri.isNotEmpty() && tri.size%3==0 && tri.all{it in points.indices}) tri.map {points[it]} else emptyList()
    val shape=SurfacePatch(anchorUUID.toString(),GroundPoint(c.x,c.z),c.y,right,boundingBoxSize.x,boundingBoxSize.y,faces)
    return shape.takeIf { it.valid }
}

// World-space line above the companion in the mixed stage.
@Composable
private fun StageSpeech() {
    val d=Home.desk
    val note=Home.hasNote
    val text=if(!note && d.care==null && d.until==0L) Room.status.ifBlank{"我在这儿。"} else Home.caption()
    Box(Modifier.widthIn(max=440.dp).clip(RoundedCornerShape(24.dp))
        .background(if(d.mood==Mood.CELEBRATE) coral else milk)
        .padding(horizontal=20.dp,vertical=10.dp)) {
        Label(text,if(text.length>35) 17 else 20,ink,true,3)
    }
}

@Composable
fun FloorCompanion(){
    val context=LocalContext.current
    val nav=LocalSpatialNavigator.current
    var scene by remember { mutableStateOf<Pair<Entity,PetRig>?>(null) }
    var anchorPart by remember { mutableStateOf<Part?>(null) }
    val ticket=remember { Any() }
    val metrePerPixel=780.dp.toMeters/with(LocalDensity.current) { 780.dp.toPx() }
    val bubble=attachmentPanelComponent(alignment=AttachmentPanelComponent.Alignment.BOTTOM_CENTER) { StageSpeech() }
    DisposableEffect(Unit){
        Room.owner=ticket
        Room.active=true;Room.here=false;Room.paused=false;Room.call=0
        Room.manual=null;Room.carry=null;Room.dropping=false;Room.follow=null
        Room.resetSpeech()
        Room.status="看一眼地面，等我落地。"
        Home.putAway()
        Home.play.stop()
        onDispose {
            if(Room.owner===ticket){
                Room.owner=null;Room.active=false;Room.status="";Room.handMode=false;Room.headPoint=null;Room.handHint=""
                Room.manual=null;Room.carry=null;Room.dropping=false;Room.follow=null
            }
            anchorPart=null
            scene?.let { (owner,rig)->rig.close();owner.destroy(true) }
            scene=null
        }
    }
    val panel=panels[LEFT]==true
    val current=scene?.second
    LaunchedEffect(current,panel,Room.onFloor){
        current?.touch?.e?.enabled=false
        current?.grab?.e?.enabled=!panel && Room.onFloor
    }
    SpatialView(modifier=Modifier.fillMaxSize()
        .pointerInput(context,current,panel){
            if(panel || current==null)return@pointerInput
            detectSpatialTapGesture(context,TargetEntity.hit(current.grab.e)){
                if(presence.visible===current && panels[LEFT]!=true && Room.carry==null)Home.send("摸头")
            }
        }
        .pointerInput(context,current,panel,metrePerPixel){
            if(panel || current==null)return@pointerInput
            var logged=false
            detectSpatialDragGesture(context,TargetEntity.hit(current.grab.e),
                onDragStart={ _,_ ->
                    if(Room.startDrag()){
                        Home.cancelPlan()
                        android.util.Log.i("DeskPet","room drag start x="+Room.carry?.x+" z="+Room.carry?.z+" e="+Room.carry?.elev)
                    }
                },
                onDragEnd={
                    if(Room.carry!=null){ Room.dropping=true; android.util.Log.i("DeskPet","room drag end") }
                },
                onDragCancel={
                    android.util.Log.i("DeskPet","room drag cancel")
                    Room.cancelDrag()
                }) {
                val delta=it.dragAmount
                if(!logged){
                    logged=true
                    android.util.Log.i("DeskPet","room drag delta="+delta.x+","+delta.y+","+delta.z+" mpp="+metrePerPixel)
                }
                Room.dragBy(delta.x*metrePerPixel,delta.y*metrePerPixel,delta.z*metrePerPixel)
            }
        },initial={content,_->
        val owner=Entity()
        owner.setName("FloorSpace")
        owner.components.set(TransformComponent(Vector3(0f,0f,0f),EulerAngles(),Vector3(1f,1f,1f)))
        content.addEntity(owner)
        val rig=PetRig(1f,true)
        rig.teddy.e.enabled=false
        rig.root.e.enabled=false
        val anchor=Part(rig.root,"SpeechAnchor",0f,SOLE_Y+.323f+.06f,0f)
        anchor.e.components.set(bubble)
        anchorPart=anchor
        owner.addChild(rig.root.e)
        scene?.let{(old,pet)->pet.close();old.destroy(true)}
        presence.attach(rig,true)
        Room.sync()
        scene=owner to rig
    })
    if(Room.onFloor)BindCompanion(scene?.second)
    // Tracking is optional, local, and bound to the lifetime of this mixed stage.
    LaunchedEffect(Room.handMode,Room.onFloor,panel){
        if(!Room.handMode || !Room.onFloor || panel)return@LaunchedEffect
        val tracker=HandTracker()
        var source:HandTrackingProvider?=null
        try {
            check(context.checkSelfPermission(HAND_PERMISSION)==PackageManager.PERMISSION_GRANTED)
            val hands=HandTrackingProvider()
            source=hands
            hands.start()
            Room.handHint="收起面板后：食指碰头顶是摸头，手到身前是握手，手到面前是击掌，快速捏指松开来个响指。"
            hands.dataFlow.collect { sample->
                if(Room.owner!==ticket || panels[LEFT]==true || !Room.handMode)return@collect
                val at=Room.headPoint?:return@collect
                val now=SystemClock.elapsedRealtime()
                if(Room.carry!=null){ tracker.reset(); return@collect }
                fun xyz(p:Vector3?):FloatArray?=p?.let{floatArrayOf(it.x,it.y,it.z)}
                var picked:HandAct?=null
                var handNo=0
                for(hand in listOf(sample.left,sample.right)){
                    val got=tracker.feed(handNo,xyz(hand?.joint(HandJoint.Index.INDEX_TIP)?.position),
                        xyz(hand?.joint(HandJoint.Index.THUMB_TIP)?.position),
                        at.x,at.y,at.z,Room.faceX,Room.faceZ,Room.floorY,
                        Home.desk.f==Friend.WHALE,now)
                    if(got!=null && picked==null)picked=got
                    handNo++
                }
                when(picked?:return@collect){
                    HandAct.SNAP->{
                        Room.place(!Room.here)
                        val line=Home.desk.f.voice(
                            if(Room.here)"听到响指啦，我转个圈就来找你！" else "响指收到，转个圈先跟到你身后。",
                            if(Room.here)"响指一响，我转个圈就游过来啦！" else "响指一响，转个圈我就跟到你身后啦。")
                        val spun=Home.tryTrick(Trick.SPIN,line)
                        if(!spun)Home.notifyPlay(if(Room.here)"听到响指啦，我来找你！" else "响指收到，我跟到你身后。")
                        android.util.Log.i("DeskPet","hand act=snap spin="+spun+" here="+Room.here)
                    }
                    HandAct.PAT,HandAct.SHAKE,HandAct.HIGH->{
                        val free=!Home.thinking && Home.modelReady && Home.pose(now)==null &&
                            Home.desk.snap==null && Home.desk.save.active==null && Home.desk.care?.quiet!=true &&
                            Home.desk.pats.lastOrNull()?.let{now-it<1600L}!=true
                        if(free){
                            val cmd=when(picked){
                                HandAct.PAT->"摸头"
                                HandAct.SHAKE->"握手"
                                else->"击掌"
                            }
                            android.util.Log.i("DeskPet","hand act="+(if(picked==HandAct.PAT)"pat" else if(picked==HandAct.SHAKE)"shake" else "highfive"))
                            Home.send(cmd)
                        } else android.util.Log.i("DeskPet","hand act=busy "+picked)
                    }
                    else->Unit
                }
            }
        }catch(e:CancellationException){throw e}
        catch(_:Throwable){
            Room.handHint="手部追踪不可用，可以直接点角色。"
            Room.handMode=false
        }finally{runCatching{source?.stop()}}
    }
    LaunchedEffect(scene){
        val (owner,rig)=scene?:return@LaunchedEffect
        val hmd=HMDTrackingProvider()
        val patches=mutableMapOf<String,FloorPatch>()
        val tables=mutableMapOf<String,SurfacePatch>()
        val trail=Follow()
        Room.follow=trail
        val idle=Gait()
        val started=SystemClock.elapsedRealtime()
        var last=started
        var lastPose=0L
        var pose:com.pico.spatial.tracking.hmd.HMDPose?=null
        var lastSeen=started
        var lastRefresh=started
        val grace=TrackingGrace()
        var measured=false
        val updated=mutableSetOf<String>()
        var subscription:com.pico.spatial.core.lifecycle.Cancellable?=null
        var alive=true
        var tracking:Job?=null
        try {
            check(context.authorized())
            fun update(a:PlaneAnchor,removed:Boolean=false) {
                val id=a.anchorUUID.toString()
                val floor=if(removed) null else a.patch()
                if(floor!=null)patches[id]=floor else patches.remove(id)
                val top=if(removed) null else a.surface()
                if(top!=null)tables[id]=top else tables.remove(id)
            }
            subscription=PlaneTrackingManager.subscribeAnchorUpdate { u->
                launch(Dispatchers.Main.immediate) {
                    if(alive) {
                        updated+=u.anchor.anchorUUID.toString()
                        update(u.anchor,u.event==AnchorUpdate.Event.REMOVED)
                    }
                }
            }
            PlaneTrackingManager.start()
            hmd.start()
            tracking=launch {
                hmd.dataFlow.collect { sample->pose=sample.hmdPose;lastPose=SystemClock.elapsedRealtime() }
            }
            withTimeoutOrNull(1200) { PlaneTrackingManager.loadAllAnchors()?.forEach {if(it.anchorUUID.toString() !in updated) update(it)} }
            while(isActive && Room.owner===ticket && presence.current(rig)){
                check(context.authorized())
                val now=SystemClock.elapsedRealtime()
                val dt=(now-last)/1000f;last=now
                // Resolve a finished drag before drawing this frame.
                if(Room.dropping){
                    Room.dropping=false
                    val c=Room.carry
                    Room.carry=null
                    if(c!=null){
                        val hit=resolveSupport(c.x,c.z,c.elev+DRAG_LIFT,patches.values,tables.values)
                        if(hit!=null && hit.table){
                            Room.manual=ManualSpot(hit.x,hit.z,hit.elevation,true)
                            Home.notifyPlay("放好啦，我就在桌面上陪着你。")
                            android.util.Log.i("DeskPet","room drop table=true elev="+hit.elevation)
                        }else if(hit!=null){
                            Room.manual=null
                            val floorPatch=patches.values.firstOrNull{it.id==hit.patchId}
                            val ok=floorPatch!=null && trail.moveTo(GroundPoint(hit.x,hit.z),floorPatch)
                            Home.notifyPlay(if(ok) "放好啦。" else "这里站不稳，先回来啦。")
                            android.util.Log.i("DeskPet","room drop table=false elev="+hit.elevation+" moved="+ok)
                        }else{
                            Room.manual=c.prev
                            Home.notifyPlay("这里没有可以站的地方，先不放了。")
                            android.util.Log.i("DeskPet","room drop none")
                        }
                    }
                }
                val view=pose
                val poseOk=view!=null && now-lastPose<500
                val time=(now-started)/1000f
                val baseHead=if(Home.desk.f==Friend.WHALE) .323f else .262f
                var shown=false
                var anchorY=SOLE_Y+baseHead
                if(poseOk){
                    val h=view!!.position
                    val head=GroundPoint(h.x,h.z)
                    val f=view.rotation.rotateVector(Vector3(0f,0f,-1f))
                    val fwd=GroundPoint(f.x,f.z)
                    val carry=Room.carry
                    val pin=Room.manual
                    val frozen=Room.paused || Home.pose(now)!=null || pin!=null || carry!=null
                    val tracked=trail.tick(dt,head,h.y,fwd,patches.values,Room.here,frozen,Room.call)
                    val headHeight=baseHead+(if(carry==null && pin==null && tracked) trail.gait.height else 0f)
                    if(carry!=null){
                        val top=carry.elev+DRAG_LIFT
                        val dx=h.x-carry.x;val dz=h.z-carry.z;val gap=hypot(dx,dz)
                        val yaw=if(gap>.06f)atan2(dx,dz)*180f/PI.toFloat() else trail.yaw
                        rig.root.t.position=owner.convertPositionFrom(Vector3(carry.x,top-SOLE_Y,carry.z),null)
                        rig.root.t.quaternion=owner.convertRotationFrom(EulerAngles(0f,yaw,0f).toQuat(),null)
                        val look=if(gap>.06f)(atan2(max(0f,h.y-(top+.18f)),max(.08f,gap))*180f/PI.toFloat()*.80f).coerceIn(0f,52f) else 0f
                        rig.frame(time,Home.desk,idle,look)
                        Room.headPoint=Vector3(carry.x,top+baseHead,carry.z)
                        Room.floorY=carry.elev
                        Room.faceX=sin(yaw*PI.toFloat()/180f);Room.faceZ=cos(yaw*PI.toFloat()/180f)
                        Room.status="拖到桌面或地上，松手放好。"
                        shown=true
                    }else if(pin!=null){
                        val dx=h.x-pin.x;val dz=h.z-pin.z;val gap=hypot(dx,dz)
                        val yaw=if(gap>.06f)atan2(dx,dz)*180f/PI.toFloat() else trail.yaw
                        rig.root.t.position=owner.convertPositionFrom(Vector3(pin.x,pin.elevation-SOLE_Y,pin.z),null)
                        rig.root.t.quaternion=owner.convertRotationFrom(EulerAngles(0f,yaw,0f).toQuat(),null)
                        val look=if(gap>.06f)(atan2(max(0f,h.y-(pin.elevation+.18f)),max(.08f,gap))*180f/PI.toFloat()*.80f).coerceIn(0f,52f) else 0f
                        rig.frame(time,Home.desk,idle,look)
                        Room.headPoint=Vector3(pin.x,pin.elevation+baseHead,pin.z)
                        Room.floorY=pin.elevation
                        Room.faceX=sin(yaw*PI.toFloat()/180f);Room.faceZ=cos(yaw*PI.toFloat()/180f)
                        Room.status=when {
                            Room.paused->"我在这里等你。"
                            pin.table->"我在桌面上陪着你。"
                            else->"我在这儿，你走远了我就跟上。"
                        }
                        shown=true
                    }else if(tracked){
                        val p=checkNotNull(trail.position)
                        anchorY=SOLE_Y+headHeight
                        Room.headPoint=Vector3(p.x,trail.floor+headHeight,p.z)
                        val at=owner.convertPositionFrom(Vector3(p.x,trail.floor-SOLE_Y,p.z),null)
                        val rotation=owner.convertRotationFrom(EulerAngles(0f,trail.yaw,0f).toQuat(),null)
                        rig.root.t.position=at
                        rig.root.t.quaternion=rotation
                        rig.frame(time,Home.desk,trail.gait,trail.lookUp)
                        Room.floorY=trail.floor
                        Room.faceX=sin(trail.yaw*PI.toFloat()/180f);Room.faceZ=cos(trail.yaw*PI.toFloat()/180f)
                        Room.status=when {
                            Room.paused->"我在这里等你。"
                            trail.walking->if(Room.here) "我来找你啦。" else "等等我呀！"
                            trail.lookUp>46f->"我看到你啦！"
                            else->"我在这儿，你走远了我就跟上。"
                        }
                        shown=true
                    }
                }
                Room.speakStatus()
                if(shown){
                    lastSeen=now
                    anchorPart?.t?.position=Vector3(0f,anchorY+.06f,0f)
                }else{
                    Room.headPoint=null
                    Room.status="正在重新寻找地面。"
                    if(now-lastSeen>6500L)error("no floor")
                    if(now-lastRefresh>1300L && now-lastSeen>700L){
                        lastRefresh=now
                        updated.clear()
                        launch {
                            try{
                                withTimeoutOrNull(800L) {
                                    PlaneTrackingManager.loadAllAnchors()?.forEach {
                                        if(alive && it.anchorUUID.toString() !in updated)update(it)
                                    }
                                }
                            } catch(e:CancellationException){throw e}
                            catch(_:Exception){ /* The subscription remains active. */ }
                        }
                    }
                }
                // Grace is visual only. No free walking or guessed height during tracking loss.
                presence.ready(rig,grace.keep(now,shown))
                Room.sync()
                // Measure the visible actor after attachment. The floor is independent of the actor.
                if(shown && !measured && trail.gait.rise==0f && now-started>500L) {
                    runCatching {
                        val bounds=rig.actor.e.getVisualBounds(owner)
                        if(bounds.max.y-bounds.min.y>.12f){
                            val ground=owner.convertPositionFrom(Vector3(0f,Room.floorY,0f),null)
                            android.util.Log.i("DeskPet","Standing space / seated bounds gap mm="+((bounds.min.y-ground.y)*1000f).roundToInt())
                            measured=true
                        }
                    }
                }
                delay(33)
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            if(Room.owner===ticket) {
                presence.ready(rig,false)
                Room.sync()
                Home.notifyPlay("地面定位中断，已回桌面。可点地面跟随重试。")
                android.util.Log.w("DeskPet","floor fallback="+e.javaClass.simpleName)
                nav.closeStage()
            }
        } finally {
            if(Room.follow===trail)Room.follow=null
            if(Room.owner===ticket){
                Room.headPoint=null
                Room.manual=null;Room.carry=null;Room.dropping=false
            }
            alive=false
            tracking?.cancel()
            runCatching {subscription?.cancel()}
            if(Room.owner===ticket || Room.owner==null)runCatching {PlaneTrackingManager.stop()}
            runCatching {hmd.stop()}
        }
    }
}
