package dev.death.audio

import android.app.Activity
import android.content.*
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.*
import java.io.*
import java.net.*
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import org.json.*
import kotlinx.coroutines.*

class NeedsConsent(val sender:IntentSender):IOException()
class DriveFailure(val code:Int,val reason:String=""):IOException("Drive HTTP $code")
class AuthFailure(cause:Exception):IOException("Google authorization failed",cause)
private fun responseFailure(link:HttpsURLConnection,code:Int):DriveFailure {
    // Keep only a machine-readable reason. Never display a server payload or token.
    val reason=runCatching {
        val error=link.errorStream?.bufferedReader()?.use{JSONObject(it.readText()).optJSONObject("error")}
        error?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason")
    }.getOrNull().orEmpty()
    return DriveFailure(code,reason)
}

object Drive {
    const val scope="https://www.googleapis.com/auth/drive.readonly"
    private const val base="https://www.googleapis.com/drive/v3/files"
    private val valid=Regex("[A-Za-z0-9_-]{8,180}")
    private val fileKeys=ConcurrentHashMap<String,Map<String,String>>()
    private val tokens=ConcurrentHashMap<String,String>()
    private val types=setOf("MP3","M4A","AAC","WAV","FLAC","OGG","OGA","AIFF","ALAC")
    fun isAudio(name:String,mime:String)=(name.audioExt() in types || mime.startsWith("audio/")) && !ScanRules.automaticSkip(name,mime)
    fun sources(c:Context)=JSONObject(c.prefs().getString("driveLinks","{}")!!)
    private fun index(c:Context,key:String)=File(c.filesDir,"drive-$key.json")
    fun tracks(c:Context):List<Song> = buildList {
        val links=sources(c)
        for(key in links.keys()){
            val info=links.getJSONObject(key)
            val tree=info.optString("tree").takeIf{it.isNotBlank()}?.let(Uri::parse)
            val list=runCatching{JSONArray(index(c,key).readText())}.getOrNull() ?: continue
            val resources=mutableMapOf<String,String>()
            for(i in 0 until list.length()){
                val entry=list.getJSONObject(i)
                val name=entry.getString("name")
                if(tree!=null){
                    val uri=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,entry.getString("id"))
                    add(Song(uri.toString(),name.substringBeforeLast('.'),info.getString("email"),name.audioExt(),
                        0,true,entry.optString("path"),original=name,stamp=entry.optString("version"),treeTrack=true))
                    continue
                }
                if(entry.has("resourceKey"))resources[entry.getString("id")]=entry.getString("resourceKey")
                val id="gdrive://"+key+"/"+entry.getString("id")+"?v="+Uri.encode(entry.optString("version"))
                add(Song(id,name.substringBeforeLast('.'),"Google Drive",name.audioExt(),0,true,entry.optString("path"),false,original=name))
            }
            fileKeys[key]=resources
        }
    }
    fun prefix(info:JSONObject,key:String):String {
        val tree=info.optString("tree")
        return if(tree.isBlank())"gdrive://$key/" else tree.trimEnd('/')+"/document/"
    }
    fun unlink(c:Context,key:String){
        val links=sources(c)
        val tree=links.getJSONObject(key).optString("tree")
        val prefix=prefix(links.getJSONObject(key),key)
        if(tree.isNotBlank())try {
            c.contentResolver.releasePersistableUriPermission(Uri.parse(tree),Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }catch(_:SecurityException){ /* grant already revoked */ }
        links.remove(key)
        c.prefs().edit().putString("driveLinks",links.toString()).apply()
        tokens.remove(key)
        fileKeys.remove(key)
        index(c,key).delete()
        val cache=AudioCache.get(c)
        cache.keys.filter { it.startsWith(prefix) }.forEach(cache::removeResource)
    }
    private fun connect(c:Context,key:String,email:String,url:String,range:String?=null,resource:String?=null):HttpsURLConnection{
        repeat(2){ attempt->
            val token=tokens[key] ?: authorize(c,email,null).also{tokens[key]=it}
            val link=URL(url).openConnection() as HttpsURLConnection
            try{
                link.instanceFollowRedirects=false
                link.connectTimeout=12000
                link.readTimeout=20000
                link.setRequestProperty("Authorization","Bearer $token")
                link.setRequestProperty("Accept-Encoding","identity")
                if(resource!=null)link.setRequestProperty("X-Goog-Drive-Resource-Keys",resource)
                if(range!=null)link.setRequestProperty("Range",range)
                val code=link.responseCode
                if(code==200 || code==206)return link
                if(code!=401 || attempt==1)throw responseFailure(link,code)
                tokens.remove(key,token)
                DriveAuth.invalidate(c,token)
            }catch(e:Exception){link.disconnect();throw e}
            link.disconnect()
        }
        throw DriveFailure(401)
    }
    private fun authorize(c:Context,email:String,activity:Activity?):String =
        try { DriveAuth.token(c,email,activity) }
        catch(e:NeedsConsent){throw e}
        catch(e:CancellationException){throw e}
        catch(e:Exception){throw AuthFailure(e)}

    fun resource(id:String,value:String):String? =
        if(valid.matches(id) && value.matches(Regex("[A-Za-z0-9_-]{1,256}"))) "$id/$value" else null

    suspend fun sync(c:Context,email:String,link:FolderLink,activity:Activity?=null,approved:String?=null):Int {
        val folder=link.id
        require(valid.matches(folder))
        val key=java.util.UUID.nameUUIDFromBytes((email+"|"+folder).toByteArray()).toString()
        if(approved!=null)tokens[key]=approved
        else if(activity!=null || !tokens.containsKey(key))tokens[key]=authorize(c,email,activity)
        val items=FolderListing<JSONObject>()
        val todo=ArrayDeque<Triple<String,String,String>>()
        val root=connect(c,key,email,"$base/$folder?fields=name,mimeType,resourceKey&supportsAllDrives=true",resource=resource(folder,link.resourceKey))
        val metadata=try{JSONObject(root.inputStream.bufferedReader().use{it.readText()})}finally{root.disconnect()}
        if(metadata.getString("mimeType")!="application/vnd.google-apps.folder")throw DriveFailure(404)
        val nameOfFolder=metadata.getString("name")
        val rootKey=metadata.optString("resourceKey").ifBlank{link.resourceKey}
        todo.add(Triple(folder,nameOfFolder+"/",rootKey))
        while(todo.isNotEmpty()){
            val (parent,path,parentKey)=todo.removeFirst()
            if(!items.visit(parent))continue
            require(valid.matches(parent))
            var page=""
            do{
                currentCoroutineContext().ensureActive()
                items.page(parent,page)
                val query=Uri.parse(base).buildUpon()
                    .appendQueryParameter("q","'$parent' in parents and trashed = false")
                    .appendQueryParameter("fields","nextPageToken,incompleteSearch,files(id,name,mimeType,version,resourceKey)")
                    .appendQueryParameter("pageSize","1000")
                    .appendQueryParameter("supportsAllDrives","true")
                    .appendQueryParameter("includeItemsFromAllDrives","true")
                if(page.isNotEmpty())query.appendQueryParameter("pageToken",page)
                val conn=connect(c,key,email,query.build().toString(),resource=resource(parent,parentKey))
                val result=try{ JSONObject(conn.inputStream.bufferedReader().use {it.readText()}) }finally{conn.disconnect()}
                if(result.optBoolean("incompleteSearch"))throw IOException("Incomplete Drive listing")
                val files=result.getJSONArray("files")
                for(i in 0 until files.length()){
                    val f=files.getJSONObject(i)
                    val name=f.getString("name")
                    val mime=f.getString("mimeType")
                    if(mime=="application/vnd.google-apps.folder") todo.add(Triple(f.getString("id"),path+name+"/",f.optString("resourceKey")))
                    else if(isAudio(name,mime))
                        items.add(f.getString("id"),f.put("path",path))
                }
                page=result.optString("nextPageToken","")
            }while(page.isNotBlank())
        }
        currentCoroutineContext().ensureActive()
        val listing=JSONArray(items.values())
        val info=JSONObject().put("email",email).put("folder",folder).put("name",nameOfFolder)
            .put("url",FolderLink(folder,rootKey).url)
        saveIndex(c,key,info,listing)
        return listing.length()
    }
    fun saveIndex(c:Context,key:String,info:JSONObject,items:JSONArray){
        val temp=File.createTempFile("listing",".tmp",c.filesDir)
        try{
            temp.writeText(items.toString())
            if(!temp.renameTo(index(c,key)))throw IOException("Index save failed")
        }finally{temp.delete()}
        val links=sources(c).put(key,info.put("count",items.length()).put("updated",System.currentTimeMillis()))
        c.prefs().edit().putString("driveLinks",links.toString()).apply()
    }
    fun media(c:Context,uri:Uri,offset:Long,length:Long):HttpsURLConnection{
        val key=uri.host ?: throw IOException("Missing link")
        val id=uri.lastPathSegment?.takeIf(valid::matches) ?: throw IOException("Invalid file")
        val email=sources(c).optJSONObject(key)?.getString("email") ?: throw IOException("Link removed")
        val end=if(length>0) (offset+length-1).toString() else ""
        val resourceKey=resource(id,fileKeys[key]?.get(id).orEmpty())
        val link=connect(c,key,email,"$base/$id?alt=media&supportsAllDrives=true","bytes=$offset-$end",resourceKey)
        if(offset>0 && (link.responseCode!=206 || !link.getHeaderField("Content-Range").orEmpty().startsWith("bytes $offset-"))){
            link.disconnect()
            throw IOException("Drive did not return the requested range")
        }
        return link
    }
}

class DriveSource(private val ctx:Context):BaseDataSource(true){
    private var link:HttpsURLConnection?=null
    private var stream:InputStream?=null
    private var address:Uri?=null
    private var left=-1L
    override fun getUri()=address
    override fun open(dataSpec:DataSpec):Long{
        transferInitializing(dataSpec)
        try{
            val connection=Drive.media(ctx,dataSpec.uri,dataSpec.position,dataSpec.length)
            link=connection
            left=if(dataSpec.length>=0)dataSpec.length else connection.contentLengthLong
            stream=connection.inputStream
            address=dataSpec.uri
            transferStarted(dataSpec)
            return left
        }catch(e:Exception){close();throw IOException("Drive unavailable",e)}
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int):Int{
        if(length==0)return 0
        if(left==0L)return C.RESULT_END_OF_INPUT
        val count=stream!!.read(buffer,offset,if(left<0) length else minOf(left,length.toLong()).toInt())
        if(count>0){if(left>0)left-=count;bytesTransferred(count)}
        else if(count<0 && left>0)throw EOFException()
        return count
    }
    override fun close(){
        try{stream?.close()}finally{
            stream=null;link?.disconnect();link=null
            if(address!=null){address=null;transferEnded()}
        }
    }
}
