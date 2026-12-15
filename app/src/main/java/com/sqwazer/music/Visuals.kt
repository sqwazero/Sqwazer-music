package com.sqwazer.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import kotlin.math.*

val Ink = Color(0xFF0B0B11)
val Panel = Color(0xFF181820)
val White = Color(0xFFF9F8FF)
val Soft = Color(0xFFA8A6BA)
val Line = Color.White.copy(alpha=.105f)
val colors = listOf(Color(0xFFC6ABFF), Color(0xFF76E4D6), Color(0xFFFFADBD), Color(0xFFFFCF8F))
val Accent = compositionLocalOf { colors[0] }
val Motion = compositionLocalOf { true }

enum class G(val path: String, val solid: Boolean = false) {
    Wave("M2 11v2 M6 8v8 M10 3v18 M14 6v12 M18 9v6 M22 11v2"),
    Home("M3 10 L12 2.8 L21 10 V19 Q21 21 19 21 H15V14 H9V21H5Q3 21 3 19Z"),
    Search("M18 10.5A7.5 7.5 0 1 1 3 10.5A7.5 7.5 0 1 1 18 10.5M16 16L21 21"),
    Library("M4 4V20 M9 4V20 M14 5L19 4L22 19L17 20Z"),
    Device("M4 14V18 Q4 21 7 21 H17 Q20 21 20 18V14 M12 3V15 M7 10L12 15L17 10"),
    Heart("M12 20.7C10 19 2 13.9 2 8.4C2 3.1 8.5 1.6 12 6.3C15.5 1.6 22 3.1 22 8.4C22 13.9 14 19 12 20.7Z"),
    Play("M6 4Q6 2 8 3L21 11Q22.2 12 21 13L8 21Q6 22 6 20Z",true),
    Pause("M5 4Q5 3 6 3H9Q10 3 10 4V20Q10 21 9 21H6Q5 21 5 20ZM14 4Q14 3 15 3H18Q19 3 19 4V20Q19 21 18 21H15Q14 21 14 20Z",true),
    Next("M4 5Q4 3.5 5.5 4.5L16.5 11Q18 12 16.5 13L5.5 19.5Q4 20.5 4 19ZM18 4H21V20H18Z",true),
    Prev("M20 5Q20 3.5 18.5 4.5L7.5 11Q6 12 7.5 13L18.5 19.5Q20 20.5 20 19ZM3 4H6V20H3Z",true),
    Back("M15 5L8 12L15 19"), Down("M5 9L12 16L19 9"), Right("M9 5L16 12L9 19"),
    Up("M5 15L12 8L19 15"), Close("M6 6L18 18 M6 18L18 6"),
    More("M5 12h.1 M12 12h.1 M19 12h.1"),
    Settings("M4 6H8 M12 6H20 M4 12H14 M18 12H20 M4 18H6 M10 18H20 M12 6a2 2 0 1 1 -4 0a2 2 0 1 1 4 0 M18 12a2 2 0 1 1 -4 0a2 2 0 1 1 4 0 M10 18a2 2 0 1 1 -4 0a2 2 0 1 1 4 0"),
    Timer("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M12 7V12L16 14"),
    Queue("M3 5H21M3 11H13M3 17H11 M16 12L22 16L16 20Z"),
    Shuffle("M3 6H5Q8 6 10 9 M14 15Q16 18 18 18H21 M18 15L21 18L18 21 M3 18H5C11 18 13 6 18 6H21 M18 3L21 6L18 9"),
    Repeat("M3 11V9Q3 6 6 6H20L17 3 M20 6L17 9 M21 13V15Q21 18 18 18H4L7 21 M4 18L7 15"),
    Plus("M12 4V20 M4 12H20"), Check("M4 12L9 17L20 6"),
    Trend("M2 17L9 10L13 14L21 5 M14 5H21V12"),
    Note("M9 17V6L21 3V15M9 9L21 6 M9 17a3.5 3 0 1 1-7 0a3.5 3 0 1 1 7 0 M21 15a3.5 3 0 1 1-7 0a3.5 3 0 1 1 7 0"),
    Folder("M3 19V5Q3 4 5 4H10L12 7H20Q21 7 21 9V19Q21 20 20 20H4Z"),
    Mark("M6 21V5Q6 3 8 3H16Q18 3 18 5V21L12 17Z"),
    Refresh("M20 9A8 8 0 1 0 20 15M20 4V9H15"),
    Link("M9 5H5Q3 5 3 7V19Q3 21 5 21H17Q19 21 19 19V15M12 12L21 3M14 3H21V10"),
    Eq("M4 4V14 M4 18V20 M12 4V6 M12 10V20 M20 4V11 M20 15V20 M6 16a2 2 0 1 1 -4 0a2 2 0 1 1 4 0 M14 8a2 2 0 1 1 -4 0a2 2 0 1 1 4 0 M22 13a2 2 0 1 1 -4 0a2 2 0 1 1 4 0")
}

