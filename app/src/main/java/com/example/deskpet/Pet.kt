package com.example.deskpet

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.*
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlinx.coroutines.*
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.platform.toMeters
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.*

private fun v(x:Float,y:Float,z:Float)=Vector3(x,y,z)

// Unit sphere with a single vertex at each pole and smooth normals.
private fun roundMesh(sides:Int,rings:Int):MeshResource {
    val points=mutableListOf(v(0f,-1f,0f))
    for(i in 1 until rings) for(j in 0 until sides) {
        val a=PI*i/rings-PI/2
        val b=2*PI*j/sides
        points+=v((cos(a)*sin(b)).toFloat(),sin(a).toFloat(),(cos(a)*cos(b)).toFloat())
    }
    points+=v(0f,1f,0f)
    fun idx(i:Int,j:Int)=when(i) {
        0->0
        rings->points.lastIndex
        else->1+(i-1)*sides+j%sides
    }
    val faces=mutableListOf<Int>()
    for(i in 0 until rings) for(j in 0 until sides) {
        val a=idx(i,j); val b=idx(i,j+1); val c=idx(i+1,j); val d=idx(i+1,j+1)
        if(i!=0) faces.addAll(listOf(a,b,c))
        if(i!=rings-1) faces.addAll(listOf(b,d,c))
    }
    return MeshResource.createWithMeshModel(MeshModel(points,faces,points),null,"round-$sides-$rings")
}

internal class Part(parent:Part?,name:String,x:Float,y:Float,z:Float,
                   val sx:Float=1f,val sy:Float=1f,val sz:Float=1f) {
    val e=Entity()
    val t=TransformComponent(v(x,y,z),EulerAngles(),v(sx,sy,sz))
    init {
        e.setName(name)
        e.components.set(t)
        parent?.e?.addChild(e)
    }
    fun tilt(roll:Float,pitch:Float=0f,yaw:Float=0f) { t.eulerAngles=EulerAngles(pitch,yaw,roll) }
    fun scale(x:Float,y:Float,z:Float=1f) { t.scaleVector=v(x*sx,y*sy,z*sz) }
}

