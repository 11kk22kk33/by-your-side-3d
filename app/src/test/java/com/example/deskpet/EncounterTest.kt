package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class EncounterTest {
    private val floor=FloorPatch("floor",GroundPoint(0f,0f),0f,GroundPoint(1f,0f),16f,16f)
    private val trail=Follow()
    private fun sample(x:Float=0f,z:Float=0f,a:Float=0f,front:Boolean=false,h:Float=1.62f,
                       pause:Boolean=false,patch:FloorPatch=floor,call:Int=0){
        assertTrue(trail.tick(1/30f,GroundPoint(x,z),h,GroundPoint(sin(a),-cos(a)),listOf(patch),front,pause,call))
    }
    private fun begin(front:Boolean=false):GroundPoint {
        repeat(3){trail.tick(1/30f,GroundPoint(0f,0f),1.62f,GroundPoint(0f,-1f),listOf(floor),front)}
        repeat(10){sample(front=front)}
        return trail.position!!
    }
    @Test fun canApproachFrontEvenPastCentre(){
        val p=begin(true)
        repeat(160){sample(z=-it*.008f,front=true);assertEquals(p,trail.position);assertFalse(trail.walking)}
        assertTrue(trail.lookUp>47f)
    }
    @Test fun turnWithHeadArcAndWalkToRear(){
        val p=begin()
        repeat(105){
            val a=it/104f*PI.toFloat()
            sample(x=.16f*sin(a),z=.16f*(1-cos(a)),a=a)
            assertEquals(p,trail.position)
        }
        repeat(65){
            sample(z=.32f+it*.01f,a=PI.toFloat())
            assertEquals(p,trail.position)
        }
        assertTrue(trail.lookUp>48f)
    }
    @Test fun summonUsesOnePointEvenIfHeadTurns(){
        begin()
        repeat(120){sample(a=it/120f*PI.toFloat(),front=true)}
        val spot=trail.position!!
        assertEquals(-1.08f,spot.z,.06f)
        repeat(110){sample(z=-it*.008f,a=-it*.045f,front=true);assertEquals(spot,trail.position)}
    }
    @Test fun pauseStillLooksAndResumeDoesNotRetreat(){
        val p=begin()
        val initial=trail.lookUp
        repeat(45){sample(z=it*.02f,pause=true)}
        val near=trail.lookUp
        assertTrue(near>initial+6f)
        repeat(45){sample(z=.88f,h=.36f,pause=true)}
        assertTrue(trail.lookUp<near-10f)
        repeat(60){sample(z=.88f)}
        assertEquals(p,trail.position)
        assertEquals(0f,trail.speed,0f)
    }
    @Test fun retreatThenCatchUpInBothModes(){
        for(front in listOf(false,true)){
            trail.lost()
            val p=begin(front)
            val s=if(front)1f else -1f
            repeat(41){sample(z=s*it*.01f,front=front);assertEquals(p,trail.position)}
            repeat(86){sample(z=s*(.40f+it*.024f),front=front)}
            repeat(100){sample(z=s*2.44f,front=front)}
            val stop=trail.position!!
            assertTrue(s*stop.z>1.08f)
            assertTrue(abs(stop.z-s*2.44f) in .78f..1.28f)
            repeat(90){sample(z=s*(2.44f-it*.009f),front=front);assertEquals(stop,trail.position)}
        }
    }
    @Test fun planeRefreshDoesNotSpawnBehindViewer(){
        val p=begin()
        repeat(24){sample(a=it*.12f,patch=floor.copy(id="changed$it"));assertEquals(p,trail.position)}
        repeat(8){assertFalse(trail.unavailable(.033f))}
        repeat(6){trail.tick(.033f,GroundPoint(0f,0f),1.62f,GroundPoint(0f,1f),listOf(floor))}
        assertEquals(p,trail.position)
    }
    @Test fun returnsToRestWhenUserComesBackDuringPursuit(){
        begin()
        repeat(48){sample(z=-it*.032f)}
        assertTrue(trail.walking)
        repeat(8){sample(z=-1.50f+it*.025f)}
        val stop=trail.position!!
        repeat(28){sample(z=-1.30f+it*.026f);assertEquals(stop,trail.position)}
        assertFalse(trail.walking)
    }
    @Test fun nearWallTurnKeepsVisibleValidFootprint(){
        val wall=floor.copy(depth=3f)
        val p=begin()
        repeat(90){
            sample(z=it*.011f,a=PI.toFloat(),patch=wall)
            assertEquals(p,trail.position)
        }
    }
    @Test fun explicitRecallWorksTwice(){
        begin()
        repeat(110){sample(front=true,call=1)}
        repeat(120){sample(a=PI.toFloat()/2,front=true,call=2)}
        assertEquals(1.08f,trail.position!!.x,.06f)
    }
    @Test fun frontWaitsWhenPassedThenReturnsAroundTheSide(){
        val p=begin(true)
        repeat(120){sample(z=-it*.02f,front=true);assertEquals(p,trail.position)}
        repeat(26){sample(z=-2.4f-it*.02f,front=true)}
        repeat(165){
            sample(z=-2.92f,front=true)
            assertTrue((trail.position!!-GroundPoint(0f,-2.92f)).length()>.30f)
        }
        assertEquals(-4f,trail.position!!.z,.06f)
        assertFalse(trail.walking)
    }
    @Test fun oppositeTurnWhileNearDoesNotReorientDestination(){
        val p=begin(true)
        repeat(180){
            val a=it*.045f
            sample(.16f*sin(a),.15f*(1-cos(a)),a,true)
            assertEquals(p,trail.position)
        }
        assertEquals(0f,trail.gait.rise,.001f)
    }
}
