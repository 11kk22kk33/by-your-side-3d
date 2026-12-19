package com.example.deskpet

import org.junit.Assert.*
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream
import com.google.gson.JsonParser

class ServiceProfileTest {
    private fun entry(url:String="https://model.invalid/v1",model:String="demo")=
        """{"enabled":true,"base_url":"$url","model":"$model","api_key":"example-only","temperature":0.7,"max_tokens":120}"""
    private fun sample()="""{"llm":${entry()}}"""
    @Test fun sharedButIndependentlyInstantiated(){
        val mapped=parseServices(sample())!!.roles
        assertEquals(2,mapped.size)
        assertNotSame(mapped[Friend.PET]!!.transport,mapped[Friend.WHALE]!!.transport)
        assertTrue(mapped.values.all{ !it.label.contains("example-only") })
    }
    @Test fun isolatedOverrides(){
        val doc="""{"llm":${entry()},"roles":{"dafeiyu":${entry("https://other.invalid","blue")}}}"""
        val mapped=parseServices(doc)!!.roles
        assertTrue(mapped[Friend.PET]!!.label.contains("model.invalid"))
        assertTrue(mapped[Friend.WHALE]!!.label.contains("other.invalid"))
        assertNull(parseServices(doc.replace("\"blue\",\"api_key\":\"example-only\"","\"blue\"")))
    }
    @Test fun requireCleanHttpsAndExplicitEnable(){
        for(url in listOf("http://model.invalid","https://x@y.invalid","https://model.invalid/#fragment","https://model.invalid/?q=token","file:///tmp/file")){
            assertNull(parseServices("""{"llm":${entry(url)}}"""))
        }
        assertNull(parseServices(sample().replace("true","false")))
        assertNull(parseServices(sample().replace("example-only","")))
        assertNull(parseServices("not json"))
    }
    @Test fun encryptedPayloadIsBoundToTheAppKey(){
        val gen=KeyPairGenerator.getInstance("RSA").apply{initialize(2048)}
        val pair=gen.generateKeyPair()
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val rsa=Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsa.init(Cipher.ENCRYPT_MODE,pair.public,OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA1,PSource.PSpecified.DEFAULT))
        val header="DP36".toByteArray()+rsa.doFinal(key.encoded)
        val iv=ByteArray(12).also{java.security.SecureRandom().nextBytes(it)}
        val aes=Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE,key,GCMParameterSpec(128,iv))
        aes.updateAAD(header)
        val body=header+iv+aes.doFinal(sample().toByteArray())
        assertEquals(sample(),unsealProfile(body,pair.private).toString(Charsets.UTF_8))
        assertTrue(runCatching{unsealProfile(body,gen.generateKeyPair().private)}.isFailure)
        body[body.lastIndex]=(body.last().toInt() xor 1).toByte()
        assertTrue(runCatching{unsealProfile(body,pair.private)}.isFailure)
    }
    @Test fun providerSpecificOptionsOnlyOnOfficialHost(){
        for(host in listOf("dashscope.aliyuncs.com","dashscope.aliyuncs.com.example.invalid","test.invalid")){
            val stream=ByteArrayOutputStream()
            val t=ChatTransport("https://"+host,"qwen-plus","",.7,120){url->
                object:HttpURLConnection(url){
                    override fun getOutputStream()=stream
                    override fun getResponseCode()=400
                    override fun connect()=error("test never contacts a service")
                    override fun usingProxy()=false
                    override fun disconnect(){}
                }
            }
            t.newCall(emptyList()).execute()
            val obj=JsonParser.parseString(stream.toString("UTF-8")).asJsonObject
            assertEquals(host=="dashscope.aliyuncs.com",obj.has("enable_thinking"))
            assertEquals(host=="dashscope.aliyuncs.com",obj.has("response_format"))
        }
    }
}
