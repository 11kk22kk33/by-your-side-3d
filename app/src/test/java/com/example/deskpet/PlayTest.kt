package com.example.deskpet
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PlayTest {
    @Test fun bumpAndRecoil() {
        val p=Play()
        p.order(Order.VISIT,false)
        repeat(70){p.step(.02f,false)}
        assertEquals(1,p.hits)
        assertTrue(hypot(p.x-p.bx,p.z-p.bz)>p.radius+.025f)
        repeat(3000){p.step(.02f,false)}
        assertEquals(1,p.hits)
    }
    @Test fun sleepBeforePlay() {
        val p=Play()
        p.order(Order.VISIT,false)
        p.order(Order.SLEEP,false)
        p.order(Order.VISIT,false)
        assertFalse(p.visit)
        p.grab()
        p.drag(1f,0f,-.043f,false)
        p.drop()
        assertTrue(hypot(p.x-p.bx,p.z-p.bz)>p.radius+.015f)
        assertEquals(0,p.hits)
        p.order(Order.WAKE,false)
        p.order(Order.VISIT,false)
        repeat(100){p.step(.015f,false)}
        assertEquals(1,p.hits)
    }
    @Test fun quietOverridesVisit() {
        val p=Play()
        p.order(Order.VISIT,false)
        repeat(300){p.step(.033f,true)}
        p.order(Order.VISIT,true)
        assertEquals(-.091f,p.x,0f)
        assertFalse(p.walking)
        assertEquals(0,p.hits)
    }
    @Test fun manualOverride() {
        val p=Play()
        p.order(Order.VISIT,false)
        p.grab()
        p.drag(-2f,1f,2f,false)
        p.drop()
        repeat(100){p.step(.033f,false)}
        assertEquals(-p.span,p.x,.0001f)
        assertEquals(p.depth,p.z,.0001f)
        assertEquals(.04f,p.y,0f)
        repeat(100){p.step(.033f,false)}
        assertTrue(p.x> -p.span && p.z<p.depth)
    }
    @Test fun summon() {
        val p=Play()
        p.order(Order.COME,false)
        repeat(100){p.step(.02f,false)}
        assertEquals(p.depth,p.z,.003f)
        assertFalse(p.walking)
    }
    @Test fun continuousDrag() {
        val p=Play()
        p.order(Order.VISIT,false)
        p.grab()
        repeat(10){p.drag(1f,0f,0f,false); p.step(.02f,false)}
        assertEquals(1,p.hits)
        assertTrue(p.x<p.bx)
    }
    @Test fun phrases() {
        assertEquals(Order.SLEEP,spatialOrder("别再撞了！"))
        assertEquals(Order.WAKE,spatialOrder("小熊醒了"))
        assertEquals(Order.VISIT,spatialOrder("去找小熊吧"))
        assertNull(spatialOrder("我不想去找小熊"))
    }

    @Test fun planOnlyOnSuccess() {
        val plan=PromisePlan()
        assertEquals(1,plannedMinutes("陪我专注1分钟，结束后去找小熊"))
        assertNull(plannedMinutes("不想专注1分钟，结束后去找小熊"))
        val n=Now(1000000,1000,1)
        val d=restore(Save(),n).send("专注1分钟",n)
        val session=d.save.active!!
        plan.schedule(session)
        val done=d.advance(n.copy(mono=62000))
        assertEquals(Order.VISIT,plan.finish(done.save,false))
        assertNull(plan.finish(done.save,false))
        plan.schedule(session)
        assertNull(plan.finish(done.save,true))
        plan.schedule(session)
        assertNull(plan.finish(d.send("结束专注",n.copy(mono=2000)).save,false))
        plan.schedule(session)
        plan.cancel()
        assertNull(plan.finish(done.save,false))
    }
}
