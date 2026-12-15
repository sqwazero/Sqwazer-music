package com.sqwazer.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.media3.common.Player
import kotlin.math.*

@Composable
fun NowPlaying(ui: Ui) {
    val p=ui.player
    val current=p.current
    val a = Accent.current
    val glow = when(current.art) {
        "drive" -> Color(0xFF935AE7)
        "coffee" -> Color(0xFFEA795C)
        "tide" -> Color(0xFF37BFC9)
        else -> a
    }
    val tint by animateColorAsState(glow,tween(if(Motion.current) 420 else 0),label="art backdrop")
    // Own the whole touch surface, including the empty space between controls.
    Box(Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures {} }) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.radialGradient(listOf(tint.copy(.37f), Color.Transparent),
                Offset(size.width*.42f,size.height*.28f), size.minDimension*.99f))
        }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val landscape = maxWidth > maxHeight * 1.28f
            val coverSize = if(landscape) minOf(maxWidth * .4f,maxHeight - 100.dp).coerceAtLeast(110.dp)
                else minOf(maxWidth - 54.dp, maxHeight - 386.dp, 430.dp).coerceAtLeast(148.dp)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Round(G.Down,"Свернуть плеер",bg=White.copy(.07f),side=44,icon=22) { ui.nav.full=false }
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        Label("Сейчас играет",15,White,FontWeight.SemiBold)
                        Label(when {
                            current.online -> "Audius"
                            current.original -> "Sq Originals"
                            else -> current.album.ifBlank { "На устройстве" }
                        },12,Soft)
                    }
                    Round(G.More,"Меню трека",side=44) { ui.more(current) }
                }
                if(landscape) {
                    Row(Modifier.fillMaxSize().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(24.dp)) {
                        Artwork(ui,Modifier.size(coverSize))
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { Controls(ui) }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=25.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceEvenly) {
                        Spacer(Modifier.height(9.dp))
                        Artwork(ui,Modifier.size(coverSize))
                        Spacer(Modifier.height(19.dp))
                        Controls(ui)
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Artwork(ui: Ui, modifier:Modifier) {
    val p=ui.player
    val factor by animateFloatAsState(if (p.playing || !Motion.current) 1f else .947f,
        animationSpec=tween(if(Motion.current) 360 else 0), label="cover")
    Box(modifier.scale(factor).shadow(22.dp,RoundedCornerShape(29.dp))
        .pointerInput(p) {
            var distance=0f
            detectHorizontalDragGestures(onDragStart={ distance=0f },onDragEnd={
                if(abs(distance)>size.width*.19f) p.step(distance<0)
            }) { change,dx -> change.consume(); distance+=dx }
        }) {
        Crossfade(p.current, animationSpec=tween(if(Motion.current) 400 else 0),label="track") { song ->
            Cover(song,Modifier.fillMaxSize(),29)
        }
    }
}

@Composable
private fun Controls(ui:Ui) {
    val p=ui.player
    val a=Accent.current
    val t=p.current
    Column(Modifier.fillMaxWidth().widthIn(max=550.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end=6.dp)) {
                Label(t.title,26,White,FontWeight.Bold,lines=2)
                Label(t.artist,17,Soft)
            }
            Like(ui,t,48,28)
        }
        if(p.error.isNotEmpty()) Label(p.error,14,Color(0xFFFFBBAE),lines=3,modifier=Modifier.padding(top=10.dp))
        Seek(ui)
        Spacer(Modifier.height(11.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            Round(G.Shuffle,"Перемешать",if (p.shuffle) a else Soft,side=42,icon=22) { p.changeShuffle() }
            Round(G.Prev,"Предыдущий трек",side=48,icon=28) { p.step(false) }
            Toggle(ui,70,true)
            Round(G.Next,"Следующий трек",side=48,icon=28) { p.step(true) }
            Box(contentAlignment=Alignment.Center) {
                val status = when(p.repeatMode) { Player.REPEAT_MODE_ONE -> "Повтор трека"; Player.REPEAT_MODE_ALL -> "Повтор очереди"; else -> "Повтор выключен" }
                Round(G.Repeat,status,if (p.repeatMode!=0) a else Soft,side=42,icon=23) {
                    p.changeRepeat()
                    ui.message(when(p.repeatMode) { Player.REPEAT_MODE_ONE -> "Повтор трека"; Player.REPEAT_MODE_ALL -> "Повтор очереди"; else -> "Повтор выключен" })
                }
                if (p.repeatMode==Player.REPEAT_MODE_ONE) Label("1",8,a,FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(19.dp))
        HorizontalDivider(color=Line)
        Row(Modifier.fillMaxWidth().padding(vertical=8.dp), horizontalArrangement=Arrangement.SpaceEvenly,
            verticalAlignment=Alignment.CenterVertically) {
            Round(G.Eq,"Эквалайзер",if(p.eqOn) a else Soft) { ui.sheet=Sheet.EQ }
            Round(G.Mark,"Закладки",if(p.marks.isNotEmpty()) a else Soft) { ui.sheet=Sheet.MARKS }
            if (p.sleepSeconds>0) Box(Modifier.clip(CircleShape).clickable { ui.sheet=Sheet.TIMER }.padding(9.dp)) {
                Label(clock(p.sleepSeconds*1000),13,a,FontWeight.SemiBold)
            } else Round(G.Timer,"Таймер сна",Soft) { ui.sheet=Sheet.TIMER }
            Round(G.Queue,"Очередь",Soft) { ui.sheet=Sheet.QUEUE }
        }
    }
}

@Composable
private fun Seek(ui:Ui) {
    val p=ui.player
    var drag by remember(p.current.uri) { mutableStateOf<Float?>(null) }
    val ms = p.length.coerceAtLeast(1L)
    val ratio = drag ?: (p.position.toFloat()/ms).coerceIn(0f,1f)
    val a = Accent.current
    Spacer(Modifier.height(7.dp))
    Box(Modifier.fillMaxWidth().height(43.dp),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().padding(horizontal=6.dp).height(6.dp)) {
            val x=size.width*ratio
            val left=Offset(0f,center.y)
            val pos=Offset(x,center.y)
            drawLine(White.copy(.18f),left,Offset(size.width,center.y),size.height,StrokeCap.Round)
            drawLine(a,left,pos,size.height,StrokeCap.Round)
            drawCircle(White,(if(drag==null) 6 else 8).dp.toPx(),pos)
        }
        Slider(value=ratio,onValueChange={drag=it},onValueChangeFinished={
            drag?.let { p.seek((ms*it).toLong()) }; drag=null
        },enabled=p.length>0, modifier=Modifier.fillMaxWidth().alpha(0f).semantics { contentDescription="Позиция в треке" })
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Label(clock((ratio*ms).toLong()),13,Soft)
        Label(clock(p.length),13,Soft)
    }
}