internal class PetRig(val unit:Float,val room:Boolean=false) {
    val root=Part(null,"Base",0f,0f,0f)
    private val forms=mutableMapOf<String,MeshResource>()
    private fun shape(key:String)=forms.getOrPut(key) {
        val form=Sculpt.make(key)
        fun vectors(data:FloatArray)=List(data.size/3) { v(data[it*3],data[it*3+1],data[it*3+2]) }
        MeshResource.createWithMeshModel(MeshModel(vectors(form.v),form.idx.toList(),vectors(form.normal)),null,"Dazi-"+key)
    }
    private val fine=roundMesh(18,10)
    private val soft=roundMesh(12,7)
    private val small=roundMesh(9,5)
    private fun paint(r:Float,g:Float,b:Float)=PhysicallyBasedMaterial.create().apply {
        setBaseColor(Color4(r,g,b,1f))
        setEmissiveColor(Color4(.135f*r,.135f*g,.135f*b,1f))
        setMetallic(if(b<.05f && g>.36f) .28f else 0f)
        setRoughness(if(r<.1f) .22f else if(b<.05f && g>.36f) .29f else .78f)
    }
    private val cream=paint(1f,.855f,.657f)
    private val coral=paint(.96f,.122f,.07f)
    private val ink=paint(.034f,.014f,.010f)
    private val coffee=paint(.148f,.048f,.019f)
    private val maple=paint(.62f,.068f,.032f)
    private val gold=paint(1f,.49f,.042f)
    private val blush=paint(1f,.315f,.236f)
    private val ivory=paint(1f,.976f,.90f)
    private val cocoa=paint(.064f,.024f,.018f)
    private val pupils=mutableListOf<Part>()
    private val brow=mutableListOf<Part>()
    private val bell:Part
    private val ribbon:Part
    private var glance=0f
    private var lean=0f
    private var lag=0f
    private fun ball(p:Part,id:String,x:Float,y:Float,z:Float,w:Float,h:Float,d:Float,
                     color:Material=cream,mesh:MeshResource=small):Part {
        val part=Part(p,id,x,y,z,w,h,d)
        part.e.components.set(ModelComponent(mesh,color))
        return part
    }
    // Dimensions in metres. Head and ear pivots do not inherit ellipsoid scales.
    val actor=Part(root,"Companion",0f,0f,0f)
    val teddy=Part(root,"Bear",0f,0f,0f)
    val hit=Part(actor,"Appearance",0f,0f,0f)
    val touch=Part(actor,"PetTouch",0f,.008f,0f)
    val grab=Part(actor,"PetGrab",0f,.145f,0f)
    private val treat=Part(hit,"Treat",0f,0f,0f)
    private val peach=paint(1f,.54f,.39f)
    private val earLag=FloatArray(2)
    private val eyelids=mutableListOf<Part>()
    private val smile=mutableListOf<Part>()
    private val motion=Motion()
    private var thinking=0f
    private var tailPhase=0f
    private var last=0f
    private val dog=Part(hit,"Shiba",0f,0f,0f)
    private val body=Part(dog,"Body",0f,-.058f,0f)
    private val head=Part(body,"Head",0f,.087f,.008f)
    private val dogBody=Part(body,"ShibaBody",0f,0f,0f)
    private val dogHead=Part(head,"ShibaHead",0f,0f,0f)
    private val tail=Part(dogBody,"Tail",.041f,-.032f,-.048f)
    private val ears=mutableListOf<Part>()
    private val eyes=mutableListOf<Part>()
    private val cheeks=mutableListOf<Part>()
    private val paws=mutableListOf<Part>()
    private val thighs=mutableListOf<Part>()
    private val legs=mutableListOf<Part>()
    private val feet=mutableListOf<Part>()
    private val caramel=paint(.57f,.275f,.112f)
    private val mint=paint(.09f,.52f,.42f)
    private val teddyEyes=mutableListOf<Part>()
    private val blend=FloatArray(Mood.entries.size)
    private val tuft:Part
    private val mouth:Part
    private var water:Maid?=null
    private var disposed=false
    private var listening=0f
    private var hushed=0f
    private var rooting=0f
    fun shibaOnly(){
        if(disposed)return
        water?.close()
        water=null
        dog.e.enabled=true
    }
    suspend fun loadMaid(){
        if(water!=null || disposed)return
        val loaded=Entity.loadSuspend("asset://dafeiyu.glb")
        var candidate:Maid?=null
        try {
            currentCoroutineContext().ensureActive()
            if(disposed || Home.desk.f!=Friend.WHALE) { loaded.destroy(true);return }
            candidate=Maid(hit,loaded)
            candidate.attach()
            dog.e.enabled=false
            candidate.enable()
            water=candidate
        }catch(e:Exception){
            if(candidate!=null)candidate.close() else loaded.destroy(true)
            if(!disposed)dog.e.enabled=true
            throw e
        }
    }
    init {
        dog.e.enabled=Home.desk.f==Friend.PET
        ball(body,"Coat",0f,-.003f,0f,.077f,.075f,.065f,cream,shape("tummy"))
        ball(tail,"Brush",.038f,.036f,-.031f,.037f,.060f,.037f,coral,shape("tail")).tilt(-26f)
        ball(tail,"BrushTip",.038f,.036f,-.031f,.037f,.060f,.037f,ivory,shape("tailTip")).tilt(-26f)
        ball(dogBody,"Bib",0f,-.017f,.048f,.046f,.046f,.021f,ivory,fine)
        ball(dogBody,"Wrap",0f,.027f,.001f,.086f,.021f,.078f,maple,shape("loop")).tilt(-4f)
        ball(dogBody,"Scarf",0f,.034f,.005f,.088f,.020f,.079f,coral,shape("loop")).tilt(5f)
        ribbon=Part(dogBody,"ScarfKnot",-.045f,.025f,-.064f)
        ball(ribbon,"Knot",0f,0f,0f,.023f,.019f,.018f,coral,soft)
        ball(ribbon,"Ribbon",-.022f,-.022f,-.009f,.016f,.036f,.009f,coral,shape("ribbon")).tilt(-36f,13f)
        ball(ribbon,"Fold",-.001f,-.025f,-.016f,.016f,.029f,.008f,maple,shape("ribbon")).tilt(8f,14f)
        bell=Part(dogBody,"Bell",0f,.017f,.081f)
        ball(bell,"Hanger",0f,-.002f,0f,.007f,.010f,.005f,maple)
        ball(bell,"Chime",0f,-.016f,.002f,.015f,.015f,.014f,gold,fine)
        ball(bell,"Rim",0f,-.015f,.002f,.016f,.0025f,.015f,gold,soft)
        ball(bell,"BellHole",0f,-.022f,.014f,.0034f,.0034f,.0019f,coffee)
        ball(bell,"BellSlit",0f,-.026f,.011f,.0014f,.005f,.0013f,coffee).tilt(0f,40f)
        ball(head,"Face",0f,.015f,0f,.115f,.094f,.096f,cream,shape("head"))
        // Keep the touch envelope independent of facial animation and squash.
        root.e.enabled=false
        teddy.e.enabled=false
        treat.e.enabled=false
        ball(treat,"Cookie",0f,0f,0f,.022f,.022f,.009f,gold,soft)
        for(i in -1..1)ball(treat,"Chip",i*.010f,if(i==0).008f else -.004f,.008f,.004f,.004f,.002f,cocoa)
        with(touch.e) {
            components.set(CollisionComponent(collisionShape=listOf(ShapeResource.createSphere(.142f)),
                physicsMaterial=PhysicsMaterialResource()))
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
        }
        with(grab.e) {
            components.set(CollisionComponent(collisionShape=listOf(ShapeResource.createCapsule(.29f,.155f)),
                physicsMaterial=PhysicsMaterialResource()))
            components.set(InteractableComponent())
            components.set(HoverEffectComponent())
            enabled=false
        }
        for(s in listOf(-1f,1f)) {
            val id=if(s<0f) "L" else "R"
            val ear=Part(dogHead,"Ear"+id,s*.089f,.077f,-.003f)
            ears+=ear
            ball(ear,"Velvet"+id,s*.029f,-.047f,.008f,.039f,.079f,.042f,coral,shape("ear"+id))
            ball(ear,"MilkTip"+id,s*.029f,-.047f,.008f,.039f,.079f,.042f,ivory,shape("dip"+id))
            if(s<0) {
                val pin=Part(ear,"Citrus",-.020f,-.019f,.041f)
                ball(pin,"Fruit",0f,0f,0f,.017f,.015f,.009f,gold,soft)
                ball(pin,"Leaf",-.009f,.014f,0f,.006f,.011f,.005f,mint,soft).tilt(51f)
                ball(pin,"Dew",-.006f,.005f,.0075f,.0034f,.0024f,.0016f,ivory).tilt(28f)
            }
            val lid=Part(head,"Lid"+id,s*.042f,.010f,.088f)
            eyelids+=lid
            ball(lid,"Arc",0f,0f,0f,.016f,.0025f,.003f,ink,shape("lid")).tilt(-4f*s,0f,s*17f)
            val lip=Part(head,"Smile"+id,s*.0071f,-.0205f,.1002f)
            smile+=lip
            ball(lip,"Cupid",0f,0f,0f,.0083f,.0018f,.00195f,ink,shape("grin")).tilt(8f*s,0f,5f*s)
            val eye=Part(head,"Eye"+id,s*.042f,.009f,.086f)
            eyes+=eye
            ball(eye,"Liner",0f,0f,.0001f,.0188f,.0216f,.0057f,coffee,fine)
            val pupil=Part(eye,"Gaze"+id,0f,.0013f,0f)
            pupils+=pupil
            ball(pupil,"Iris",0f,0f,.0008f,.018f,.020f,.0062f,ink,fine)
            ball(pupil,"Catch",-.0058f,.007f,.00635f,.0056f,.0058f,.0019f,ivory,soft)
            ball(pupil,"Spark",.006f,-.0035f,.00662f,.0024f,.0024f,.001f,ivory)
            ball(pupil,"Amber",.001f,-.013f,.0049f,.007f,.0027f,.001f,coffee,soft).tilt(6f,32f)
            brow+=ball(head,"Brow"+id,s*.046f,.0385f,.084f,.009f,.0032f,.0022f,peach,soft)
            cheeks+=ball(head,"Blush"+id,s*.067f,-.011f,.078f,.019f,.009f,.002f,blush,shape("blush"+id))
            thighs+=ball(dog,"Thigh"+id,s*.038f,-.071f,0f,.0275f,.033f,.028f,cream,soft)
            legs+=ball(dog,"Leg"+id,s*.038f,-.095f,0f,.023f,.029f,.0225f,cream,soft)
            val foot=Part(dog,"Foot"+id,s*.044f,-.11f,.046f)
            feet+=foot
            ball(foot,"Sole",0f,0f,0f,.0315f,.042f,.022f,cream,shape("paw"))
            ball(foot,"Bean",0f,-.006f,.0172f,.014f,.011f,.0016f,peach,soft)
            for(k in -1..1) ball(foot,"Toe",k*.012f,.018f-.003f*k*k,.0172f,.005f,.006f,.00135f,peach)
            val paw=Part(body,"Paw"+id,s*.069f,-.008f,.044f)
            paws+=paw
            ball(paw,"Mitten",0f,0f,0f,.0235f,.038f,.024f,cream,shape("mitten"+id))
            ball(paw,"Thumb",-s*.014f,-.014f,.013f,.011f,.013f,.011f,cream,soft)
            ball(teddy,"Ear",s*.052f,.018f,0f,.023f,.024f,.017f,caramel,soft)
            ball(teddy,"InnerEar",s*.052f,.018f,.013f,.015f,.015f,.007f,peach)
            teddyEyes+=ball(teddy,"Bead",s*.026f,-.011f,.052f,.006f,.008f,.006f,ink)
            ball(teddy,"Pad",s*.036f,-.113f,.031f,.026f,.021f,.027f,caramel,soft)
            ball(teddy,"Arm",s*.051f,-.075f,.004f,.019f,.031f,.022f,caramel,soft).tilt(s*35f)
        }
        tuft=ball(dogHead,"Tuft",-.006f,.107f,.016f,.018f,.025f,.023f,cream,shape("tuft"))
        ball(dogHead,"Fringe",.015f,.103f,.016f,.012f,.018f,.018f,cream,shape("tuft")).tilt(-24f)
        ball(dogHead,"Nose",0f,-.0074f,.101f,.0095f,.0062f,.0055f,cocoa,shape("nose"))
        ball(dogHead,"NoseDot",-.003f,-.005f,.1061f,.0029f,.0015f,.0007f,peach)
        mouth=Part(head,"Mouth",0f,-.023f,.099f)
        ball(mouth,"MouthInside",0f,0f,0f,.011f,.006f,.0025f,cocoa,soft)
        ball(mouth,"Tongue",0f,-.0025f,.0024f,.007f,.0033f,.0013f,blush,soft)
        root.scale(unit,unit,unit)
        ball(teddy,"Belly",0f,-.083f,0f,.05f,.05f,.041f,caramel,soft)
        ball(teddy,"Band",0f,-.059f,.008f,.049f,.014f,.042f,mint,soft)
        ball(teddy,"Head",0f,-.016f,0f,.067f,.056f,.057f,caramel,fine)
        ball(teddy,"Snout",0f,-.031f,.053f,.027f,.017f,.012f,cream,soft)
        ball(teddy,"Nose",0f,-.024f,.064f,.009f,.006f,.005f,ink)
        frame(0f,Home.desk)
    }

