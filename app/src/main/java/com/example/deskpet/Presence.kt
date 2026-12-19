package com.example.deskpet

/** Only the latest owner of each surface can change its visibility.
 * Hide the outgoing rig before exposing the incoming rig. */
internal class Presence<T:Any>(private val show:(T,Boolean)->Unit) {
    private var desk:T?=null
    private var stage:T?=null
    var visible:T?=null
        private set
    private var floorReady=false
    val onFloor get()=floorReady && stage!=null
    fun current(asset:T)=asset===stage || asset===desk
    fun attach(asset:T,floor:Boolean){
        if(floor){ stage=asset;floorReady=false } else desk=asset
        sync()
    }
    fun detach(asset:T){
        if(asset===stage){stage=null;floorReady=false}
        if(asset===desk)desk=null
        sync()
    }
    fun ready(asset:T,value:Boolean){
        if(stage!==asset || value==floorReady)return
        floorReady=value
        sync()
    }
    private fun sync(){
        val next=if(onFloor)stage else desk
        if(visible===next)return
        visible?.let{show(it,false)}
        visible=next
        next?.let{show(it,true)}
    }
}

internal class TrackingGrace {
    private var lastGood:Long?=null
    fun keep(now:Long,tracked:Boolean):Boolean {
        if(tracked)lastGood=now
        return lastGood?.let{ now-it in 0L..1100L }?:false
    }
}
