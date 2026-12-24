package dev.death.audio

import java.io.InputStream
import java.io.DataInputStream

data class Filters(val formats:Set<String> = emptySet(), val recordings:Boolean=true, val whatsapp:Boolean=true){
    fun matches(format:String,hi:Boolean):Boolean = formats.isEmpty() ||
        format in formats || (format=="FLAC" && hi && "Hi-Res FLAC" in formats) ||
        (format !in options && "Other" in formats)
    companion object { val options=listOf("MP3","M4A","AAC","FLAC","Hi-Res FLAC","WAV","OGG","Other") }
}

object ScanRules {
    private val folders=setOf("voicerecords","callrecorders","soundrecorder","callrecordingsbackup","voiceclips",
        "recordings","recording","soundrecordings","voicerecorder","recorder","voicerecordings",
        "callrecordings","callrecording","callrecorder","callrecord","callrecords","voicenotes",
        "telegramvoice","voicemessages","audiorecorder","audiorecordings","voicememos","voice","memos")
    private val rec=Regex("""^(call[ _-]?record(ing)?|voice[ _-]?record(ing)?|sound[ _-]?record(ing)?|recorder|recording|rec|call|voice)[ _.-]+[0-9+]""")
    private val wa=Regex("""^(aud|ptt|vid)-\d{8}-wa\d+|^whatsapp[ _-]+(audio|voice)""")
    @JvmStatic fun include(name:String,path:String,mime:String,isRecording:Boolean,filters:Filters):Boolean {
        val file=name.lowercase()
        val dirs=path.lowercase().split('/',':').map {s->s.filter { it.isLetterOrDigit() }}
        if(dirs.any {it in setOf("ringtones","ringtone","notifications","alarms")})return false
        val whats=wa.containsMatchIn(file)||dirs.any{it.startsWith("whatsapp")||it=="comwhatsapp"||it=="comwhatsappw4b"}
        if(filters.whatsapp && whats)return false
        if(filters.recordings && (isRecording || rec.containsMatchIn(file) ||
            dirs.any {it in folders || it.endsWith("voicenotes")} || file.startsWith("ptt-")))return false
        return true
    }
    fun accept(name:String,path:String,mime:String,flagged:Boolean):Boolean =
        !automaticSkip(name,mime) && include(name,path,mime,flagged,Filters())
    fun automaticSkip(name:String,mime:String)=name.substringAfterLast('.', "").lowercase() in setOf("opus","amr","awb") ||
        mime.contains("opus",true)
}

data class FlacInfo(val bits:Int,val hz:Int){
    val high:Boolean get()=bits>=24 && hz>=44100
    override fun toString()="$bits-bit · "+(hz/1000.0).toString().removeSuffix(".0")+" kHz"
}
object FlacHeader {
    // FLAC STREAMINFO starts after the four-byte signature and first metadata header.
    fun read(stream:InputStream):FlacInfo? = runCatching {
        val input=DataInputStream(stream)
        if(input.readInt()!=0x664c6143 || (input.readInt() and 0x7fffffff)!=34) return null
        input.readFully(ByteArray(10))
        val packed=input.readInt()
        val hz=packed ushr 12
        val bits=((packed ushr 4) and 31)+1
        if(hz>0 && bits>=4) FlacInfo(bits,hz) else null
    }.getOrNull()
}
