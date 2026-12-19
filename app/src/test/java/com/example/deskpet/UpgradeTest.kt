package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test

class UpgradeTest {
    @Test fun enabledAfterBindingUnlessManuallyOff() {
        assertFalse(chatEnabled(false))
        assertFalse(chatEnabled(false,true))
        assertTrue(chatEnabled(true))
        assertFalse(chatEnabled(true,false))
    }

    @Test fun visibleToyIsRequiredForImpact() {
        val p=Play()
        p.grab()
        p.drag(.43f,0f,-.043f,false)
        assertFalse(p.toy)
        assertEquals(0,p.hits)
        assertTrue(p.x>p.bx)
        p.drop()
        p.order(Order.VISIT,false)
        assertTrue(p.toy)
        assertTrue(p.bx<0f)
        repeat(100){p.step(.033f,false)}
        assertEquals(1,p.hits)
        repeat(180){p.step(.033f,false)}
        assertFalse(p.toy)
        assertEquals(0f,p.impact,0f)
    }

    @Test fun userCanDismissToyMidApproach() {
        val p=Play()
        p.order(Order.VISIT,false)
        p.hideToy()
        assertFalse(p.walking || p.visit || p.toy)
        repeat(1200){p.step(.033f,false)}
        assertEquals(0,p.hits)
    }

    @Test fun draggedAndAutonomousReachScalesWithWindow(){
        val p=Play()
        p.resize(1220f,532f)
        assertTrue(p.span>.44f && p.depth>.32f)
        var right=false
        var left=false
        var near=false
        var far=false
        repeat(1900){
            p.step(.033f,false)
            right=right || p.x>.35f
            left=left || p.x<-.35f
            near=near || p.z>.25f
            far=far || p.z<-.25f
        }
        assertTrue(right && left && near && far)
        p.resize(1740f,810f)
        p.grab()
        p.drag(1.1f,0f,2f,false)
        assertTrue(p.x>.65f && p.z>.48f)
        p.resize(900f,440f)
        assertTrue(p.x<=p.span && p.z<=p.depth)
    }

    @Test fun visibilityIsExclusiveOnTurnover(){
        val live=mutableSetOf<Any>()
        val p=Presence<Any>{pet,on->
            if(on)live.add(pet) else live.remove(pet)
            assertTrue(live.size<=1)
        }
        val desk=Any()
        val floor=Any()
        val another=Any()
        p.attach(desk,false)
        p.attach(floor,true)
        assertSame(desk,p.visible)
        p.ready(floor,true)
        assertSame(floor,p.visible)
        p.attach(another,true)
        p.ready(another,true)
        p.ready(floor,false)
        p.detach(floor)
        assertSame(another,p.visible)
        p.ready(another,false)
        assertSame(desk,p.visible)
        p.detach(another)
        p.detach(desk)
        assertTrue(live.isEmpty())
    }

    @Test fun trackingLossHasShortBoundedGrace(){
        val gate=TrackingGrace()
        assertFalse(gate.keep(0,false))
        assertTrue(gate.keep(50,true))
        assertTrue(gate.keep(950,false))
        assertFalse(gate.keep(1250,false))
        assertTrue(gate.keep(1500,true))
    }

    @Test fun nearBackWallFallsBackToSide() {
        val follow=Follow()
        val floor=FloorPatch("edge",GroundPoint(0f,0f),0f,GroundPoint(1f,0f),6f,4f)
        val head=GroundPoint(0f,1.8f)
        repeat(5){follow.tick(.03f,head,1.55f,GroundPoint(0f,-1f),listOf(floor))}
        val point=checkNotNull(follow.position)
        assertTrue(floor.contains(point,.14f) && (head-point).length()>.43f)
        repeat(60){follow.tick(.03f,head,1.55f,GroundPoint(1f,0f),listOf(floor))}
        assertEquals(point,follow.position)
    }

    @Test fun stopAndTimeoutInvalidateSpeechCallbacks(){
        val w=VoiceWindow()
        val old=w.begin(90000)
        assertTrue(w.valid(old,50000))
        w.stop()
        assertFalse(w.valid(old,50001))
        val active=w.begin(120000)
        assertFalse(w.valid(old,50001))
        assertTrue(w.valid(active,119999))
        assertFalse(w.valid(active,120000))
    }

    @Test fun offlineChineseTokensReachExistingRoutes(){
        assertEquals(Action.SWITCH_CHARACTER,route(dictated("换 一 只")).action)
        assertEquals(Action.FEED,route(dictated(" 喂 一 口 ")).action)
        assertEquals(Intent(Action.START_FOCUS,"25"),route(dictated("专注 二十 五 分钟")))
        assertEquals("hello world",dictated("hello world"))
        assertNull(spatialOrder(dictated("不要 去 找 小熊")))
    }

    @Test fun localTricksDoNotMatchNegations(){
        assertNull(trickCommand("先不要握手"))
        assertNull(trickCommand("转圈是什么意思"))
        assertEquals(Trick.SHAKE,trickCommand("请和我握个手吧"))
        assertEquals(Trick.HIGH,trickCommand("击掌"))
        assertEquals(Trick.NOD,trickCommand("点点头！"))
        assertEquals(Trick.SPIN,trickCommand("转一圈"))
    }

    @Test fun gesturesHaveCleanEnds(){
        for(move in Trick.entries){
            assertEquals(0f,move.pose(0)!!.strength,0f)
            assertEquals(1f,move.pose(move.ms/2)!!.strength,0f)
            assertNull(move.pose(move.ms))
            assertEquals(if(move==Trick.SPIN)180f else 0f,move.pose(move.ms/2)!!.turn,.01f)
        }
    }
    @Test fun handOnlyFiresOnceUntilWithdrawn(){
        val gate=HandContact()
        assertFalse(gate.approach(.08f,40L))
        assertTrue(gate.approach(.08f,160L))
        assertFalse(gate.approach(.06f,2500L))
        assertFalse(gate.approach(.30f,2800L))
        assertFalse(gate.approach(.09f,2900L))
        assertTrue(gate.approach(.09f,3100L))
    }
}
