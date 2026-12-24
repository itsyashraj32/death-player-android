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

import androidx.compose.ui.layout.ContentScale
import androidx.core.view.WindowCompat
import androidx.compose.runtime.saveable.rememberSaveable
import android.graphics.ImageDecoder
import java.io.File
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions

class Look(val prefs:SharedPreferences) {
    var style by mutableStateOf(prefs.getBoolean("scribble",false))
    var mode by mutableIntStateOf(prefs.getInt("appearance",0))
    var graph by mutableStateOf(prefs.getBoolean("graph",true))
    var wall by mutableStateOf(prefs.getString("wall",null))
    var name by mutableStateOf(prefs.getString("name",null))
    fun save(){
        prefs.edit().putBoolean("scribble",style).putInt("appearance",mode)
            .putBoolean("graph",graph).putString("wall",wall).putString("name",name).apply()
    }
}
val appearance=staticCompositionLocalOf<Look>{error("No theme")}
val night=staticCompositionLocalOf { true }
val ink:Color @Composable get()=MaterialTheme.colorScheme.background
val paper:Color @Composable get()=MaterialTheme.colorScheme.onBackground
val red:Color @Composable get()=MaterialTheme.colorScheme.primary
val dim:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
val panel:Color @Composable get()=MaterialTheme.colorScheme.surfaceContainer
val sketch:Boolean @Composable get()=appearance.current.style
val type:FontFamily @Composable get()=if(sketch) FontFamily.Serif else FontFamily.Monospace

