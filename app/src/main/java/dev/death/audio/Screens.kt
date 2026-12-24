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

@Composable fun Action(title:String,image:ImageVector,primary:Boolean,click:()->Unit){
    Row(Modifier.fillMaxWidth().then(if(primary) Modifier.background(paper,RoundedCornerShape(14.dp)) else Modifier.glass(14))
        .clickable(onClick=click).heightIn(min=60.dp).padding(horizontal=18.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically){
        val fg=if(primary) ink else paper
        Icon(image,null,tint=fg);Spacer(Modifier.width(14.dp))
        Text(title,Modifier.weight(1f),fontWeight=FontWeight.Medium,color=fg)
        Icon(icon.ArrowForward,null,tint=fg)
    }
}
@Composable fun SongRow(s:Song,active:Boolean,fav:Boolean,play:()->Unit,heart:()->Unit,remove:()->Unit){
    var show by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick=play).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Cover(s,Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        TrackText(s,Modifier.weight(1f),active)
        Column(Modifier.widthIn(max=64.dp).padding(start=4.dp),horizontalAlignment=Alignment.End){
            Label(s.format,if(active) red else dim,10)
            if(s.duration>0) Label(clock(s.duration),dim,10)
        }
        Key(if(fav) icon.Favorite else icon.FavoriteBorder,"Toggle favourite",if(fav)red else dim,heart)
        if(s.picked && !s.drive && !s.treeTrack) Box {
            Icon(icon.MoreVert,"Track options",Modifier.size(30.dp,48.dp).clickable{show=true}.padding(horizontal=3.dp),tint=dim)
            DropdownMenu(expanded=show,onDismissRequest={show=false}){
                DropdownMenuItem(text={Text("Remove from library")},onClick={show=false;remove()})
            }
        }
    }

}
@Composable fun Sources(allowed:Boolean,count:Int,scan:()->Unit,pick:()->Unit,filters:()->Unit,reload:()->Unit,unlink:(String)->Unit){
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    var cache by remember { mutableStateOf(c.prefs().getBoolean("cache",true)) }
    var bytes by remember { mutableLongStateOf(-1) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(c){
        while(isActive) {
            bytes=withContext(Dispatchers.IO){runCatching { AudioCache.get(c).cacheSpace }.getOrDefault(-2L)}
            delay(2000)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=22.dp)){
        Spacer(Modifier.height(12.dp))
        AppearancePanel()
        Spacer(Modifier.height(24.dp));Label("SOURCES");Spacer(Modifier.height(12.dp))
        Action("Music filters",icon.Tune,false,filters)
        Spacer(Modifier.height(10.dp))
        Action(if(allowed)"Rescan device" else "Scan device",icon.PhoneAndroid,true,scan)
        Spacer(Modifier.height(10.dp))
        Action("Choose files",icon.FolderOpen,false,pick)
        Text("Open the file picker’s side menu to select Drive if available. Long-press to select several tracks.",color=dim,
            fontSize=14.sp,modifier=Modifier.padding(vertical=12.dp))
        Label(if(count==1)"1 FILE LINKED" else "$count FILES LINKED")
        Spacer(Modifier.height(25.dp))
        DrivePanel(reload,unlink,pick)
        Label("FILE CACHE")
        Row(verticalAlignment=Alignment.CenterVertically){
            Text("Keep recently played audio",Modifier.weight(1f),fontSize=17.sp)
            Switch(cache,{cache=it;c.prefs().edit().putBoolean("cache",it).apply()})
        }
        Text("Applies to Drive and picker files starting with the next load. Scanned device tracks play directly.",color=dim,fontSize=14.sp)
        Spacer(Modifier.height(22.dp))
        LinearProgressIndicator(progress={ (bytes/AudioCache.LIMIT.toFloat()).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth(),trackColor=panel)
        Spacer(Modifier.height(12.dp))
        Label(cacheLabel(bytes,AudioCache.LIMIT))
        Text("Only saved audio counts here. Android and Drive may store their own copies. Cached tracks can be evicted.",color=dim,fontSize=12.sp)
        TextButton(enabled=bytes>0 && !clearing,onClick={
            clearing=true
            scope.launch {
                val result=withContext(Dispatchers.IO){runCatching {
                    val disk=AudioCache.get(c)
                    disk.keys.toList().forEach { disk.removeResource(it) }
                    disk.cacheSpace
                }}
                bytes=result.getOrDefault(bytes)
                if(result.isFailure) Toast.makeText(c,"Could not clear cache",Toast.LENGTH_SHORT).show()
                clearing=false
            }
        }) {Text(if(clearing)"Clearing…" else "Clear cache")}
        val look=appearance.current
        var edit by remember {mutableStateOf(false)}
        var user by remember {mutableStateOf(look.name.orEmpty())}
        TextButton(onClick={edit=true}){Text("Edit display name")}
        if(edit) AlertDialog(onDismissRequest={edit=false},title={Text("Display name")},text={
            TextField(user,{user=it.take(32)},singleLine=true,placeholder={Text("Guest")})
        },confirmButton={TextButton(onClick={look.name=user.trim();look.save();edit=false}){Text("Save")}})
        Spacer(Modifier.height(20.dp))
    }
}
@Composable fun NowPlaying(s:Song,p:Player,playing:Boolean,revision:Int,fav:Boolean,
                           back:()->Unit,toggle:()->Unit,heart:()->Unit,queue:()->Unit) {
    var pos by remember(s.id) { mutableLongStateOf(0L) }
    var drag by remember(s.id) { mutableStateOf<Float?>(null) }
    val total=remember(s.id,revision){ p.duration.takeIf{it>0} ?: s.duration }
    val buffering=remember(revision){p.playbackState==Player.STATE_BUFFERING}
    val shuffle=remember(revision){p.shuffleModeEnabled}
    val repeat=remember(revision){p.repeatMode}
    val seekable=remember(revision){ p.isCurrentMediaItemSeekable }
    LaunchedEffect(s.id,revision){
        while(isActive){
            pos=p.currentPosition.coerceAtLeast(0L)
            if(!p.isPlaying) break
            delay(350)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){
        val artSize=minOf(maxHeight*.44f,maxWidth-52.dp,420.dp).coerceAtLeast(122.dp)
        Column(Modifier.widthIn(max=500.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(9.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Key(icon.KeyboardArrowDown,"Close player",action=back)
                Label(if(buffering) "BUFFERING" else if(playing) "NOW PLAYING" else "PAUSED",if(buffering) red else paper,12)
                Key(icon.QueueMusic,"Play queue",action=queue)
            }
            Cover(s,Modifier.size(artSize),1200,playingArt=p.mediaMetadata.artworkData)
            if(sketch){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Key(if(fav)icon.Favorite else icon.FavoriteBorder,"Favourite",if(fav) red else paper,heart)
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(s.name,Modifier.rotate(-1f),fontSize=22.sp,fontFamily=type,fontWeight=FontWeight.Bold,
                            letterSpacing=1.sp,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                        Text(s.artist,fontFamily=type,color=dim,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    Label(s.format)
                }
            } else {
                Row(verticalAlignment=Alignment.CenterVertically){
                    TrackText(s,Modifier.weight(1f),big=true)
                    Key(if(fav)icon.Favorite else icon.FavoriteBorder,"Toggle favourite",if(fav) red else paper,heart)
                }
                Row(Modifier.fillMaxWidth()){Label((s.quality?.toString() ?: s.format)+"  /  "+when{ s.drive || s.fromDrivePicker->"DRIVE";s.picked->"FILES";else->"DEVICE"},dim)}
            }
            Column {
                val fraction=drag ?: (pos.toFloat()/total.coerceAtLeast(1)).coerceIn(0f,1f)
                SeekBar(fraction,total>0 && seekable,{drag=it}){
                    drag?.let { p.seekTo((it*total).toLong()) };drag=null
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Label(clock(if(drag!=null)(fraction*total).toLong() else pos))
                    Label(if(total>0)clock(total) else "--:--")
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Key(icon.Shuffle,"Shuffle",if(shuffle)red else dim){p.shuffleModeEnabled=!shuffle}
                Key(icon.SkipPrevious,"Previous"){p.seekToPrevious()}
                if(buffering && p.playWhenReady)IconButton(onClick=toggle){CircularProgressIndicator()} else PlayKey(playing,true,toggle)
                Key(icon.SkipNext,"Next"){p.seekToNextMediaItem()}
                Key(if(repeat==Player.REPEAT_MODE_ONE) icon.RepeatOne else icon.Repeat,"Repeat",
                    if(repeat==Player.REPEAT_MODE_OFF)dim else red){
                    p.repeatMode=when(repeat){Player.REPEAT_MODE_OFF->Player.REPEAT_MODE_ALL;Player.REPEAT_MODE_ALL->Player.REPEAT_MODE_ONE;else->Player.REPEAT_MODE_OFF}
                }
            }
        }
    }
}
