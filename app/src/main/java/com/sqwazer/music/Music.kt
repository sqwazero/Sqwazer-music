package com.sqwazer.music
import android.app.*
import android.content.*
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay

class Playing:Service(){
 companion object { var alive=false }
 override fun onBind(i:Intent?)=null
 override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
  val n=i?.getParcelableExtra<Notification>("notification")
  if(n!=null)startForeground(i.getIntExtra("id",1),n) else stopSelf()
  return START_NOT_STICKY
 }
}
@Composable fun Hub.mini(){
 val prefs=getSharedPreferences("sqwazer_prefs",0)
 var title by input("Sq Music")
 var playing by remember{mutableStateOf(false)}
 LaunchedEffect(active){while(active){
  title=prefs.getString("widget_title","Sq Music")?:"Sq Music"
  playing=prefs.getBoolean("widget_playing",false);delay(1200)
 }}
 panel{
  hint("SQ MUSIC   •   Запусков треков ${prefs.getInt("plays",0)}")
  heading(title)
  line{btn("Плеер"){go("Плеер")};btn(if(playing)"Ⅱ" else "▶"){if(prefs.getBoolean("alive",false))sendBroadcast(Intent("SQWAZER_PLAY_PAUSE").setPackage(packageName)) else go("Плеер")};btn("▶|"){sendBroadcast(Intent("SQWAZER_NEXT").setPackage(packageName))}}
 }
}
@Composable fun Hub.online(){
 var url by input()
 panel{heading("Слушать по ссылке");hint("Вставьте прямой HTTPS-адрес аудио, разрешённого для прослушивания. Поиск в плеере открывает фрагменты iTunes.")
  field("Ссылка на аудио",url){url=it}
  btn("Воспроизвести"){val u=Uri.parse(url.trim());if(u.scheme=="https"&&!u.host.isNullOrBlank())startActivity(Intent(this@online,MainActivity::class.java).setData(u).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) else say("Нужна HTTPS-ссылка")}
 }
 mini()
}