@Composable fun Root(activity:ComponentActivity){
    val look=remember {Look(activity.prefs())}
    val dark=when(look.mode){1->false;2->true;else->isSystemInDarkTheme()}
    val bg=if(dark)Color.Black else if(look.style) Color(0xFFFFFDF8) else Color(0xFFF8F8F7)
    val fg=if(dark)Color(0xFFF8F7F2) else Color(0xFF151514)
    val palette=(if(dark) darkColorScheme() else lightColorScheme()).copy(
        background=bg,surface=bg,onSurface=fg,onBackground=fg,primary=if(dark)Color(0xffff6358) else Color(0xffbe2924),
        onPrimary=Color.White,onSurfaceVariant=if(dark) Color(0xffbfbfbe) else Color(0xff4c4c50),
        surfaceContainer=if(dark)Color(0xff202022) else Color(0xffe8e7e5),
        surfaceContainerHigh=if(dark) Color(0xff232325) else Color(0xfff5f4f2))
    SideEffect {
        val window=activity.window
        WindowCompat.getInsetsController(window,window.decorView).run{
            isAppearanceLightStatusBars=!dark
            isAppearanceLightNavigationBars=!dark
        }
        if(Build.VERSION.SDK_INT<35) {
            window.statusBarColor=bg.toArgb()
            window.navigationBarColor=bg.toArgb()
        }
    }
    CompositionLocalProvider(appearance provides look,night provides dark){
        MaterialTheme(colorScheme=palette) {
            Surface(Modifier.fillMaxSize(),color=bg){
                Box(Modifier.fillMaxSize()){
                    CanvasBackground(look)
                    Box(Modifier.safeDrawingPadding().imePadding().widthIn(max=660.dp).fillMaxSize().align(Alignment.Center)){
                        if(look.name==null) Welcome(look) else PlayerApp()
                    }
                }
            }
        }
    }
}
@Composable private fun CanvasBackground(look:Look){
    val fg=paper
    val ctx=LocalContext.current
    val filename=look.wall
    if(filename!=null) {
        val img by produceState<ImageBitmap?>(null,filename){
            value=withContext(Dispatchers.IO){runCatching {
                android.graphics.BitmapFactory.decodeFile(File(ctx.filesDir,filename).path)?.asImageBitmap()
            }.getOrNull()}
        }
        img?.let {Image(it,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop,alpha=if(night.current).42f else .29f)}
        return
    }
    if(!look.graph || look.style) return
    Canvas(Modifier.fillMaxSize()){
        val unit=22.dp.toPx()
        val dx=(size.width/2)%unit
        val dy=12.dp.toPx()
        for(i in 0..(size.width/unit).toInt()){
            val x=dx+i*unit
            drawLine(fg.copy(alpha=if(i%5==1).105f else .047f),Offset(x,0f),Offset(x,size.height),.6.dp.toPx())
        }
        for(i in 0..(size.height/unit).toInt()){
            val y=dy+i*unit
            drawLine(fg.copy(alpha=if(i%5==3).105f else .047f),Offset(0f,y),Offset(size.width,y),.6.dp.toPx())
            if(i%5==3) for(k in 1..(size.width/unit).toInt() step 5){
                val o=Offset(dx+unit*k,y)
                val l=3.dp.toPx()
                drawLine(fg.copy(alpha=.24f),o-Offset(l,0f),o+Offset(l,0f),1.7f)
                drawLine(fg.copy(alpha=.24f),o-Offset(0f,l),o+Offset(0f,l),1.7f)
            }
        }
    }
}
@Composable fun Modifier.glass(radius:Int=17):Modifier {
    val fg=paper
    val bg=ink
    val alpha=if(night.current).12f else .09f
    return this.clip(RoundedCornerShape(radius.dp))
        .background(bg.copy(alpha=if(appearance.current.wall==null).25f else .55f))
        .background(Brush.linearGradient(listOf(fg.copy(alpha=alpha),fg.copy(alpha=alpha*.4f),fg.copy(alpha=alpha*.72f))))
}
@Composable fun Welcome(look:Look){
    var value by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
        horizontalAlignment=Alignment.CenterHorizontally){
        Spacer(Modifier.height(28.dp));Wordmark();Spacer(Modifier.height(22.dp))
        Disc(Modifier.size(184.dp),8,true)
        Spacer(Modifier.height(32.dp))
        Text("Hey there.",fontSize=37.sp,letterSpacing=(-1).sp,fontFamily=if(sketch)type else FontFamily.Default)
        Text("What should we call you?",color=dim,fontSize=17.sp)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().glass().padding(18.dp)){
            if(value.isEmpty()) Text("Your name",color=dim)
            BasicTextField(value,{value=it.take(32)},Modifier.fillMaxWidth().semantics{contentDescription="Name"},
                singleLine=true,textStyle=TextStyle(color=paper,fontSize=18.sp),cursorBrush=SolidColor(red),
                keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Words))
        }
        Spacer(Modifier.height(14.dp))
        Action(if(value.isBlank()) "Continue as guest" else "Continue",icon.ArrowForward,true){
            look.name=value.trim();look.save()
        }
        Spacer(Modifier.height(12.dp))
        Choice("Scribble",look.style){look.style=it;look.save()}
    }
}
@Composable fun Choice(title:String,state:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clickable{change(!state)},verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),fontSize=16.sp)
        Switch(state,onCheckedChange=null,colors=SwitchDefaults.colors(uncheckedBorderColor=Color.Transparent,
            uncheckedTrackColor=paper.copy(alpha=.15f),uncheckedThumbColor=dim))
    }
}
@Composable fun AppearancePanel(){
    val a=appearance.current
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val pick=rememberLauncherForActivityResult(GetContent()){uri->
        if(uri!=null) scope.launch{
            busy=true
            val result=withContext(Dispatchers.IO){runCatching {
                val image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver,uri)){decoder,info,_->
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.setTargetSampleSize(kotlin.math.ceil(maxOf(info.size.width,info.size.height)/1920.0).toInt().coerceAtLeast(1))
                }
                val dest=File.createTempFile("backdrop",".jpg",ctx.filesDir)
                dest.outputStream().use {check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it))}
                dest.name
            }}
            result.onSuccess { new->
                val old=a.wall;a.wall=new;a.save()
                old?.let {File(ctx.filesDir,it).delete()}
            }.onFailure {Toast.makeText(ctx,"Cannot open this image.",Toast.LENGTH_SHORT).show()}
            busy=false
        }
    }
    Label("APPEARANCE")
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().glass().padding(horizontal=16.dp,vertical=9.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf("System","Light","Dark").forEachIndexed { i,s ->
                Text(s,Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if(a.mode==i) paper else Color.Transparent).clickable{a.mode=i;a.save()}
                    .padding(vertical=13.dp),textAlign=TextAlign.Center,color=if(a.mode==i) ink else paper,fontSize=14.sp)
            }
        }
        Choice("Scribble",a.style){a.style=it;a.save()}
        if(!a.style && a.wall==null) Choice("Graph background",a.graph){a.graph=it;a.save()}
        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth().clickable(enabled=!busy){pick.launch("image/*")}.heightIn(min=48.dp)){
            Text(if(busy)"Opening…" else if(a.wall!=null)"Change wallpaper" else "Choose wallpaper",Modifier.weight(1f))
            Icon(icon.Image,"Wallpaper")
        }
        if(a.wall!=null) TextButton(onClick={val old=a.wall;a.wall=null;a.save();old?.let{File(ctx.filesDir,it).delete()}}){Text("Remove wallpaper")}
    }
}
