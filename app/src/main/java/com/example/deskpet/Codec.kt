package com.example.deskpet

import java.io.*

/** Version 1. UTF-8 strings are length-prefixed. Collection sizes are bounded on read. */
object Codec {
    private const val MAGIC=0x44505401
    fun write(s: Save, stream: OutputStream) = with(DataOutputStream(stream.buffered())) {
        writeInt(MAGIC)
        writeUTF(s.name)
        writeUTF(s.current.name)
        writeLong(s.serial)
        writeInt(s.facts.size)
        s.facts.forEach { writeUTF(it) }
        writeInt(s.cards.size)
        for(c in s.cards) {
            writeLong(c.date); writeUTF(c.owner.name); writeUTF(c.mood.name); writeUTF(c.caption)
        }
        writeInt(s.pets.size)
        for(p in s.pets.values) {
            writeUTF(p.who.name); writeLong(p.tick); writeLong(p.seen)
            require(p.dims.size==9)
            p.dims.forEach { writeDouble(it) }
            writeInt(p.trust); writeDouble(p.intimacy); writeDouble(p.satiety)
            writeInt(p.count); writeInt(p.lastMinutes)
            writeInt(p.ledger.size)
            for(c in p.ledger) { writeLong(c.id); writeInt(c.minutes); writeUTF(c.result) }
            writeInt(p.impressions.size)
            p.impressions.forEach { writeUTF(it) }
        }
        writeBoolean(s.active!=null)
        s.active?.let {
            writeLong(it.id); writeUTF(it.owner.name); writeInt(it.minutes)
            writeLong(it.start.wall); writeLong(it.start.mono); writeInt(it.start.boot)
        }
        flush()
    }

    fun read(stream: InputStream): Save = with(DataInputStream(stream.buffered())) {
        fun size(max:Int)=readInt().also { require(it in 0..max) }
        fun friend()=Friend.valueOf(readUTF())
        fun minutes()=readInt().also { require(it in listOf(1,5,25)) }
        require(readInt()==MAGIC)
        val name=readUTF()
        val who=friend()
        val serial=readLong()
        val facts=List(size(20)) { readUTF() }
        val cards=List(size(9)) { Card(readLong(),friend(),Mood.valueOf(readUTF()),readUTF()) }
        val members=List(size(Friend.entries.size)) {
            EmotionState(friend(),readLong(),readLong(),
                List(9) { readDouble().also { require(it in 0.0..100.0) } },
                size(100),readDouble().also { require(it in -1.0..1.0) },
                readDouble().also { require(it in 0.0..100.0) },size(Int.MAX_VALUE),size(25),
                List(size(8)) { Contract(readLong(),minutes(),readUTF()) },
                List(size(5)) { readUTF() })
        }
        val pets=members.associateBy { it.who }
        require(members.size==pets.size)
        val session=if(readBoolean()) Session(readLong(),friend(),minutes(),Now(readLong(),readLong(),readInt())) else null
        require(who in pets && read()==-1)
        val open=pets.values.flatMap { it.ledger }.filter { it.result=="active" }
        if(session!=null) {
            require(session.owner==who && session.id==serial)
            require(open.size==1 && pets.getValue(who).ledger.last()==Contract(serial,session.minutes))
        } else require(open.isEmpty())
        Save(name,who,pets,facts,cards,serial,session)
    }
}
