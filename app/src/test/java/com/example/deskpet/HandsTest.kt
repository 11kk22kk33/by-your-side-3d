package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test

class HandsTest {
    @Test fun pinchReleaseSnapAndCooldown(){
        val d=SnapDetector()
        assertFalse(d.update(.09f,0))
        assertFalse(d.update(.03f,1000))
        assertFalse(d.update(.045f,1080))
        assertTrue(d.update(.065f,1113))
        // Disarmed until the hand opens, then a cooldown before the next snap.
        assertFalse(d.update(.03f,1200))
        assertFalse(d.update(.09f,1230))
        assertFalse(d.update(.03f,1300))
        assertFalse(d.update(.065f,1333))
        assertFalse(d.update(.03f,2000))
        assertFalse(d.update(.07f,2010))
        assertFalse(d.update(.03f,2100))
        assertTrue(d.update(.065f,2133))
    }
    @Test fun slowOrLongPinchIsNotSnap(){
        val slow=SnapDetector()
        slow.update(.09f,0)
        assertFalse(slow.update(.03f,100))
        assertFalse(slow.update(.04f,300))
        assertFalse(slow.update(.07f,330))
        val long=SnapDetector()
        long.update(.09f,0)
        assertFalse(long.update(.03f,100))
        assertFalse(long.update(.03f,600))
        assertFalse(long.update(.08f,640))
        val noisy=SnapDetector()
        noisy.update(.09f,0)
        assertFalse(noisy.update(Float.NaN,10))
        assertFalse(noisy.update(.03f,20))
        assertFalse(noisy.update(Float.NaN,30))
        assertFalse(noisy.update(.07f,40))
    }
    @Test fun patDwellAndHighFiveAreSeparate(){
        val t=HandTracker()
        val far=floatArrayOf(.5f,.5f,.5f)
        val other=floatArrayOf(.6f,.6f,.6f)
        val head=floatArrayOf(0f,1.2f,0f)
        fun feed(p:FloatArray,now:Long)=t.feed(0,p,other,0f,1.2f,0f,0f,-1f,0f,false,now)
        assertNull(feed(far,0))
        assertNull(feed(head,100))
        assertEquals(HandAct.PAT,feed(head,210))
        assertNull(feed(head,320))
        // Index moves to the face front: a different gesture at a new anchor.
        val front=floatArrayOf(0f,1.18f,-.13f)
        assertNull(feed(front,1400))
        assertEquals(HandAct.HIGH,feed(front,1510))
        // A different tracker recognizes the hand in front of the body as a handshake.
        val s=HandTracker()
        fun shake(p:FloatArray,now:Long,floor:Float=0f,whale:Boolean=false)=
            s.feed(1,p,other,0f,1.2f,0f,0f,-1f,floor,whale,now)
        assertNull(shake(floatArrayOf(0f,.12f,-.16f),0))
        assertEquals(HandAct.SHAKE,shake(floatArrayOf(0f,.12f,-.16f),110))
        val w=HandTracker()
        assertNull(w.feed(0,floatArrayOf(0f,.16f,-.16f),other,0f,1.2f,0f,0f,-1f,0f,true,0))
        assertEquals(HandAct.SHAKE,w.feed(0,floatArrayOf(0f,.16f,-.16f),other,0f,1.2f,0f,0f,-1f,0f,true,110))
    }
    @Test fun trackerSnapUsesThumbAndIndex(){
        val t=HandTracker()
        fun tips(index:FloatArray,thumb:FloatArray,now:Long)=
            t.feed(0,index,thumb,0f,1.2f,0f,0f,-1f,0f,false,now)
        assertNull(tips(floatArrayOf(.03f,1.2f,0f),floatArrayOf(.03f,1.2f,.09f),0))
        assertNull(tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.03f),100))
        assertNull(tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.05f),180))
        assertEquals(HandAct.SNAP,tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.065f),213))
        assertNull(tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.09f),240))
        t.reset()
        assertNull(tips(floatArrayOf(.03f,1.2f,0f),floatArrayOf(.03f,1.2f,.09f),3000))
        assertNull(tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.03f),3100))
        assertEquals(HandAct.SNAP,tips(floatArrayOf(0f,1.2f,0f),floatArrayOf(0f,1.2f,.065f),3133))
    }
}
