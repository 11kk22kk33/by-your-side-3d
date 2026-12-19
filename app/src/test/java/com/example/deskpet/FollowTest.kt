package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FollowTest {
    val zero=GroundPoint(0f,0f)
    val face=GroundPoint(0f,-1f)
    val floor=FloorPatch("room",zero,-.18f,GroundPoint(1f,0f),12f,12f)
    val sim=Follow()
    fun tick(x:Float=0f,z:Float=0f,dir:GroundPoint=face,area:FloorPatch=floor,
             summon:Boolean=false,pause:Boolean=false)=sim.tick(1/30f,GroundPoint(x,z),1.40f,dir,listOf(area),summon,pause)
    @Test fun stableThenFollow(){
        repeat(3){assertFalse(tick())}
        assertTrue(tick())
        assertEquals(1.08f,sim.position!!.z,.001f)
        assertEquals(-.18f,sim.floor,.0001f)
        repeat(90){assertTrue(tick(z=-it*.03f))}
        repeat(65){assertTrue(tick(z=-2.7f))}
        assertEquals(-1.62f,sim.position!!.z,.06f)
        assertEquals(0f,sim.gait.rise,.01f)
    }
    @Test fun turnInPlace(){
        repeat(15){tick()}
        val start=sim.position
        repeat(100){tick(dir=face*(-1f))}
        assertEquals(start,sim.position)
    }
    @Test fun locateAfterCorner(){
        repeat(8){tick()}
        repeat(90){tick(x=it*.022f)}
        repeat(65){tick(x=2f)}
        assertEquals(.92f,sim.position!!.x,.065f)
        assertEquals(0f,sim.position!!.z,.08f)
    }
    @Test fun noAssumedGround(){
        assertFalse(tick(area=floor.copy(elevation=1.3f)))
        assertFalse(tick(area=floor.copy(width=.1f)))
        assertFalse(tick(x=Float.NaN))
        repeat(5){tick()}
        assertFalse(sim.tick(.033f,zero,1.4f,face,emptyList()))
        assertNull(sim.position)
        repeat(5){tick()}
        assertFalse(tick(x=4f))
        assertNull(sim.position)
    }
    @Test fun edgeAndJitter(){
        repeat(10){tick(z=5.15f)}
        assertTrue(sim.position!!.z in 5.60f..5.855f)
        repeat(5){tick(z=5.15f,area=floor.copy(elevation=-.179f))}
        assertEquals(-.18f,sim.floor,.0001f)
    }
    @Test fun summonAndWait(){
        repeat(5){tick()}
        repeat(105){tick(summon=true);assertTrue(sim.position!!.length()>.32f)}
        assertEquals(-1.08f,sim.position!!.z,.06f)
        val start=sim.position
        repeat(90){tick(pause=true)}
        assertEquals(start,sim.position)
    }
    @Test fun rotatedPatchAndHoles(){
        val patch=floor.copy(width=2f,depth=5f,right=face)
        assertTrue(patch.contains(GroundPoint(1.3f,0f)))
        assertFalse(patch.contains(GroundPoint(0f,1.3f)))
        val tri=floor.copy(triangles=listOf(zero,face,GroundPoint(1f,0f)))
        assertTrue(tri.contains(GroundPoint(.15f,-.15f)))
        assertFalse(tri.contains(GroundPoint(.6f,-.6f)))
    }
    @Test fun standBeforeMovingAndSitAtRest(){
        val p=Play()
        p.order(Order.VISIT,false)
        val start=p.x
        repeat(8){p.step(1/30f,false)}
        assertEquals(start,p.x,.0001f)
        repeat(5){p.step(1/30f,false)}
        assertTrue(p.gait.ready && p.x>start)
        repeat(70){p.step(1/30f,false)}
        assertEquals(1,p.hits)
        assertEquals(0f,p.gait.rise,.001f)
    }
    @Test fun feetAlternateAndPlant(){
        val g=Gait()
        var left=false;var right=false
        for(i in 0..150) {
            g.update(.033f,true,if(g.ready) .009f else 0f,true)
            val a=g.foot(-1f);val b=g.foot(1f)
            if(a.lift>.03f)left=true
            if(b.lift>.03f)right=true
            assertTrue(min(a.lift,b.lift)<.0001f)
            for(foot in listOf(a,b)){
                val h=foot.y-Gait.bottom(foot.pitch)
                assertTrue(h>=SOLE_Y-.00001f)
                assertEquals(SOLE_Y+foot.lift,h,.00001f)
            }
        }
        assertTrue(left && right)
    }

    @Test fun tableDropResolution(){
        val table=SurfacePatch("t",GroundPoint(1.2f,-1.2f),.72f,GroundPoint(1f,0f),.8f,.6f)
        assertTrue(table.valid)
        val small=SurfacePatch("s",GroundPoint(1.2f,-1.2f),-.1f,GroundPoint(1f,0f),.4f,.4f)
        assertTrue(small.valid); assertTrue(small.contains(GroundPoint(1.2f,-1.2f),.06f))
        assertFalse(FloorPatch("x",small.center,-.18f,small.right,.4f,.4f).valid)
        // At floor height the table top is out of reach: the floor catches the pet.
        val low=resolveSupport(1.2f,-1.2f,.05f,listOf(floor),listOf(table))
        assertNotNull(low); assertFalse(low!!.table); assertEquals(-.18f,low.elevation,.0001f)
        // Lowered near table height the table top wins.
        val up=resolveSupport(1.2f,-1.2f,.55f,listOf(floor),listOf(table))
        assertNotNull(up); assertTrue(up!!.table); assertEquals(.72f,up.elevation,.0001f)
        // Same spot with a real table top boundary: just outside the edge is not on the table.
        val edge=resolveSupport(1.65f,-1.2f,.55f,listOf(floor),listOf(table))
        assertNotNull(edge); assertFalse(edge!!.table)
        // No floor beneath: too low for the table means nowhere to stand.
        assertNull(resolveSupport(1.2f,-1.2f,-.3f,emptyList(),listOf(table)))
        assertNull(resolveSupport(Float.NaN,-1.2f,.55f,listOf(floor),listOf(table)))
    }
    @Test fun handPlacedFloorSpotResumesFollow(){
        val f=Follow()
        val fsim={x:Float,z:Float->f.tick(1/30f,GroundPoint(x,z),1.40f,face,listOf(floor))}
        repeat(5){fsim(0f,0f)}
        val spot=GroundPoint(1.0f,-1.0f)
        assertFalse(f.moveTo(GroundPoint(20f,20f),floor))
        assertEquals(0f,f.position!!.x,.0001f)
        assertTrue(f.moveTo(spot,floor))
        assertEquals(spot,f.position)
        assertEquals(-.18f,f.floor,.0001f)
        // Still standing where the user put it while the head stays nearby.
        repeat(10){assertTrue(fsim(0f,0f))}
        assertEquals(spot,f.position)
        // Head walks away past the follow distance: the pet resumes following.
        var x=0f
        for(i in 1..90){x=-i*.03f;assertTrue(fsim(0f,x))}
        // The user stops; the pet finishes catching up to just behind the spot it left.
        repeat(70){assertTrue(fsim(0f,x))}
        assertTrue((f.position!!-spot).length()>.6f)
        val gap=(f.position!!-GroundPoint(0f,x)).length()
        assertTrue(gap<1.45f)
        assertTrue(f.position!!.valid())
    }
}
