package com.example.deskpet

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.*
import android.util.Log
import androidx.compose.runtime.*
import org.vosk.Recognizer

/** Only a panel action may start a 90 second window. Audio is never written or sent. */
class Voice(context:Context,private val deliver:(String)->Unit) {
    private val app=context.applicationContext
    private val handler=Handler(Looper.getMainLooper())
    private val window=VoiceWindow()
    private var deadline=0L
    @Volatile private var generation=0L
    var listening by mutableStateOf(false)
        private set
    var hint by mutableStateOf("")
        private set
    fun stop(message:String="") {
        generation++
        window.stop()
        if(Readout.mic===this)Readout.mic=null
        listening=false
        hint=message
        handler.removeCallbacksAndMessages(null)
    }
    fun pauseForSpeech(){
        if(!listening)return
        val end=deadline
        stop("正在朗读，读完继续听")
        listening=true
        Readout.mic=this
        val token=generation
        fun resume(){
            if(generation!=token)return
            if(SystemClock.elapsedRealtime()>=end){stop("本次聆听已结束。");return}
            if(Readout.busy)handler.postDelayed({resume()},180L)
            else activate(end)
        }
        handler.postDelayed({resume()},450L)
    }
    fun start(){
        Readout.hush()
        Readout.mic?.stop()
        activate(SystemClock.elapsedRealtime()+90000L)
    }
    private fun activate(end:Long){
        stop()
        deadline=end
        val token=generation
        val session=window.begin(end)
        listening=true
        Readout.mic=this
        hint="正在准备本机普通话听写…"
        fun now()=SystemClock.elapsedRealtime()
        fun post(action:()->Unit){handler.post {if(generation==token && window.valid(session,now()))action()}}
        handler.postDelayed({if(token==generation)stop("本次聆听已结束。")},(end-now()).coerceAtLeast(1L))
        Mandarin.worker.execute {
            val hz=Mandarin.RATE
            val channel=AudioFormat.CHANNEL_IN_MONO
            val pcm=AudioFormat.ENCODING_PCM_16BIT
            var error="中文模型加载失败，请检查设备空间后重试。"
            var recorder:AudioRecord?=null
            try {
                if(generation!=token || now()>=end)return@execute
                val model=Mandarin.model(app)
                val min=AudioRecord.getMinBufferSize(hz,channel,pcm)
                error="无法打开麦克风，请检查系统麦克风开关或其他应用是否在录音。"
                require(min>0)
                Recognizer(model,hz.toFloat()).use { decoder ->
                    if(token!=generation || now()>=end)return@execute
                    val source=AudioRecord(MediaRecorder.AudioSource.MIC,hz,channel,pcm,maxOf(min*2,hz))
                    recorder=source
                    check(source.state==AudioRecord.STATE_INITIALIZED)
                    if(token!=generation || now()>=end)return@execute
                    source.startRecording()
                    check(source.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                    post {hint="正在本机听写，说完停顿一下即可发送。"}
                    val buffer=ShortArray(1600)
                    var last=now()
                    var silence=last
                    var lastPreview=""
                    error="收音中断，请检查系统麦克风开关后重试。"
                    while(generation==token && now()<end) {
                        val n=source.read(buffer,0,buffer.size)
                        check(n>0)
                        if(generation!=token)break
                        if((0 until n).any { kotlin.math.abs(buffer[it].toInt())>15 })silence=now()
                        if(now()-silence>7000){
                            post{stop("没有收到声音，请检查头显系统麦克风开关或占用。")}
                            break
                        }
                        if(decoder.acceptWaveForm(buffer,n)){
                            val text=Mandarin.words(decoder.result)
                            lastPreview=""
                            if(text.isNotEmpty())post{
                                hint="听到「"+text.take(42)+"」"
                                deliver(text)
                            }
                        }else if(now()-last>=350L){
                            last=now()
                            val preview=Mandarin.words(decoder.partialResult,"partial")
                            if(preview.isNotBlank() && preview!=lastPreview) {
                                lastPreview=preview
                                post{hint="听写中  ·  "+preview.take(42)}
                            }
                        }
                    }
                }
            }catch(e:Throwable){
                val message=if(e is SecurityException)"请先在系统设置中允许使用麦克风。" else error
                Log.w("DeskPet","asr capture error="+e.javaClass.simpleName)
                post{stop(message)}
            }finally{
                runCatching{recorder?.stop()}
                runCatching{recorder?.release()}
                Mandarin.idle()
            }
        }
    }
}
