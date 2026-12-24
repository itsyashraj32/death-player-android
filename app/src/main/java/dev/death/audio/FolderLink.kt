package dev.death.audio

import java.net.URI

// Persist only the Drive folder ID and optional resource key. Discard tracking and account hints.
data class FolderLink(val id:String,val resourceKey:String="") {
    val url:String get()="https://drive.google.com/drive/folders/$id"+
        if(resourceKey.isEmpty()) "" else "?resourcekey=$resourceKey"
    companion object {
        private val valid=Regex("[A-Za-z0-9_-]{8,180}")
        private val folderPath=Regex("/(?:drive/)?(?:u/[0-9]+/)?folders/([A-Za-z0-9_-]{8,180})/?")
        @JvmStatic fun parse(value:String):FolderLink? {
            val raw=value.trim()
            if(valid.matches(raw))return FolderLink(raw)
            val uri=runCatching {URI(raw)}.getOrNull() ?: return null
            if(!uri.scheme.equals("https",true) || !uri.host.equals("drive.google.com",true) ||
                uri.userInfo!=null || uri.port !in listOf(-1,443))return null
            val id=folderPath.matchEntire(uri.rawPath.orEmpty())?.groupValues?.get(1) ?: return null
            val resource=uri.rawQuery.orEmpty().split('&').firstOrNull {
                it.substringBefore('=').equals("resourcekey",true)
            }?.substringAfter('=',"").orEmpty()
            if(resource.isNotEmpty() && !resource.matches(Regex("[A-Za-z0-9_-]{1,256}")))return null
            return FolderLink(id,resource)
        }
    }
}

// Repeated IDs can occur across pages. Do not publish a partial listing on an incomplete scan.
class FolderListing<T> {
    private val entries=linkedMapOf<String,T>()
    private val visited=hashSetOf<String>()
    private val pages=hashSetOf<Pair<String,String>>()
    fun visit(id:String)=visited.add(id)
    fun page(parent:String,token:String) {
        if(!pages.add(parent to token))throw java.io.IOException("Repeated folder page")
    }
    fun add(id:String,entry:T){entries[id]=entry}
    fun values()=entries.values.toList()
}

fun <T> sortedLibrary(items:List<T>,id:(T)->String,title:(T)->String):List<T> =
    items.distinctBy(id).sortedWith(compareBy<T>{title(it).trim().lowercase()}.thenBy(id))

// Only a complete directory listing replaces its previous snapshot. Failures stay per folder.
suspend fun refreshEachFolder(
    keys:List<String>,
    scan:suspend (String)->Unit,
    explain:(Exception)->String
):Map<String,String>{
    val failures=mutableMapOf<String,String>()
    for(key in keys){
        try{scan(key)}
        catch(e:java.util.concurrent.CancellationException){throw e}
        catch(e:Exception){failures[key]=explain(e)}
    }
    return failures
}
