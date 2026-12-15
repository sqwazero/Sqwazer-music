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
import android.provider.Settings
import kotlinx.coroutines.*

@Composable
fun SearchPage(ui:Ui, state:LazyListState) {
    val n=ui.nav
    val query=n.query.trim()
    val db=ui.lib
    var rows by remember { mutableStateOf<List<Track>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(query, n.online, refresh, db.local) {
        rows = emptyList()
        problem=""
        busy=n.online
        state.scrollToItem(0)
        if (!n.online) {
            rows=withContext(Dispatchers.Default) { (db.local + originals).matching(query) }
        } else {
            if (query.isNotBlank()) delay(450)
            try {
                rows=withContext(Dispatchers.IO) { Audius.search(query) }
            } catch (e:CancellationException) { throw e }
            catch (e:Exception) {
                problem=if(e is IllegalStateException) e.message.orEmpty()
                    else "Проверь подключение к интернету и попробуй ещё раз."
            } finally { if (isActive) busy=false }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header("Поиск")
        Column(Modifier.padding(horizontal=18.dp)) {
            SearchField(n.query, "Трек или исполнитель") { n.query=it.take(180) }
            Row(Modifier.padding(top=14.dp,bottom=3.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                Pill("Онлайн",n.online,G.Wave) { n.online=true }
                Pill("На устройстве",!n.online,G.Device) { n.online=false }
            }
        }
        LazyColumn(state=state, contentPadding=edges, modifier=Modifier.fillMaxSize()) {
            if (n.online && query.isEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Tile("Фонк",G.Wave,Color(0xFFA48EF9),Modifier.weight(1f)) { n.search("phonk") }
                        Tile("Хип-хоп",G.Eq,Color(0xFFFFAE83),Modifier.weight(1f)) { n.search("hip hop") }
                    }
                    Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Tile("Электро",G.Note,Color(0xFF72D7E5),Modifier.weight(1f)) { n.search("electronic") }
                        Tile("Для отдыха",G.Timer,Color(0xFFFFA3C3),Modifier.weight(1f)) { n.search("lofi") }
                    }
                }
            }
            item {
                Subheading(if(!n.online) "Офлайн" else if(query.isEmpty()) "В тренде на Audius" else "Треки на Audius")
                when {
                    busy -> Box(Modifier.fillMaxWidth().padding(24.dp),contentAlignment=Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp),strokeWidth=2.dp)
                    }
                    problem.isNotEmpty() -> Notice("Каталог недоступен",problem,"Повторить") { refresh++ }
                    rows.isEmpty() -> Notice("Ничего не найдено",
                        if(n.online) "Попробуй другое название или имя артиста. Здесь доступен каталог Audius."
                        else "Проверь название или добавь файлы в разделе «Офлайн».")
                }
            }
            trackRows(ui,rows,"search")
        }
    }
}

@Composable
private fun Category(title:String, subtitle:String, icon:G, onClick:()->Unit) {
    val a = Accent.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick=onClick)
        .padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(
            Brush.linearGradient(listOf(a.copy(.32f),a.copy(.09f)))),contentAlignment=Alignment.Center) {
            Symbol(icon,25,a,icon==G.Heart)
        }
        Column(Modifier.weight(1f).padding(horizontal=14.dp)) {
            Label(title,16,White,FontWeight.SemiBold)
            Label(subtitle,13,Soft)
        }
        Symbol(G.Right,21,Soft)
    }
}

@Composable
fun CollectionPage(ui:Ui,state:LazyListState) {
    val db=ui.lib
    Column(Modifier.fillMaxSize()) {
        Header("Медиатека") { Round(G.Plus,"Новый плейлист",Ink,Accent.current,43) { ui.create() } }
        LazyColumn(Modifier.fillMaxSize(),state=state,contentPadding=edges) {
            item {
                Category("Избранное",countLabel(db.favorites.size),G.Heart) { ui.nav.detail=LIKES }
                Category("История",countLabel(db.recent.size),G.Timer) { ui.nav.detail=RECENT }
                Category("После заката","Sq Originals  ·  3 трека",G.Wave) { ui.nav.detail=PACK }
                Subheading("Плейлисты","Создать") { ui.create() }
            }
            if (db.playlists.isEmpty()) item {
                Notice("Собери первый плейлист","Нажми на три точки рядом с песней, чтобы добавить её в свой плейлист.",
                    "Создать плейлист") { ui.create() }
            }
            items(db.playlists.keys.toList(),key={ LIST+it }) { name ->
                Category(name,countLabel(db.playlists[name].orEmpty().size),G.Library) { ui.nav.detail=LIST+name }
            }
        }
    }
}

