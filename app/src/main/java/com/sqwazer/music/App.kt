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

import androidx.compose.runtime.saveable.listSaver
import android.widget.Toast
import android.content.Context

enum class Page(val label: String, val icon: G) {
    HOME("Главная",G.Home), SEARCH("Поиск",G.Search), COLLECTION("Медиатека",G.Library), LOCAL("Офлайн",G.Device)
}
enum class Sheet { SETTINGS, TIMER, EQ, MENU, ADD, NEW, DELETE, MARKS, QUEUE }
const val LIKES = "likes"
const val RECENT = "recent"
const val PACK = "pack"
const val LIST = "playlist/"

class Navigation {
    var page by mutableStateOf(Page.HOME)
    var detail by mutableStateOf("")
    var full by mutableStateOf(false)
    var online by mutableStateOf(true)
    var query by mutableStateOf("")
    var filter by mutableStateOf("")
    fun visit(p: Page) {
        full = false
        detail = ""
        page = p
    }
    fun search(q: String) {
        query=q
        online=true
        visit(Page.SEARCH)
    }
    companion object {
        val saver = listSaver<Navigation, String>(
            save = { listOf(it.page.name, it.detail, it.full.toString(), it.online.toString(), it.query,it.filter) },
            restore = { Navigation().apply {
                page = Page.valueOf(it[0]); detail = it[1]; full = it[2].toBoolean()
                online = it[3].toBoolean(); query = it[4]; filter=it[5]
            } })
    }
}