@Composable
fun Symbol(g: G, size: Int = 23, tint: Color = White, filled: Boolean = false) {
    val path = remember(g) { PathParser.createPathFromPathData(g.path)!!.asComposePath() }
    Canvas(Modifier.size(size.dp)) {
        val factor = this.size.width / 24f
        scale(factor, factor, Offset.Zero) {
            drawPath(path, tint, style = if (g.solid || filled) Fill else Stroke(
                width = when(g) { G.More -> 3.6f; G.Wave -> 2.45f; else -> 1.8f },
                cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Round(g: G, description: String, tint: Color = White, bg: Color = Color.Transparent,
          side: Int = 46, icon: Int = 23, filled: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(side.dp).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Symbol(g, icon, tint, filled)
    }
}

@Composable
fun Label(value: String, size: Int = 15, col: Color = White, weight: FontWeight = FontWeight.Normal,
          modifier: Modifier = Modifier, lines: Int = 1, italic: Boolean = false) {
    Text(value, modifier, color = col, fontSize = size.sp, fontWeight = weight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        letterSpacing = (if (size >= 24) -0.75 else if (size >= 18) -.35 else 0.0).sp,
        lineHeight = (size + 5).sp, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Pill(value: String, active: Boolean = false, glyph: G? = null, onClick: () -> Unit) {
    val a = Accent.current
    Row(Modifier.heightIn(min=42.dp).clip(CircleShape).background(if(active) a.copy(.19f) else White.copy(.05f))
        .border(1.dp, if(active) a.copy(.6f) else Line, CircleShape)
        .clickable(role=Role.Button, onClick=onClick).padding(horizontal=15.dp, vertical=9.dp),
        horizontalArrangement=Arrangement.spacedBy(7.dp), verticalAlignment=Alignment.CenterVertically) {
        if (glyph!=null) Symbol(glyph, 17, if(active) a else White)
        Label(value, 14, if(active) a else White, FontWeight.Medium)
    }
}

@Composable
fun Underlay(accent: Color) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Ink)
        drawRect(Brush.radialGradient(listOf(accent.copy(.15f), Color.Transparent),
            Offset(size.width*.85f, -size.height*.08f), size.width*1.12f))
    }
}

@Composable
fun Pulses(tint: Color, modifier: Modifier) {
    val t = if (Motion.current) {
        val a = rememberInfiniteTransition(label="audio")
        a.animateFloat(0f, 6.283185f, infiniteRepeatable(tween(1100, easing=LinearEasing)), label="pulse").value
    } else 1f
    Canvas(modifier) {
        for(i in 0..3) {
            val x=size.width*(i+.5f)/4
            val h=size.height*(.16f+.28f*abs(sin(t*(if(i%2==0) 1 else 2)+i*1.12f)))
            drawLine(tint, Offset(x,center.y-h),Offset(x,center.y+h),size.width*.135f, StrokeCap.Round)
        }
    }
}

@Composable
fun Ribbon(tint: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        repeat(30) { j ->
            val ph = j / 30f
            val path = Path().apply {
                moveTo(-.12f*w,h*(.41f+ph*.55f))
                cubicTo(w*.28f,h*(-.45f+ph*.7f),w*.52f,h*(1.55f-ph*.85f),w*1.1f,h*(.1f+ph*.63f))
            }
            drawPath(path,tint.copy(.15f + .38f*ph),style=Stroke(.72.dp.toPx()))
        }
    }
}

private val covers = object : LruCache<String,Bitmap>(16*1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount/1024 + 1
}
private val missing = LruCache<String,String>(400)
@OptIn(ExperimentalCoroutinesApi::class)
private val coverIO = Dispatchers.IO.limitedParallelism(3)

private fun loadCover(ctx: Context, url: String): Bitmap? {
    covers.get(url)?.let { return it }
    if (missing.get(url) != null) return null
    val uri = Uri.parse(url)
    val image = if (Build.VERSION.SDK_INT >= 29) runCatching {
        ctx.contentResolver.loadThumbnail(uri, Size(620,620), null)
    }.getOrNull() else null
    val art = image ?: runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(ctx, uri)
            val bytes = retriever.embeddedPicture ?: return@runCatching null
            val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)
            while (max(opt.outWidth, opt.outHeight) / opt.inSampleSize > 1024) opt.inSampleSize *= 2
            opt.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opt)
        } finally { retriever.release() }
    }.getOrNull()
    if (art != null) covers.put(url, art) else missing.put(url, "none")
    return art
}

