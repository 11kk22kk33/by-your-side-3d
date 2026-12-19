package com.example.deskpet

import kotlin.math.*

data class GroundPoint(val x:Float,val z:Float) {
    operator fun plus(b:GroundPoint)=GroundPoint(x+b.x,z+b.z)
    operator fun minus(b:GroundPoint)=GroundPoint(x-b.x,z-b.z)
    operator fun times(k:Float)=GroundPoint(x*k,z*k)
    fun length()=hypot(x,z)
    fun normalized():GroundPoint {
        val d=length()
        return if(d<.001f) GroundPoint(0f,0f) else this*(1f/d)
    }
    fun dot(p:GroundPoint)=x*p.x+z*p.z
    fun valid()=x.isFinite() && z.isFinite()
}

// Bound the feet to the detected FLOOR patch. No assumption that world Y=0 is the floor.
data class FloorPatch(val id:String,val center:GroundPoint,val elevation:Float,
                      val right:GroundPoint,val width:Float,val depth:Float,
                      val triangles:List<GroundPoint> = emptyList()) {
    private val front=GroundPoint(-right.z,right.x)
    // All points and the patch revision (id) use world XZ in metres.
    private val epsilon=.00001f
    val valid get()=elevation.isFinite() && width in .54f..100f && depth in .54f..100f &&
        center.valid() && right.length() in .97f..1.03f
    fun contains(p:GroundPoint,margin:Float=0f):Boolean {
        val d=p-center
        if(!valid || !p.valid() || abs(right.dot(d))>width*.5f-margin || abs(front.dot(d))>depth*.5f-margin) return false
        if(triangles.isEmpty()) return true
        fun side(a:GroundPoint,b:GroundPoint)=(a.x-p.x)*(b.z-p.z)-(a.z-p.z)*(b.x-p.x)
        for(i in 0 until triangles.size-2 step 3){
            val a=triangles[i];val b=triangles[i+1];val c=triangles[i+2]
            val ab=side(a,b);val bc=side(b,c);val ca=side(c,a)
            if(abs(ab+bc+ca)>epsilon && (minOf(ab,bc,ca)>=-epsilon || maxOf(ab,bc,ca)<=epsilon)) return true
        }
        return false
    }
}

// Horizontal, upward-facing furniture planes (table tops and similar) from scene semantics.
data class SurfacePatch(val id:String,val center:GroundPoint,val elevation:Float,
                        val right:GroundPoint,val width:Float,val depth:Float,
                        val triangles:List<GroundPoint> = emptyList()) {
    private val front=GroundPoint(-right.z,right.x)
    private val epsilon=.00001f
    val valid get()=elevation.isFinite() && width in .12f..50f && depth in .12f..50f &&
        center.valid() && right.length() in .97f..1.03f
    fun contains(p:GroundPoint,margin:Float=0f):Boolean {
        val d=p-center
        if(!valid || !p.valid() || abs(right.dot(d))>width*.5f-margin || abs(front.dot(d))>depth*.5f-margin) return false
        if(triangles.isEmpty()) return true
        fun side(a:GroundPoint,b:GroundPoint)=(a.x-p.x)*(b.z-p.z)-(a.z-p.z)*(b.x-p.x)
        for(i in 0 until triangles.size-2 step 3){
            val a=triangles[i];val b=triangles[i+1];val c=triangles[i+2]
            val ab=side(a,b);val bc=side(b,c);val ca=side(c,a)
            if(abs(ab+bc+ca)>epsilon && (minOf(ab,bc,ca)>=-epsilon || maxOf(ab,bc,ca)<=epsilon)) return true
        }
        return false
    }
}

data class Support(val x:Float,val z:Float,val elevation:Float,val table:Boolean,val patchId:String)

// Drop target: the highest furniture top under the carried pet (when within reach), else the floor.
internal fun resolveSupport(x:Float,z:Float,feetY:Float,floors:Collection<FloorPatch>,
                            tables:Collection<SurfacePatch>):Support? {
    if(!x.isFinite() || !z.isFinite() || !feetY.isFinite()) return null
    val p=GroundPoint(x,z)
    var best:Support?=null
    for(t in tables){
        if(!t.valid || !t.contains(p,.06f)) continue
        if(t.elevation>feetY+.30f || t.elevation<feetY-.85f) continue
        if(best==null || t.elevation>best.elevation) best=Support(x,z,t.elevation,true,t.id)
    }
    if(best!=null) return best
    for(f in floors){
        if(!f.valid || !f.contains(p,.10f)) continue
        if(f.elevation>feetY+.12f || f.elevation<feetY-1.20f) continue
        if(best==null || f.elevation>best.elevation) best=Support(x,z,f.elevation,false,f.id)
    }
    return best
}

