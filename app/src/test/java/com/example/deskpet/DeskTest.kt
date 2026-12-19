package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class DeskTest {
    private fun at(ms:Long=0)=Now(1000000L+ms,1000L+ms,5)
    private fun fresh()=restore(Save(),at())
    private fun bytes(s:Save)=ByteArrayOutputStream().also { Codec.write(s,it) }.toByteArray()
    private fun round(s:Save)=Codec.read(bytes(s).inputStream())

    @Test fun namesAndMemory() {
        val d=fresh().send("我叫小禾",at()).send("记住我喜欢茶",at())
        assertEquals("小禾",d.send("我叫什么？",at()).line)
        assertEquals("我喜欢茶",d.send("你记得吗",at()).line)
        assertEquals(d.save,round(d.save))
        assertEquals(2,rememberFact(d.save.facts,"我不喜欢茶").size)
        assertEquals(1,rememberFact(d.save.facts,"我喜欢茶。").size)
    }
    @Test fun routing() {
        for(t in listOf("别结束专注","不要拍照","别喂我","别换一只")) assertEquals(Action.NONE,route(t).action)
        assertEquals("25",route("陪我专注二十五分钟").arg)
        assertEquals("5",route("专心五分钟").arg)
        assertNull(fresh().send("专注两分钟",at()).save.active)
    }
    @Test fun sessionRestarts() {
        val d=fresh().send("陪我专注一分钟",at())
        assertEquals(Mood.FOCUSING,d.mood)
        assertEquals(d.save,d.send("喂食",at(500)).save)
        assertEquals(1L,d.save.active!!.remaining(at(59999).copy(wall=0)))
        val done=restore(round(d.save),at(60000).copy(boot=6,mono=0))
        assertEquals(1,done.p.count)
        assertEquals("done",done.p.ledger.last().result)
        assertEquals(Mood.CELEBRATE,done.mood)
        assertEquals(1,restore(round(done.save),at(90000)).p.count)
    }
    @Test fun abort() {
        val d=fresh().send("专注",at()).send("结束专注",at(1000))
        assertNull(d.save.active)
        assertEquals("aborted",d.p.ledger.last().result)
        assertEquals(0,d.p.count)
        assertEquals(Mood.SAD,d.mood)
    }
    @Test fun petAndFeed() {
        val d=fresh().send("摸摸",at())
        assertEquals(d,d.send("摸摸",at(400)))
        val e=d.send("摸头",at(1500)).send("摸头",at(3000))
        assertEquals(Mood.CURIOUS,e.mood)
        val fed=e.send("喂食",at(3300)).send("喂食",at(3400))
        assertEquals(85.0,fed.p.satiety,0.001)
    }
    @Test fun album() {
        var d=fresh()
        for(i in 0..11) {
            val t=i*6100L
            val pose=d.send("茄子",at(t))
            assertNotNull(pose.snap)
            assertEquals(pose.save,pose.send("专注",at(t+2999)).save)
            d=pose.advance(at(t+3000))
            assertNull(d.send("拍照",at(t+3100)).snap)
        }
        assertEquals(9,round(d.save).cards.size)
    }
    @Test fun reunionAndDecay() {
        val p=fresh().p.change(joy=20)
        assertEquals(60.0,p.age(at(28800000).wall,true).dims[1],.0001)
        assertEquals(Mood.MISS_YOU,restore(fresh().save,at(7200000)).mood)
        assertEquals(Mood.HUNGRY,restore(fresh().save,at(28800000)).mood)
    }
    @Test fun casualSpeech() {
        assertEquals("小禾",route("我叫小禾记住哦").arg)
        assertEquals(Action.NONE,route("我叫什么来着").action)
        assertEquals(Action.GET_STATUS,route("专注了几次").action)
        assertEquals("5",route("专注5").arg)
        assertNull(fresh().send("专注8",at()).save.active)
    }
    @Test fun integrity() {
        val s=fresh().save
        val raw=bytes(s)
        for(b in listOf(raw+1.toByte(),raw.copyOf(raw.size-1),bytes(s.copy(active=Session(1,Friend.PET,1,at()))))) {
            assertTrue(runCatching { Codec.read(b.inputStream()) }.isFailure)
        }
    }
    @Test fun growth() {
        var d=fresh()
        repeat(10) {
            d=d.send("专注1分钟",at(it*66000L)).advance(at(it*66000L+60000))
        }
        assertEquals("成体",d.p.stage)
        assertEquals(8,d.p.ledger.size)
        assertEquals(5,d.p.impressions.size)
        assertEquals(10,d.p.count)
    }
}

