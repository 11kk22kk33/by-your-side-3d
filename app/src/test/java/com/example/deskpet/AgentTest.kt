package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.io.ByteArrayOutputStream

class AgentTest {
    private fun at(ms:Long=0)=Now(1000000L+ms,10000L+ms,1)
    private fun desk()=restore(Save(),at())
    private fun accept(raw:RawReply,d:Desk=desk(),ms:Long=0)=validate(raw,d,at(ms),"再说说看。")
    private fun valid(op:String,arg:String="")=accept(RawReply("好呀",op,arg)).intent.action
    private val ok=ResultLine(RawReply("真想坐你旁边。","none",""))
    private val fake=Transport { object:Call {
        override fun execute()=ok
        override fun cancel() {}
    } }

    @Test fun strictJson() {
        val text="""{"say":"好呀","do":"pet"}"""
        val fenced="```json\n$text\n```"
        assertEquals(RawReply("好呀","pet",""),parseReply("  $fenced "))
        assertEquals("none",parseReply("""{"say":"嗯"}""")!!.op)
        for(bad in listOf("","null","{}","[]","[$text]","$text$text","回复$text","$text!", "{'say':'x'}",
            """{"do":"pet"}""","""{"say":"嗯","say":"嘿"}""","""{"say":"好","extra":0}""",
            """{"say":1}""","""{"say":"好","do":null}""","""{"say":"好","arg":[]}"""))
            assertNull(bad,parseReply(bad))
        assertEquals("你说\"好\"\n嗯",parseReply("""{"say":"你说\"好\"\n嗯"}""")!!.say)
    }
    @Test fun operations() {
        assertEquals(10,Action.entries.size)
        for(action in Action.entries) {
            val d=if(action==Action.STOP_FOCUS) desk().send("专注",at()) else desk()
            assertEquals(action,accept(RawReply("好",action.name.lowercase(),if(action==Action.SWITCH_CHARACTER)"dafeiyu" else "5"),d).intent.action)
        }
        for(op in listOf("switch_character","clear","play","write_file")) assertEquals(Action.NONE,valid(op))
    }
    @Test fun parameters() {
        for(value in listOf("1","5","25","10","0","-1","1.5")) {
            for(v in listOf(value,"\"$value\"")) {
                val r=parseReply("""{"say":"好","do":"start_focus","arg":$v}""")!!
                assertEquals(value in listOf("1","5","25"),accept(r).intent.action==Action.START_FOCUS)
            }
        }
        for((op,size) in listOf("set_name" to 12,"remember" to 30)) {
            assertNotEquals(Action.NONE,valid(op,"好".repeat(size)))
            for(v in listOf(""," ","好".repeat(size+1))) assertEquals(Action.NONE,valid(op,v))
        }
        assertEquals("",accept(RawReply("好","pet","abc")).intent.arg)
    }
    @Test fun dialogueFilter() {
        assertEquals("别难过啦 我在呢",cleanSay("（歪头）**别难过啦**\n- 我在呢"))
        assertEquals("嗯",cleanSay("(挪动)【点头】*开心*嗯"))
        assertEquals("好。嗯！",cleanSay("好。嗯！尾巴。"))
        for(t in listOf("AI","模型","助手","程序","接口","人工智能","TOKEN","我可以帮你","DeepSeek","开心值 85","信任 60","78 分","（点头）","   ")) {
            assertEquals("",cleanSay(t))
            assertEquals("再说说看。",accept(RawReply(t,"none","")).say)
        }
        assertEquals("好。",cleanSay("好。"+"嗯".repeat(63)))
        assertEquals(60,cleanSay("啊".repeat(80)).length)
        assertEquals("先歇一会儿。",cleanSay("先歇一会儿。"))
    }
    @Test fun contextBudget() {
        val s=desk().save.copy(name="小禾",facts=listOf("我喜欢红茶","我不喜欢红茶")+(1..6).map { "最近的事$it" })
        val d=desk().copy(save=s)
        val memory=memoryBlock(d,"我喜欢红茶")
        assertTrue(memory.contains("我喜欢红茶"))
        assertFalse(memory.contains("我不喜欢红茶"))
        assertTrue(prompt(d,"我喜欢红茶","哈".repeat(2500)).endsWith(memory))
        val long=d.copy(save=s.copy(facts=(1..20).map { "长".repeat(119)+it }))
        assertTrue(memoryBlock(long,"今天").length<=400)
        assertTrue(prompt(long,"今天").length<=1400)
        assertTrue(memoryBlock(long,"今天").contains("小禾"))
        assertFalse(emotionBlock(d).any(Char::isDigit))
        val history=historyWindow((1..20).map { Message("user","字".repeat(95)+it) })
        assertTrue(history.size<=8 && history.sumOf { it.content.length }<=600)
        assertTrue(history.last().content.endsWith("20"))
    }
    @Test fun rulesAndOffline() {
        val a=Conversation(null)
        var d=a.submit(desk(),"今天有点累，但还想再撑一会儿",at())
        assertTrue(d.line.contains("歇会"))
        assertNull(a.pending)
        val c=Conversation(fake)
        c.offline(true)
        d=c.submit(d,"聊聊天吧",at())
        assertNull(c.pending)
        c.offline(false)
        for(t in listOf("我叫小禾","你还记得吗","别拍照","喂食","专注1分钟","陪我说话","摸摸","停止专注")) {
            d=c.submit(d,t,at())
            assertNull(c.pending)
        }
    }
    @Test fun circuitBreaker() {
        val a=Conversation(fake)
        var d=desk()
        for(i in 0L..1L) {
            d=a.submit(d,"今天写文章",at(i))
            d=a.finish(a.pending!!,ResultLine(),d,at(i))
        }
        assertFalse(a.canRequest(at(60000).mono))
        d=a.submit(d,"早安",at(60000))
        assertNull(a.pending)
        d=a.submit(d,"早安",at(60001))
        val turn=a.pending!!
        val reply=fake.newCall(turn.messages).execute()
        d=a.finish(turn,reply,d,at(60002))
        assertEquals(0L,a.retryAt)
        assertEquals(ok.raw!!.say,d.line)
    }
    @Test fun staleAndOnce() {
        val a=Conversation(fake)
        var d=a.submit(desk(),"真棒",at())
        assertEquals(56.0,d.p.dims[1],0.0)
        d=a.finish(a.pending!!,ResultLine(RawReply("我喜欢你","none","")),d,at(1))
        assertEquals(56.0,d.p.dims[1],0.0)
        d=a.submit(d,"再聊一会",at(2))
        val stale=a.pending!!
        d=a.submit(d,"专注",at(3))
        assertEquals(d,a.finish(stale,ResultLine(RawReply("好","stop_focus","")),d,at(4)))
        assertEquals(Mood.FOCUSING,d.mood)
    }
    @Test fun timeoutAndActions() {
        val c=Conversation(fake)
        var d=c.submit(desk(),"有点累",at())
        val r=ResultLine(RawReply("记下啦","remember","喜欢茶"))
        d=c.finish(c.pending!!,r,d,at(6000))
        assertTrue(d.line.contains("歇会") && d.save.facts.isEmpty())
        d=c.submit(d,"请记下我喜欢茶",at(7000))
        d=c.finish(c.pending!!,r,d,at(7050))
        assertEquals(listOf("喜欢茶"),d.save.facts)
        val first=d.send("摸摸",at(8000))
        assertEquals(Action.NONE,accept(RawReply("嗯","pet",""),first,8200).intent.action)
        val active=first.send("专注5分钟",at(9000))
        assertEquals("嘘，我还在陪你。",accept(RawReply("好","feed",""),active,9200).say)
    }
    @Test fun repeatedTouch() {
        val f=TouchFeedback()
        assertEquals("",f.tap(0,false,false))
        assertTrue(f.tap(100,false,true).isNotEmpty())
        assertEquals("轻一点呀。",f.tap(200,false,true))
        assertEquals("嘘，我还在陪你。",f.tap(300,true,true))
    }
    @Test fun motionRange() {
        val m=Motion(kotlin.random.Random(11))
        val seen=mutableSetOf<Move>()
        repeat(450) {
            m.update(it/30f,Mood.CALM,false)
            assertTrue(m.strength in 0f..1f)
            m.current?.let(seen::add)
        }
        assertTrue(seen.size>=3)
        repeat(30) { m.update(15+it/30f,Mood.FOCUSING,false) }
        assertTrue(m.strength<.001f)
    }
    @Test fun simulatedHttp() {
        assertEquals("https://test.invalid/v1/chat/completions",endpoint("https://test.invalid/v1/"))
        assertEquals("https://test.invalid/chat/completions",endpoint("https://test.invalid/chat/completions/"))
        val bytes=ByteArrayOutputStream()
        var status=200
        var payload="""{"choices":[{"message":{"content":"{\"say\":\"我在呢\"}"}}]}"""
        val transport=ChatTransport("https://test.invalid","demo","",.7,120) { url ->
            object:HttpURLConnection(url) {
                override fun getOutputStream()=bytes
                override fun getResponseCode()=status
                override fun getInputStream()=payload.byteInputStream()
                override fun disconnect() {}
                override fun usingProxy()=false
                override fun connect()=error("No network")
            }
        }
        fun run()=transport.newCall(listOf(Message("user","早安"))).execute()
        assertEquals("我在呢",run().raw!!.say)
        assertTrue(bytes.toString("UTF-8").contains("早安"))
        status=401
        assertEquals("http_401",run().failure)
        status=200
        payload="oops"
        assertNull(run().raw)
        val call=transport.newCall(emptyList())
        call.cancel()
        assertEquals("cancelled",call.execute().failure)
    }
}
