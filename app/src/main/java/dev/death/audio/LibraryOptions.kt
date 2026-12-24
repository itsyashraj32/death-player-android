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

@Composable fun DrivePanel(reload:()->Unit,unlink:(String)->Unit,pick:()->Unit){
    val activity=generateSequence(LocalContext.current){(it as? android.content.ContextWrapper)?.baseContext}.filterIsInstance<Activity>().first()
    val scope=rememberCoroutineScope()
    var input by rememberSaveable {mutableStateOf("")}
    var email by rememberSaveable {mutableStateOf("")}
    var status by rememberSaveable {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var failed by rememberSaveable {mutableStateOf(false)}
    var dialog by rememberSaveable {mutableStateOf(false)}
    var version by remember { mutableIntStateOf(0) }
    val links=remember(version){Drive.sources(activity)}
    var pending by remember {mutableStateOf("")}
    var consentToken by remember {mutableStateOf<String?>(null)}
    val consent=rememberLauncherForActivityResult(StartIntentSenderForResult()){result->
        if(result.resultCode==Activity.RESULT_OK){
            consentToken=runCatching {DriveAuth.afterConsent(activity,result.data)}.getOrNull()
            if(consentToken.isNullOrBlank())status="Drive permission unavailable. Try linking again."
        } else status="Drive permission cancelled."
    }
    fun sync(account:String,folder:String,approved:String?=null){
        if(busy)return
        busy=true;failed=false;status="Connecting to Drive…"
        scope.launch{
            try{
                val count=withContext(Dispatchers.IO){Drive.sync(activity,account,folder,approved)}
                status=if(count==0)"No audio found. Check this folder and its sharing permissions." else "Indexed $count tracks."
                version++;reload()
            }catch(e:NeedsConsent){
                if(approved==null)consent.launch(IntentSenderRequest.Builder(e.sender).build())
                else status="Google permission missing. Reconnect this folder."
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                failed=true
                status=when(e){
                    is DriveFailure->driveHttpMessage(e.code,e.reason)
                    is AuthFailure->{
                        val cause=e.cause ?: e
                        val root=if(cause is java.util.concurrent.ExecutionException)cause.cause ?: cause else cause
                        authMessage(root.javaClass.simpleName,DriveAuth.statusCode(root))
                    }
                    is java.net.SocketTimeoutException, is java.net.UnknownHostException, is java.net.ConnectException -> "Drive is unreachable. Check your connection and retry."
                    is javax.net.ssl.SSLException -> "Could not verify the secure connection to Drive."
                    is org.json.JSONException -> "Drive returned an unreadable folder listing. Retry sync."
                    else -> "Could not finish indexing this folder. Check storage and try again."
                }
            }finally{busy=false}
        }
    }
    LaunchedEffect(consentToken,busy){
        val token=consentToken
        if(!busy && !token.isNullOrBlank()){
            consentToken=null
            Drive.folder(input)?.let{sync(email,it,token)}
        }
    }
    val chooser=rememberLauncherForActivityResult(StartActivityForResult()){r->
        val account=r.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        val folder=Drive.folder(input)
        if(r.resultCode==Activity.RESULT_OK && account!=null && folder!=null){
            email=account
            sync(account,folder)
        } else status="No account selected."
    }
    fun readTree(uri:android.net.Uri){
        if(busy)return
        busy=true;failed=false;status="Reading folder…"
        scope.launch{
            try {
                val count=withContext(Dispatchers.IO){indexPickedFolder(activity.applicationContext,uri)}
                status=if(count>0)"Indexed $count tracks." else "No supported audio in this folder."
                version++;reload()
            }catch(e:CancellationException){throw e}
            catch(e:Exception){failed=true;status="Android could not open the folder. Retry when it finishes loading or select individual files."}
            finally{busy=false}
        }
    }
    val folderPicker=rememberLauncherForActivityResult(OpenDocumentTree()){uri->
        if(uri!=null)readTree(uri) else {status="If Drive is missing from Android’s folder picker, select individual files.";failed=true}
    }
    Label("GOOGLE DRIVE")
    Spacer(Modifier.height(10.dp))
    for(key in links.keys()){
        val link=links.getJSONObject(key)
        Column(Modifier.fillMaxWidth().glass().padding(12.dp)){
            Text(link.getString("email"))
            Text(link.getString("folder")+" · "+link.getInt("count")+" tracks",color=dim,fontSize=12.sp)
            Row{
                TextButton(enabled=!busy,onClick={
                    if(link.has("tree"))readTree(android.net.Uri.parse(link.getString("tree")))
                    else {
                        input=link.getString("folder");email=link.getString("email")
                        sync(email,input)
                    }
                }){Text("Sync")}
                TextButton(enabled=!busy,onClick={pending=key}){Text("Remove")}
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    if(!busy)Action("Link Drive folder",icon.FolderOpen,false){failed=false;status="";dialog=true}
    else LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotEmpty())Text(status,color=dim,fontSize=14.sp,modifier=Modifier.padding(top=10.dp))
    if(failed && !busy)TextButton(onClick={failed=false;status="";pick()}){Text("Choose files from Drive")}
    if(dialog)AlertDialog(onDismissRequest={dialog=false},title={Text("Link Google Drive")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            Text("Choose a folder with Android to share only that folder. Some providers only support individual files.",color=dim,fontSize=14.sp)
            TextButton(onClick={
                dialog=false
                runCatching{folderPicker.launch(null)}.onFailure{failed=true;status="Folder picker unavailable."}
            }){Text("Choose folder with Android")}
            Spacer(Modifier.height(8.dp))
            Text("Or paste a private Drive folder link or ID to connect a Google account. Subfolders are included.")
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value=input,onValueChange={input=it},label={Text("Drive folder")},maxLines=3)
            if(input.isNotBlank() && Drive.folder(input)==null)Text("Enter a Drive folder URL or ID.",color=red)
            Spacer(Modifier.height(14.dp))
            Text("Google grants read access to all files in this account. The app scans the selected folder. For individual files, use Choose files instead.",color=dim,fontSize=14.sp)
        }
    },confirmButton={TextButton(enabled=Drive.folder(input)!=null,onClick={
        dialog=false
        runCatching{chooser.launch(AccountManager.newChooseAccountIntent(null,null,arrayOf("com.google"),null,null,null,null))}
            .onFailure {status="Google account chooser unavailable."}
    }){Text("Choose account")}},dismissButton={TextButton(onClick={dialog=false}){Text("Cancel")}})
    if(pending.isNotEmpty())AlertDialog(onDismissRequest={pending=""},title={Text("Remove folder?")},
        text={Text("Removes this folder and its audio cache from this player. Google Drive files stay intact. Manage account permissions in Google Account.")},
        confirmButton={TextButton(onClick={
            val key=pending;pending="";busy=true;status="Removing…";unlink(Drive.prefix(links.getJSONObject(key),key))
            scope.launch{
                try {withContext(Dispatchers.IO){Drive.unlink(activity,key)};status="Folder removed."}
                catch(e:Exception){status="Check folder and cache status."}
                finally{version++;busy=false;reload()}
            }
        }){Text("Remove")}},dismissButton={TextButton(onClick={pending=""}){Text("Cancel")}})
    Spacer(Modifier.height(24.dp))
}
