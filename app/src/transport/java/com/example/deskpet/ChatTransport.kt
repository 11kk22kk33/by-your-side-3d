package com.example.deskpet

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import com.google.gson.JsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.SocketTimeoutException

internal fun endpoint(base:String):String = base.trimEnd('/').let {
    if(it.endsWith("/chat/completions")) it else "$it/chat/completions"
}

internal class ChatTransport(
    base:String,private val model:String,private val key:String,private val temperature:Double,private val limit:Int,
    private val open:(URL)->HttpURLConnection={it.openConnection() as HttpURLConnection}
):Transport {
    private val address=URL(endpoint(base)).also { require(it.protocol=="https" && it.userInfo==null) }
    private val gson:Gson=GsonBuilder().setStrictness(Strictness.STRICT).create()
    override fun newCall(messages:List<Message>):Call=object:Call {
        @Volatile private var conn:HttpURLConnection?=null
        @Volatile private var stopped=false
        override fun cancel() { stopped=true; conn?.disconnect() }
        override fun execute():ResultLine {
            if(stopped) return ResultLine(failure="cancelled")
            try {
                val c=open(address)
                conn=c
                if(stopped) return ResultLine(failure="cancelled")
                c.requestMethod="POST"
                c.instanceFollowRedirects=false
                c.connectTimeout=2000
                c.readTimeout=6000
                c.useCaches=false
                c.doOutput=true
                c.setRequestProperty("Content-Type","application/json")
                c.setRequestProperty("Authorization","Bearer "+key)
                val request=linkedMapOf<String,Any>("model" to model,"messages" to messages,
                    "temperature" to temperature,"max_tokens" to limit,"stream" to false)
                val host=address.host.lowercase()
                if(host in setOf("dashscope.aliyuncs.com","dashscope-intl.aliyuncs.com","dashscope-us.aliyuncs.com") ||
                    host.endsWith(".maas.aliyuncs.com")){
                    if(model.startsWith("qwen-plus") || model.startsWith("qwen-flash") || model.startsWith("deepseek-v4")){
                        request["enable_thinking"]=false
                        request["response_format"]=mapOf("type" to "json_object")
                    }
                }
                val body=gson.toJson(request).toByteArray()
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
                val code=c.responseCode
                if(code!=200) return ResultLine(failure="http_$code")
                val data=c.inputStream.use { it.readNBytes(65537) }
                if(data.size>65536 || stopped) return ResultLine()
                val envelope=gson.fromJson(data.toString(Charsets.UTF_8),JsonObject::class.java)
                val content=envelope.getAsJsonArray("choices")[0].asJsonObject
                    .getAsJsonObject("message").getAsJsonPrimitive("content")
                if(!content.isString) return ResultLine()
                return ResultLine(parseReply(content.asString))
            } catch(_:SocketTimeoutException) { return ResultLine(failure="timeout") }
              catch(_:java.io.IOException) { return ResultLine(failure="offline") }
              catch(_:Exception) { return ResultLine() }
            finally { conn?.disconnect(); conn=null }
        }
    }
}
