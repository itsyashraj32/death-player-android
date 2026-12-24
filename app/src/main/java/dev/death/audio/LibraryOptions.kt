package dev.death.audio

import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

fun Context.filters()=Filters(prefs().getStringSet("formats",emptySet()).orEmpty().toSet(),
    prefs().getBoolean("excludeRec",true),prefs().getBoolean("excludeWA",true))
fun Context.saveFilters(value:Filters){
    prefs().edit().putStringSet("formats",value.formats).putBoolean("excludeRec",value.recordings)
        .putBoolean("excludeWA",value.whatsapp).apply()
}
@Composable fun FilterDialog(init:Filters,dismiss:()->Unit,apply:(Filters)->Unit){
    var selection by remember {mutableStateOf(init)}
    AlertDialog(onDismissRequest=dismiss,title={Text("Music filters")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            Text("Leave all formats off to show all music.",color=dim,fontSize=14.sp)
            for(f in Filters.options){
                Choice(f,f in selection.formats){ checked->
                    var types=if(checked)selection.formats+f else selection.formats-f
                    if(checked && f=="Hi-Res FLAC")types-="FLAC"
                    if(checked && f=="FLAC")types-="Hi-Res FLAC"
                    selection=selection.copy(formats=types)
                }
            }
            Text("FLAC includes all resolutions. Hi-Res checks for 24-bit or higher at 44.1 kHz or above. Checking cloud files uses data.",fontSize=13.sp,color=dim)
            Spacer(Modifier.height(16.dp))
            Choice("Hide recordings",selection.recordings){selection=selection.copy(recordings=it)}
            Choice("Hide WhatsApp audio",selection.whatsapp){selection=selection.copy(whatsapp=it)}
            TextButton(onClick={selection=Filters()}){Text("Reset to defaults")}
        }
    },confirmButton={TextButton(onClick={apply(selection)}){Text("Apply")}},
    dismissButton={TextButton(onClick=dismiss){Text("Cancel")}})
}

