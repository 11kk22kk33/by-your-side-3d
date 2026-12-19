package com.example.deskpet

import kotlin.math.*
import kotlin.random.Random

enum class Move { TILT, LOOK, EARS, WAG, HOP, STRETCH, KNEAD, WAVE, NOD, CHASE }

class Motion(private val random:Random=Random.Default) {
    private var next=1.1f
    private var start=-5f
    private var duration=1f
    private var blinkTime=1.6f
    private var second=false
    private var previous:Move?=null
    var current:Move?=null
        private set
    var blink=0f
        private set
    var strength=0f
        private set
    var phase=0f
        private set
    fun update(time:Float,mood:Mood,suppressed:Boolean) {
        val delta=time-blinkTime
        blink=if(delta in 0f..0.18f) sin(PI.toFloat()*delta/.18f) else 0f
        if(delta>.18f) {
            second=!second && random.nextFloat()<.21f
            blinkTime=time+if(second) .12f else 3f+random.nextFloat()*1.8f
        }
        if(suppressed || mood==Mood.FOCUSING || mood==Mood.CELEBRATE) {
            next=time+1f
            strength*=.63f
            return
        }
        if(time>=next) {
            val options=Move.entries.toMutableList()
            when(mood) {
                Mood.HUNGRY,Mood.TIRED,Mood.SAD -> {
                    options.removeAll(listOf(Move.CHASE,Move.HOP))
                    options.addAll(listOf(Move.NOD,Move.NOD,Move.STRETCH,Move.KNEAD))
                }
                Mood.HAPPY -> options.addAll(listOf(Move.HOP,Move.WAG,Move.WAVE))
                else -> options.addAll(listOf(Move.TILT,Move.EARS,Move.LOOK))
            }
            val chosen=options.filter { it!=current && it!=previous }.random(random)
            previous=current
            current=chosen
            start=time
            duration=if(chosen==Move.HOP) .86f else 1.25f+random.nextFloat()*.98f
            next=time+3f+random.nextFloat()*1.4f
        }
        phase=((time-start)/duration).coerceIn(0f,1f)
        val x=(min(phase,1-phase)*duration/.25f).coerceIn(0f,1f)
        strength=x*x*(3f-2f*x)
    }
    fun amount(m:Move)=if(current==m) strength else 0f
}
