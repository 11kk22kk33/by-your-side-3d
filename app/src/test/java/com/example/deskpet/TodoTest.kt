package com.example.deskpet

import org.junit.Test
import org.junit.Assert.*
import java.time.*

class TodoTest {
    private val tz=ZoneId.of("Asia/Shanghai")
    private fun at(day:Int,h:Int,m:Int)=ZonedDateTime.of(2026,12,day,h,m,0,0,tz).toInstant().toEpochMilli()
    private val now=at(19,14,31)
    private fun parse(s:String)=parseTodo(s,now,tz)
    @Test fun relativeSpeechAndText(){
        assertEquals(TodoOrder.Add("喝水",at(19,14,41)),parse("请十分钟后提醒我喝水。"))
        assertEquals(TodoOrder.Add("休息",at(19,15,1)),parse("提醒我半小时后休息"))
        assertEquals(TodoOrder.Add("洗衣服",at(19,16,31)),parse("两小时后提醒我洗衣服"))
        assertEquals(TodoOrder.Add("站起来",at(19,14,56)),parse("提醒我二十五分钟后站起来"))
    }
    @Test fun calendarTimesAreLocal(){
        assertEquals(TodoOrder.Add("开会",at(20,15,0)),parse("明天下午三点提醒我开会"))
        assertEquals(TodoOrder.Add("记录",at(20,15,0)),parse("添加待办明天 15:00 记录"))
        assertEquals(TodoOrder.Add("练琴",at(19,21,30)),parse("提醒我晚上九点半练琴"))
        assertEquals(TodoOrder.Add("散步",at(20,8,5)),parse("提醒我八点零五分散步"))
        assertEquals(TodoOrder.Add("回家",at(21,18,5)),parse("后天18：05提醒我回家"))
    }
    @Test fun rejectMissingOrImpossibleTime(){
        for(s in listOf("今天上午八点提醒我出门","0分钟后提醒我洗澡","三十一天后提醒我来","提醒我明天开会",
            "提醒我喝水","提醒我25:00吃饭","25:95提醒我开会","提醒我明天九点","添加待办   "))
            assertEquals(s,TodoOrder.Invalid,parse(s))
    }
    @Test fun noCommandOnOrdinaryConversation(){
        for(s in listOf("不想说话","今天有点累","帮我换一只","别提醒我","不要十分钟后提醒我去睡觉","专注1分钟","我记得你提醒我过"))
            assertNull(s,parse(s))
    }
    @Test fun untimedAndQueries(){
        assertEquals(TodoOrder.Add("收衣服",0),parse("新增待办，收衣服"))
        assertEquals(TodoOrder.ListOpen,parse("查看待办？"))
        assertEquals(TodoOrder.Finish("喝水"),parse("完成待办喝水"))
    }
    @Test fun noDoubleAlarmAcrossRestarts(){
        val b=TaskBoard()
        b.add("later",now+200,now)
        b.add("first",now+100,now)
        assertEquals(now+100,b.next())
        assertTrue(b.claim(now).isEmpty())
        assertEquals(listOf("first"),b.claim(now+100).map{it.title})
        val fresh=TaskBoard(b.ordered())
        assertEquals(now+200,fresh.next())
        assertEquals(listOf("later"),fresh.claim(now+300).map{it.title})
        assertTrue(fresh.claim(now+400).isEmpty())
        assertNull(fresh.next())
    }
    @Test fun snoozeCompleteRestoreDelete(){
        val b=TaskBoard()
        val t=b.add("喝水",now,now)!!
        assertEquals(1,b.claim(now).size)
        b.update(t.id){it.copy(due=now+600000,notified=false)}
        assertEquals(now+600000,b.next())
        b.update(t.id){it.copy(done=true)}
        assertNull(b.next())
        assertTrue(b.claim(now+600000).isEmpty())
        b.update(t.id){it.copy(done=false)}
        assertEquals(1,b.claim(now+600001).size)
        b.remove(t.id)
        assertTrue(b.rows.isEmpty())
    }
    @Test fun stableIdsDedupeAndOrder(){
        val b=TaskBoard()
        val a=b.add(" 散步 ",0,now)!!
        assertNull(b.add("散步",0,now))
        val v=b.add("散步",now+6000,now)!!
        assertNotEquals(a.id,v.id)
        assertEquals(listOf(v,a),b.ordered())
        assertEquals(listOf(v),b.claim(now+6000))
        assertTrue(b.claim(now+6000000).isEmpty())
    }
    @Test fun cannotOverflowBoard(){
        val b=TaskBoard()
        for(i in 1..80)assertNotNull(b.add(i.toString(),0,now))
        assertNull(b.add("多余",0,now))
        assertEquals(80,b.rows.map{it.id}.distinct().size)
    }
    @Test fun bothDirectionsAndPanelButtons(){
        val n=Now(now,1000,1)
        val dog=restore(Save(),n)
        val fish=dog.send("换成大肥鱼",n)
        assertEquals(Friend.WHALE,fish.f)
        assertEquals(Friend.PET,fish.send("换成红白柴犬",n).f)
        for(d in listOf(dog,fish)){
            for(style in Company.entries){
                val live=d.send(style.request,n)
                assertEquals(style,live.care?.how)
                assertEquals(style,live.send("以后请"+style.request,n).p.preference)
            }
            for(line in listOf("我有点累","我有点紧张","今天有点难过","我很孤单","我有点心烦","我有个好消息"))
                assertNotNull(line,d.send(line,n).care)
        }
    }
}
