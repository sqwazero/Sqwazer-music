package com.sqwazer.music
import android.app.*
import android.content.*
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult as launchFor
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.*
import net.objecthunter.exp4j.ExpressionBuilder
import org.json.*
import java.net.*
import java.security.SecureRandom
import java.time.*
import kotlin.math.*

@Composable fun Hub.feature(){
 when(page){
  "Ассистент"->ai()
  "Сейф"->vault()
  in groups.getValue("Sq Games").split("|")->game()
  "Онлайн"->online()
  "Калькулятор"->calculator()
  "Величины"->converter()
  "Пароли"->{
   var n by remember{mutableFloatStateOf(20f)}
   var s by input()
   panel{heading("Длина · ${n.toInt()}");Slider(n,{n=it},valueRange=12f..64f,steps=51)
    btn("Создать"){val chars="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%&*-_";val rng=SecureRandom();s=List(n.toInt()){chars[rng.nextInt(chars.length)]}.joinToString("")}
    androidx.compose.foundation.text.selection.SelectionContainer{Text(s)}
   }
  }
  "QR-коды","Изображения","Сканер","Материалы","Файлы","PDF"->files()
  "Секундомер","Таймер","Подготовка","Фокус"->clock()
  "Календарь"->calendar()
  "Баланс","Расходы","Доходы","Копилка"->money()
  else->records()
 }
}
fun calculate(s:String):Double=ExpressionBuilder(s.replace(',','.').replace("×","*").replace("÷","/")).variables("pi","e").build().setVariable("pi",PI).setVariable("e",E).evaluate().also{require(it.isFinite())}
@Composable fun calculator(){
 var s by input()
 var out by input()
 panel{
  field("Выражение",s){s=it};heading(out)
  hint("Углы в радианах · log — натуральный логарифм")
  for(r in listOf("sin cos tan sqrt","log pi ^ %","( ) C ⌫","7 8 9 ÷","4 5 6 ×","1 2 3 -","0 . = +"))line{
   r.split(" ").forEach{k->FilledTonalButton({when(k){
    "C"->{s="";out=""}
    "⌫"->s=s.dropLast(1)
    "="->out=runCatching{calculate(s).toString().removeSuffix(".0")}.getOrDefault("Проверьте выражение")
    else->s+=k+if(k.length>2)"(" else ""
   }},Modifier.weight(1f),contentPadding=PaddingValues(3.dp)){Text(k)}}
  }
 }
}
@Composable fun converter(){
 val units=mapOf("Длина" to mapOf("м" to 1.0,"км" to 1000.0,"см" to .01,"дюйм" to .0254,"миля" to 1609.344),"Масса" to mapOf("кг" to 1.0,"г" to .001,"т" to 1000.0,"фунт" to .45359237),"Время" to mapOf("с" to 1.0,"мин" to 60.0,"ч" to 3600.0,"дни" to 86400.0),"Объём" to mapOf("л" to 1.0,"мл" to .001,"м³" to 1000.0))
 var k by input("Длина");var v by input("1");var from by input("м")
 choices(units.keys.toList()){k=it;from=units.getValue(k).keys.first()}
 panel{field("$k · $from",v){v=it};val m=units.getValue(k);choices(m.keys.toList()){from=it}
  v.replace(',','.').toDoubleOrNull()?.let{a->m.forEach{(n,f)->Text("%.6g  %s".format(a*m.getValue(from)/f,n))}}
 }
}
fun Hub.job(action:suspend ()->Unit){lifecycleScope.launch{try{withContext(Dispatchers.IO){action()}}catch(e:Exception){say("Операция не выполнена. Проверьте данные и доступ.")}}}
fun Hub.bitmap(uri:Uri):Bitmap{
 val o=BitmapFactory.Options().apply{inJustDecodeBounds=true}
 contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,o)}
 require(o.outWidth>0);while(max(o.outWidth,o.outHeight)/o.inSampleSize>2048)o.inSampleSize*=2
 o.inJustDecodeBounds=false
 return contentResolver.openInputStream(uri)!!.use{BitmapFactory.decodeStream(it,null,o)}!!
}
fun qr(s:String):Bitmap{
 val m=MultiFormatWriter().encode(s,BarcodeFormat.QR_CODE,768,768,mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
 return Bitmap.createBitmap(IntArray(768*768){if(m[it%768,it/768])android.graphics.Color.BLACK else -1},768,768,Bitmap.Config.ARGB_8888)
}
fun readQr(b:Bitmap):String{
 val a=IntArray(b.width*b.height)
 b.getPixels(a,0,b.width,0,0,b.width,b.height)
 return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width,b.height,a))),mapOf(DecodeHintType.TRY_HARDER to true)).text
}
@Composable fun Hub.files(){
 var b by remember{mutableStateOf<Bitmap?>(null)}
 var s by input();var quality by remember{mutableFloatStateOf(78f)}
 val code=page=="QR-коды";val scan=page=="Сканер"
 fun accept(pic:Bitmap){b=pic
  if(code)s=runCatching{readQr(pic)}.getOrDefault("Код не распознан")
  if(scan)job{val pixels=IntArray(pic.width*pic.height);pic.getPixels(pixels,0,pic.width,0,0,pic.width,pic.height)
   for(i in pixels.indices){val c=pixels[i];val y=(((c shr 16 and 255)*30+(c shr 8 and 255)*59+(c and 255)*11)/100-50)*3/2;pixels[i]=-16777216+y.coerceIn(0,255)*65793}
   b=Bitmap.createBitmap(pixels,pic.width,pic.height,Bitmap.Config.ARGB_8888)}
 }
 val pick=launchFor(OpenDocument()){u->if(u!=null)job{accept(bitmap(u))}}
 val camera=launchFor(TakePicturePreview()){it?.let{accept(it)}}
 val jpg=launchFor(CreateDocument("image/jpeg")){u->if(u!=null)job{contentResolver.openOutputStream(u)!!.use{check(b!!.compress(Bitmap.CompressFormat.JPEG,quality.toInt(),it))}}}
 val png=launchFor(CreateDocument("image/png")){u->if(u!=null)job{contentResolver.openOutputStream(u)!!.use{check(b!!.compress(Bitmap.CompressFormat.PNG,100,it))}}}
 if(page in listOf("Файлы","Материалы","PDF")){
  val open=launchFor(OpenDocument()){u->if(u!=null)runCatching{
   contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)
   val name=contentResolver.query(u,null,null,null,null)?.use{if(it.moveToFirst())it.getString(it.getColumnIndexOrThrow("_display_name")) else null}
   save(Item(page,name?:"Документ",u.toString()))
  }.onFailure{say("Нет доступа к документу")}}
  hint("Добавьте ссылку на документ с телефона. Удаление ссылки сохранит оригинал.")
  btn("Выбрать файл"){open.launch(arrayOf(if(page=="PDF")"application/pdf" else "*/*"))}
  data().forEach{i->panel{Text(i.name);line{btn("Открыть"){runCatching{val u=Uri.parse(i.detail);startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u,contentResolver.getType(u)).addFlags(1))}.onFailure{say("Нужен просмотрщик файла")}};btn("Убрать"){remove(i)}}}}
  return
 }
 panel{
  if(code){field("Текст или ссылка",s){s=it};btn("Создать QR"){job{b=qr(s)}}}
  line{btn("Из галереи"){pick.launch(arrayOf("image/*"))};btn("Камера"){runCatching{camera.launch(null)}.onFailure{say("Нет камеры")}}}
  hint("Камера даёт миниатюру. Для деталей выберите фото из галереи, до 2048 пикселей по длинной стороне.")
  b?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxWidth().heightIn(max=300.dp));hint("Качество JPEG · ${quality.toInt()}%");Slider(quality,{quality=it},valueRange=10f..100f)
   line{btn("В JPEG"){jpg.launch("Sq.jpg")};btn("В PNG"){png.launch("Sq.png")}}
  }
 }
}
@Composable fun Hub.backup(){
 val write=launchFor(CreateDocument("application/json")){u->if(u!=null)job{
  val arr=JSONArray()
  rows.filter{it.kind !in listOf("Файлы","Материалы","PDF","Ассистент")}.forEach{i->arr.put(JSONArray(listOf(i.kind,i.name,i.detail,i.date,i.done,i.id,i.created)))}
  contentResolver.openOutputStream(u)!!.bufferedWriter().use{it.write(arr.toString())}
  withContext(Dispatchers.Main){say("Копия сохранена")}
 }}
 val load=launchFor(OpenDocument()){u->if(u!=null)job{
  val j=JSONArray(contentResolver.openInputStream(u)!!.bufferedReader().use{it.readText()})
  val items=List(j.length()){val a=j.getJSONArray(it);val k=a.getString(0);require(k !in listOf("Файлы","Материалы","PDF","Ассистент"))
   Item(k,a.getString(1),a.getString(2),LocalDate.parse(a.getString(3)).toString(),a.getBoolean(4),java.util.UUID.fromString(a.getString(5)).toString(),a.getLong(6))}
  db.records().put(*items.toTypedArray());withContext(Dispatchers.Main){say("Загружено · ${items.size}")}
 }}
 panel{heading("Копия записей");hint("Открытый JSON, включая дневник и финансы. Без сейфа, вложений, ИИ, музыки и настроек. При импорте совпадающие записи заменяются.")
  line{btn("Экспорт"){write.launch("SqHub.json")};btn("Импорт"){load.launch(arrayOf("application/json","text/plain"))}}
 }
}
fun fetch(url:String):JSONObject{
 val c=URL(url).openConnection() as HttpURLConnection
 c.connectTimeout=8000;c.readTimeout=15000
 return try{JSONObject(c.inputStream.bufferedReader().use{it.readText()})}finally{c.disconnect()}
}
@Composable fun Hub.weather(){
 var city by input(get("city","Москва"))
 panel{heading("Погода");hint(get("forecast","Город передаётся Open-Meteo только при обновлении"))
  field("Город",city){city=it}
  btn("Обновить"){val q=city;job{
   val r=fetch("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&name="+URLEncoder.encode(q,"UTF-8")).getJSONArray("results").getJSONObject(0)
   val f=fetch("https://api.open-meteo.com/v1/forecast?latitude=${r.getDouble("latitude")}&longitude=${r.getDouble("longitude")}&current=temperature_2m,wind_speed_10m&timezone=auto").getJSONObject("current")
   set("city",q);set("forecast","${r.getString("name")} · ${f.getDouble("temperature_2m")} °C · ветер ${f.getDouble("wind_speed_10m")} км/ч\n${f.getString("time").replace('T',' ')} · Open-Meteo")
  }}
 }
}
