package dev.death.audio

import android.content.*
import android.os.*
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.media3.common.*
import androidx.media3.session.*
import kotlinx.coroutines.*

private fun playerIsDrive(p:Player?)=p?.currentMediaItem?.mediaId?.startsWith("gdrive://")==true

class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        volumeControlStream=android.media.AudioManager.STREAM_MUSIC
        setContent { Root(this) }
    }
}
@Composable fun PlayerApp(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val prefs=remember { ctx.prefs() }
    val access=if(Build.VERSION.SDK_INT>=33) "android.permission.READ_MEDIA_AUDIO" else "android.permission.READ_EXTERNAL_STORAGE"
    var allowed by remember { mutableStateOf(ctx.checkSelfPermission(access)==0) }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    var fav by remember { mutableStateOf(prefs.getStringSet("favs",emptySet())!!.toSet()) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var search by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var previous by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var queue by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<Player?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    fun msg(value:String)=Toast.makeText(ctx,value,Toast.LENGTH_LONG).show()
    fun heart(s:Song){
        fav=if(s.id in fav) fav-s.id else fav+s.id
        prefs.edit().putStringSet("favs",fav).apply()
    }
    val permission=rememberLauncherForActivityResult(RequestPermission()){ granted ->
        allowed=granted
        if(granted){ refresh++;filter=0;page=2 }
        else msg("Music access is off. Select files individually or enable access in App info.")
    }
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()){ list ->
        if(list.isNotEmpty()) scope.launch {
            loading=true
            val skipped=withContext(Dispatchers.IO){ ctx.addDocuments(list) }
            if(skipped>0) msg("Could not keep access to $skipped file(s). Try another provider.")
            page=2;search=false;query="";filter=0;refresh++
        }
    }
    fun choose(){ picker.launch(arrayOf("audio/*","application/ogg","application/x-flac")) }
    fun scan(){
        if(ctx.checkSelfPermission(access)==0) { allowed=true;refresh++;filter=0;page=2 }
        else permission.launch(access)
    }
    var all by remember {mutableStateOf(emptyList<Song>())}
    var unreadable by remember {mutableIntStateOf(0)}
    var status by remember {mutableStateOf("")}
    var options by remember {mutableStateOf(ctx.filters())}
    var filtersOpen by remember {mutableStateOf(false)}
    var bindAttempt by remember {mutableIntStateOf(0)}
    val folderRevision by FolderSync.revision.collectAsState()
    val syncing by FolderSync.running.collectAsState()
    val syncNote by FolderSync.message.collectAsState()
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner){
        val listener=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_START)scope.launch {
                // Let the stored library draw first and any returning account picker finish.
                delay(600)
                FolderSync.refresh(ctx)
            }
        }
        owner.lifecycle.addObserver(listener)
        onDispose { owner.lifecycle.removeObserver(listener) }
    }
    LaunchedEffect(refresh,allowed,options,folderRevision){
        loading=true
        try{
            val local=withContext(Dispatchers.IO){runCatching {if(allowed)ctx.deviceTracks() else emptyList()}}
            if(local.isFailure)msg("Could not scan this device. Check music permissions.")
            all=withContext(Dispatchers.IO){
                sortedLibrary(local.getOrDefault(emptyList())+ctx.documents()+Drive.tracks(ctx),Song::id,Song::name)
            }
            if("Hi-Res FLAC" in options.formats && all.any{it.picked}){
                val quick=withContext(Dispatchers.IO){ctx.filteredLibrary(all.filterNot{it.picked},options)}
                songs=quick.first
                unreadable=quick.second
            }
            val result=withContext(Dispatchers.IO){ctx.filteredLibrary(all,options)}
            songs=result.first
            unreadable=result.second
        } finally {loading=false}
    }
    DisposableEffect(ctx,bindAttempt){
        val listener=object:Player.Listener {
            override fun onEvents(player:Player,events:Player.Events){ revision++ }
            override fun onPlayWhenReadyChanged(playWhenReady:Boolean,reason:Int) {
                if(!playWhenReady && reason==Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS)
                    msg("Audio focus lost. Close other audio or calls, then press Play.")
            }
            override fun onPlayerError(error:PlaybackException){
                val drive=playerIsDrive(controller)
                status=error.errorCodeName+" · "+when {
                    drive -> "Check connection or sync Drive again in Menu."
                    error.errorCode==PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "Choose this file again or allow music access."
                    else -> "Check file access and audio format."
                }
            }
        }
        val connection=object:ServiceConnection{
            override fun onServiceConnected(name:ComponentName,binder:IBinder){
                val engine=(binder as Playback.LocalBinder).engine
                controller=engine
                engine.addListener(listener)
                revision++
            }
            override fun onServiceDisconnected(name:ComponentName){controller=null;status="Playback service disconnected."}
            override fun onBindingDied(name:ComponentName){controller=null;status="Playback service stopped."}
        }
        val bound=runCatching{ctx.bindService(Intent(ctx,Playback::class.java).setAction(Playback.LOCAL),connection,Context.BIND_AUTO_CREATE)}.getOrDefault(false)
        if(!bound)status="Unable to connect to playback."
        onDispose { controller?.removeListener(listener);if(bound)ctx.unbindService(connection) }
    }
    val p=controller
    val index=remember(all){ all.associateBy { it.id } }
    val current=remember(revision,p,index){ p?.currentMediaItem?.let { index[it.mediaId] } }
    val playing=remember(revision,p){p?.isPlaying==true}
    val waiting=remember(revision,p){p?.playWhenReady==true && p.playbackState==Player.STATE_BUFFERING}
    LaunchedEffect(p,playing,waiting,current?.id,p?.playbackSuppressionReason,p?.playbackState){
        if(p==null || current==null)return@LaunchedEffect
        if(p.isPlaying){
            val sound=ctx.getSystemService(android.media.AudioManager::class.java)
            status=if(sound.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==0)"Media volume is muted. Use the volume buttons." else ""
        } else if(p.playbackSuppressionReason!=Player.PLAYBACK_SUPPRESSION_REASON_NONE){
            status="Playback interrupted. Check audio focus or connected headphones."
        } else if(waiting){
            delay(12000)
            if(p.playbackState==Player.STATE_BUFFERING)status="Loading is taking too long. Retry to bypass the cache."
        } else if(p.playerError==null && !p.playWhenReady && p.playbackState==Player.STATE_READY)status=""
    }
    val shown=remember(filter,query,songs,fav,search) {
        songs.filter { s -> (search || when(filter){1-> !s.picked;2->s.picked && !s.drive;3->s.id in fav;4->s.drive || s.fromDrivePicker;else->true}) &&
            (s.name.contains(query,true)||s.artist.contains(query,true)||s.format.contains(query,true)) }
    }
    fun play(i:Int,items:List<Song> = shown){
        if(p==null){ msg("Player is starting. Try again in a moment.");return }
        if(i !in items.indices)return
        status=""
        p.stop()
        p.volume=1f
        p.setMediaItems(items.map { it.item() },i,0L)
        p.prepare()
        p.play()
    }
    fun toggle(){
        if(p==null)return
        if(playing || waiting) p.pause() else {
            if(p.playbackState==Player.STATE_ENDED) p.seekToDefaultPosition()
            if(p.playbackState==Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }
    fun remove(s:Song){
        if(p!=null) for(i in p.mediaItemCount-1 downTo 0) if(p.getMediaItemAt(i).mediaId==s.id) p.removeMediaItem(i)
        if(s.id in fav) heart(s)
        scope.launch { withContext(Dispatchers.IO){ctx.forget(s)};refresh++ }
    }
    var recentIds by remember { mutableStateOf(prefs.getString("recent","").orEmpty().split("\n").filter {it.isNotBlank()}) }
    LaunchedEffect(current?.id,playing,revision) {
        if(current!=null && p?.isPlaying==true && recentIds.firstOrNull()!=current.id){
            recentIds=(listOf(current.id)+recentIds).distinct().take(20)
            prefs.edit().putString("recent",recentIds.joinToString("\n")).apply()
        }
    }
    val recent=remember(songs,recentIds){
        val available=songs.associateBy {it.id}
        recentIds.mapNotNull {available[it]}
    }
    fun navigate(i:Int){
        if(page!=1 && i==1) previous=page
        page=i;search=false;query=""
        if(i==2)filter=0
    }
    BackHandler(page!=0||search||queue){
        when {
            queue->queue=false
            search->{search=false;query=""}
            page==1->navigate(previous)
            page==2 && filter!=0->filter=0
            else->navigate(0)
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
        if(page!=1)Header(search,query,{query=it},{search=it;query=""})
        if(status.isNotBlank()) Row(Modifier.fillMaxWidth().glass().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
            Text(status,Modifier.weight(1f),fontSize=13.sp,maxLines=4,overflow=TextOverflow.Ellipsis)
            TextButton(onClick={
                status=""
                if(p==null)bindAttempt++ else if(current!=null){
                    Playback.retryDirect.add(current.id)
                    val pos=p.currentPosition.coerceAtLeast(0)
                    val q=(0 until p.mediaItemCount).map{p.getMediaItemAt(it)}
                    val at=p.currentMediaItemIndex
                    p.stop();p.setMediaItems(q,at,pos);p.prepare();p.play()
                }
            }){Text("Retry")}
            Key(icon.Close,"Dismiss"){status=""}
        }
        if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        Box(Modifier.weight(1f).fillMaxWidth()){
            when {
                page==3 && !search->Sources(allowed,all.count{it.picked && !it.drive},{scan()},{choose()},
                    {filtersOpen=true},{key->
                        if(p!=null)for(i in p.mediaItemCount-1 downTo 0)
                            if(p.getMediaItemAt(i).mediaId.startsWith(key))p.removeMediaItem(i)
                    })
                page==1 && p!=null && current!=null -> NowPlaying(current,p,playing,revision,current.id in fav,
                    {navigate(previous)},{toggle()},{heart(current)},{queue=true})
                loading && songs.isEmpty()-> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                page==1 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),horizontalAlignment=Alignment.CenterHorizontally){
                    Spacer(Modifier.height(40.dp))
                    Disc(Modifier.size(208.dp),4,true)
                    Spacer(Modifier.height(28.dp))
                    Text("Nothing playing",fontSize=23.sp)
                    Spacer(Modifier.height(20.dp))
                    Action("Open collection",icon.Layers,false){navigate(2)}
                }
                page==0 && !search && all.isNotEmpty() && songs.isEmpty()->Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                    Action("No matches · Change filters",icon.Tune,false){filtersOpen=true}
                }
                page==0 && !search->Home(songs,recent,fav,{items,i->play(i,items);navigate(1)},
                    {navigate(2);filter=it},{choose()},{scan()})
                else->Column(Modifier.fillMaxSize()){
                    if(!search)Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Collection",fontSize=32.sp,letterSpacing=(-.9).sp,fontFamily=if(sketch)type else FontFamily.Default)
                        Spacer(Modifier.weight(1f))
                        Label(if(loading)"…" else shown.size.toString())
                        Key(icon.Tune,"Music filters",if(options!=Filters())red else paper){filtersOpen=true}
                        if(Drive.sources(ctx).length()>0)Key(icon.Refresh,"Refresh linked folders",if(syncing)red else paper){
                            if(!syncing)scope.launch{FolderSync.refresh(ctx)}
                        }
                        Key(icon.Add,"Choose files"){choose()}
                    }
                    if(!search && (filter==4 || filter==2) && (syncing || syncNote.isNotEmpty()))
                        Text(if(syncing)"Refreshing folders…" else syncNote,color=dim,fontSize=12.sp)
                    if(!search && options.formats.isNotEmpty())Text(options.formats.joinToString(" · "),fontSize=13.sp,color=dim,modifier=Modifier.clickable{filtersOpen=true})
                    if(!search && unreadable>0)Text("$unreadable FLAC headers unavailable",color=dim,fontSize=13.sp)
                    if(!search) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(21.dp)){
                        listOf("All","Device","Files","Favourites","Drive").forEachIndexed { i,title->
                            Column(Modifier.clickable{filter=i}.padding(top=14.dp,bottom=10.dp)) {
                                Text(title,color=if(filter==i) paper else dim,fontSize=15.sp)
                                Spacer(Modifier.height(9.dp))
                                Box(Modifier.size(21.dp,2.dp).background(if(filter==i) red else Color.Transparent))
                            }
                        }
                    }
                    if(shown.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                        if(search) Text("No matching tracks",color=dim)
                        else if(all.isNotEmpty() && songs.isEmpty()) Action("Change filters",icon.Tune,false){filtersOpen=true}
                        else when(filter){
                            4->Action("Manage Drive",icon.FolderOpen,false){navigate(3)}
                            2->Action("Choose files",icon.FolderOpen,true){choose()}
                            3->Text("Tap a heart to save a track here.",color=dim)
                            else->Column{
                                Action("Scan device",icon.PhoneAndroid,true){scan()}
                                Spacer(Modifier.height(10.dp))
                                Action("Choose files",icon.FolderOpen,false){choose()}
                            }
                        }
                    } else key(filter,query){
                        LazyColumn(Modifier.weight(1f)) {
                            itemsIndexed(shown,key={_,s->s.id}){ i,s ->
                                SongRow(s,s==current,s.id in fav,{play(i)},{heart(s)},{remove(s)})
                            }
                        }
                    }
                }
            }
        }
        if(current!=null && p!=null && page!=1 && !search){
            Row(Modifier.fillMaxWidth().padding(top=6.dp).glass().clickable{navigate(1)}.padding(9.dp),
                verticalAlignment=Alignment.CenterVertically){
                Cover(current,Modifier.size(44.dp),playingArt=p.mediaMetadata.artworkData)
                Spacer(Modifier.width(10.dp));TrackText(current,Modifier.weight(1f))
                if(waiting)IconButton(onClick={toggle()}){CircularProgressIndicator(Modifier.size(24.dp))}else PlayKey(playing){ toggle() }
                Key(icon.SkipNext,"Next"){p.seekToNextMediaItem()}
            }
        }
        if(!search) Dock(page){navigate(it)}
    }
    if(filtersOpen) FilterDialog(options,{filtersOpen=false}){ value->
        ctx.saveFilters(value);options=value;filtersOpen=false;filter=0
    }
    if(queue && p!=null) AlertDialog(onDismissRequest={queue=false},title={Text("Play queue")},text={
        LazyColumn(Modifier.heightIn(max=360.dp)){
            items(p.mediaItemCount){ i ->
                val entry=p.getMediaItemAt(i)
                Text(entry.mediaMetadata.title?.toString() ?: "Audio",maxLines=2,overflow=TextOverflow.Ellipsis,
                    color=if(i==p.currentMediaItemIndex)red else paper,
                    modifier=Modifier.fillMaxWidth().clickable { p.seekToDefaultPosition(i);p.prepare();p.play();queue=false }.padding(vertical=14.dp))
            }
        }
    },confirmButton={TextButton(onClick={queue=false}){Text("Close")}})
}

