package dev.death.audio

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun folderError(e:Exception):String = when(e){
    is NeedsConsent -> "Tap Sync to renew Google access."
    is DriveFailure -> driveHttpMessage(e.code,e.reason)
    is AuthFailure -> {
        val cause=e.cause ?: e
        val root=if(cause is java.util.concurrent.ExecutionException)cause.cause ?: cause else cause
        authMessage(root.javaClass.simpleName,DriveAuth.statusCode(root))
    }
    is java.net.SocketTimeoutException, is java.net.UnknownHostException, is java.net.ConnectException ->
        "Drive is unreachable. Check your connection and refresh."
    is javax.net.ssl.SSLException -> "Could not verify the secure connection to Drive."
    is org.json.JSONException -> "Unreadable folder listing. Retry sync."
    is SecurityException -> "Folder access expired. Select this folder again."
    else -> "Could not finish indexing. Check the provider and retry."
}

// Interactive links, refreshes and removal use the same lock. Never let a late scan undo removal.
object FolderSync {
    private val gate=Mutex()
    val running=MutableStateFlow(false)
    val revision=MutableStateFlow(0)
    val message=MutableStateFlow("")
    val errors=MutableStateFlow<Map<String,String>>(emptyMap())

    suspend fun <T> change(block:suspend ()->T):T = gate.withLock {
        running.value=true
        try {
            withContext(Dispatchers.IO){block()}
        } finally {
            revision.value++
            running.value=false
        }
    }

    suspend fun refresh(ctx:Context){
        if(running.value)return
        val c=ctx.applicationContext
        if(Drive.sources(c).length()==0)return
        change {
            val links=Drive.sources(c)
            val keys=links.keys().asSequence().toList()
            val failures=refreshEachFolder(keys,{key->
                currentCoroutineContext().ensureActive()
                val info=links.getJSONObject(key)
                if(info.has("tree"))indexPickedFolder(c,Uri.parse(info.getString("tree")))
                else {
                    val link=FolderLink.parse(info.optString("url").ifBlank{info.getString("folder")})
                        ?: throw java.io.IOException("Invalid saved folder")
                    // Never supply an activity to a silent refresh.
                    Drive.sync(c,info.getString("email"),link)
                }
            },::folderError)
            val synced=keys.size-failures.size
            errors.value=failures
            message.value=when {
                failures.isNotEmpty() -> "Refreshed $synced of ${links.length()} folders. Previous tracks kept for failed folders. See Menu."
                synced==1 -> "Folder refreshed."
                else -> "$synced folders refreshed."
            }
        }
    }
}
