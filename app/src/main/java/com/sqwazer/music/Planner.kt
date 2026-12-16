package com.sqwazer.music
import android.app.*
import android.content.*
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

class Bell:BroadcastReceiver(){
 override fun onReceive(c:Context,i:Intent){
  val m=c.getSystemService(NotificationManager::class.java)
  m.createNotificationChannel(NotificationChannel("plan","Напоминания",NotificationManager.IMPORTANCE_DEFAULT))
  val open=PendingIntent.getActivity(c,0,Intent(c,Hub::class.java),PendingIntent.FLAG_IMMUTABLE)
  m.notify(i.action.hashCode(),Notification.Builder(c,"plan").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Sq Hub").setContentText(i.getStringExtra("msg")).setAutoCancel(true).setContentIntent(open).build())
 }
}
fun Hub.bell(id:String,msg:String,at:Long=0){
 val m=getSystemService(AlarmManager::class.java)
 val p=PendingIntent.getBroadcast(this,0,Intent(this,Bell::class.java).setAction(id).putExtra("msg",msg),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
 if(at==0L){m.cancel(p);return}
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"),55)
 m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p)
}
@Composable fun Hub.calendar(){
 var d by remember{mutableStateOf(LocalDate.now())}
 panel{
  line{btn("‹"){d=d.minusMonths(1)};heading(d.toString().take(7));btn("›"){d=d.plusMonths(1)}}
  val start=d.withDayOfMonth(1).dayOfWeek.value-1
  Row{listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach{Text(it,Modifier.weight(1f))}}
  val events=rows.filter{it.kind in listOf("Расписание","Домашние задания","Экзамены","Задачи","События","Напоминания","Цели")}
  repeat((d.lengthOfMonth()+start+6)/7){r->Row{repeat(7){c->
   val n=r*7+c-start+1
   if(n in 1..d.lengthOfMonth()){
    val date=d.withDayOfMonth(n)
    TextButton({d=date},Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){Text(if(date==d)"[$n]" else if(events.any{it.date==date.toString()})"$n•" else "$n")}
   }else Spacer(Modifier.weight(1f))
  }}}
  heading(d.toString())
  events.filter{it.date==d.toString()}.forEach{Text(it.kind+" · "+it.name+" "+it.detail)}
  btn("Добавить событие"){selected=d;go("События")}
 }
}
fun streak(dates:Set<String>,date:LocalDate=LocalDate.now()):Int{
 var d=if(date.toString() in dates)date else date.minusDays(1);var n=0
 while(d.toString() in dates){n++;d=d.minusDays(1)}
 return n
}
@Composable fun Hub.records(){
 val k=page
 val grade=k=="Оценки";val card=k=="Карточки";val habit=k=="Привычки"
 val check=k in listOf("Задачи","Домашние задания","Цели")
 val timed=k in listOf("Напоминания","Расписание","Экзамены","События")
 var name by input();var detail by input();var time by input()
 var edit by remember{mutableStateOf<Item?>(null)}
 var day by remember{mutableStateOf(selected?:LocalDate.now())}
 DisposableEffect(Unit){selected=null;onDispose{}}
 val list=data()
 if(grade&&list.isNotEmpty())heading("Средний балл · %.2f".format(list.mapNotNull{it.detail.toIntOrNull()}.average()))
 if(check)hint("Серия дней с выполненными задачами · "+streak(list.filter{it.done}.map{it.date}.toSet()))
 panel{
  field(when{grade->"Предмет";card->"Вопрос";habit->"Привычка";else->"Новая запись"},name){name=it}
  if(!habit)field(when{grade->"Оценка от 1 до 5";card->"Ответ";else->"Подробности"},detail){detail=it}
  if(timed||check||grade||k=="Дневник")btn("Дата  ·  $day"){DatePickerDialog(this@records,{_,y,m,d->day=LocalDate.of(y,m+1,d)},day.year,day.monthValue-1,day.dayOfMonth).show()}
  if(timed){btn("Напомнить  ·  "+time.ifBlank{"выбрать время"}){TimePickerDialog(this@records,{_,h,m->time=LocalTime.of(h,m).toString()},9,0,true).show()};hint("Уведомления могут задерживаться. После перезагрузки задайте время заново.")}
  btn(if(edit==null)"Добавить" else "Сохранить"){
   if(name.isBlank()||grade&&(detail.toIntOrNull()?:0) !in 1..5||card&&detail.isBlank()||k=="Напоминания"&&time.isEmpty())say("Проверьте поля")
   else{
    val i=(edit?:Item(k,name)).copy(name=name,detail=if(time=="")detail else "$time $detail",date=day.toString())
    val at=if(time=="")0L else day.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    if(at!=0L&&at<=System.currentTimeMillis())say("Выберите будущее время")
    else{if(timed)bell(i.id,name,at);save(i);name="";detail="";edit=null;time=""}
   }
  }
 }
 (if(timed||check)list.sortedBy{it.date+it.detail} else list).forEach{i->key(i.id){
  panel{
   var show by remember{mutableStateOf(false)}
   heading(i.name)
   if(habit){
    val ds=i.detail.split(",").filter{it.isNotBlank()}.toSet()
    hint("Серия · ${streak(ds)} дн.   Всего · ${ds.size}")
    btn(if(today() in ds)"Готово ✓  Отменить" else "Отметить сегодня"){save(i.copy(detail=(if(today() in ds)ds-today() else ds+today()).joinToString(",")))}
   }else{
    if(card)btn(if(show)"Скрыть" else "Ответ"){show=!show}
    if(!card||show)Text(i.detail)
    hint(i.date+if(timed)"  ·  Дней до события: "+(LocalDate.parse(i.date).toEpochDay()-LocalDate.now().toEpochDay()) else "")
    if(check)line{Checkbox(i.done,{save(i.copy(done=it))});Text(if(i.done)"Выполнено" else "В плане")}
   }
   line{
    if(!timed&&!habit)TextButton({edit=i;name=i.name;detail=i.detail;day=LocalDate.parse(i.date);say("Измените запись вверху")}){Text("Изменить")}
    TextButton({if(timed)bell(i.id,"");remove(i)}){Text("Удалить")}
   }
  }
 }}
}
