package com.example.deskpet

import android.app.Application
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey

private const val ALIAS="deskpet_service_36"
private const val STORE="AndroidKeyStore"

// The app publishes only its public encryption key to its private, non-backup directory.
// Reading or refreshing the configuration never calls the external service.
internal fun loadServices(app:Application):ServiceSet {
    return runCatching {
        val keys=KeyStore.getInstance(STORE).apply{load(null)}
        if(!keys.containsAlias(ALIAS)){
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,STORE).apply{
                initialize(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA1)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .build())
            }.generateKeyPair()
        }
        val dir=app.noBackupFilesDir
        val out=AtomicFile(File(dir,"deskpet.public"))
        val stream=out.startWrite()
        try{
            stream.write(keys.getCertificate(ALIAS).publicKey.encoded)
            out.finishWrite(stream)
        }catch(e:Exception){out.failWrite(stream);throw e}
        val f=File(dir,"deskpet.service")
        if(!f.isFile)return ServiceSet(status="请先从电脑为这台头显导入服务配置，然后点「重新读取配置」。")
        if(f.length() !in 289L..33056L)return ServiceSet(status="配置长度不正确，请重新导入。")
        val key=keys.getKey(ALIAS,null) as PrivateKey
        val decoded=unsealProfile(f.readBytes(),key)
        try{
            parseServices(decoded.toString(Charsets.UTF_8))?:ServiceSet(status="服务配置不完整或未启用，请核对后重新导入。")
        }finally{decoded.fill(0)}
    }.getOrElse{ android.util.Log.w("DeskPet","profile read error="+it.javaClass.simpleName);ServiceSet(status="无法读取本机配置。重新安装或换设备后需重新导入。") }
}
