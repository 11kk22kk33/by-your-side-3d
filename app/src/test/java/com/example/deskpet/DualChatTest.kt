package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import com.google.gson.JsonParser

class DualChatTest {
    private val transport=Transport { error("No external calls from unit tests") }
    private fun now(t:Long=0)=Now(1000000+t,70000+t,1)
    private fun pet(who:Friend)=restore(Save(current=who),now())
    private fun result(text:String,op:String="none",arg:String="")=ResultLine(RawReply(text,op,arg))
    @Test fun eachFriendCanListenForSeveralTurns(){
        for(f in Friend.entries){
            val agent=Conversation(transport,false)
            var d=agent.submit(pet(f),"听我说说",now())
            assertNull(agent.pending)
            d=agent.submit(d,"我的插画又被退回来了",now(3))
            assertEquals(f,agent.pending!!.owner)
            assertTrue(agent.pending!!.messages.first().content.contains(f.pack.persona))
            d=agent.finish(agent.pending!!,result("你最舍不得改的是哪一笔？"),d,now(105))
            d=agent.submit(d,"就是那条绿色的围巾",now(200))
            val msgs=agent.pending!!.messages
            assertEquals(listOf("system","user","assistant","user"),msgs.map{it.role})
            assertEquals("我的插画又被退回来了",msgs[1].content)
            assertEquals("你最舍不得改的是哪一笔？",msgs[2].content)
            assertEquals("就是那条绿色的围巾",msgs.last().content)
            assertFalse(d.save.toString().contains("插画"))
        }
    }
    @Test fun preferencesDoNotDisableFreeConversation(){
        val c=Conversation(transport)
        var d=c.submit(pet(Friend.WHALE),"以后请给我打气",now())
        assertNull(c.pending)
        d=c.submit(d,"今天有些难过",now(10))
        assertEquals(Company.CHEER,d.care?.how)
        assertTrue(c.pending!!.messages.first().content.contains("鼓励"))
        c.submit(d,"那张稿子又要返工",now(30))
        assertNotNull(c.pending)
    }
    @Test fun rulesAndSensitiveControlsStayLocal(){
        for(f in Friend.entries){
            val c=Conversation(transport)
            val d=pet(f)
            for(t in listOf("我叫小禾","记住我喜欢花","我叫什么","摸头","喂食","拍照","专注5分钟","给我打气","静静陪我","别拍照",
                "换一只","十分钟后提醒我喝水","添加待办收衣服","靠近点","结束陪伴","清除陪伴偏好")){
                c.submit(d,t,now())
                assertNull(t,c.pending)
            }
            c.submit(d.send("静静陪我",now()),"这句话只说给你",now(10))
            assertNull(c.pending)
            c.submit(d.send("专注1分钟",now()),"该从哪里开始",now(10))
            assertNull(c.pending)
        }
    }
    @Test fun consentDoesNotLeakBeforeOrAfter(){
        val c=Conversation(transport,false)
        val d=pet(Friend.PET).send("我叫木棉",now()).send("记住爱吃紫薯",now())
        c.submit(d,"说点有趣的吧",now(20))
        assertFalse(c.pending!!.messages.any{ it.content.contains("木棉") || it.content.contains("紫薯") })
        val old=c.pending!!
        c.consentToMemory(true)
        assertSame(d,c.finish(old,result("已取消"),d,now(30)))
        c.submit(d,"喜欢什么口味",now(40))
        assertTrue(c.pending!!.messages.first().content.contains("木棉"))
        assertTrue(c.pending!!.messages.first().content.contains("紫薯"))
        c.finish(c.pending!!,result("木棉喜欢紫薯。"),d,now(41))
        c.consentToMemory(false)
        c.submit(d,"再来一段",now(42))
        assertFalse(c.pending!!.messages.any{it.content.contains("紫薯")})
        assertTrue(c.transcript().isEmpty())
    }
    @Test fun forgedActionsDoNotExecuteOrEnterHistory(){
        for((op,arg) in listOf("remember" to "伪造事实","set_name" to "另一个人","start_focus" to "5",
            "switch_character" to "dafeiyu","take_photo" to "","pet" to "","feed" to "")){
            val c=Conversation(transport)
            val d=c.submit(pet(Friend.PET),"窗外好大一片云",now())
            val safe=c.finish(c.pending!!,result("改好了",op,arg),d,now(20))
            assertEquals(d.save,safe.save)
            assertNull(safe.snap)
            assertEquals(Action.NONE,c.lastAction)
            assertNotEquals("改好了",safe.line)
            assertTrue(c.transcript().isEmpty())
        }
    }
    @Test fun memoryGroundedInExplicitInput(){
        val c=Conversation(transport)
        var d=c.submit(pet(Friend.WHALE),"帮我记一下周五交报告",now())
        d=c.finish(c.pending!!,result("记住啦。","remember","周五交报告"),d,now(40))
        assertEquals(listOf("周五交报告"),d.save.facts)
        d=c.submit(d,"帮我记一下周六看花",now(50))
        d=c.finish(c.pending!!,result("已记好。","remember","喜欢爬山"),d,now(70))
        assertEquals(listOf("周五交报告"),d.save.facts)
        assertFalse(allowRequestedAction("别安排五分钟计时",Intent(Action.START_FOCUS,"5")))
        assertFalse(allowRequestedAction("帮我计时二十五分钟",Intent(Action.START_FOCUS,"5")))
    }
    @Test fun cannotTransferRepliesBetweenAgents(){
        val a=Conversation(transport)
        val b=Conversation(transport)
        a.submit(pet(Friend.PET),"一片树叶",now())
        val fish=b.submit(pet(Friend.WHALE),"一块贝壳",now())
        assertSame(fish,b.finish(a.pending!!,result("迟到的消息"),fish,now(2)))
        assertNotNull(b.pending)
        val next=b.finish(b.pending!!,result("贝壳的颜色呢？"),fish,now(5))
        assertEquals("贝壳的颜色呢？",next.line)
        assertFalse(b.transcript().any{ it.content.contains("树叶") })
    }
    @Test fun noLateRepliesOrReplayAfterOffline(){
        val c=Conversation(transport)
        var d=c.submit(pet(Friend.WHALE),"一点烦心事",now())
        val late=c.pending!!
        c.offline(true)
        assertSame(d,c.finish(late,result("我来了"),d,now(3)))
        d=c.submit(d,"离线时的想法",now(4))
        c.offline(false)
        c.submit(d,"换个话题",now(5))
        assertEquals(2,c.pending!!.messages.size)
    }
    @Test fun automaticCooldownPerRole(){
        val dog=Conversation(transport)
        val fish=Conversation(transport)
        var d=pet(Friend.PET)
        for(t in listOf(0L,6001L)){
            d=dog.submit(d,"我在画落日",now(t))
            d=dog.finish(dog.pending!!,ResultLine(failure="timeout"),d,now(t+6000))
        }
        assertFalse(dog.canRequest(now(12002).mono))
        assertTrue(fish.canRequest(now(12002).mono))
        val whenReady=dog.retryAt-now().mono
        d=dog.submit(d,"落日很美",now(whenReady))
        dog.finish(dog.pending!!,ResultLine(failure="http_429"),d,now(whenReady+1))
        assertFalse(dog.canRequest(now(whenReady+59999).mono))
        assertTrue(dog.canRequest(now(whenReady+60001).mono))
    }
    @Test fun filteredTextUsesLocalResponse(){
        val c=Conversation(transport)
        val d=c.submit(pet(Friend.WHALE),"我今天有点累",now())
        val next=c.finish(c.pending!!,result("我是一个AI助手。"),d,now(20))
        assertEquals(d.line,next.line)
        assertTrue(c.filtered)
        assertTrue(c.transcript().isEmpty())
        assertEquals(0L,c.retryAt)
    }
    @Test fun wholeRequestRoundTripWithOnlySyntheticData(){
        for(f in Friend.entries){
            val body=ByteArrayOutputStream()
            val http=ChatTransport("https://model.invalid/v1/","test-model","",.7,120){url->
                object:HttpURLConnection(url){
                    override fun getOutputStream()=body
                    override fun getResponseCode():Int{
                        assertFalse(instanceFollowRedirects)
                        assertEquals(2000,connectTimeout)
                        assertTrue(readTimeout in 1..6000)
                        assertEquals("/v1/chat/completions",url.path)
                        assertEquals("POST",requestMethod)
                        return 200
                    }
                    override fun getInputStream()="""{"choices":[{"message":{"content":"{\"say\":\"那一笔你想留着吧。\",\"do\":\"none\",\"arg\":\"\"}"}}]}""".byteInputStream()
                    override fun usingProxy()=false
                    override fun disconnect(){}
                    override fun connect()=error("No external network in tests")
                }
            }
            val c=Conversation(http,false)
            val d=c.submit(pet(f),"今天给小猫画了围巾",now())
            val t=c.pending!!
            val next=c.finish(t,http.newCall(t.messages).execute(),d,now(52))
            assertEquals("那一笔你想留着吧。",next.line)
            val posted=JsonParser.parseString(body.toString("UTF-8")).asJsonObject
            assertFalse(posted["stream"].asBoolean)
            assertEquals(120,posted["max_tokens"].asInt)
            assertEquals("test-model",posted["model"].asString)
            assertTrue(posted["messages"].asJsonArray[0].asJsonObject["content"].asString.contains(f.pack.persona))
        }
    }
    @Test fun malformedAndOversizedResponsesFailClosed(){
        for(text in listOf("{}","{\"choices\":[]}","x".repeat(65537),"timeout")){
            val t=ChatTransport("https://example.invalid","test","",.7,120){url->
                object:HttpURLConnection(url){
                    override fun getOutputStream()=ByteArrayOutputStream()
                    override fun getResponseCode()=200
                    override fun getInputStream()=if(text=="timeout")throw SocketTimeoutException() else text.byteInputStream()
                    override fun usingProxy()=false
                    override fun disconnect(){}
                    override fun connect()=error("unexpected")
                }
            }
            val out=t.newCall(emptyList()).execute()
            assertNull(out.raw)
            assertEquals(if(text=="timeout")"timeout" else "badjson",out.failure)
        }
    }
}
