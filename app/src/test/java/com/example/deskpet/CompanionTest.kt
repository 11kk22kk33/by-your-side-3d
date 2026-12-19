package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class CompanionTest {
    private val n=Now(2000000,38000,1)
    private fun at(ms:Long)=Now(n.wall+ms,n.mono+ms,1)
    private fun open()=restore(Save(),n)
    private fun round(d:Desk):Desk {
        val out=ByteArrayOutputStream()
        Codec.write(d.save,out)
        val read=Codec.read(out.toByteArray().inputStream())
        assertEquals(d.save,read)
        return restore(read,n)
    }
    @Test fun distinctFriendsRememberChoicesButNotRawVent(){
        var d=round(open()).send("我叫小禾",n).send("记住我喜欢红茶",n)
        d=d.send("以后我累了请安静陪我",n).send("今天有点累，工作里有个秘密",n)
        assertTrue(d.care!!.quiet)
        assertEquals(listOf("我喜欢红茶"),d.save.facts)
        assertFalse(d.save.toString().contains("秘密"))
        d=d.send("叫大肥鱼出来",n)
        assertEquals(Friend.WHALE,d.f)
        assertNull(d.care);assertNull(d.p.preference)
        assertEquals(55.0,d.p.dims[1],.001)
        assertEquals(50,d.p.trust)
        assertFalse(prompt(d,"最近").contains("安静陪我"))
        assertEquals("小禾",d.send("我叫什么",n).line)
        assertEquals("我喜欢红茶",d.send("你记得吗",n).line)
        d=round(d.send("记住，下次请给我打气",n))
        assertEquals(Friend.WHALE,d.f)
        assertEquals(Company.CHEER,d.send("今天有点累",n).care!!.how)
        d=d.send("换回柴犬",n)
        assertTrue(round(d).send("今天有点累",n).care!!.quiet)
        assertEquals(Company.QUIET,d.p.preference)
        assertFalse(memoryBlock(d,"偏好").contains("给我打气"))
        d=round(d.send("忘掉陪伴偏好",n))
        assertNull(d.p.preference)
        assertEquals(Company.CHEER,d.send("换一只",n).p.preference)
    }
    @Test fun temporaryPreferenceAndSilence(){
        var d=open().send("今天我不想说话",n)
        assertTrue(d.care!!.quiet)
        assertNull(d.p.preference)
        d=d.advance(at(900000))
        assertTrue(d.care!!.quiet)
        assertEquals("",d.line)
        assertNull(round(d).care)
        assertEquals(Company.LISTEN,d.send("听我说说",at(910000)).care!!.how)
        assertNull(d.send("结束陪伴",at(910000)).care)
    }
    @Test fun supportWithoutPenaltyOrTimer(){
        var d=open().send("我真没用",n)
        assertEquals(50,d.p.trust)
        assertEquals(Feeling.DOUBT,d.care!!.feeling)
        val answer=d.line
        d=d.send("又要重做",at(1000))
        assertNotEquals(answer,d.line)
        assertTrue(d.line.contains("反复"))
        d=d.send("嗯",at(2000))
        assertEquals(50,d.p.trust)
        d=d.send("好多了",at(3000));assertNull(d.care)
        assertNull(d.save.active)
        d=d.send("今天有点累，但还想再撑一会儿",at(4000))
        assertEquals(Feeling.TIRED,d.care!!.feeling)
        assertTrue(d.send("陪我收尾",at(4600)).line.contains("看一会儿时间"))
        assertNull(d.save.active)
    }
    @Test fun timedTaskCannotBeSwitchedOrStolen(){
        val d=open().send("以后请听我说",n).send("换角色",n).send("专注1分钟",n)
        assertEquals(Friend.WHALE,d.f)
        for(line in listOf("换一只","叫柴犬出来","你是谁","我很累","以后请给我打气")){
            assertEquals(d.save,d.send(line,at(700)).save)
        }
        assertEquals(Action.NONE,validate(RawReply("","switch_character","shiba"),d,at(600),"").intent.action)
        val done=d.advance(at(60000))
        assertEquals(1,done.p.count)
        assertEquals(0,done.save.pets.getValue(Friend.PET).count)
        assertEquals(Company.LISTEN,done.send("换回搭子",at(60001)).p.preference)
    }
    @Test fun choiceSurvivesLongFocusHistory(){
        var d=open().send("以后请给我打气",n)
        repeat(10){ i-> d=d.send("专注1分钟",at(i*70000L)).advance(at(i*70000L+61000L)) }
        assertEquals(5,d.p.impressions.size)
        assertEquals(Company.CHEER,round(d).p.preference)
    }
    @Test fun permitOnlyKnownTargetsAndDropStaleTurns(){
        val d=open()
        assertEquals(Action.NONE,route("不要换一只").action)
        assertEquals(Action.NONE,route("我说的是大肥鱼").action)
        for(arg in listOf("","三号","shiba","5","../dog"))assertEquals(Action.NONE,
            validate(RawReply("","switch_character",arg),d,n,"").intent.action)
        val switched=d.applyReply(validate(RawReply("旧角色台词","switch_character","dafeiyu"),d,n,""),n)
        assertEquals(Friend.WHALE,switched.f)
        assertEquals(Friend.WHALE.pack.arrival,switched.line)
        val a=Conversation(Transport { error("no real calls") })
        val original=a.submit(d,"一段私密的话",n)
        val turn=a.pending!!
        a.finish(turn,ResultLine(RawReply("好的","none","")),original,at(50))
        a.submit(original,"聊天",at(60))
        val late=a.pending!!
        assertEquals(switched,a.finish(late,ResultLine(RawReply("迟到","feed","")),switched,at(70)))
        a.submit(switched,"聊聊天",at(80))
        assertFalse(a.pending!!.messages.any { it.content.contains("一段私密的话") })
    }
    @Test fun explicitNameAndLineDiversity(){
        val pet=open()
        val fish=pet.send("换大肥鱼",n)
        assertEquals("红白柴犬",pet.f.pack.display)
        assertTrue(pet.send("你是谁",n).line.contains("柴犬"))
        assertTrue(fish.send("你是谁",n).line.contains("大肥鱼"))
        for(m in Mood.entries) assertNotEquals(pet.f.line(m),fish.f.line(m))
        for(t in listOf("我好难过","今天有点累","我今天很开心","想家了","我好紧张","听我说说","好孤单","好烦","给我打气")){
            val a=pet.send(t,n);val b=fish.send(t,n)
            assertNotNull(t,a.care);assertNotNull(t,b.care)
            assertNotEquals(t,a.line,b.line)
            assertTrue(a.line.length<=60 && b.line.length<=60)
        }
    }
    @Test fun quietStaysQuietAndCancellationIsNotRejection(){
        val d=open().send("以后我累的时候就静静陪我",n).send("好累",at(800))
        val silent=d.advance(at(6200)).send("又要重做",at(6700))
        assertEquals("",silent.line)
        assertTrue(silent.care!!.quiet)
        val again=silent.send("听我说说",at(9000))
        assertFalse(again.care!!.quiet)
        assertEquals(Company.QUIET,again.p.preference)
        val focus=again.send("专注1分钟",at(15000))
        assertNull(focus.care)
        assertEquals(focus.p.trust,focus.send("结束专注",at(17000)).p.trust)
    }
    @Test fun preferenceNotInFactsOrOtherHistory(){
        val d=open().send("记住，以后请听我说说",n)
        assertTrue(d.save.facts.isEmpty())
        val next=d.send("不要记住我喜欢安静陪我",n)
        assertEquals(Company.LISTEN,next.p.preference)
        val fish=next.send("切换到大肥鱼",n)
        assertEquals(Friend.WHALE,fish.f)
        assertTrue(fish.save.facts.isEmpty())
        assertNull(fish.p.preference)
        assertFalse(prompt(fish,"你好").contains("陪伴偏好·听我说"))
    }
}