// Lock a spot in room coordinates. Only a deliberate call or a real departure changes it.
class Follow {
    companion object {
        const val START_GAP=1.55f
        const val SPAWN_GAP=1.08f
        private const val DEPARTURE=.42f
        private const val STOP_EPS=.038f
        private const val WALK_SAMPLE=.21f
    }
    var gait=Gait()
        private set
    var position:GroundPoint?=null
        private set
    var floor=0f
        private set
    var yaw=0f
        private set
    var speed=0f
        private set
    var lookUp=0f
        private set
    val walking get()=goal!=null
    private var lastHead:GroundPoint?=null
    private var restHead:GroundPoint?=null
    private var sampleHead:GroundPoint?=null
    private var approachHead:GroundPoint?=null
    private var goal:GroundPoint?=null
    private var calling=false
    private var lead=GroundPoint(0f,-1f)
    private var trailSide=lead*(-1f)
    private var wasFront=false
    private var lastCall=0
    private var wasPaused=false
    private var awayTime=0f
    private var seen=0
    private var candidate:String?=null
    private var cached:GroundPoint?=null
    private var stale=0f
    private var cachedFloor=0f

    private fun settle(head:GroundPoint){
        restHead=head;goal=null;calling=false;speed=0f;awayTime=0f
        sampleHead=head;approachHead=head
    }
    // Resume tracking from a hand-placed floor spot instead of the previous walk state.
    fun moveTo(point:GroundPoint,patch:FloorPatch):Boolean {
        if(!point.valid() || !patch.valid || !patch.contains(point,.11f)) return false
        candidate=patch.id;floor=patch.elevation
        position=point;cached=null;cachedFloor=patch.elevation;stale=0f
        goal=null;calling=false;speed=0f;gait=Gait()
        restHead=lastHead;sampleHead=lastHead;approachHead=lastHead;awayTime=0f
        seen=maxOf(seen,4)
        return true
    }
    fun lost(){
        position=null;cached=null;lastHead=null;restHead=null;goal=null
        speed=0f;seen=0;candidate=null;awayTime=0f;lookUp=0f;calling=false
        gait=Gait()
    }
    // Hide on missing input. A brief plane refresh must not re-spawn behind a turned head.
    fun unavailable(dt:Float):Boolean {
        if(position!=null){
            cached=position;cachedFloor=floor;stale=0f
            position=null;speed=0f;goal=null;seen=0;gait=Gait()
        }
        stale+=dt.coerceIn(0f,.5f)
        if(stale>1.5f && cached!=null) lost()
        return false
    }
    private fun spot(head:GroundPoint,dir:GroundPoint,patch:FloorPatch):GroundPoint? {
        var result:GroundPoint?=null
        for(i in 1..12){
            val point=head+dir*(SPAWN_GAP*i/12f)
            if(!patch.contains(point,.145f)){
                if(i==1 && patch.contains(point))continue
                break
            }
            if(i>=5)result=point
        }
        return result
    }
    // At a wall the direction behind the user can be outside a valid floor.
    // Pick another supported point once, never recompute it merely on head rotation.
    private fun place(head:GroundPoint,dir:GroundPoint,patch:FloorPatch):GroundPoint? {
        spot(head,dir,patch)?.let{return it}
        val side=GroundPoint(-dir.z,dir.x)
        for(candidate in listOf(dir+side,dir-side,side,side*(-1f),side-dir,(side+dir)*(-1f),dir*(-1f))) {
            spot(head,candidate.normalized(),patch)?.let{return it}
        }
        return null
    }
    private fun route(at:GroundPoint,head:GroundPoint,target:GroundPoint,patch:FloorPatch):GroundPoint {
        val offset=at-head
        val aim=target-at
        val nearest=offset+aim*(-offset.dot(aim)/max(.00001f,aim.dot(aim))).coerceIn(0f,1f)
        if(nearest.length()>=.38f || offset.length()<=.30f || offset.dot(aim)>=0f)return target
        val toGoal=(target-head).normalized()
        val cross=GroundPoint(-toGoal.z,toGoal.x)
        val side=if(offset.dot(cross)<0f) -1f else 1f
        val first=head+cross*(.61f*side)
        val other=head-cross*(.61f*side)
        return when {
            patch.contains(first,.15f)->first
            patch.contains(other,.15f)->other
            else->at
        }
    }
    private fun look(step:Float,head:GroundPoint,height:Float,at:GroundPoint,heading:GroundPoint,initial:Boolean){
        val delta=head-at
        val gap=delta.length()
        val face=if(walking) heading else delta
        if(face.length()>.055f){
            val desired=atan2(face.x,face.z)*180f/PI.toFloat()
            val turn=(desired-yaw+5580f)%360f-180f
            yaw=if(initial) desired else yaw+turn.coerceIn(-step*290f,step*290f)
            if(abs(yaw)>720f)yaw%=360f
        }
        val eyeY=floor+.18f+gait.height
        val elevation=atan2(max(0f,height-eyeY),max(.08f,gap))*180f/PI.toFloat()
        val walkWeight=if(walking) .17f+.30f*max(0f,heading.normalized().dot(delta.normalized())) else 1f
        val target=(elevation*.80f).coerceIn(0f,52f)*walkWeight
        lookUp=if(initial) target else lookUp+(target-lookUp)*(1f-exp(-step*7.5f))
    }
    fun tick(dt:Float,head:GroundPoint,height:Float,forward:GroundPoint,
             floors:Collection<FloorPatch>,summon:Boolean=false,paused:Boolean=false,call:Int=0):Boolean {
        if(!dt.isFinite() || !head.valid() || !height.isFinite() || !forward.valid()){lost();return false}
        val step=dt.coerceIn(0f,.075f)
        val patch=floors.asSequence().filter { height-it.elevation in .33f..2.75f && it.contains(head) }
            .minByOrNull { if(it.id==candidate) -1f else abs(height-it.elevation-1.55f) }
            ?:return unavailable(dt)
        if(lastHead?.let{(head-it).length()>1f}==true){lost();return false}
        lastHead=head
        if(candidate==null || abs(patch.elevation-floor)>.12f) {
            lost();lastHead=head;floor=patch.elevation
        }
        candidate=patch.id
        if(abs(patch.elevation-floor)>.002f) floor+=(patch.elevation-floor)*min(1f,step*9f)
        if(++seen<4)return false
        // Sample view direction at a placement event. Never chase gaze each frame.
        val initial=position==null
        val command=summon!=wasFront || call!=lastCall
        val resume=wasPaused && !paused
        if(initial || command){
            if(forward.length()>.24f)lead=forward.normalized()
            if(initial){
                val saved=cached?.takeIf{abs(cachedFloor-floor)<.12f && patch.contains(it,.11f)}
                position=saved ?: place(head,if(summon)lead else lead*(-1f),patch) ?: return false
                cached=null;settle(head)
            }
            if(command && !paused) {
                settle(head)
                goal=place(head,if(summon)lead else lead*(-1f),patch)
                calling=goal!=null
            }
        }
        wasFront=summon;wasPaused=paused;lastCall=call
        var at=checkNotNull(position)
        if(!patch.contains(at,.11f))return unavailable(dt)
        val gap=(head-at).length()
        if(paused){
            settle(head)
        }else if(walking){
            // Isolate headset translation from the animal's own progress.
            val reference=approachHead?:head
            val closing=(reference-at).length()-gap
            if(closing>.055f || (!calling && !summon && gap<.84f)){
                settle(head)
            }else {
                if(closing<0f || (reference-head).length()>.18f)approachHead=head
                val motion=head-(sampleHead?:head)
                if(!calling && motion.dot((head-at).normalized())>.012f){
                    // Update the last partial stride without estimating heading from small head arcs.
                    if(motion.length()>=WALK_SAMPLE){
                        trailSide=motion.normalized()*(-1f)
                        sampleHead=head
                    }
                    val aim=if(summon)lead else trailSide
                    goal=spot(head,aim,patch)?:spot(head,(at-head).normalized(),patch)?:place(head,aim,patch)
                    if(goal==null)settle(head)
                }
            }
        }else{
            val base=restHead?:head
            val motion=head-base
            val closest=(base-at).length()
            if(gap<closest)restHead=head
            val departed=gap>START_GAP && motion.length()>DEPARTURE && gap>closest+.22f
            awayTime=if(departed) awayTime+step else 0f
            if(awayTime>=.16f || (resume && gap>START_GAP)){
                trailSide=if(motion.length()>.2f)motion.normalized()*(-1f) else (at-head).normalized()
                if(summon && forward.length()>.24f)lead=forward.normalized()
                goal=spot(head,if(summon)lead else trailSide,patch)?:spot(head,(at-head).normalized(),patch)?:place(head,if(summon)lead else trailSide,patch)
                calling=false;sampleHead=head;approachHead=head;awayTime=0f
            }
        }
        var delta=GroundPoint(0f,0f)
        var actual=0f
        goal?.let { target->
            delta=route(at,head,target,patch)-at
            val distance=delta.length()
            if(distance<=STOP_EPS || !patch.contains(target,.11f))settle(head)
            else {
                val want=if(gait.ready) min(1.48f,sqrt(4.5f*distance)) else 0f
                speed+=(want-speed).coerceIn(-4.2f*step,3.6f*step)
                val travel=min(distance,speed*step)
                val shift=delta.normalized()*travel
                if(patch.contains(at+shift,.11f) && patch.contains(at+shift*.5f,.11f)){
                    at+=shift;actual=travel
                }else settle(head)
            }
        }
        gait.update(step,walking,actual,speed>.33f)
        look(step,head,height,at,delta,initial)
        position=at
        return true
    }
}
