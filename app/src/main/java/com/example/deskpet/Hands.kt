package com.example.deskpet

import kotlin.math.*

internal enum class HandAct { SNAP, PAT, HIGH, SHAKE }

// A hand snap is a short tight pinch followed by a fast opening. Distances are thumb-to-index tip.
internal class SnapDetector {
    companion object {
        const val TOUCH=.032f
        const val RELEASE=.060f
        const val AWAY=.045f
        const val MIN_HOLD=30L
        const val MAX_HOLD=430L
        const val MAX_RELEASE=170L
        const val MIN_SPEED=.25f
        const val COOLDOWN=900L
    }
    private var pinching=false
    private var pinchAt=0L
    private var releaseAt=-1L
    private var releaseSpeed=0f
    private var last=-5000L
    private var armed=true
    private var prev=Float.NaN
    private var prevAt=0L
    val pinchingNow get()=pinching
    fun reset(){ pinching=false;releaseAt=-1L;releaseSpeed=0f;armed=true;prev=Float.NaN }
    fun update(distance:Float,time:Long):Boolean {
        if(!distance.isFinite()){ reset();return false }
        val speed=if(prev.isFinite() && time>prevAt) (distance-prev)*1000f/(time-prevAt) else 0f
        prev=distance;prevAt=time
        if(!pinching) {
            if(!armed){ if(distance>=AWAY)armed=true; return false }
            if(distance<=TOUCH && time-last>=COOLDOWN && time>=pinchAt) {
                pinching=true;pinchAt=time;releaseAt=-1L;releaseSpeed=0f
            }
            return false
        }
        val held=time-pinchAt
        if(distance>TOUCH) {
            if(releaseAt<0L){ releaseAt=time;releaseSpeed=speed } else releaseSpeed=max(releaseSpeed,speed)
            if(distance>=RELEASE){
                val ok=held in MIN_HOLD..MAX_HOLD && releaseAt-pinchAt<=MAX_RELEASE &&
                    time-pinchAt<=MAX_RELEASE+60L && releaseSpeed>=MIN_SPEED && time-last>=COOLDOWN
                pinching=false;armed=false
                if(ok){ last=time;return true }
                return false
            }
            if(held>MAX_HOLD || (releaseAt>=0L && time-releaseAt>MAX_RELEASE)){ pinching=false;armed=false;return false }
        } else if(held>MAX_HOLD) { pinching=false;armed=false }
        return false
    }
}

// Maps tracked hand tips near the companion to one gesture per approach.
internal class HandTracker {
    private val pat=HandContact()
    private val high=HandContact(.13f,.085f)
    private val shake=HandContact(.13f,.085f)
    private val snaps=arrayOf(SnapDetector(),SnapDetector())
    private var last=-10000L
    fun reset(){
        pat.reset();high.reset();shake.reset();snaps.forEach{it.reset()};last=-10000L
    }
    fun feed(hand:Int,index:FloatArray?,thumb:FloatArray?,px:Float,py:Float,pz:Float,
             fx:Float,fz:Float,floor:Float,whale:Boolean,now:Long):HandAct? {
        val tip=index?.takeIf{it.size==3 && it.all{c->c.isFinite()}}
        val t=thumb?.takeIf{it.size==3 && it.all{c->c.isFinite()}}
        if(tip!=null && t!=null) {
            val det=snaps[hand and 1]
            if(det.update(dist(t,tip),now)) { last=now;return HandAct.SNAP }
            // While the fingers are still pinching for a snap, do not also count a pat or wave.
            if(det.pinchingNow) return null
        } else snaps[hand and 1].update(Float.NaN,now)
        if(tip==null) return null
        if(now-last<1100L) return null
        fun d(x:Float,y:Float,z:Float)=dist(tip,floatArrayOf(x,y,z))
        val dPat=d(px,py,pz)
        val dHigh=d(px+fx*.13f,py-.02f,pz+fz*.13f)
        val low=floor+(if(whale) .16f else .12f)
        val dShake=d(px+fx*.16f,low,pz+fz*.16f)
        val act=when {
            pat.approach(dPat,now)->HandAct.PAT
            high.approach(dHigh,now)->HandAct.HIGH
            shake.approach(dShake,now)->HandAct.SHAKE
            else->null
        }
        if(act!=null) last=now
        return act
    }
    private fun dist(a:FloatArray,b:FloatArray):Float {
        val x=a[0]-b[0];val y=a[1]-b[1];val z=a[2]-b[2]
        return sqrt(x*x+y*y+z*z)
    }
}