@Composable fun DrivePanel(unlink:(String)->Unit,pick:()->Unit){
    val activity=generateSequence(LocalContext.current){(it as? android.content.ContextWrapper)?.baseContext}.filterIsInstance<Activity>().first()
    val scope=rememberCoroutineScope()
    val app=activity.applicationContext
    val prefs=remember{app.prefs()}
    var draft by remember{mutableStateOf(prefs.getString("pendingFolder","").orEmpty())}
    fun saveDraft(value:String){
        draft=value
        prefs.edit().putString("pendingFolder",value).apply()
    }
    var input by rememberSaveable {mutableStateOf(draft)}
    var requestUrl by rememberSaveable {mutableStateOf("")}
    var syncKey by rememberSaveable {mutableStateOf("")}
    var email by rememberSaveable {mutableStateOf("")}
    var status by rememberSaveable {mutableStateOf("")}
    var working by remember {mutableStateOf(false)}
    val running by FolderSync.running.collectAsState()
    val errors by FolderSync.errors.collectAsState()
    val note by FolderSync.message.collectAsState()
    val busy=working || running
    var failed by rememberSaveable {mutableStateOf(false)}
    var dialog by rememberSaveable {mutableStateOf(false)}
    val version by FolderSync.revision.collectAsState()
    val links=remember(version){Drive.sources(activity)}
    var pending by remember {mutableStateOf("")}
    var consentToken by remember {mutableStateOf<String?>(null)}
    val consent=rememberLauncherForActivityResult(StartIntentSenderForResult()){result->
        if(result.resultCode==Activity.RESULT_OK){
            consentToken=runCatching {DriveAuth.afterConsent(activity,result.data)}.getOrNull()
            if(consentToken.isNullOrBlank())status="Drive permission unavailable. Try linking again."
        } else status="Drive permission cancelled."
    }
    fun sync(account:String,folder:FolderLink,approved:String?=null){
        if(working)return
        requestUrl=folder.url
        working=true;failed=false;status="Connecting to Drive…"
        scope.launch{
            try{
                val count=FolderSync.change {
                    Drive.sync(app,account,folder,activity,approved).also {
                        if(prefs.getString("pendingFolder","")==folder.url)
                            prefs.edit().remove("pendingFolder").apply()
                    }
                }
                if(draft==folder.url){draft="";input=""}
                FolderSync.errors.value=errors-syncKey
                FolderSync.message.value=""
                status=if(count==0)"Folder linked. New music will appear after refresh." else "Indexed $count tracks."
            }catch(e:NeedsConsent){
                if(approved==null)consent.launch(IntentSenderRequest.Builder(e.sender).build())
                else status="Google permission missing. Reconnect this folder."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                failed=true
                status=folderError(e)
            }finally{working=false}
        }
    }
    LaunchedEffect(consentToken,busy){
        val token=consentToken
        if(!busy && !token.isNullOrBlank()){
            consentToken=null
            FolderLink.parse(requestUrl)?.let{sync(email,it,token)}
        }
    }
    val chooser=rememberLauncherForActivityResult(StartActivityForResult()){r->
        val account=r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        val folder=FolderLink.parse(requestUrl)
        if(r.resultCode==Activity.RESULT_OK && account!=null && folder!=null){
            email=account
            sync(account,folder)
        } else status="No account selected."
    }
    fun readTree(uri:android.net.Uri){
        if(working)return
        working=true;failed=false;status="Reading folder…"
        scope.launch{
            try {
                val count=FolderSync.change{indexPickedFolder(app,uri)}
                FolderSync.errors.value=errors-syncKey
                FolderSync.message.value=""
                status=if(count>0)"Indexed $count tracks." else "Folder linked. New music will appear after refresh."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){failed=true;status="Android could not open the folder. Retry when it finishes loading or select individual files."}
            finally{working=false}
        }
    }
    val folderPicker=rememberLauncherForActivityResult(OpenDocumentTree()){uri->
        if(uri!=null)readTree(uri) else {status="If Drive is missing from Android’s folder picker, select individual files.";failed=true}
    }
    Label("GOOGLE DRIVE")
    Spacer(Modifier.height(10.dp))
    if(links.length()>0){
        Text("Linked folders refresh when the app opens. Use Refresh in Collection to check again.",color=dim,fontSize=13.sp)
        if(note.isNotBlank())Text(note,color=dim,fontSize=12.sp)
        Spacer(Modifier.height(10.dp))
    }
    if(draft.isNotEmpty()){
        Column(Modifier.fillMaxWidth().glass().padding(12.dp)){
            Label("SAVED LINK · NOT CONNECTED")
            Text(draft,fontSize=12.sp,color=dim)
            Row{
                TextButton(enabled=!busy,onClick={input=draft;status="";failed=false;dialog=true}){Text("Connect")}
                TextButton(enabled=!busy,onClick={saveDraft("");input="";failed=false;status=""}){Text("Forget link")}
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    for(key in links.keys()){
        val link=links.getJSONObject(key)
        val folder=if(link.has("tree"))null else FolderLink.parse(link.optString("url").ifBlank{link.getString("folder")})
        Column(Modifier.fillMaxWidth().glass().padding(12.dp)){
            Text(link.optString("name").ifBlank{link.getString("folder")}+" · "+link.getInt("count")+" tracks")
            Text(link.getString("email"),color=dim,fontSize=12.sp)
            if(folder!=null)androidx.compose.foundation.text.selection.SelectionContainer {
                Text(folder.url,color=dim,fontSize=12.sp)
            }
            val updated=link.optLong("updated")
            if(updated>0)Text("Last synced "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,
                java.text.DateFormat.SHORT).format(java.util.Date(updated)),fontSize=12.sp,color=dim)
            errors[key]?.let{Text(it,color=red,fontSize=12.sp)}
            Row{
                TextButton(enabled=!busy,onClick={
                    syncKey=key
                    if(link.has("tree"))readTree(android.net.Uri.parse(link.getString("tree")))
                    else if(folder!=null){
                        email=link.getString("email")
                        sync(email,folder)
                    }
                }){Text("Sync")}
                TextButton(enabled=!busy,onClick={pending=key}){Text("Remove")}
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if(!busy)Action("Link Drive folder",icon.FolderOpen,false){input="";failed=false;status="";dialog=true}
    else LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotEmpty())Text(status,color=dim,fontSize=14.sp,modifier=Modifier.padding(top=10.dp))
    if(failed && !busy)TextButton(onClick={failed=false;status="";pick()}){Text("Choose files from Drive")}
    if(dialog)AlertDialog(onDismissRequest={dialog=false},title={Text("Link Google Drive")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            Text("Choose a folder with Android to share only that folder. Some providers only support individual files.",color=dim,fontSize=14.sp)
            TextButton(onClick={
                dialog=false;syncKey=""
                runCatching{folderPicker.launch(null)}.onFailure{failed=true;status="Folder picker unavailable."}
            }){Text("Choose folder with Android")}
            Spacer(Modifier.height(8.dp))
            Text("Paste a Drive folder link or ID once. Sign in with an account that can read it. The folder can stay private. Subfolders are included.")
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value=input,onValueChange={input=it},label={Text("Drive folder")},maxLines=3)
            if(input.isNotBlank() && FolderLink.parse(input)==null)Text("Enter a Drive folder URL or ID.",color=red)
            Spacer(Modifier.height(14.dp))
            Text("Google grants read access to all files in this account. The app scans the selected folder. For individual files, use Choose files instead.",color=dim,fontSize=14.sp)
        }
    },confirmButton={TextButton(enabled=FolderLink.parse(input)!=null,onClick={
        val selected=FolderLink.parse(input) ?: return@TextButton
        requestUrl=selected.url
        saveDraft(requestUrl)
        syncKey=""
        dialog=false
        runCatching{chooser.launch(AccountManager.newChooseAccountIntent(null,null,arrayOf("com.google"),null,null,null,null))}
            .onFailure {status="Google account chooser unavailable."}
    }){Text("Choose account")}},dismissButton={TextButton(onClick={dialog=false}){Text("Cancel")}})
    if(pending.isNotEmpty())AlertDialog(onDismissRequest={pending=""},title={Text("Remove folder?")},
        text={Text("Removes this folder and its audio cache from this player. Google Drive files stay intact. Manage account permissions in Google Account.")},
        confirmButton={TextButton(onClick={
            val key=pending;pending="";working=true;status="Removing…";unlink(Drive.prefix(links.getJSONObject(key),key))
            scope.launch{
                try {FolderSync.change{Drive.unlink(app,key)}
                    FolderSync.errors.value=errors-key
                    FolderSync.message.value=""
                    status="Folder removed."}
                catch(e:Exception){status="Check folder and cache status."}
                finally{working=false}
            }
        }){Text("Remove")}},dismissButton={TextButton(onClick={pending=""}){Text("Cancel")}})
    Spacer(Modifier.height(24.dp))
}
