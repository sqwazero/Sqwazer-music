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

import android.content.Intent
import android.net.Uri
import kotlin.math.*

@Composable
private fun Option(label:String, glyph:G, color:Color=White, clicked:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role=Role.Button, onClick=clicked)
        .padding(horizontal=6.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically) {
        Symbol(glyph,22,color)
        Spacer(Modifier.width(15.dp))
        Label(label,16,color,FontWeight.Medium,Modifier.weight(1f))
    }
}

@Composable
private fun SwitchRow(label:String,value:Boolean, set:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Label(label,16,White,modifier=Modifier.weight(1f))
        Switch(checked=value,onCheckedChange=set,modifier=Modifier.semantics { contentDescription=label })
    }
}

@Composable
fun SheetBody(ui:Ui,page:Sheet) {
    val p=ui.player
    val db=ui.lib
    val t=ui.selected ?: p.current
    val a=Accent.current
    val danger=Color(0xFFFF9A9F)
    val context=LocalContext.current
    val listName=ui.nav.detail.removePrefix(LIST)
    val title=when(page) {
        Sheet.SETTINGS -> "Настройки"
        Sheet.TIMER -> "Таймер сна"
        Sheet.EQ -> "Эквалайзер"
        Sheet.MENU -> "Действия с треком"
        Sheet.ADD -> "В плейлист"
        Sheet.NEW -> "Новый плейлист"
        Sheet.DELETE -> "Управление плейлистом"
        Sheet.MARKS -> "Закладки"
        Sheet.QUEUE -> "Очередь"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(bottom=18.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Label(title,23,White,FontWeight.Bold,Modifier.weight(1f))
            Round(G.Close,"Закрыть",Soft,side=42) { ui.close() }
        }
        if(page==Sheet.QUEUE) {
            val state=rememberLazyListState(initialFirstVisibleItemIndex=max(0,p.index-1))
            Label(countLabel(p.queue.size),14,Soft,modifier=Modifier.padding(bottom=8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=480.dp),state=state) {
                itemsIndexed(p.queue) { index,song ->
                    TrackRow(ui,song,index==p.index,index) { p.select(index); ui.close() }
                }
            }
        } else key(page) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                when(page) {
                    Sheet.SETTINGS -> {
                        Label("Цвет акцента",15,Soft,modifier=Modifier.padding(vertical=10.dp))
                        Row(Modifier.fillMaxWidth().padding(bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                            colors.forEachIndexed { index,c ->
                                Box(Modifier.size(46.dp).clip(CircleShape).background(c)
                                    .semantics {
                                        contentDescription=listOf("Сиреневый","Мятный","Розовый","Янтарный")[index]
                                        selected=db.palette==index
                                    }.clickable { db.theme(index) },contentAlignment=Alignment.Center) {
                                    if(index==db.palette) Symbol(G.Check,24,Ink)
                                }
                            }
                        }
                        SwitchRow("Анимации",db.motion) { db.animate(it) }
                        HorizontalDivider(color=Line)
                        Option("Эквалайзер",G.Eq) { ui.sheet=Sheet.EQ }
                        Option("Таймер сна",G.Timer) { ui.sheet=Sheet.TIMER }
                        Option("Добавить музыку",G.Folder) { ui.close(); ui.nav.visit(Page.LOCAL) }
                        HorizontalDivider(color=Line)
                        Spacer(Modifier.height(18.dp))
                        Label("Sq Music 2.0",15,White,FontWeight.Bold)
                        Label("Онлайн-поиск использует каталог Audius. Запрос отправляется при поиске онлайн. Плейлисты и история хранятся на телефоне.",14,Soft,
                            modifier=Modifier.padding(vertical=8.dp),lines=6)
                    }
                    Sheet.TIMER -> {
                        if(p.sleepSeconds>0) {
                            Label("До паузы  " + clock(p.sleepSeconds*1000),17,a)
                            Option("Выключить таймер",G.Close) { p.timer(0); ui.close() }
                        } else Label("Воспроизведение остановится через",15,Soft,lines=2)
                        for (m in listOf(5,10,15,30,45,60,90)) Option("$m мин",G.Timer) {
                            p.timer(m)
                            ui.close()
                            ui.message("Таймер на $m мин")
                        }
                    }
                    Sheet.EQ -> {
                        if(p.bands.isEmpty()) {
                            Notice("Эквалайзер недоступен",
                                if(!p.playing) "Начни воспроизведение. Настройки звука появятся, если устройство поддерживает эквалайзер."
                                else "На текущем аудиовыходе системный эквалайзер недоступен.")
                        } else {
                            SwitchRow("Включить",p.eqOn) { p.enableEq(it) }
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=10.dp),
                                horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                Pill("Ровно") { p.bands.indices.forEach { p.gain(it,0f) } }
                                Pill("Бас") { p.bands.forEachIndexed { i,b -> p.gain(i,if(b.hz<100) 5f else if(b.hz<400) 2f else 0f) } }
                                Pill("Голос") { p.bands.forEachIndexed { i,b -> p.gain(i,if(b.hz in 500..4000) 3f else -1f) } }
                                Pill("Яркость") { p.bands.forEachIndexed { i,b -> p.gain(i,if(b.hz>4000) 4f else if(b.hz>1000) 2f else 0f) } }
                            }
                            p.bands.forEachIndexed { i,b ->
                                val hz = if (b.hz>=1000) (b.hz/1000f).toString().removeSuffix(".0")+" кГц" else b.hz.toString()+" Гц"
                                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                                    Label(hz,13,Soft,modifier=Modifier.width(68.dp))
                                    Slider(value=b.db,onValueChange={ p.gain(i,it.roundToInt().toFloat()) },valueRange=p.eqRange,
                                        modifier=Modifier.weight(1f).semantics { contentDescription = hz })
                                    Label(b.db.roundToInt().toString()+" дБ",13,White,modifier=Modifier.width(50.dp))
                                }
                            }
                        }
                    }
                    Sheet.MARKS -> {
                        Label(p.current.title,16,Soft)
                        Option("Запомнить " + clock(p.position),G.Mark,a) {
                            val value = p.position/1000*1000
                            if (value !in p.marks) p.mark(value)
                        }
                        p.marks.forEach { ms ->
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    Option(clock(ms),G.Play) {
                                        p.seek(ms)
                                        if(!p.playing && !p.waiting) p.toggle()
                                        ui.close()
                                    }
                                }
                                Round(G.Close,"Удалить закладку",Soft) { p.mark(ms) }
                            }
                        }
                    }
                    Sheet.MENU -> {
                        Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                            Cover(t,Modifier.size(58.dp))
                            SongTitle(t,Modifier.weight(1f).padding(horizontal=12.dp),subtitle=t.artist+"  ·  "+clock(t.ms))
                            Like(ui,t)
                        }
                        HorizontalDivider(color=Line)
                        Option("Слушать следующим",G.Next) { p.enqueue(t,true); ui.close(); ui.message("Трек будет следующим") }
                        Option("В конец очереди",G.Queue) { p.enqueue(t,false); ui.close(); ui.message("Трек в очереди") }
                        Option("В плейлист",G.Plus) { ui.sheet=Sheet.ADD }
                        if(t.link.startsWith("https://audius.co/")) {
                            Option("Открыть на Audius",G.Link) {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.link))) }
                                    .onFailure { ui.message("Нет приложения для открытия ссылки") }
                                ui.close()
                            }
                        }
                        if(ui.nav.detail.startsWith(LIST) && db.playlists[listName].orEmpty().any { it.uri == t.uri }) {
                            Option("Убрать из плейлиста",G.Close,danger) {
                                db.setList(listName, db.playlists[listName].orEmpty().filterNot { it.uri==t.uri })
                                ui.close()
                            }
                        }
                    }
                    Sheet.ADD -> {
                        Option("Новый плейлист",G.Plus,a) { ui.create(t) }
                        db.playlists.forEach { (name,list) ->
                            val has = list.any { it.uri==t.uri }
                            Option(name,if(has) G.Check else G.Library, if(has) a else White) {
                                if(!has) db.setList(name,list+t)
                                ui.message(if(has) "Трек уже в плейлисте" else "Добавлено в «$name»")
                                ui.close()
                            }
                        }
                    }
                    Sheet.NEW -> {
                        var input by rememberSaveable { mutableStateOf("") }
                        val name=input.trim()
                        val duplicate=db.playlists.keys.any { it.equals(name,true) }
                        OutlinedTextField(input,{ input=it.take(55) },Modifier.fillMaxWidth(),
                            label={ Text("Название") },singleLine=true,shape=RoundedCornerShape(16.dp),isError=duplicate)
                        if (duplicate) Label("Это имя занято",14,danger)
                        Button(modifier=Modifier.fillMaxWidth().padding(vertical=14.dp).height(50.dp),
                            enabled=name.isNotBlank() && !duplicate,onClick={
                                db.setList(name,listOfNotNull(ui.selected))
                                ui.close()
                                ui.message("Плейлист «$name» создан")
                            }) { Text("Создать") }
                    }
                    Sheet.DELETE -> {
                        Label(listName,18,a,FontWeight.Bold)
                        Label("Удалить плейлист? Сами треки останутся на месте.",15,Soft,
                            modifier=Modifier.padding(vertical=12.dp),lines=3)
                        Option("Удалить плейлист",G.Close,danger) {
                            db.setList(listName,null)
                            ui.nav.detail=""
                            ui.close()
                        }
                        Option("Отмена",G.Back) { ui.close() }
                    }
                    Sheet.QUEUE -> Unit
                }
            }
        }
    }
}
