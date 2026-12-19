package com.example.deskpet

import com.google.gson.*
import java.net.URI
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

internal fun unsealProfile(bytes:ByteArray,key:PrivateKey):ByteArray {
    require(bytes.size in 289..33056 && String(bytes,0,4,Charsets.US_ASCII)=="DP36")
    val unwrap=Cipher.getInstance("RSA/ECB/OAEPPadding")
    unwrap.init(Cipher.DECRYPT_MODE,key,OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA1,PSource.PSpecified.DEFAULT))
    val session=unwrap.doFinal(bytes,4,256)
    try {
        require(session.size==32)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,SecretKeySpec(session,"AES"),GCMParameterSpec(128,bytes,260,12))
        cipher.updateAAD(bytes,0,260)
        return cipher.doFinal(bytes,272,bytes.size-272)
    }finally { session.fill(0) }
}

internal fun parseServices(json:String):ServiceSet?=runCatching {
    require(json.length<=32768)
    val root=GsonBuilder().setStrictness(Strictness.STRICT).create().fromJson(json.removePrefix("\uFEFF"),JsonObject::class.java)
    val shared=root.getAsJsonObject("llm")
    val profiles=root.getAsJsonObject("roles")
    val roles=mutableMapOf<Friend,RoleService>()
    for(who in Friend.entries){
        val id=who.pack.id
        // Each override is complete. Never combine a URL with a key from another profile.
        val config=if(profiles?.has(id)==true)profiles.getAsJsonObject(id) else shared?:continue
        if(config["enabled"]?.asJsonPrimitive?.let{it.isBoolean && it.asBoolean}!=true)continue
        fun str(k:String)=config.getAsJsonPrimitive(k).also{require(it.isString)}.asString.trim()
        val url=str("base_url").trimEnd('/')
        val address=URI(url)
        require(address.scheme=="https" && address.host!=null && address.rawUserInfo==null &&
            address.rawFragment==null && address.rawQuery==null && address.port in -1..65535 && address.port!=0 &&
            address.normalize()==address && url.length<=512)
        val model=str("model")
        require(model.length in 1..128 && model.none { it.isISOControl() || it.isWhitespace() })
        val key=str("api_key")
        require(key.length in 1..2048 && key.all { it.code in 33..126 && it !in "<>\u0022" })
        val temp=config["temperature"]?.asDouble?:.7
        val max=config["max_tokens"]?.asInt?:120
        require(temp in 0.0..2.0 && max in 1..1024)
        val transport=ChatTransport(url,model,key,temp,max)
        roles[who]=RoleService(transport,address.host+" · "+model)
    }
    require(roles.isNotEmpty())
    ServiceSet(roles,if(roles.size<2)"当前角色未配置服务，请切换到另一位搭子。" else "")
}.getOrNull()
