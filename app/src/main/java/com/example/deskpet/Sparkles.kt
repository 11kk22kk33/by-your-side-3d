package com.example.deskpet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import kotlin.math.*

@Composable
fun Sparkles(clock:()->Long) {
    Canvas(Modifier.fillMaxSize()) {
        val t=clock()
        val d=Home.desk
        if(d.save.active!=null || d.snap!=null) return@Canvas
        val p=Home.play
        val petAge=(t-Home.pulseAt)/1000f
        val pat=Home.pulse==Action.PET && petAge in 0f..1f
        val win=d.mood==Mood.CELEBRATE
        val hit=p.bump<.8f
        if(!hit && !pat && !win) return@Canvas
        val u=when { hit->p.bump/.8f;pat->petAge;else->(t%1400)/1400f }
        val m=Play.SCALE_DP.dp.toPx()
        val x=center.x+(if(hit) p.bx+p.nx*.08f else p.x)*m
        val y=center.y-(if(hit) .015f else p.y+.102f)*m
        val count=if(win) 16 else 8
        for(i in 0 until count) {
            val a=(i+.5f)*2f*PI.toFloat()/count
            val r=(.035f+.095f*(1f-(1-u)*(1-u)))*m
            val cx=x+r*cos(a)
            val cy=y+r*sin(a)*(if(hit) .78f else .36f)-u*m*.07f
            val k=m*(.009f+.005f*(i%2))*min(1f,3*(1-u))
            val color=(if(pat && !hit) Color(0xffff6871) else if(i%2==0) Color.White else Color(0xffffbe37)).copy(alpha=1-u*u)
            val path=Path()
            if(pat && !hit) {
                path.moveTo(cx,cy+k)
                path.cubicTo(cx-2*k,cy-k*.4f,cx-k*.5f,cy-1.5f*k,cx,cy-k*.42f)
                path.cubicTo(cx+k*.5f,cy-1.5f*k,cx+2*k,cy-k*.4f,cx,cy+k)
            } else for(j in 0..7) {
                val l=if(j%2==0) k else .33f*k
                val b=a+j*.7854f+u*2
                val px=cx+l*cos(b)
                val py=cy+l*sin(b)
                if(j==0) path.moveTo(px,py) else path.lineTo(px,py)
            }
            path.close()
            drawPath(path,color)
            if(hit && u<.48f) drawLine(color,Offset(cx,cy),Offset(cx+k*cos(a)*1.8f,cy+k*sin(a)*1.8f),k*.24f,StrokeCap.Round)
        }
    }
}
