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

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextStyle

val edges = PaddingValues(start=18.dp, end=18.dp, bottom=22.dp, top=8.dp)

@Composable
fun Header(title: String, onBack: (() -> Unit)?=null, content: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp).heightIn(min=48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack!=null) Round(G.Back, "Назад", onClick=onBack)
        Label(title, if(onBack==null) 28 else 22, White,FontWeight.Bold,Modifier.weight(1f))
        content()
    }
}

@Composable
fun Subheading(label: String, action: String?=null, onClick: () -> Unit={}) {
    Row(Modifier.fillMaxWidth().padding(top=16.dp,bottom=8.dp).heightIn(min=32.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Label(label,20,White,FontWeight.Bold,Modifier.weight(1f))
        if(action!=null) Box(Modifier.clip(CircleShape).clickable(onClick=onClick)
            .padding(vertical=7.dp,horizontal=6.dp)) {
            Label(action,14,Accent.current,FontWeight.SemiBold)
        }
    }
}

@Composable
fun TrackRow(ui:Ui,t:Track,active:Boolean=ui.player.current.uri==t.uri,queueIndex:Int?=null,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick=onClick)
        .padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(51.dp),contentAlignment=Alignment.Center) {
            Cover(t, Modifier.fillMaxSize())
            if (active && ui.player.playing) {
                Box(Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(.44f)))
                Pulses(White,Modifier.size(21.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        SongTitle(t,Modifier.weight(1f),active,if(t.online) t.artist + "  ·  Audius" else t.artist)
        if(queueIndex==null) {
            Like(ui,t)
            Round(G.More,"Меню трека",Soft,side=40,icon=22) { ui.more(t) }
        } else {
            if (queueIndex>0) Round(G.Up,"Поднять в очереди",Soft,side=40) { ui.player.moveUp(queueIndex) }
            if (!active) Round(G.Close,"Убрать из очереди",Soft,side=40) { ui.player.remove(queueIndex) }
        }
    }
}

fun LazyListScope.trackRows(ui:Ui, songs:List<Track>, prefix:String="rows") {
    itemsIndexed(songs,key={_, song -> prefix + song.uri},contentType={_,_->"song"}) { i,t ->
        TrackRow(ui,t) { ui.play(songs,i) }
    }
}

@Composable
fun SearchField(text:String, hint:String, edit:(String)->Unit) {
    val focus=LocalFocusManager.current
    Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(18.dp))
        .background(White.copy(.075f)).border(1.dp,Line,RoundedCornerShape(18.dp))
        .padding(start=16.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Symbol(G.Search,21,Soft)
        Spacer(Modifier.width(11.dp))
        BasicTextField(value=text,onValueChange=edit,modifier=Modifier.weight(1f).semantics { contentDescription=hint },
            singleLine=true, textStyle=TextStyle(color=White,fontSize=16.sp),
            cursorBrush=SolidColor(Accent.current),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
            keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
            decorationBox={ inner ->
                Box(contentAlignment=Alignment.CenterStart) {
                    if(text.isEmpty()) Label(hint,15,Soft)
                    inner()
                }
            })
        if(text.isNotEmpty()) Round(G.Close,"Очистить",Soft,side=40,icon=20) { edit("") }
    }
}

@Composable
fun Notice(title:String, info:String, button:String?=null, action:()->Unit={}) {
    Column(Modifier.fillMaxWidth().padding(vertical=9.dp).clip(RoundedCornerShape(19.dp))
        .background(White.copy(.05f)).padding(18.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Label(title,18,White,FontWeight.SemiBold,lines=2)
        Label(info,14,Soft,lines=5)
        if(button!=null) Pill(button,true,onClick=action)
    }
}

@Composable
private fun Spotlight(ui: Ui) {
    val p=ui.player
    val hasHistory=ui.lib.recent.isNotEmpty()
    val track=if(hasHistory) p.current else originals.first()
    val a=Accent.current
    val shape=RoundedCornerShape(25.dp)
    val play = {
        if (!hasHistory) ui.play(originals)
        else { if(!p.playing && !p.waiting) p.toggle(); ui.nav.full=true }
    }
    Box(Modifier.fillMaxWidth().heightIn(min=175.dp,max=245.dp).aspectRatio(1.84f)
        .clip(shape).clickable(onClick=play)) {
        Cover(track,Modifier.matchParentSize(),25)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(
            Ink.copy(.72f),Ink.copy(.18f),Color.Transparent))))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
            Color.Transparent, Color.Black.copy(.07f),Color.Black.copy(.72f)))))
        Column(Modifier.fillMaxSize().padding(19.dp),verticalArrangement=Arrangement.SpaceBetween) {
            Row(Modifier.clip(CircleShape).background(Ink.copy(.56f)).padding(horizontal=10.dp, vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                if(p.playing) Pulses(a,Modifier.size(14.dp)) else Symbol(G.Wave,15,a)
                Label(if(p.playing) "Сейчас играет" else if(hasHistory) "Продолжить" else "Sq Originals",12,
                    White,FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end=8.dp)) {
                    Label(track.title,26,White,FontWeight.Bold)
                    Label(if (!hasHistory) "Синтвейв  ·  3 трека" else track.artist,14,White.copy(.82f))
                }
                Round(if (p.playing) G.Pause else G.Play, if (p.playing) "Пауза" else "Слушать",
                    Ink,White,48,23) { if(p.playing) p.toggle() else play() }
            }
        }
        Box(Modifier.matchParentSize().border(1.dp,Line,shape))
    }
}