@Composable
fun LocalPage(ui:Ui,state:LazyListState,permit:()->Unit,pick:()->Unit) {
    val db=ui.lib
    val n=ui.nav
    val ctx=LocalContext.current
    val rows=remember(db.local,n.filter) { db.local.matching(n.filter) }
    LaunchedEffect(n.filter) { state.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        Header("Офлайн") {
            Round(G.Folder,"Выбрать файлы",onClick=pick)
            Round(G.Refresh,"Обновить список") { db.refresh() }
        }
        LazyColumn(Modifier.fillMaxSize(),state=state,contentPadding=edges) {
            if (!db.granted) item {
                Notice("Музыка с телефона","Разреши доступ к аудио для автоматического поиска песен или выбери отдельные файлы.",
                    "Найти музыку",permit)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Pill("Выбрать файлы",false,G.Folder,pick)
                    Pill("Разрешения") {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:" + ctx.packageName)))
                    }
                }
            } else item {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Pill("Добавить файлы",true,G.Plus,pick)
                    if(db.local.isNotEmpty()) Pill("Перемешать",false,G.Shuffle) { ui.play(db.local.shuffled()) }
                }
            }
            item {
                if (db.warning.isNotEmpty()) Label(db.warning,14,Accent.current,modifier=Modifier.padding(top=12.dp),lines=3)
                if (db.scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top=12.dp))
                if (db.local.isNotEmpty() || n.filter.isNotBlank()) {
                    Spacer(Modifier.height(15.dp))
                    SearchField(n.filter,"Поиск по файлам") { n.filter=it }
                    Subheading(countLabel(rows.size),if(db.newest) "Сначала новые" else "По алфавиту") { db.sort() }
                } else if (db.granted && !db.scanning) {
                    Notice("Музыка не найдена","Выбери папку с треками в системном окне и отметь нужные аудиофайлы.")
                }
            }
            trackRows(ui,rows,"local")
            item { Subheading("Встроенные треки") }
            trackRows(ui,originals,"built")
        }
    }
}

@Composable
fun DetailPage(ui:Ui,key:String) {
    val db=ui.lib
    val name=key.removePrefix(LIST)
    val (title,rows)=when(key) {
        LIKES -> "Избранное" to db.favorites
        RECENT -> "История" to db.recent
        PACK -> "После заката" to originals
        else -> name to db.playlists[name].orEmpty()
    }
    Column(Modifier.fillMaxSize()) {
        Header(title, ui::back) {
            if(key.startsWith(LIST)) Round(G.More,"Управление плейлистом") { ui.sheet=Sheet.DELETE }
        }
        LazyColumn(Modifier.fillMaxSize(),contentPadding=edges) {
            item {
                if (rows.isEmpty()) {
                    Notice("Пока пусто",when(key) {
                        LIKES -> "Нажми на сердце рядом с треком, чтобы добавить его сюда."
                        RECENT -> "Здесь появятся треки, которые ты слушал."
                        else -> "Открой меню трека и выбери «В плейлист»."
                    },"Перейти к музыке") { ui.nav.visit(Page.HOME) }
                } else {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom=14.dp),
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Pill("Слушать",true,G.Play) { ui.play(rows) }
                        Pill("Перемешать",false,G.Shuffle) { ui.play(rows.shuffled()) }
                    }
                    Label(countLabel(rows.size),14,Soft,modifier=Modifier.padding(bottom=6.dp))
                }
            }
            trackRows(ui,rows,"detail")
        }
    }
}