    fun frame(time:Float,desk:Desk,travel:Gait?=null,lookUp:Float=0f) {
        Home.syncMotion(time)
        for(i in blend.indices) blend[i]+=((if(desk.mood.ordinal==i)1f else 0f)-blend[i])*.30f
        fun weight(m:Mood)=blend[m.ordinal]
        val joy=weight(Mood.HAPPY)
        val focus=weight(Mood.FOCUSING)
        val win=weight(Mood.CELEBRATE)
        val hungry=weight(Mood.HUNGRY)
        val miss=weight(Mood.MISS_YOU)
        val low=weight(Mood.SAD)+weight(Mood.TIRED)
        val pose=desk.snap!=null
        val growth=when { desk.p.count>=6->1.10f; desk.p.count>=3->1.05f; else->1f }
        tuft.scale(growth,growth+.12f*joy+.18f*win)
        tuft.tilt(-12f+15f*joy+20f*miss)
        val dt=(time-last).coerceIn(0f,.075f)
        last=time
        val care=desk.care
        val strength=min(1f,dt*6f)
        fun ease(value:Float,active:Boolean)=value+((if(active)1f else 0f)-value)*strength
        listening=ease(listening,care?.how==Company.LISTEN && care.feeling!=Feeling.SUCCESS)
        hushed=ease(hushed,care?.quiet==true)
        rooting=ease(rooting,desk.until!=0L && (care?.how==Company.CHEER || care?.feeling==Feeling.SUCCESS))
        val p=Home.play
        val before=p.hits
        val age=(android.os.SystemClock.elapsedRealtime()-Home.pulseAt)/1000f
        val trick=Home.pose(android.os.SystemClock.elapsedRealtime())
        val turnAround=trick?.turn?:0f
        val nodding=if(trick?.kind==Trick.NOD)trick.strength*10f+trick.wave*11f else 0f
        val pat=Home.pulse==Action.PET && age in 0f..1.10f
        val eating=Home.pulse==Action.FEED && age in 0f..1.40f
        if(!room && presence.visible===this) p.step(dt,desk.save.active!=null || care?.quiet==true,
            pose || Home.thinking || care!=null || trick!=null || pat || eating || desk.mood==Mood.CELEBRATE)
        teddy.e.enabled=!room && p.toy
        if(before!=p.hits) Home.notifyPlay("啵！小熊也晃了晃。")
        val gait=travel?:p.gait
        val swing=gait.swing
        val up=gait.rise
        val bob=gait.height
        val squash=if(room) 0f else p.impact*exp(-6f*p.bump)*sin(20f*p.bump)
        val wobble=if(room) 0f else p.impact*exp(-4f*p.bump)*sin(16f*p.bump)
        if(!room) actor.t.position=v(p.x,p.y,p.z)
        hit.scale(1f+.12f*squash,1f-.19f*squash,1f)
        hit.t.position=v(0f,-.026f*squash,0f)
        val u=(age/.78f).coerceIn(0f,1f)
        val arc=sin(u*PI.toFloat())
        val bite=if(eating && age>.54f)sin((age-.54f)/.86f*PI.toFloat()).coerceAtLeast(0f) else 0f
        val nuzzle=if(pat)sin(age/1.1f*PI.toFloat()) else 0f
        val fish=water!=null
        hit.tilt(if(fish) -10f*nuzzle+4f*wobble else 0f,when{
            !room && p.held -> -8f
            fish -> 11f*nuzzle+bite*(9f+5f*sin(age*20f))-12f*squash
            else->0f
        },turnAround+(if(room) 0f else p.heading))
        treat.e.enabled=eating && age<.78f
        if(eating){
            val r=(1f-(u-.74f)/.26f).coerceIn(.01f,1f)
            treat.scale(r,r,r)
            treat.t.position=v(.108f*(1f-u),.025f+arc*.055f+(if(fish).055f else -.010f)*u,
                .157f-u*(if(fish).11f else .034f))
            treat.tilt((1f-u)*80f)
        }
        teddy.t.position=v(p.bx-p.nx*wobble*.014f,abs(wobble)*.014f,p.bz-p.nz*wobble*.014f)
        teddy.tilt(19f*wobble*p.nx,if(p.asleep) 14f else -12f*wobble,-17f)

        val pulse=maxOf(nuzzle,bite,if(age in 0f..0.8f) sin(PI.toFloat()*age/.8f) else 0f)
        water?.let {
            it.animate(desk,gait,room,lookUp,pat,!room && p.held,!room && p.bump<.6f,eating)
            for(eye in teddyEyes)eye.scale(1f,if(p.asleep) .16f else 1f)
            return
        }
        val speaking=Readout.busy && focus<.1f && hushed<.1f
        val mouthMotion=if(speaking) (.48f+.30f*sin(time*24f)+.17f*sin(time*16f)-.19f*cos(time*9f)).coerceIn(.1f,1f) else 0f
        val rub=if(Home.pulse==Action.PET) pulse*(1f-.70f*focus) else 0f
        val munch=if(Home.pulse==Action.FEED) pulse*(1f-focus) else 0f
        thinking+=((if(Home.thinking) 1f else 0f)-thinking)*.25f
        motion.update(time,desk.mood,trick!=null || care!=null || pose || pulse>0f || thinking>.03f || up>.01f || p.held || p.walking || p.bump<.9f)
        fun move(m:Move)=motion.amount(m)
        val wave=sin(motion.phase*2f*PI.toFloat())
        val stretch=move(Move.STRETCH)
        val nod=move(Move.NOD)
        val knead=move(Move.KNEAD)*wave
        val hop=move(Move.HOP)*sin(motion.phase*PI.toFloat())
        val breath=sin(time*2.32f)*(1f-hushed)+hushed*sin(time*1.44f)
        val attentive=if(room) .48f else 1f
        val listeningNod=sin(time*3.4f)*max(0f,sin(time*1.6f))*listening
        val bounce=abs(sin(time*5f))*(.005f*joy+.03f*win+.006f*miss)+.028f*hop
        // Model faces local +Z. Negative pitch turns the muzzle towards +Y.
        val lift=if(room) lookUp.coerceIn(0f,52f) else 0f
        val attention=lift/52f
        val watch=when {
            care!=null -> .08f*sin(.73f*time)
            room->.12f*sin(.86f*time)
            p.held->0f
            p.visit->1f
            p.bump<1.55f -> .92f
            else -> .55f*sin(.86f*time)+.35f*sin(1.95f*time)
        }
        glance+=(watch-glance)*min(dt*19,1f)
        lean+=(glance-lean)*min(dt*5,1f)
        lag+=(lean-lag)*min(dt*4,1f)
        bell.tilt(17f*swing+21f*wobble+5f*breath+12f*rub)
        ribbon.tilt(-14f*swing+27f*wobble+4f*breath-18f*hop)
        val jump=(bounce+if(trick?.kind==Trick.SPIN).021f*trick.strength else 0f)*(1-up)
        val centre=-.058f+bob+jump-.005f*rub
        body.t.position=v(.008f*knead+.006f*swing,centre,.017f*miss*(1-up))
        body.scale(growth,1f+.017f*breath+.045f*focus-.07f*low+.08f*stretch-.035f*rub)
        val chest=lift*.12f
        body.tilt(-knead*4f+3f*swing,up*(3f+5f*gait.fast)-chest,if(room) 0f else move(Move.CHASE)*wave*57f)
        if(room)head.t.position=v(0f,.087f+.010f*attention,.008f+.007f*attention)
        val expression=10f*focus+12f*low-9f*hungry-6f*miss+rub*10f+nod*18f-stretch*14f+munch*7f*sin(18f*age)
        val turn=focus*(7f+sin(.8f*time)*6f)+lean*15f*(1f-focus)+sin(time)*2f+wave*move(Move.LOOK)*24f-12f*rub
        head.tilt(if(pose) -19f else (if(desk.f==Friend.PET) 9f else -8f)*listening+13f*weight(Mood.CURIOUS)+8f*miss+3f*breath*(1-focus)
            +4f*lean*(1f-focus)+12f*wobble+15f*move(Move.TILT)+thinking*12f+rub*12f*sin(8f*age),
            nodding-up*5f-(lift-chest)+attentive*(4f*listeningNod+6f*hushed-5f*rooting)+expression*(if(room).36f else 1f),
            turn*(if(room).28f else 1f))
        tailPhase+=dt*(1f-.64f*hushed-.34f*listening)*(3f+joy*4f+win*6f+move(Move.WAG)*7f+rub*4f)
        tail.tilt(-6f+sin(tailPhase)*(13f+16f*joy+8f*miss)*(1f-.88f*focus)*(1f-.7f*hushed),-6f,5f*cos(tailPhase))
        val shut=maxOf(if(p.bump<.19f) 1f else 0f,motion.blink,rub*1.2f,nod,stretch,win)
        for(i in 0..1) {
            val s=i*2f-1f
            val flick=move(Move.EARS)*sin(motion.phase*16f+s)
            val target=7f+listening*6f-hushed*5f+joy*13f+win*36f+miss*14f-low*11f-hungry*7f+breath*3f+26f*wobble+8f*swing+flick*17f-rub*13f+thinking*7f*sin(time*6f+s)+s*9f*(lean-lag)
            earLag[i]+=(target-earLag[i])*min(1f,dt*(if(i==0) 12f else 9f))
            ears[i].tilt(s*earLag[i],-4f+5f*sin(time*2.32f+s)+10f*hop,-s*2f)
            val closed=shut>.67f || pose && i==1
            val show=if(closed) .002f else 1f
            val arc=if(closed) 1f else .002f
            eyelids[i].scale(arc,arc,arc)
            val softClose=1f-.85f*(motion.blink/.7f).coerceIn(0f,1f)
            eyes[i].scale(show*(1f+.08f*miss),show*softClose*(1f-.21f*hushed)*(1f-.36f*focus-.10f*joy+.08f*miss-.43f*low),show)
            eyes[i].tilt(s*(joy*5f-low*11f),0f,s*17f)
            pupils[i].t.position=v(glance*.0024f,.0013f-.002f*focus+.0011f*miss+.0021f*attention,0f)
            brow[i].tilt(s*(8f+12f*joy-32f*low),0f,s*18f)
            brow[i].t.position=v(s*.046f,.0385f+.004f*miss-.002f*low,.084f-.0015f*miss)
            cheeks[i].t.position=v(s*.067f,-.011f,.078f+.00035f*(joy+rub+miss))
            val hello=if(i==1) max(move(Move.WAVE),rooting*max(0f,sin(time*2.6f))) else 0f
            paws[i].tilt(s*(21f-9f*up+win*60f+joy*15f-miss*47f-hungry*40f+hello*(73f+20f*wave)+stretch*45f),s*31f*gait.effort*cos(gait.cycle*2f*PI.toFloat()))
            paws[i].t.position=v(s*(.068f-.035f*(miss+hungry)-munch*.023f),
                .025f*win-.008f+.012f*knead*s+.032f*hello+.008f*munch,.039f-.022f*up+.025f*(miss+hungry+munch))
            if(i==0 && trick!=null && (trick.kind==Trick.SHAKE || trick.kind==Trick.HIGH)){
                val high=trick.kind==Trick.HIGH
                val a=trick.strength
                paws[i].tilt(-20f-a*(if(high)132f else 59f),-a*(if(high)17f else 53f))
                paws[i].t.position=v(-.068f-a*(if(high).047f else .018f),
                    -.008f+a*(if(high).102f else .040f)+trick.wave*(if(high).006f else .015f),
                    .039f+a*(if(high).057f else .085f))
            }
            val a=gait.foot(s)
            val ankle=a.y+jump
            feet[i].t.position=v(a.x,ankle,a.z)
            feet[i].tilt(0f,a.pitch,s*(11f-7f*up))
            feet[i].scale(1f,Gait.lengthScale(a.pitch),1f)
            val hipY=centre-.042f
            val hipZ=-.008f
            val jointY=ankle+.009f
            val jointZ=a.z-.012f*up
            val h=hipY-jointY
            val dz=hipZ-jointZ
            val distance=max(.001f,hypot(h,dz))
            val bend=(.010f+.011f*(1f-(distance/.09f).coerceIn(0f,1f))+.36f*a.lift)*up
            val kneeY=(hipY+jointY)*.5f-dz/distance*bend
            val kneeZ=(hipZ+jointZ)*.5f+h/distance*bend
            val showLeg=(up*2.5f).coerceIn(.001f,1f)
            fun link(part:Part,y0:Float,z0:Float,y1:Float,z1:Float,end:Float) {
                part.t.position=v(a.x,(y0+y1)*.5f,(z0+z1)*.5f)
                part.tilt(0f,atan2(z0-z1,y0-y1)*180f/PI.toFloat())
                part.scale(showLeg,showLeg*(hypot(y0-y1,z0-z1)*.5f+end)/part.sy,showLeg)
            }
            link(thighs[i],hipY,hipZ,kneeY,kneeZ,.021f)
            link(legs[i],kneeY,kneeZ,jointY,jointZ,.016f)
            teddyEyes[i].scale(1f,if(p.asleep) .16f else 1f)

            val lip=if(speaking || hungry+win+stretch+munch+low>.28f) .002f else 1f
            smile[i].scale(lip,lip,lip)
        }
        val open=if(speaking || hungry+win+stretch+munch+low>.28f) 1f else .002f
        mouth.scale(open*(1f+.55f*win-.14f*mouthMotion),open*((if(speaking) .2f+mouthMotion else 1f)+hungry*.35f+win*.45f+stretch*.6f+.5f*munch*sin(age*25f)),open)
    }
    fun close() {
        if(disposed)return
        presence.detach(this)
        Room.sync()
        disposed=true;water?.close();water=null
        root.e.destroy(true)
        forms.values.forEach { it.close() }
        listOf(fine,soft,small,cream,coral,ink,peach,caramel,mint,coffee,maple,gold,blush,ivory,cocoa).forEach { it.close() }
    }
}

