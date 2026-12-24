package dev.death.audio

import android.content.*
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.media3.common.*
import androidx.media3.datasource.*
import androidx.media3.datasource.cache.*
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.*
import java.io.File
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

data class Song(val id:String, val name:String, val artist:String, val format:String,
                val duration:Long, val picked:Boolean = false, val folder:String="", val recording:Boolean=false,
                val quality:FlacInfo?=null,val original:String=name,val stamp:String="", val treeTrack:Boolean=false) {
    val drive get()=id.startsWith("gdrive://")
    val fromDrivePicker get()=picked && !drive && artist=="Google Drive"
    fun item() = MediaItem.Builder().setMediaId(id).setUri(Uri.parse(id))
        .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist(artist)
            .setIsPlayable(true).setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
}

fun Context.prefs() = getSharedPreferences("library",Context.MODE_PRIVATE)
fun String.audioExt():String = substringAfterLast('.', "").takeIf { it.length in 2..5 }?.uppercase() ?: "AUDIO"
fun Context.deviceTracks():List<Song> = buildList {
    val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val modern = android.os.Build.VERSION.SDK_INT >= 29
    val fields = mutableListOf("_id","title","artist","_display_name","duration",
        if(modern) "relative_path" else "_data","mime_type","is_ringtone","is_alarm","is_notification","is_podcast")
    if(android.os.Build.VERSION.SDK_INT >= 31) fields.add("is_recording")
    fields.add("date_modified")
    contentResolver.query(base,fields.toTypedArray(),if(android.os.Build.VERSION.SDK_INT>=31)"(is_music != 0 OR is_recording != 0)" else "is_music != 0",null,"title COLLATE NOCASE")?.use { rows ->
        while(rows.moveToNext()){
            val file = rows.getString(3) ?: "Audio"
            val path=rows.getString(5).orEmpty()
            if((7..10).any {rows.getInt(it)!=0} || ScanRules.automaticSkip(file,rows.getString(6).orEmpty())) continue
            add(Song(ContentUris.withAppendedId(base,rows.getLong(0)).toString(),
                rows.getString(1) ?: file.substringBeforeLast('.'),
                rows.getString(2)?.takeUnless { it == "<unknown>" } ?: "Unknown artist",
                file.audioExt(),rows.getLong(4),folder=if(modern) path else path.substringBeforeLast('/'),
                recording=android.os.Build.VERSION.SDK_INT>=31 && rows.getInt(11)!=0,original=file,
                stamp=rows.getString(fields.lastIndex).orEmpty()))
        }
    }
}
fun Context.addDocuments(uris:List<Uri>):Int {
    val store=prefs()
    val doc=JSONObject(store.getString("files","{}")!!)
    var failed=0
    for(uri in uris.distinct()) {
        runCatching {
            require(uri.scheme=="content")
            val name=contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)
                ?.use { if(it.moveToFirst()) it.getString(0) else null } ?: "Audio"
            contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            doc.put(uri.toString(),name)
        }.onFailure { failed++ }
    }
    store.edit().putString("files",doc.toString()).apply()
    return failed
}
fun Context.documents():List<Song> {
    val doc=JSONObject(prefs().getString("files","{}")!!)
    return doc.keys().asSequence().map { id ->
        val file=doc.getString(id)
        val drive=Uri.parse(id).authority.orEmpty().contains("google.android.apps.docs")
        Song(id,file.substringBeforeLast('.'),if(drive) "Google Drive" else "Files",file.audioExt(),0,true,Uri.decode(id).substringBeforeLast('/'),original=file)
    }.toList()
}
fun Context.forget(song:Song) {
    val doc=JSONObject(prefs().getString("files","{}")!!)
    doc.remove(song.id)
    prefs().edit().putString("files",doc.toString()).apply()
    runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(song.id),Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    runCatching { AudioCache.get(this).removeResource(song.id) }
}

