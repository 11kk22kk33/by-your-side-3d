package com.example.deskpet
import kotlin.math.*

enum class Order { COME, VISIT, SLEEP, WAKE, ROAM, STAY }
fun spatialOrder(text:String):Order? = when(text.trim().trimEnd('。','！','!', '～','呀','吧','啦','了')) {
    "来我这里","过来","拉近","靠近点","靠近我","到我这来" -> Order.COME
    "去找小熊","找小熊","碰一下小熊","和小熊玩","去找小熊玩" -> Order.VISIT
    "别碰小熊","小熊在睡觉","别再撞","别撞小熊","别吵醒小熊" -> Order.SLEEP
    "小熊醒","可以碰小熊","小熊睡醒" -> Order.WAKE
    "去逛逛","自己玩","自由活动","去走走" -> Order.ROAM
    "停下","别动","待在这里","别乱跑" -> Order.STAY
    else -> null
}

// Distances in scene metres. The parent scales uniformly with the volume.
class Play {
    companion object {
        const val SCALE_DP=780f/.84f
        const val EDGE=.201f
    }
    var span=.455f
        private set
    var depth=.336f
        private set
    var lift=.04f
        private set
    fun resize(width:Float,height:Float) {
        if(!width.isFinite() || !height.isFinite() || width<1f || height<1f)return
        // PICO volume uses uniform resizing. The control rows are excluded from height.
        span=(width/(2*SCALE_DP)-EDGE).coerceIn(.21f,1.2f)
        depth=(width*(1020f/1220f)/(2*SCALE_DP)-.212f).coerceIn(.130f,.65f)
        lift=(height/(2*SCALE_DP)-.234f).coerceIn(0f,.115f)
        x=x.coerceIn(-span,span);z=z.coerceIn(-depth,depth);y=y.coerceIn(-lift,lift)
        tx=tx.coerceIn(-span,span);tz=tz.coerceIn(-depth,depth)
        if(toy && bx>span)hideToy()
    }
    var toy=false
        private set
    private var remaining=0f
    fun hideToy(){
        if(visit)stop()
        toy=false;remaining=0f;bump=10f;impact=0f
    }
    private fun showToy(){
        if(!toy) {
            bx=(if(x>.05f) -1f else 1f)*min(.201f,span)
            bz=if(z<-.07f).07f else -.034f
        }
        toy=true;remaining=24f
    }
    var bx=.201f
        private set
    var bz=-.034f
        private set
    val radius=.183f
    var x=-.091f
    var z=.009f
    var y=0f
    var tx=x
    var tz=z
    var walking=false
    var roam=true
    var asleep=false
    var held=false
    var visit=false
    var pause=3.8f
    val gait=Gait()
    var stride=0f
    var speed=0f
    var side=0f
    var heading=0f
    var bump=10f
    var impact=0f
    var hits=0
    var nx=0f
    var nz=0f
    private var previousQuiet=false
    private var lastTouch=10f
    private var waypoint=0
    // Normalised waypoints span both axes, even after resize.
    private val stops=listOf(-.9f to .67f, .54f to .89f, .92f to -.12f,
        .42f to -.9f, -.72f to -.82f, -.95f to -.07f, .05f to .44f, .83f to .32f)
    fun stop(seconds:Float=4f) { walking=false; visit=false; pause=seconds }
    private fun go(a:Float,b:Float,toBear:Boolean=false) { tx=a;tz=b;walking=true;visit=toBear }
    fun order(o:Order,quiet:Boolean):String {
        if(held) return "先放我下来吧。"
        if(quiet && o in listOf(Order.VISIT,Order.ROAM)) return "等专注结束再去玩。"
        return when(o) {
            Order.SLEEP -> { asleep=true;stop(); "记住了，我会绕开小熊。" }
            Order.WAKE -> { asleep=false; "小熊醒啦，可以去找它了。" }
            Order.STAY -> { roam=false; stop(); "好，我待在这里。" }
            Order.ROAM -> { roam=true; stop(.05f); "去桌边转一圈。" }
            Order.COME -> { stop(); go(-.035f,min(.4f,depth)); "我来啦，就在你手边。" }
            Order.VISIT -> if(asleep) "小熊还在睡，等你说「小熊醒了」。"
                else { showToy();go(bx,bz,true); "我去蹭蹭它。" }
        }
    }
    fun grab() { held=true; stop(); lastTouch=0f; bump=10f }
    fun drop() { held=false; stop(6f) }
    fun drag(dx:Float,dy:Float,dz:Float,quiet:Boolean) {
        if(!held || !dx.isFinite() || !dy.isFinite() || !dz.isFinite()) return
        y=(y+dy).coerceIn(-lift,lift)
        lastTouch=0f
        val mx=dx.coerceIn(-2*span,2*span)
        val mz=dz.coerceIn(-2*depth,2*depth)
        val count=ceil(hypot(mx,mz)/.009f).toInt().coerceIn(1,350)
        repeat(count) { advance(mx/count,mz/count,quiet, .8f) }
    }
    private fun advance(dx:Float,dz:Float,quiet:Boolean,force:Float) {
        val a=(x+dx).coerceIn(-span,span)
        val b=(z+dz).coerceIn(-depth,depth)
        val dist=hypot(a-bx,b-bz)
        val safe=asleep || quiet || (!held && !visit)
        val r=radius+if(safe) .026f else 0f
        if(toy && dist<r) {
            val ux=if(dist>.0001f) (a-bx)/dist else -1f
            val uz=if(dist>.0001f) (b-bz)/dist else 0f
            // Do not convert a direct push into an unsolicited sideways slide.
            if(held && dx*ux+dz*uz<-.7f*hypot(dx,dz) && hypot(x-bx,z-bz)>=r-.0001f) {
                if(!safe && bump>1.25f){
                    hits++;remaining=5f;bump=0f;impact=force;nx=ux;nz=uz
                }
                stop(3.5f)
                return
            }
            z=(bz+uz*r).coerceIn(-depth,depth)
            val tangent=sqrt(max(0f,r*r-(z-bz)*(z-bz)))
            val side=if(ux>=0f)1f else -1f
            val projected=bx+side*tangent
            if(abs(projected)<=span)x=projected
            else {
                x=side*span
                z=(bz+(if(uz>=0f)1f else -1f)*sqrt(max(0f,r*r-(x-bx)*(x-bx)))).coerceIn(-depth,depth)
            }
            if(!safe && bump>1.25f && dx*ux+dz*uz<0f) {
                hits++; remaining=5f; bump=0f;impact=force;nx=ux;nz=uz
            }
            stop(3.5f)
        } else { x=a;z=b }
    }
    fun step(seconds:Float,quiet:Boolean,freeze:Boolean=false) {
        val dt=seconds.coerceIn(0f,.075f)
        if(quiet && !previousQuiet) { stop();bump=10f }
        if(toy) {
            remaining-=dt
            if(remaining<=0 || quiet)hideToy()
        }
        previousQuiet=quiet
        bump+=dt
        lastTouch+=dt
        if(held && lastTouch>12f) drop()
        val old=x
        val oldZ=z
        var gait=0f
        if(!held && !freeze) {
            if(bump<.45f && !walking && !quiet) {
                val recoil=.48f*impact*exp(-8f*bump)*dt
                x=(x+nx*recoil).coerceIn(-span,span)
                z=(z+nz*recoil).coerceIn(-depth,depth)
            }
            if(!walking && roam && !quiet) {
                pause-=dt
                if(pause<=0f) {
                    val p=stops[waypoint]
                    waypoint=(waypoint+1)%stops.size
                    go(p.first*span,p.second*depth)
                }
            }
            if(walking) {
                val d=hypot(tx-x,tz-z)
                if(d<.002f) stop(2.4f) else if(this.gait.ready) {
                    val step=min(d,dt*(if(visit) .27f else .225f))
                    advance((tx-x)*step/d,(tz-z)*step/d,quiet,1f)
                    gait=1f
                }
            }
        }
        val aim=if(gait>0 && hypot(x-old,z-oldZ)>.00001f) atan2(x-old,z-oldZ)*180f/PI.toFloat() else 0f
        val turn=(aim-heading+540f)%360f-180f
        heading=(heading+turn.coerceIn(-dt*235f,dt*235f)+540f)%360f-180f
        this.gait.update(dt,walking && !held && !freeze,if(gait>0f) hypot(x-old,z-oldZ) else 0f,visit)
        speed+=(gait-speed)*min(1f,dt*10)
        stride+=dt*14*speed
        side+=(((x-old)/max(.00001f,dt)*7f).coerceIn(-1f,1f)-side)*min(1f,dt*7)
    }
}

private val planned=Regex("""(?:陪我|先|陪我先)?专注(1|5|25|一|五|二十五)分钟[，, ]*(?:结束后|再|结束再|然后|结束后再)去找小熊[！。!]?""")
fun plannedMinutes(input:String):Int? {
    val raw=planned.matchEntire(input)?.groupValues?.get(1) ?: return null
    return when(raw) { "一"->1; "五"->5; "二十五"->25; else->raw.toInt() }
}

// One explicit promise per session. Aborts and changed preferences revoke it.
class PromisePlan {
    var id:Long?=null
        private set
    fun schedule(session:Session) { id=session.id }
    fun cancel() { id=null }
    fun finish(save:Save,asleep:Boolean):Order? {
        val target=id ?: return null
        if(save.active?.id==target) return null
        cancel()
        val ok=save.pet.ledger.lastOrNull()?.let { it.id==target && it.result=="done" }==true
        return if(ok && save.active==null && !asleep) Order.VISIT else null
    }
}
