package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FootTest {
    @Test fun pawHasBroadNearFlatContactAndNarrowHeel() {
        val points=Sculpt.make("paw").v.toList().chunked(3)
        // Measure the physical footprint within 0.5 mm of the support plane.
        val bottom=points.maxOf{ it[2] }
        val low=points.filter { (bottom-it[2])*22f <= .5f }
        assertTrue((low.maxOf{it[1]}-low.minOf{it[1]})*42f > 36f)
        assertTrue((low.maxOf{it[0]}-low.minOf{it[0]})*31.5f > 36f)
        assertTrue(points.filter { it[1]>.4f }.maxOf{ abs(it[0]) } >
                   points.filter { it[1]<-.4f }.maxOf{ abs(it[0]) })
    }
    @Test fun standingAndRunningLeaveOneFullPawOnPlane() {
        for(run in listOf(false,true)) {
            val gait=Gait()
            repeat(12){ gait.update(1f/30,true,0f,false) }
            assertTrue(gait.ready)
            val angles=mutableListOf<Float>()
            repeat(150) {
                gait.update(1f/60,true,if(run) .009f else .003f,run)
                val feet=listOf(gait.foot(-1f),gait.foot(1f))
                val support=feet.minBy{ it.lift }
                assertEquals(90f,support.pitch,.001f)
                assertEquals(SOLE_Y,support.y-Gait.bottom(support.pitch),.00001f)
                angles.add(feet.maxBy{it.lift}.pitch)
            }
            assertTrue(angles.min()<87f && angles.max()>100f)
        }
    }
}