@Composable
fun Tile(title:String, glyph:G, color:Color, modifier:Modifier=Modifier, wave:Boolean=false, onClick:()->Unit) {
    val shape=RoundedCornerShape(20.dp)
    Box(modifier.height(108.dp).clip(shape).background(Brush.linearGradient(listOf(
        lerp(Panel,color,.32f),lerp(Ink,color,.10f))))
        .border(1.dp,color.copy(.22f),shape).clickable(onClick=onClick)) {
        if(wave) Ribbon(color,Modifier.fillMaxWidth().height(77.dp))
        else Canvas(Modifier.matchParentSize()) {
            repeat(6) { i ->
                drawCircle(color.copy(.13f), size.minDimension*(.45f+.083f*i),
                    androidx.compose.ui.geometry.Offset(size.width*.85f,0f), style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
        }
        if(!wave) Box(Modifier.padding(15.dp)) { Symbol(glyph,28,color) }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start=14.dp,bottom=13.dp,end=10.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Label(title,16,White,FontWeight.Bold,Modifier.weight(1f))
            Symbol(if(wave) G.Play else G.Right,17,White)
        }
    }
}

@Composable
fun HomePage(ui:Ui,state:LazyListState) {
    val recent=ui.lib.recent
    LazyColumn(Modifier.fillMaxSize(), state=state, contentPadding=edges) {
        item {
            Row(Modifier.fillMaxWidth().padding(top=6.dp,bottom=17.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(37.dp).clip(RoundedCornerShape(12.dp)).background(
                    Brush.linearGradient(listOf(Accent.current.copy(.8f),Color(0xFF49337F)))),
                    contentAlignment=Alignment.Center) { Symbol(G.Wave,24) }
                Spacer(Modifier.width(10.dp))
                Label("Sq Music",28,White,FontWeight.ExtraBold,Modifier.weight(1f),italic=true)
                Round(G.Timer,"Таймер сна",if(ui.player.sleepSeconds>0) Accent.current else White) { ui.sheet=Sheet.TIMER }
                Round(G.Settings,"Настройки",bg=White.copy(.065f),side=42,icon=22) { ui.sheet=Sheet.SETTINGS }
            }
            Spotlight(ui)
            Subheading("Для тебя")
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Tile("Мой микс",G.Wave,Accent.current,Modifier.weight(1f),true) { ui.play(ui.mix().shuffled()) }
                Tile("В тренде",G.Trend,Color(0xFFFF98BD),Modifier.weight(1f)) { ui.nav.search("") }
            }
            if (recent.isNotEmpty()) Subheading("Недавно слушали","Все") { ui.nav.detail=RECENT }
            else Subheading("После заката","Весь мини-альбом") { ui.nav.detail=PACK }
        }
        trackRows(ui, if(recent.isEmpty()) originals else recent.take(5), "home")
        if (recent.isNotEmpty()) {
            item { Subheading("Sq Originals","Все") { ui.nav.detail=PACK } }
            trackRows(ui,originals,"orig")
        }
        if(ui.lib.local.isEmpty()) item {
            Notice("Твоя музыка","Добавь любимые песни с телефона и слушай их без интернета.","Добавить музыку") {
                ui.nav.visit(Page.LOCAL)
            }
        }
    }
}
