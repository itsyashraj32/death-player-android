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

import androidx.compose.animation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.*

@Composable fun Header(find:Boolean,query:String,change:(String)->Unit,search:(Boolean)->Unit){
    val requester=remember {FocusRequester()}
    Box(Modifier.fillMaxWidth().height(68.dp),contentAlignment=Alignment.CenterEnd){
        if(!find) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Wordmark()
            Spacer(Modifier.weight(1f))
            Key(icon.Search,"Search music"){search(true)}
        }
        AnimatedVisibility(find,enter=expandHorizontally(expandFrom=Alignment.End)+fadeIn(),
            exit=shrinkHorizontally(shrinkTowards=Alignment.End)+fadeOut()){
            LaunchedEffect(Unit){requester.requestFocus()}
            Row(Modifier.fillMaxWidth().glass(24).padding(start=16.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(icon.Search,null,tint=dim)
                Box(Modifier.weight(1f).padding(horizontal=12.dp)){
                    if(query.isEmpty()) Text("Search your music",color=dim)
                    BasicTextField(query,change,Modifier.fillMaxWidth().focusRequester(requester)
                        .semantics {contentDescription="Track, artist or format"},singleLine=true,
                        textStyle=TextStyle(color=paper,fontSize=16.sp),cursorBrush=SolidColor(red))
                }
                Key(icon.Close,"Close search"){search(false)}
            }
        }
    }
}
@Composable fun Home(songs:List<Song>,recent:List<Song>,favs:Set<String>,play:(List<Song>,Int)->Unit,
    open:(Int)->Unit,choose:()->Unit,scan:()->Unit) {
    val name=appearance.current.name.orEmpty()
    val picks=if(recent.isEmpty()) songs.take(4) else recent.take(4)
    val loved=remember(favs,songs){songs.filter { it.id in favs }}
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())){
        Spacer(Modifier.height(10.dp))
        Text(if(name.isBlank()) "Hi there" else "Hi, $name",fontSize=32.sp,letterSpacing=(-.8).sp,
            fontFamily=if(sketch)type else FontFamily.Default,maxLines=2,overflow=TextOverflow.Ellipsis)
        if(songs.isEmpty()){
            Box(Modifier.fillMaxWidth().padding(vertical=22.dp),contentAlignment=Alignment.Center){
                Disc(Modifier.size(178.dp),6,true)
            }
            Text("Add your music",fontSize=23.sp)
            Spacer(Modifier.height(18.dp));Action("Scan device",icon.PhoneAndroid,true,scan)
            Spacer(Modifier.height(10.dp));Action("Choose files",icon.FolderOpen,false,choose)
        } else {
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(if(recent.isEmpty())"From your collection" else "Recently played",Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Medium)
                TextButton(onClick={open(0)}){Text("View all")}
            }
            val sk=sketch
            picks.chunked(2).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    row.forEachIndexed { col,s ->
                        Column(Modifier.weight(1f).clickable {
                            if(recent.isEmpty())play(songs,2*r+col) else play(recent,2*r+col)
                        }) {
                            val tile=Modifier.fillMaxWidth().aspectRatio(1f)
                            Box(if(sk) tile else tile.glass(14),contentAlignment=Alignment.Center){
                                Cover(s,Modifier.fillMaxSize(),640)
                            }
                            Spacer(Modifier.height(8.dp))
                            TrackText(s,Modifier.fillMaxWidth())
                        }
                    }
                    if(row.size==1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
            }
            if(loved.isNotEmpty()){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Favourites",Modifier.weight(1f),fontSize=18.sp)
                    Key(icon.ArrowForward,"All favourites"){open(3)}
                }
                loved.take(3).forEachIndexed {i,s->
                    Row(Modifier.fillMaxWidth().clickable {play(loved,i)}.padding(vertical=7.dp),
                        verticalAlignment=Alignment.CenterVertically){
                        Cover(s,Modifier.size(44.dp));Spacer(Modifier.width(12.dp));TrackText(s,Modifier.weight(1f))
                        Icon(icon.PlayArrow,"Play")
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
