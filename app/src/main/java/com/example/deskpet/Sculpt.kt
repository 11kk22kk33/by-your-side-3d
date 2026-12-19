package com.example.deskpet

import kotlin.math.*

/** Local, unit-sized surfaces, shared by the live rig and offline model export. */
data class PetSurface(val v:FloatArray,val idx:IntArray,val normal:FloatArray)

object Sculpt {
    private fun sq(x:Double)=x*x
    private fun cheek(y:Double)=1-.145*y+.064*exp(-sq((y+.36)*3.6))
    private fun faceZ(x:Double,y:Double,z:Double):Double {
        val muzzle=.084*exp(-sq(x*3.3)-sq((y+.30)*4.3))
        val cheeks=.046*exp(-sq((abs(x)-.59)*4.4)-sq((y+.29)*4.7))
        val sockets=.034*exp(-sq((abs(x)-.37)*5.3)-sq((y+.074)*4.4))
        return z*(1-.028*y)+sq(max(0.0,z))*(muzzle+cheeks-sockets)
    }
    fun surface(x:Double,y:Double):Double {
        val j=(y-.015)/.094
        val i=x/.115
        return .096*faceZ(i,j,sqrt(max(0.0,1-sq(j)-sq(i/cheek(j)))))
    }
    private fun polar(n:Int,m:Int,lo:Int=0,hi:Int=m,shape:(Double,Double,Double,Double)->DoubleArray):PetSurface {
        val v=ArrayList<Float>()
        val idx=ArrayList<Int>()
        val normal=ArrayList<Float>()
        for(row in 0..m) {
            val a=PI*row/m-PI/2
            for(j in 0 until if(row==0 || row==m) 1 else n) {
                val b=2*PI*j/n
                val x=cos(a)*sin(b)
                val pos=shape(x,sin(a),cos(a)*cos(b),b)
                for(t in pos) { v+=t.toFloat(); normal+=0f }
            }
        }
        fun at(i:Int,j:Int)=when(i) { 0->0; m->(m-1)*n+1;else->1+(i-1)*n+j%n }
        fun tri(i:Int,a:Int,b:Int,c:Int) {
            val u=FloatArray(3) { v[b*3+it]-v[a*3+it] }
            val w=FloatArray(3) { v[c*3+it]-v[a*3+it] }
            for(k in 0..2) {
                val j=(k+1)%3
                val l=(k+2)%3
                val f=u[j]*w[l]-u[l]*w[j]
                for(r in intArrayOf(a,b,c)) normal[r*3+k]+=f
            }
            if(i in lo until hi) { idx+=a;idx+=b;idx+=c }
        }
        for(i in 0 until m) for(j in 0 until n) {
            val a=at(i,j);val b=at(i,j+1);val c=at(i+1,j);val d=at(i+1,j+1)
            if(i>0) tri(i,a,b,c)
            if(i<m-1) tri(i,b,d,c)
        }
        val used=idx.distinct().sorted()
        val remap=IntArray(v.size/3)
        for((id,i) in used.withIndex()) {
            remap[i]=id
            val len=sqrt((0..2).sumOf { sq(normal[i*3+it].toDouble()) }).toFloat()
            check(len>1e-10f)
            for(k in 0..2) normal[i*3+k]/=len
        }
        fun pack(data:List<Float>)=FloatArray(used.size*3) { data[used[it/3]*3+it%3] }
        return PetSurface(pack(v),idx.map {remap[it]}.toIntArray(),pack(normal))
    }
    fun make(key:String):PetSurface {
        val s=if(key.endsWith("L")) -1.0 else 1.0
        return when(key.removeSuffix("L").removeSuffix("R")) {
            "head" -> polar(42,26) { x,y,z,_ ->
                val u=x*cheek(y)
                doubleArrayOf(u,y,faceZ(u,y,z))
            }
            "blush" -> polar(14,7) { x,y,z,_ ->
                val u=x*.019+s*.067
                val j=y*.009-.011+x*s*.0015
                doubleArrayOf(x,(j+.011)/.009,(surface(u,j)-.078+.0005+.0009*z)/.002)
            }
            "ear","dip" -> {
                val dip=key.startsWith("dip")
                polar(20,16,if(dip) 0 else 6,if(dip) 6 else 16) { x,y,z,b ->
                    val u=x*(1-.37*y)+s*(.07-.43*y-.22*y*y)
                    val a=y+.044*cos(3*b+.7)*exp(-sq(5*(y+.37)))
                    doubleArrayOf(u,a,z*(1-.17*y)-.26*y+.27*y*y)
                }
            }
            "tuft" -> polar(16,11) { x,y,z,_ ->
                doubleArrayOf(x*(1-.42*y)+.7*y*y+.34*y,y,z*(1-.29*y)-.36*y)
            }
            "tummy" -> polar(22,14) { x,y,z,_ ->
                doubleArrayOf(x*(1-.14*y),y,z*(1-.17*y))
            }
            "mitten" -> polar(14,10) { x,y,z,_ ->
                doubleArrayOf(x*(1-.165*y)+s*.19*y*y,y,z-.34*y)
            }
            "nose" -> polar(14,9) { x,y,z,_ -> doubleArrayOf(x*(1+.35*y),y,z) }
            "paw" -> polar(20,14) { x,y,z,_ ->
                // A broad toe box, rounded heel and level contact patch in local +Z.
                val side=sign(x)*abs(x).pow(.84)*(1.0+.16*y)
                val toe=sign(y)*abs(y).pow(.88)+.06*z
                val sole=if(z>.55) .55+.24*(1-exp(-9*(z-.55))) else z*(1-.30*y)
                doubleArrayOf(side,toe,sole)
            }
            "tail","tailTip" -> {
                val tip=key=="tailTip"
                polar(18,17,if(tip) 10 else 0,if(tip) 17 else 10) { x,y,z,b ->
                    doubleArrayOf(x*(1+.32*y)-.38*y*y+.34*y,y+.06*sin(4*b)*exp(-sq((y-.28)*4)),z*(1+.30*y)-.26*y)
                }
            }
            "loop" -> polar(26,12) { x,y,z,_ ->
                val f=1+.30*y*y
                doubleArrayOf(x*f,y-.35*z+.29*x*x,z*f)
            }
            "ribbon" -> polar(12,9) { x,y,z,_ -> doubleArrayOf(x*(1-.26*y)-.26*y*y,y,z-.62*y*y) }
            "grin","lid" -> polar(8,12) { x,y,z,_ ->
                val arc=key.startsWith("lid")
                val w=1.0+1.15*y*y
                doubleArrayOf(y,-x*w+(if(arc) -2.45 else 1.65)*y*y,z*w-(if(arc) .6 else .18)*y*y)
            }
            else -> error(key)
        }
    }
}

