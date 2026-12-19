package com.example.deskpet

import android.util.Log
import androidx.compose.runtime.*
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.ecs.animation.*
import kotlinx.coroutines.*
import kotlin.math.*

/** One avatar in PetTouch. Local +Z faces forward, exported sole plane Y=0. */
internal class Maid(private val parent:Part, private val model:Entity){
    private val socket=Part(parent,"DafeiyuMount",0f,SOLE_Y,0f,.288f,.288f,.288f)
    private val clips=mutableMapOf<String,Pair<Entity,AnimationResource>>()
    private val loops=mutableMapOf<String,AnimationResource>()
    private var playing:AnimationPlaybackController?=null
    private var current=""
    private var canPlay=true
    private var rate=0f
    fun attach(){
        socket.e.enabled=false
        check(socket.e.addChild(model))
        val entities=listOf(model)+model.findSkeletonRootEntity(true).toList()+model.findSkinnedMeshEntity(true).toList()
        val keys=listOf("idle","listen","quiet","happy","pat","walk","look","follow","talk","talklook","shake","highfive","nod","spin","snack","recoil")
        runCatching {
            for(host in entities.distinct()){
                val resources=host.getAnimationResources()
                for((index,res) in resources.withIndex()){
                    val name=res.getName().orEmpty().lowercase()
                    val key=keys.firstOrNull{ it==name || name.endsWith("/"+it) || name.endsWith("|"+it) }
                        ?: if(resources.size==keys.size)keys[index] else null
                    if(key!=null && !clips.containsKey(key))clips[key]=host to res
                }
            }
        }.onFailure{Log.w("DeskPet","Model pose only. "+it.javaClass.simpleName)}
        Log.i("DeskPet","Maid loaded. Available motions = "+clips.size)
    }
    fun enable(){socket.e.enabled=true}
    fun animate(d:Desk,gait:Gait,room:Boolean,elevation:Float,pat:Boolean,held:Boolean,collided:Boolean,feeding:Boolean){
        if(!canPlay)return
        val trick=Home.pose(android.os.SystemClock.elapsedRealtime())
        val action=when{
            trick!=null -> trick.kind.clip
            feeding->"snack"
            collided->"recoil"
            held || pat->"pat"
            gait.effort>.16f->if(room && elevation>7f)"follow" else "walk"
            Readout.busy->if(room && elevation>12f)"talklook" else "talk"
            d.mood==Mood.CELEBRATE || d.care?.how==Company.CHEER && d.until!=0L || d.mood==Mood.HAPPY->"happy"
            room && elevation>19f->"look"
            d.care?.quiet==true || d.save.active!=null || d.mood==Mood.TIRED->"quiet"
            d.care!=null || Home.thinking || d.mood==Mood.CURIOUS->"listen"
            else->"idle"
        }
        val key=if(action in clips)action else if(room && elevation>12f && "look" in clips)"look" else "idle"
        val (target,resource)=clips[key]?:return
        runCatching {
            if(current!=key || playing?.isComplete()==true) {
                val old=playing
                val sequence=loops.getOrPut(key){runCatching{resource.repeat(300)}.getOrDefault(resource)}
                val next=target.playAnimation(sequence,AnimationPlayConfig(transitionDuration=.22f))
                playing=next;current=key;rate=1f
                old?.close()
            }
            val moving=key=="walk" || key=="follow"
            val speed=if(moving) .70f+gait.fast*.55f else 1f
            if(abs(rate-speed)>.012f){playing?.setSpeed(speed);rate=speed}
        }.onFailure{canPlay=false;Log.w("DeskPet","Animation unavailable. "+it.javaClass.simpleName)}
    }
    fun close(){
        runCatching{playing?.stop();playing?.close()}
        runCatching { model.stopAllAnimations() }
        loops.values.distinct().forEach{runCatching{it.close()}}
        socket.e.destroy(true)
    }
}
@Composable
internal fun BindCompanion(rig:PetRig?){
    val who=Home.desk.f
    LaunchedEffect(rig,who){
        val active=rig?:return@LaunchedEffect
        if(!presence.current(active))return@LaunchedEffect
        if(who==Friend.PET){
            active.shibaOnly()
            Home.appearance(true)
            return@LaunchedEffect
        }
        Home.appearance(false)
        try{
            active.loadMaid()
            currentCoroutineContext().ensureActive()
            if(presence.visible===active && Home.desk.f==who)Home.appearance(true)
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            Log.w("DeskPet","Cannot attach avatar "+e.javaClass.simpleName)
            if(presence.visible===active && Home.desk.f==who){active.shibaOnly();Home.modelUnavailable()}
        }
    }
}
