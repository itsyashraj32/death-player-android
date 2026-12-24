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

val icon=Icons.Rounded
@Composable fun Label(value:String,color:Color=dim,size:Int=11) {
    Text(value,color=color,fontFamily=type,fontSize=size.sp,letterSpacing=1.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
}
@Composable fun Key(image:ImageVector,desc:String,tint:Color=paper,action:()->Unit){
    IconButton(onClick=action) {
        when {
            sketch && (image==icon.SkipNext || image==icon.SkipPrevious) -> SkipGlyph(image==icon.SkipNext)
            else -> Icon(image,desc,tint=tint,modifier=Modifier.size(24.dp).rotate(if(sketch) -4f else 0f))
        }
    }
}
@Composable fun Wordmark(){
    val letters=remember { listOf(
        listOf(30,17,17,17,17,17,30), listOf(31,16,16,30,16,16,31),
        listOf(14,17,17,31,17,17,17), listOf(31,4,4,4,4,4,4),
        listOf(17,17,17,31,17,17,17)
    ) }
    if(sketch){
        Text("DEATH PLAYS",fontFamily=FontFamily.Serif,fontWeight=FontWeight.Bold,letterSpacing=2.sp,fontSize=17.sp,
            modifier=Modifier.rotate(-2f))
        return
    }
    val paper=paper
    val red=red
    Row(verticalAlignment=Alignment.CenterVertically){
    Canvas(Modifier.size(91.dp,21.dp)){
        val d=size.height/7
        letters.forEachIndexed { i,g -> g.forEachIndexed { y,r -> for(x in 0..4)
            if((r and (16 shr x))!=0) drawCircle(paper,d*.405f,Offset((6*i+x+.5f)*d,(y+.5f)*d))
        }}
        drawCircle(red,d*.48f,Offset(30*d,6.5f*d))
    }
    Text(" PLAYS",fontFamily=type,letterSpacing=1.sp,fontSize=15.sp,color=paper)
    }
}

// Parametric groove pattern used when a track has no local cover art.
@Composable fun Disc(mod:Modifier,seed:Int=0,active:Boolean=false){
    val paper=Color(0xFFF2F1EB)
    val ink=Color.Black
    val red=red
    Canvas(mod.aspectRatio(1f)){
        val r=size.minDimension*.49f
        val phase=(seed%90)*.07
        drawCircle(Color(0xFF1B1B1C),r)
        val count=if(r<160) 12 else 41
        val steps=if(r<160) 70 else 244
        for(i in 0 until count){
            val f=i.toFloat()/count
            val radius=r*(.27f+.72f*f)
            for(s in 0 until steps){
                val a=s*2*Math.PI/steps
                val t=Math.cos(a*2+f*4+phase)*.42+Math.sin(a*5-f*8+phase)*.24+Math.cos(a*3-f*5)*.34
                val value=(.5+.5*t).toFloat()
                val k=radius+r*.08f*(Math.sin(Math.PI*f)*t).toFloat()
                drawCircle(paper.copy(alpha=.15f+.83f*value),
                    r/count*(.11f+value*.30f),center+Offset(k*Math.cos(a).toFloat(),k*Math.sin(a).toFloat()))
            }
        }
        drawCircle(if(active) red else paper,r*.23f)
        drawCircle(ink,r*.044f)
    }
}
fun clock(ms:Long):String {
    val s=ms.coerceAtLeast(0)/1000
    return (s/60).toString()+":"+(s%60).toString().padStart(2,'0')
}
@Composable fun PlayKey(playing:Boolean,large:Boolean=false,action:()->Unit) {
    if(sketch){
        IconButton(onClick=action,modifier=Modifier.size(if(large)76.dp else 48.dp)){SketchPlay(playing,large)}
        return
    }
    IconButton(onClick=action,modifier=Modifier.size(if(large) 76.dp else 48.dp).glass(if(large)38 else 24)){
        Icon(if(playing) icon.Pause else icon.PlayArrow,if(playing) "Pause" else "Play",
            tint=paper,modifier=Modifier.size(if(large) 42.dp else 28.dp))
    }
}
@Composable fun TrackText(song:Song,mod:Modifier,active:Boolean=false,big:Boolean=false){
    Column(mod) {
        Text(song.name,color=if(active) red else paper,fontWeight=FontWeight.Medium,
            fontSize=if(big) 26.sp else 16.sp,letterSpacing=if(big) (-.7).sp else 0.sp,
            maxLines=if(big) 2 else 1,overflow=TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Text(song.artist,color=dim,fontSize=if(big) 16.sp else 13.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