@Composable
fun Cover(t: Track, modifier: Modifier, radius: Int = 12) {
    Box(modifier.clip(RoundedCornerShape(radius.dp)).background(Panel),contentAlignment = Alignment.Center) {
        if (t.art == "drive") {
            Image(painterResource(R.drawable.night), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alignment=Alignment.CenterEnd)
        } else {
            val tone = when (t.art) {
                "coffee" -> Color(0xFFFF9E76)
                "tide" -> Color(0xFF45D8DF)
                else -> colors[(t.uri.hashCode() and 3)]
            }
            Canvas(Modifier.fillMaxSize()) {
                val w=size.width
                val h=size.height
                val l=size.minDimension
                drawRect(Brush.linearGradient(listOf(tone, tone.copy(.27f), Color(0xFF141328))))
                if (t.art=="coffee") {
                    drawCircle(Color(0xFF211825), l*.46f, Offset(w*.58f,h*.58f))
                    for(i in 1..36) drawCircle(tone.copy(.18f), l*(.18f+i*.007f), Offset(w*.58f,h*.58f),
                        style=Stroke(l*.0016f))
                    drawCircle(tone,l*.16f,Offset(w*.58f,h*.58f))
                    drawCircle(Ink,l*.022f,Offset(w*.58f,h*.58f))
                } else {
                    drawCircle(White.copy(.78f),l*.148f,Offset(w*.65f,h*.34f))
                    for (i in 0..6) {
                        val y=h*(.41f+i*.086f)
                        val path=Path().apply {
                            moveTo(0f,y)
                            cubicTo(w*.32f,y+h*.22f,w*.52f,y-h*.20f,w,y+h*.01f)
                            lineTo(w,h); lineTo(0f,h); close()
                        }
                        drawPath(path,lerp(tone,Ink,.43f+i*.085f))
                    }
                }
            }
            if (t.art.startsWith("https://")) {
                AsyncImage(model=t.art, contentDescription=null, modifier=Modifier.fillMaxSize(), contentScale=ContentScale.Crop)
            } else if (t.uri.startsWith("content:")) {
                val ctx = LocalContext.current.applicationContext
                key(t.uri) {
                    val cover by produceState<Bitmap?>(covers.get(t.uri), t.uri) {
                        if (value==null) value = withContext(coverIO) { loadCover(ctx,t.uri) }
                    }
                    cover?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale=ContentScale.Crop) }
                }
            }
        }
        Box(Modifier.matchParentSize().border(1.dp, Line,RoundedCornerShape(radius.dp)))
    }
}
