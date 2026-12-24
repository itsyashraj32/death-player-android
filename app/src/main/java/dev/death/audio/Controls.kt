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

import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.animation.core.*
import androidx.compose.ui.text.style.TextAlign

// The contours are deliberately irregular. They are fixed between frames.
@Composable fun SketchPlay(playing:Boolean,large:Boolean){
    val color=paper
    Canvas(Modifier.size(if(large) 70.dp else 40.dp).semantics { contentDescription=if(playing)"Pause" else "Play" }){
        scale(size.width/100f,size.height/100f,Offset.Zero){
            val ring=Path().apply{
                moveTo(52f,5f); cubicTo(82f,3f,96f,29f,95f,51f)
                cubicTo(94f,79f,72f,96f,49f,95f)
                cubicTo(21f,94f,4f,78f,5f,48f)
                cubicTo(6f,19f,30f,4f,56f,6f)
            }
            drawPath(ring,color,style=Stroke(5.8f,cap=StrokeCap.Round))
            if(playing) {
                drawLine(color,Offset(40f,31f),Offset(39f,70f),11.5f,StrokeCap.Round)
                drawLine(color,Offset(60f,30f),Offset(61f,69f),12.5f,StrokeCap.Round)
            } else drawPath(Path().apply {
                moveTo(37f,28f);cubicTo(36f,29f,36f,69f,38f,73f)
                cubicTo(40f,75f,76f,53f,74f,49f)
                cubicTo(71f,45f,40f,24f,37f,28f)
            },color)
        }
    }
}
@Composable fun SkipGlyph(next:Boolean){
    val fg=paper
    Canvas(Modifier.size(28.dp).semantics { contentDescription=if(next)"Next" else "Previous" }){
        if(!next) translate(size.width,0f){scale(-1f,1f,Offset.Zero){drawSkip(fg)}}
        else drawSkip(fg)
    }
}
private fun DrawScope.drawSkip(fg:Color){
    scale(size.width/32,size.height/32,Offset.Zero){
        drawPath(Path().apply{
            moveTo(4f,4f);cubicTo(2f,7f,3f,25f,4f,28f)
            cubicTo(6f,30f,25f,18f,25f,15f)
            cubicTo(22f,11f,7f,2f,4f,4f)
        },fg)
        drawLine(fg,Offset(27f,5f),Offset(26f,27f),4.6f,StrokeCap.Round)
    }
}
@Composable fun SeekBar(progress:Float,enabled:Boolean,change:(Float)->Unit,done:()->Unit){
    val fore=paper
    val highlight=red
    val sk=sketch
    Box(Modifier.height(43.dp).fillMaxWidth(),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxWidth().padding(horizontal=10.dp).height(20.dp)){
            val x=size.width*progress
            val y=center.y
            if(sk){
                val curve=Path().apply {
                    moveTo(0f,y);cubicTo(size.width*.38f,y+1.dp.toPx(),size.width*.59f,y-1.4.dp.toPx(),size.width,y)
                }
                drawPath(curve,fore,style=Stroke(2.8.dp.toPx(),cap=StrokeCap.Round))
                drawCircle(fore,5.6.dp.toPx(),Offset(x,y))
            }else{
                drawLine(fore.copy(alpha=.21f),Offset(0f,y),Offset(size.width,y),3.dp.toPx(),StrokeCap.Round)
                drawLine(highlight,Offset(0f,y),Offset(x,y),3.dp.toPx(),StrokeCap.Round)
                drawCircle(fore,5.5.dp.toPx(),Offset(x,y))
            }
        }
        Slider(value=progress,onValueChange=change,onValueChangeFinished=done,enabled=enabled,
            modifier=Modifier.fillMaxWidth().alpha(0f).semantics{contentDescription="Seek"})
    }
}
@Composable fun Dock(selected:Int,onSelect:(Int)->Unit){
    val items=listOf("Home","Playing","Collection","Menu")
    val icons=listOf(icon.Home,icon.GraphicEq,icon.Layers,icon.Menu)
    val sk=sketch
    val fg=paper
    val accent=red
    val position by animateFloatAsState(selected.toFloat(),animationSpec=spring(stiffness=460f,dampingRatio=.83f),label="Tab")
    Box(Modifier.fillMaxWidth().padding(vertical=9.dp).glass(17)){
        Canvas(Modifier.matchParentSize()){
            val width=size.width/4
            val margin=5.dp.toPx()
            val x=position*width
            if(!sk)drawRoundRect(fg.copy(alpha=.09f),Offset(x+margin,margin),androidx.compose.ui.geometry.Size(width-2*margin,size.height-2*margin),androidx.compose.ui.geometry.CornerRadius(13.dp.toPx()))
            val y=size.height-8.dp.toPx()
            if(sk)drawLine(accent,Offset(x+width*.32f,y+2),Offset(x+width*.68f,y-2),2.dp.toPx(),StrokeCap.Round)
            else drawCircle(accent,1.8.dp.toPx(),Offset(x+width/2,y))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            items.forEachIndexed { i, title ->
                val tint=if(selected==i)paper else dim
                Column(Modifier.weight(1f).semantics { this.selected=selected==i }.clickable { onSelect(i) }
                    .padding(top=11.dp,bottom=15.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(icons[i],null,Modifier.size(23.dp).rotate(if(sk) (if(i%2==0)-6f else 5f) else 0f),tint=tint)
                    Spacer(Modifier.height(4.dp))
                    Text(title,color=tint,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis,
                        fontWeight=if(selected==i)FontWeight.SemiBold else FontWeight.Normal,
                        fontFamily=if(sk) type else FontFamily.Default)
                }
            }
        }
    }
}
