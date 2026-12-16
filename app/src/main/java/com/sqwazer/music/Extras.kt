package com.sqwazer.music
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

@Composable fun Hub.avatar(){
 val f=File(filesDir,"avatar.jpg")
 var image by remember{mutableStateOf(if(f.exists())BitmapFactory.decodeFile(f.path) else null)}
 val pick=rememberLauncherForActivityResult(OpenDocument()){u->if(u!=null)job{
  val b=bitmap(u);val n=minOf(b.width,b.height)
  val cropped=Bitmap.createScaledBitmap(Bitmap.createBitmap(b,(b.width-n)/2,(b.height-n)/2,n,n),256,256,true)
  f.outputStream().use{cropped.compress(Bitmap.CompressFormat.JPEG,88,it)}
  image=cropped
 }}
 line{
  image?.let{Image(it.asImageBitmap(),"Аватар",Modifier.size(62.dp).clip(CircleShape))}
  btn("Выбрать аватар"){pick.launch(arrayOf("image/*"))}
 }
}
@Composable fun Hub.pdf(u:Uri){
 var index by remember(u){mutableIntStateOf(0)}
 var total by remember(u){mutableIntStateOf(0)}
 var photo by remember(u){mutableStateOf<Bitmap?>(null)}
 var error by remember(u){mutableStateOf(false)}
 LaunchedEffect(u,index){
  try{
   photo=withContext(Dispatchers.IO){
    contentResolver.openFileDescriptor(u,"r")!!.use{fd->PdfRenderer(fd).use{doc->
     total=doc.pageCount
     doc.openPage(index).use{p->
      val scale=1800f/maxOf(p.width,p.height)
      val b=Bitmap.createBitmap(maxOf(1,(p.width*scale).toInt()),maxOf(1,(p.height*scale).toInt()),Bitmap.Config.ARGB_8888)
      b.eraseColor(Color.WHITE)
      p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);b
     }
    }}
   }
  }catch(e:Exception){error=true}
 }
 if(error)hint("Невозможно открыть PDF. Проверьте доступ и защиту паролем.")
 photo?.let{Image(it.asImageBitmap(),"Страница",Modifier.fillMaxWidth())}
 line{if(index>0)btn("‹"){index--};hint("${index+1} / $total");if(index+1<total)btn("›"){index++}}
}
@Composable fun Hub.fileActions(){
 var source by remember{mutableStateOf<Item?>(null)}
 var displayed by remember{mutableStateOf<Item?>(null)}
 val copy=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){u->
  val from=source
  if(u!=null&&from!=null&&u.toString()!=from.detail)job{
   contentResolver.openInputStream(Uri.parse(from.detail))!!.use{a->contentResolver.openOutputStream(u)!!.use{b->a.copyTo(b)}}
   withContext(Dispatchers.Main){say("Копия сохранена")}
  }
 }
 displayed?.let{pdf(Uri.parse(it.detail));btn("Закрыть PDF"){displayed=null}}
 data().forEach{i->key(i.id){panel{
  var name by input(i.name)
  field("Название в списке",name){name=it}
  line{btn("Открыть"){
   if(page=="PDF")displayed=i else runCatching{
    val u=Uri.parse(i.detail)
    startActivity(android.content.Intent("android.intent.action.VIEW").setDataAndType(u,contentResolver.getType(u)).addFlags(1))
   }.onFailure{say("Нужен просмотрщик файла")}
  };btn("Копия"){source=i;copy.launch(i.name)}}
  line{btn("Убрать"){if(displayed==i)displayed=null;remove(i)};if(name!=i.name)btn("Сохранить"){save(i.copy(name=name))}}
 }}}
}
