package com.sqwazer.music
import android.net.Uri
import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.*
import java.net.*
import java.io.ByteArrayOutputStream

private const val local="http://127.0.0.1:11434/api/"
@Composable fun Hub.ai(){
 var models by remember{mutableStateOf(emptyList<String>())}
 var model by input();var task by input();var mode by input("Объясни")
 var photo by remember{mutableStateOf<Uri?>(null)}
 val picker=rememberLauncherForActivityResult(OpenDocument()){photo=it}
 var status by input("Для ответов нужен запущенный на этом телефоне Ollama с установленной моделью. В APK нет весов модели.")
 var busy by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 panel{
  hint(status)
  btn("Проверить модели"){if(!busy)scope.launch{
   busy=true
   try{
    models=withContext(Dispatchers.IO){
     val a=fetch(local+"tags").getJSONArray("models")
     List(a.length()){a.getJSONObject(it).getString("name")}.filterNot{it.contains("cloud",true)}
    }
    model=models.firstOrNull().orEmpty()
    status=if(model.isBlank())"Нет локальных моделей" else "Выберите модель"
   }catch(e:Exception){models=emptyList();model="";status="Ollama недоступна на этом телефоне"}finally{busy=false}
  }}
  if(model!=""){
   choices(models){model=it};hint(model)
   choices(listOf("Объясни","Реши задачу","Напиши текст","Переведи","Предложи идеи","Составь план","Помоги с кодом")){mode=it}
   field(mode,task){task=it}
   btn(if(photo==null)"Фото для модели с поддержкой зрения" else "Убрать фото"){if(photo!=null)photo=null else picker.launch(arrayOf("image/*"))}
   hint("Запрос передаётся локальной службе. Используйте только свою офлайн-модель. Текст истории хранится вне сейфа.")
   Button(enabled=!busy&&task.isNotBlank(),onClick={
    val prompt="$mode. Ответь на русском, если не указан другой язык.\n$task"
    val selected=model;val picture=photo
    busy=true;status="Выполняется запрос…"
    scope.launch{
     try{
      val answer=withContext(Dispatchers.IO){
       val body=JSONObject().put("model",selected).put("stream",false).put("prompt",prompt)
       if(picture!=null){
        val out=ByteArrayOutputStream();bitmap(picture).compress(Bitmap.CompressFormat.JPEG,80,out)
        body.put("images",JSONArray().put(Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)))
       }
       val c=URL(local+"generate").openConnection() as HttpURLConnection
       try{
        c.instanceFollowRedirects=false;c.doOutput=true;c.connectTimeout=5000;c.readTimeout=180000;c.setRequestProperty("Content-Type","application/json")
        c.outputStream.use{it.write(body.toString().toByteArray())}
        JSONObject(c.inputStream.bufferedReader().use{it.readText()}).getString("response").also{require(it.isNotBlank())}
       }finally{c.disconnect()}
      }
      save(Item("Ассистент",prompt,answer));status="Ответ сохранён";photo=null
     }catch(e:Exception){status="Нет ответа. Проверьте модель и поддержку вложений."}finally{busy=false}
    }
   }){Text("Отправить модели")}
  }
 }
 data().forEach{i->panel{hint(i.name);androidx.compose.foundation.text.selection.SelectionContainer{Text(i.detail)};btn("Удалить"){remove(i)}}}
}