@Composable
fun PetVolume() {
    val context=LocalContext.current
    var rig by remember { mutableStateOf<PetRig?>(null) }
    val width=780.dp.toMeters
    val scale=width/.84f
    val metrePerPixel=width/with(LocalDensity.current) { 780.dp.toPx() }
    val p=Home.play
    var clock by remember { mutableLongStateOf(0L) }
    val density=LocalDensity.current.density
    val interactive=panels[LEFT]!=true && !Room.active
    LaunchedEffect(rig,interactive) {
        rig?.touch?.e?.enabled=interactive
        if(!interactive && p.held)p.drop()
    }
    SpatialView(modifier=Modifier.fillMaxSize().onSizeChanged {
        p.resize(it.width/density,it.height/density)
    }.pointerInput(context,rig,scale,interactive) {
        if(!interactive)return@pointerInput
        val target=rig?.touch?.e ?: return@pointerInput
        detectSpatialDragGesture(context,TargetEntity.hit(target),
            onDragStart={ _,_ -> Home.cancelPlan();p.grab() },onDragEnd={ p.drop() },onDragCancel={ p.drop() }) {
            val delta=it.dragAmount
            val c=metrePerPixel/scale
            if(!p.held) p.grab()
            val depth=if(abs(delta.z)>=1f)delta.z else delta.y
            p.drag(delta.x*c,if(abs(delta.z)>=1f)-delta.y*c else 0f,depth*c,Home.desk.save.active!=null)
        }
    }.pointerInput(context,rig,interactive) {
        if(!interactive)return@pointerInput
        val target=rig?.touch?.e ?: return@pointerInput
        detectSpatialTapGesture(context,TargetEntity.hit(target)) { tap ->
            android.util.Log.i("DeskPet","tap kind="+tap.interactionKind+" entity="+tap.targetEntity?.getName())
            if(!p.held && panels[LEFT]!=true && presence.visible===rig)Home.send("摸头")
        }
    }, initial={ content,_ ->
        val pet=PetRig(scale)
        content.addEntity(pet.root.e)
        rig?.close()
        presence.attach(pet,false)
        rig=pet
        android.util.Log.i("DeskPet","3D attached")
    })
    BindCompanion(rig)
    Sparkles { clock }
    DisposableEffect(Unit) { onDispose { p.drop();rig?.close(); rig=null } }
    LaunchedEffect(rig) {
        val pet=rig ?: return@LaunchedEffect
        val start=android.os.SystemClock.elapsedRealtime()
        while(presence.current(pet)) {
            pet.frame((android.os.SystemClock.elapsedRealtime()-start)/1000f,Home.desk)
            clock=android.os.SystemClock.elapsedRealtime()
            delay(33)
        }
    }
}