// MediaStore files play directly. Picker and Drive items can use disk caching.
object AudioCache {
    const val LIMIT = 256L * 1024 * 1024
    const val FRAGMENT = 2L * 1024 * 1024
    private var instance:SimpleCache?=null
    @Synchronized fun get(c:Context):SimpleCache {
        val context=c.applicationContext
        return instance ?: SimpleCache(File(context.cacheDir,"audio-v1"),
            LeastRecentlyUsedCacheEvictor(LIMIT),
            StandaloneDatabaseProvider(context)).also { instance=it }
    }
}
private class Source(val context:Context):DataSource {
    private val listeners=mutableListOf<TransferListener>()
    private var upstream:DataSource?=null
    override fun addTransferListener(listener:TransferListener) { listeners.add(listener);upstream?.addTransferListener(listener) }
    override fun open(dataSpec:DataSpec):Long {
        val direct:DataSource.Factory=if(dataSpec.uri.scheme=="gdrive") DataSource.Factory{DriveSource(context)}
            else DefaultDataSource.Factory(context)
        val retry = Playback.retryDirect.remove(dataSpec.uri.toString())
        val useCache=dataSpec.uri.authority!="media" && !retry && context.prefs().getBoolean("cache",true)
        val disk=if(useCache)runCatching { AudioCache.get(context) }.getOrNull() else null
        val selected=if(disk!=null) CacheDataSource.Factory().setCache(disk)
            .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(disk).setFragmentSize(AudioCache.FRAGMENT))
            .setUpstreamDataSourceFactory(direct).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSource() else direct.createDataSource()
        upstream=selected
        listeners.forEach { selected.addTransferListener(it) }
        val request=if(disk==null)dataSpec else dataSpec.buildUpon()
            .setFlags(dataSpec.flags or DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION).build()
        return selected.open(request)
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int)=checkNotNull(upstream).read(buffer,offset,length)
    override fun getUri()=upstream?.uri
    override fun close() { upstream?.close();upstream=null }
}
class Playback:MediaSessionService() {
    private var session:MediaSession?=null
    inner class LocalBinder:android.os.Binder(){
        val engine:Player get()=session!!.player
    }
    override fun onBind(intent:Intent?):android.os.IBinder? =
        if(intent?.action==LOCAL) LocalBinder() else super.onBind(intent)
    companion object { val retryDirect=java.util.concurrent.ConcurrentHashMap.newKeySet<String>(); const val LOCAL="dev.death.audio.LOCAL_PLAYBACK" }

    override fun onCreate(){
        super.onCreate()
        val music=AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val player=ExoPlayer.Builder(this,DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(DataSource.Factory { Source(applicationContext) }))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(7500,30000,450,1500)
                .setBackBuffer(5000,false).build())
            .setAudioAttributes(music,true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        session=MediaSession.Builder(this,player).setSessionActivity(android.app.PendingIntent.getActivity(
            this,0,Intent(this,MainActivity::class.java),android.app.PendingIntent.FLAG_IMMUTABLE)).build()
        addSession(session!!)
    }
    override fun onGetSession(controllerInfo:MediaSession.ControllerInfo)=session
    override fun onDestroy(){
        session?.let { it.player.release();it.release() }
        session=null
        super.onDestroy()
    }
}

suspend fun Context.filteredLibrary(tracks:List<Song>,filters:Filters):Pair<List<Song>,Int>{
    val metadata=getSharedPreferences("flac-v1",Context.MODE_PRIVATE)
    val write=metadata.edit()
    var unresolved=0
    val selected=tracks.mapNotNull {s->
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if(ScanRules.automaticSkip(s.original,"") || !ScanRules.include(s.original,s.folder,"",s.recording,filters))return@mapNotNull null
        if(s.format!="FLAC" || "Hi-Res FLAC" !in filters.formats || "FLAC" in filters.formats)
            return@mapNotNull s.takeIf{filters.matches(s.format,false)}
        val key=s.id+"#"+s.stamp
        val packed=metadata.getLong(key,0)
        val info=if(packed!=0L) FlacInfo((packed ushr 32).toInt(),packed.toInt())
        else runCatching{
            val uri=Uri.parse(s.id)
            if(s.drive){
                val conn=Drive.media(this,uri,0,42)
                try{conn.inputStream.use(FlacHeader::read)}finally{conn.disconnect()}
            }else contentResolver.openInputStream(uri)?.use(FlacHeader::read)
        }.getOrNull()?.also {write.putLong(key,(it.bits.toLong() shl 32) or it.hz.toLong())}
        if(info==null)unresolved++
        if(info?.high==true) s.copy(quality=info) else null
    }
    write.apply()
    return selected to unresolved
}
