package dev.death.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document as Doc
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

// ASK only for read access to the directory the user selected in Android's picker.
suspend fun indexPickedFolder(ctx:Context,tree:Uri):Int {
    require(tree.scheme=="content" && Docs.isTreeUri(tree))
    val resolver=ctx.contentResolver
    val key=java.util.UUID.nameUUIDFromBytes(tree.toString().toByteArray()).toString()
    val existed=Drive.sources(ctx).has(key)
    if(!resolver.persistedUriPermissions.any{it.uri==tree && it.isReadPermission})
        resolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION)
    var keep=existed
    try {
        val root=Docs.getTreeDocumentId(tree)
        val name=resolver.query(Docs.buildDocumentUriUsingTree(tree,root),arrayOf(Doc.COLUMN_DISPLAY_NAME),null,null,null)
            ?.use{if(it.moveToFirst())it.getString(0) else null} ?: "Selected folder"
        val cols=arrayOf(Doc.COLUMN_DOCUMENT_ID,Doc.COLUMN_DISPLAY_NAME,Doc.COLUMN_MIME_TYPE,Doc.COLUMN_LAST_MODIFIED)
        val queue=ArrayDeque<Pair<String,String>>()
        val listing=FolderListing<JSONObject>()
        queue.add(root to "$name/")
        while(queue.isNotEmpty()){
            currentCoroutineContext().ensureActive()
            val (folder,path)=queue.removeFirst()
            if(!listing.visit(folder))continue
            val uri=Docs.buildChildDocumentsUriUsingTree(tree,folder)
            val cursor=resolver.query(uri,cols,null,null,null) ?: throw IOException("Folder unavailable")
            cursor.use {
                if(it.extras.containsKey(Docs.EXTRA_ERROR) || it.extras.getBoolean(Docs.EXTRA_LOADING))throw IOException("Folder loading")
                while(it.moveToNext()){
                    currentCoroutineContext().ensureActive()
                    val id=it.getString(0) ?: continue
                    val file=it.getString(1) ?: continue
                    val mime=it.getString(2).orEmpty()
                    if(mime==Doc.MIME_TYPE_DIR)queue.add(id to (path+file+"/"))
                    else if(Drive.isAudio(file,mime))listing.add(id,JSONObject().put("id",id).put("name",file)
                        .put("path",path).put("version",it.getString(3).orEmpty()))
                }
            }
        }
        currentCoroutineContext().ensureActive()
        val tracks=JSONArray(listing.values())
        val label=if(tree.authority.orEmpty().contains("google.android.apps.docs"))"Google Drive" else "Android folder"
        val info=JSONObject().put("tree",tree.toString()).put("folder",name).put("email",label)
        Drive.saveIndex(ctx,key,info,tracks)
        keep=true
        return tracks.length()
    } finally {
        if(!keep)runCatching{resolver.releasePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION)}
    }
}
