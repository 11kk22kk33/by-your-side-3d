package com.example.deskpet

import kotlin.math.*

/** Local +Z points forward. The support plane is fixed below the rig pivot. */
const val SOLE_Y=-.137f
class Gait {
    var progress=0f
        private set
    var cycle=0f
        private set
    var effort=0f
        private set
    var fast=0f
        private set
    private var settle=0f
    val ready get()=progress>=.97f
    val rise get()=progress*progress*(3f-2f*progress)
    val swing get()=effort*sin(cycle*2f*PI.toFloat())
    val height get()=.051f*rise+effort*(.004f+.0055f*fast)*sin(cycle*2f*PI.toFloat()).let { it*it }
    fun update(dt:Float,wantsMove:Boolean,metres:Float,run:Boolean) {
        if(wantsMove) settle=.20f else settle=max(0f,settle-dt)
        progress=(progress+if(wantsMove || settle>0f) dt/.295f else -dt/.37f).coerceIn(0f,1f)
        fast+=((if(run) 1f else 0f)-fast)*min(1f,dt*9f)
        val active=metres>.00001f && ready
        effort+=((if(active) 1f else 0f)-effort)*min(1f,dt*16f)
        if(active) cycle=(cycle+min(dt*3.15f,metres/(.14f+.078f*fast)))%1f
        if(progress==0f) { cycle=0f;effort=0f }
    }
    data class Foot(val x:Float,val y:Float,val z:Float,val pitch:Float,val lift:Float)
    fun foot(side:Float):Foot {
        val f=(cycle+if(side>0f) .5f else 0f)%1f
        val air=max(0f,(f-.5f)*2f)
        val lift=sin(air*PI.toFloat()).coerceAtLeast(0f).let { it*it }*effort
        // Stance moves back at the ground speed. The returning foot follows a raised arc.
        val trace=if(f<=.5f) 1f-4f*f else -cos(air*PI.toFloat())
        val step=(.035f+.0195f*fast)*trace*effort
        val pitch=-7f+97f*rise+lift*(47f-80f*air)
        val y=lift*(.019f+.016f*fast)
        return Foot(side*(.044f-.006f*rise),SOLE_Y+bottom(pitch)+y,.051f-.038f*rise+step,pitch,y)
    }
    companion object {
        private val sole=Sculpt.make("paw").v
        fun lengthScale(pitch:Float)=.71f+.29f*((pitch+7f)/82f).coerceIn(0f,1f)
        // Minimise local Y across the actual shaped sole plus the pad and toe ellipsoids.
        fun bottom(pitch:Float):Float {
            val a=pitch*PI.toFloat()/180f
            val y=cos(a)*lengthScale(pitch);val z=sin(a)
            var h=0f
            for(i in 0 until sole.size step 3) h=max(h,.022f*sole[i+2]*z-.042f*sole[i+1]*y)
            val pad=.0172f*z+.006f*y+hypot(.011f*y,.0016f*z)
            val toe=.0172f*z-.015f*y+hypot(.006f*y,.00135f*z)
            return maxOf(h,pad,toe)
        }
    }
}