class Ui(val player: MusicService, val nav: Navigation, private val ctx: Context) {
    val lib get() = player.library
    var sheet by mutableStateOf<Sheet?>(null)
    var selected by mutableStateOf<Track?>(null)
    fun close() { sheet = null }
    fun more(t: Track) { selected = t; sheet = Sheet.MENU }
    fun create(forTrack: Track? = null) { selected = forTrack; sheet = Sheet.NEW }
    fun message(s: String) { Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show() }
    fun play(songs: List<Track>, index: Int=0) {
        if (index !in songs.indices) return
        player.start(songs, index)
        nav.full=true
    }
    fun mix(): List<Track> = (lib.favorites + lib.local + originals).distinctBy { it.uri }
    fun back() {
        when {
            sheet != null -> close()
            nav.full -> nav.full=false
            nav.detail.isNotEmpty() -> nav.detail=""
            nav.page != Page.HOME -> nav.visit(Page.HOME)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SqMusic(player: MusicService, permit: () -> Unit, pick: () -> Unit) {
    val nav = rememberSaveable(saver=Navigation.saver) { Navigation() }
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val ui = remember(player) { Ui(player, nav, ctx) }
    val a = colors[ui.lib.palette]
    val motion = ui.lib.motion
    val theme = darkColorScheme(primary = a, onPrimary = Ink, background = Ink,
        onBackground = White, onSurface = White, surface=Panel, surfaceVariant=Panel,
        onSurfaceVariant = Soft, outline = Soft, secondary = a, surfaceContainerLow = Panel)
    BackHandler(nav.full || nav.page!=Page.HOME || nav.detail.isNotEmpty()) { ui.back() }
    val states = Page.entries.map { rememberLazyListState() }
    LaunchedEffect(nav.full,nav.page,ui.sheet) { focus.clearFocus() }
    MaterialTheme(colorScheme=theme) {
        CompositionLocalProvider(Accent provides a, Motion provides motion) {
            Box(Modifier.fillMaxSize()) {
                Underlay(a)
                Column(Modifier.fillMaxSize()
                    .then(if (nav.full) Modifier.clearAndSetSemantics {} else Modifier)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).imePadding()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        val state = states[nav.page.ordinal]
                        if (nav.detail.isNotEmpty()) DetailPage(ui, nav.detail)
                        else when (nav.page) {
                            Page.HOME -> HomePage(ui,state)
                            Page.SEARCH -> SearchPage(ui,state)
                            Page.COLLECTION -> CollectionPage(ui,state)
                            Page.LOCAL -> LocalPage(ui,state,permit,pick)
                        }
                    }
                    val keyboard = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
                    if (!keyboard) {
                        MiniPlayer(ui)
                        NavigationBar(ui)
                    }
                }
                androidx.compose.animation.AnimatedVisibility(visible = nav.full,
                    enter = slideInVertically(tween(if(motion) 305 else 0)) { it },
                    exit = slideOutVertically(tween(if(motion) 245 else 0)) { it }) {
                    NowPlaying(ui)
                }
                ui.sheet?.let { page ->
                    ModalBottomSheet(onDismissRequest = ui::close, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
                        containerColor=Color(0xFF1A1923), contentColor=White,
                        shape=RoundedCornerShape(topStart=28.dp, topEnd=28.dp)) {
                        SheetBody(ui, page)
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationBar(ui: Ui) {
    Row(Modifier.background(Ink.copy(.94f)).fillMaxWidth().navigationBarsPadding().height(68.dp)
        .padding(horizontal=6.dp)) {
        for (page in Page.entries) {
            val active = page==ui.nav.page
            val c = if (active) Accent.current else Soft
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp))
                .selectableTab(active) { ui.nav.visit(page) },
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                Symbol(page.icon,23,c)
                Spacer(Modifier.height(5.dp))
                Label(page.label,11,c, if(active) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

private fun Modifier.selectableTab(on: Boolean, click: () -> Unit) =
    semantics { selected=on }.clickable(role=Role.Tab, onClick=click)

@Composable
fun Toggle(ui: Ui, size: Int=44, large: Boolean=false) {
    val p=ui.player
    val fill = if(large) Accent.current else White
    if (p.waiting) {
        Box(Modifier.size(size.dp).clip(CircleShape).background(fill).clickable { p.toggle() }
            .semantics { contentDescription = "Отменить загрузку" }, contentAlignment=Alignment.Center) {
            CircularProgressIndicator(modifier=Modifier.size((size*.42f).dp), color=Ink, strokeWidth=2.dp)
        }
    } else {
        Round(if(p.playing) G.Pause else G.Play, if(p.playing) "Пауза" else "Включить",
            Ink,fill,size, if(large) 32 else 21) { p.toggle() }
    }
}

@Composable
fun Like(ui: Ui, song: Track, side: Int=44, size: Int=21) {
    val liked = ui.lib.favorites.any { it.uri==song.uri }
    Round(G.Heart, if(liked) "Убрать из избранного" else "В избранное",
        if(liked) Accent.current else Soft, side=side, icon=size, filled=liked) { ui.lib.like(song) }
}

@Composable
fun SongTitle(t: Track, modifier: Modifier=Modifier, active: Boolean=false, subtitle: String=t.artist, size: Int=15) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Label(t.title,size, if(active) Accent.current else White, FontWeight.SemiBold)
        Label(subtitle,13,Soft)
    }
}

@Composable
fun MiniPlayer(ui: Ui) {
    val p=ui.player
    val t=p.current
    val a=Accent.current
    val shape=RoundedCornerShape(19.dp)
    Box(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,top=6.dp,bottom=2.dp)
        .clip(shape).background(Brush.linearGradient(listOf(lerp(Panel,a,.155f),Color(0xFF1B1A27))))
        .border(1.dp,Line,shape).clickable { ui.nav.full=true }) {
        Row(Modifier.fillMaxWidth().padding(start=9.dp,end=6.dp,top=9.dp,bottom=10.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Cover(t, Modifier.size(44.dp),11)
            Spacer(Modifier.width(11.dp))
            SongTitle(t,Modifier.weight(1f),subtitle=if(p.error.isBlank()) t.artist else "Не удалось воспроизвести",size=14)
            Toggle(ui,40)
            Round(G.Next,"Следующий трек",side=44,icon=20) { p.step(true) }
        }
        Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).padding(horizontal=14.dp)) {
            drawRect(White.copy(.08f))
            val ratio = if(p.length>0) (p.position.toFloat()/p.length).coerceIn(0f,1f) else 0f
            drawRect(a, size=size.copy(width=size.width*ratio))
        }
    }
}
