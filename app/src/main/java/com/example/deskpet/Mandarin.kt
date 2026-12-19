package com.example.deskpet

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.util.Log
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.Model
import org.vosk.Recognizer

/** One worker owns the native decoder. Never run inference on the UI/render thread. */
internal object Mandarin {
    val worker=Executors.newSingleThreadExecutor()
    private var instance:Model?=null
    const val RATE=16000
    private const val ROOT="vosk-model-small-cn-0.22/"
    private val main=Handler(Looper.getMainLooper())
    private var releaseId=0L
    private var checked=false

    fun model(app:Context):Model {
        releaseId++
        instance?.let{return it}
        val dir=File(app.noBackupFilesDir,"speech-cn-022")
        val marker=File(dir,".complete")
        if(!marker.exists()){
            app.assets.open("mandarin022.zip").use { stream ->
                ZipInputStream(stream.buffered()).use { zip ->
                    while(true){
                        val entry=zip.nextEntry?:break
                        require(entry.name.startsWith(ROOT))
                        if(!entry.isDirectory) {
                            val output=File(dir,entry.name.removePrefix(ROOT))
                            require(output.canonicalPath.startsWith(dir.canonicalPath+File.separator))
                            output.parentFile!!.mkdirs()
                            output.outputStream().buffered().use { zip.copyTo(it) }
                        }
                        zip.closeEntry()
                    }
                }
            }
            require(File(dir,"am/final.mdl").length()>0 && File(dir,"graph/Gr.fst").length()>0)
            marker.createNewFile()
        }
        LibVosk.vosk_set_log_level(-1)
        return Model(dir.absolutePath).also { instance=it }
    }
    fun idle(){
        val id=++releaseId
        main.postDelayed({worker.execute {
            if(releaseId==id) {instance?.close();instance=null}
        }},90000L)
    }
    fun words(json:String,key:String="text")=dictated(JSONObject(json).optString(key))

    // Silent first-run check uses the packaged sample only, never AudioRecord or Home.send.
    fun verify(app:Context) {
        if(checked)return
        checked=true
        val local=runCatching{SpeechRecognizer.isOnDeviceRecognitionAvailable(app)}.getOrDefault(false)
        val default=runCatching{SpeechRecognizer.isRecognitionAvailable(app)}.getOrDefault(false)
        Log.i("DeskPet","asr onDevice="+local+" system="+default)
        val prefs=app.getSharedPreferences("play",0)
        if(prefs.getBoolean("asr022Ready",false))return
        worker.execute {
            runCatching {
                val sample=app.assets.open("sample16.pcm").use { it.readBytes() }
                val value=Recognizer(model(app),RATE.toFloat()).use { decoder ->
                    if(decoder.acceptWaveForm(sample,sample.size)) words(decoder.result)
                    else words(decoder.finalResult)
                }
                val ok="好听" in value || "一遍" in value || "再讲" in value
                Log.i("DeskPet","asr sample matched="+ok+" chars="+value.length)
                if(ok)prefs.edit().putBoolean("asr022Ready",true).apply()
            }.onFailure { Log.w("DeskPet","asr check error="+it.javaClass.simpleName) }
            idle()
        }
    }
}
