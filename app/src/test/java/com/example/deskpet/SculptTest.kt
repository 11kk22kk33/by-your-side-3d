package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class SculptTest {
    private val keys=listOf("head","blushL","blushR","earL","earR","dipL","dipR","tuft","tummy","mittenR","mittenL","nose","paw","tail","tailTip","loop","ribbon","grin","lid")
    @Test fun finiteUnitNormalsAndValidTriangles() {
        for(key in keys) {
            val f=Sculpt.make(key)
            assertEquals(f.v.size,f.normal.size)
            assertEquals(0,f.idx.size%3)
            assertTrue(f.v.all { it.isFinite() })
            for(k in f.v.indices step 3) {
                val d=(k..k+2).sumOf { f.normal[it].toDouble().pow(2) }
                assertEquals(key,1.0,d,.00001)
            }
            assertTrue(f.idx.all { it in 0 until f.v.size/3 })
            for(k in f.idx.indices step 3) {
                val a=f.idx[k]*3
                val b=f.idx[k+1]*3
                val c=f.idx[k+2]*3
                fun diff(i:Int,j:Int)=f.v[i+j]-f.v[a+j]
                var len=0f
                for(axis in 0..2) {
                    val u=(axis+1)%3; val v=(axis+2)%3
                    val cross=diff(b,u)*diff(c,v)-diff(c,u)*diff(b,v)
                    len+=cross*cross
                }
                assertTrue(key,len>1e-13f)
            }
        }
    }
    @Test fun earAndTailSeamsShareLocationsAndNormals() {
        fun seam(key:String):Map<List<Float>,List<Float>> {
            val f=Sculpt.make(key)
            return f.v.toList().chunked(3).zip(f.normal.toList().chunked(3)).toMap()
        }
        for((base,cap,n) in listOf(Triple("earL","dipL",20),Triple("earR","dipR",20),Triple("tail","tailTip",18))) {
            val a=seam(base);val b=seam(cap)
            val keys=a.keys.intersect(b.keys)
            assertEquals(n,keys.size)
            for(k in keys) assertEquals(a[k],b[k])
        }
    }
    @Test fun cheekFollowsFace() {
        for(s in listOf(-1,1)) {
            val cheek=Sculpt.make(if(s<0) "blushL" else "blushR")
            for(i in cheek.v.indices step 3) {
                val x=.067*s+cheek.v[i]*.019
                val y=-.011+cheek.v[i+1]*.009
                val z=.078+cheek.v[i+2]*.002
                assertTrue(abs(z-Sculpt.surface(x,y))<.0015)
            }
        }
    }
}
