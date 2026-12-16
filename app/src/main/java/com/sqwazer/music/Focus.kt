package com.sqwazer.music
import android.media.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlin.math.*
import kotlin.random.Random

fun duration(ms:Long):String{
 val s=(ms/1000).coerceAtLeast(0)
 return "%02d:%02d:%02d".format(s/3600,s%3600/60,s%60)
}
@Composable fun Hub.clock(){
 val k=page
 val watch=k=="Секундомер"
 val focus=k=="Фокус"||k=="Подготовка"
 var minutes by input(if(focus)"25" else "5")
 var start by remember{mutableLongStateOf(get("start$k").toLongOrNull()?:0)}
 var total by remember{mutableLongStateOf(get("total$k").toLongOrNull()?:0)}
 var elapsed by remember{mutableLongStateOf(get("elapsed$k").toLongOrNull()?:0)}
 var now by remember{mutableLongStateOf(System.currentTimeMillis())}
 var noise by input("Тишина")
 fun sync(){set("start$k","$start");set("elapsed$k","$elapsed");set("total$k","$total")}
 val used=elapsed+if(start==0L)0L else (now-start).coerceAtLeast(0)
 LaunchedEffect(start,active){
  while(active&&start!=0L){
   now=System.currentTimeMillis()
   if(!watch&&now-start+elapsed>=total){
    if(focus)save(Item("Сессия",k,(total/60000).toString()))
    start=0;elapsed=0;noise="Тишина";sync();say("Время вышло");break
   }
   delay(250)
  }
 }
 LaunchedEffect(noise,active){
  if(noise!="Тишина"&&active)withContext(Dispatchers.IO){
   val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).setAudioFormat(AudioFormat.Builder().setSampleRate(22050).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(16384).build()
   try{
    track.play();var a=0.0;var t=0
    while(isActive){val buf=ShortArray(2048){a=.93*a+Random.nextDouble(-1.0,1.0);(a*700*(if(noise=="Волны")1+.7*sin(t++/22050.0) else 1.0)).toInt().toShort()};track.write(buf,0,buf.size)}
   }finally{track.release()}
  }
 }
 panel{
  if(!watch&&start==0L&&elapsed==0L){field("Минуты",minutes){minutes=it};choices(listOf("5","15","25","45","60")){minutes=it}}
  heading(duration(if(watch)used else if(start==0L&&elapsed==0L)(minutes.toLongOrNull()?:0)*60000 else total-used))
  if(!watch&&total>0&&used>0)LinearProgressIndicator(progress={(used.toFloat()/total).coerceIn(0f,1f)})
  line{
   btn(if(start!=0L)"Пауза" else if(elapsed!=0L)"Продолжить" else "Старт"){
    now=System.currentTimeMillis()
    if(start!=0L){elapsed+=now-start;start=0;bell(k,"")}
    else{
     if(elapsed==0L)total=(minutes.toLongOrNull()?:0).coerceIn(0L,1440L)*60000
     if(watch||total>0){start=now;if(!watch)bell(k,if(focus)"Сессия завершена. Пора отдохнуть!" else "Таймер завершён",now+total-elapsed)}
     else say("Укажите минуты")
    };sync()
   }
   btn("Сброс"){start=0;elapsed=0;total=0;bell(k,"");sync()}
  }
 }
 if(focus){
  panel{heading("Фон · $noise");choices(listOf("Тишина","Дождь","Волны")){noise=it}
   val sessions=data("Сессия").filter{it.date==today()}
   hint("Сегодня · ${sessions.size} сессий · ${sessions.sumOf{it.detail.toIntOrNull()?:0}} мин")
   btn("План дня"){go("Задачи")}
  }
 }
}
