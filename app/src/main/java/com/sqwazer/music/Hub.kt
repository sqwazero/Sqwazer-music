package com.sqwazer.music
import android.content.*
import android.os.Bundle
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

val groups=linkedMapOf(
 "Sq Tools" to "Задачи|Заметки|Календарь|Напоминания|Калькулятор|Таймер|Секундомер|Величины|Пароли|QR-коды|Дневник|Привычки|Расходы|События|Файлы|PDF|Изображения",
 "Sq Study" to "Расписание|Домашние задания|Оценки|Конспекты|Сканер|Карточки|Подготовка|Материалы|Экзамены",
 "Sq Focus" to "Фокус|Задачи|Привычки|Цели",
 "Sq Music" to "Плеер|Онлайн",
 "Sq Games" to "Змейка|2048|Крестики-нолики|Сапёр|Судоку|Пятнашки|Пинг-понг|Реакция|Память|Викторина",
 "Sq Vault" to "Сейф",
 "Sq Finance" to "Баланс|Расходы|Доходы|Копилка",
 "Sq AI" to "Ассистент")
val widgets=listOf("Сегодня","Музыка","Быстрый доступ","События","Заметки","Цели","Погода")
val accents=listOf(0xff97abff,0xffc299ff,0xff59dac3,0xffffac91)
val icons=listOf(Icons.Default.Build,Icons.Default.DateRange,Icons.Default.CheckCircle,Icons.Default.PlayArrow,Icons.Default.Star,Icons.Default.Lock,Icons.Default.ShoppingCart,Icons.Default.Face)
@Composable fun field(label:String,v:String,change:(String)->Unit){
 OutlinedTextField(v,change,label={Text(label)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(17.dp))
}
@Composable fun btn(s:String,run:()->Unit){FilledTonalButton(onClick=run){Text(s)}}
@Composable fun heading(s:String){Text(s,fontWeight=FontWeight.Bold,fontSize=20.sp)}
@Composable fun hint(s:String){Text(s,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)}
@Composable fun panel(mod:Modifier=Modifier,body:@Composable ColumnScope.()->Unit){
 val shape=RoundedCornerShape(24.dp)
 Column(mod.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(.12f),MaterialTheme.colorScheme.onSurface.copy(.045f)))).border(1.dp,MaterialTheme.colorScheme.onSurface.copy(.09f),shape).padding(17.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=body)
}
@Composable fun line(body:@Composable RowScope.()->Unit){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically,content=body)}
@Composable fun input(default:String="")=remember{mutableStateOf(default)}
@Composable fun choices(items:List<String>,action:(String)->Unit){Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){items.forEach{btn(it){action(it)}}}}
class Hub:ComponentActivity(){
 val db by lazy{Room.databaseBuilder(applicationContext,Db::class.java,"sq.db").build()}
 var rows by mutableStateOf(listOf<Item>())
 var prefs by mutableStateOf(emptyPreferences())
 var page by mutableStateOf("Главная")
 val stack=mutableListOf<String>()
 var selected:LocalDate?=null
 var active by mutableStateOf(false)
 fun get(k:String,d:String="")=prefs[stringPreferencesKey(k)]?:d
 fun set(k:String,v:String){lifecycleScope.launch{settings.edit{it[stringPreferencesKey(k)]=v}}}
 fun data(k:String=page)=rows.filter{it.kind==k}
 fun save(i:Item){lifecycleScope.launch{db.records().put(i)}}
 fun remove(i:Item){lifecycleScope.launch{db.records().remove(i)}}
 fun say(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
 fun go(s:String,root:Boolean=false){
  if(get("haptic")!="0")window.decorView.performHapticFeedback(1)
  if(s=="Плеер"){startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));return}
  if(root)stack.clear() else if(page!=s)stack.add(page)
  page=s
 }
 override fun onResume(){super.onResume();active=true}
 override fun onPause(){active=false;super.onPause()}
 override fun onCreate(state:Bundle?){
  super.onCreate(state);enableEdgeToEdge()
  getSharedPreferences("sqwazer_prefs",0).edit().putBoolean("alive",Playing.alive).apply()
  lifecycleScope.launch{settings.data.collect{prefs=it}}
  lifecycleScope.launch{db.records().all().collect{rows=it}}
  lifecycleScope.launch{settings.edit{val k=stringPreferencesKey("visits");it[k]=((it[k]?.toIntOrNull()?:0)+1).toString()}}
  setContent{
   val light=get("light")=="1"
   val color=Color(accents[get("color").toIntOrNull()?.coerceIn(0,3)?:0])
   MaterialTheme(colorScheme=if(light) lightColorScheme(primary=color.copy(red=color.red*.49f,green=color.green*.49f,blue=color.blue*.49f),background=Color(0xfff5f6ff),primaryContainer=color.copy(.32f)) else darkColorScheme(primary=color,background=Color(0xff080911),surface=Color(0xff121420),onBackground=Color(0xfff2f3ff),secondaryContainer=color.copy(.18f),onSecondaryContainer=color)){
    BackHandler(page!="Главная"){page=stack.removeLastOrNull()?:"Главная"}
    val tabs=listOf("Главная","Разделы",get("shortcut","Фокус"),"Профиль")
    Scaffold(bottomBar={
     NavigationBar(containerColor=MaterialTheme.colorScheme.surface){
      tabs.forEachIndexed{i,t->NavigationBarItem(page==t,{go(t,true)},icon={Icon(listOf(Icons.Default.Home,Icons.Default.List,Icons.Default.Star,Icons.Default.Person)[i],t)},label={Text(t,maxLines=1)})}
     }
    }){pad->
     val motion=get("simple")!="1" && active
     Box(Modifier.fillMaxSize().padding(pad)){
      if(motion){
       val pulse by rememberInfiniteTransition(label="").animateFloat(.09f,.21f,infiniteRepeatable(tween(4200),RepeatMode.Reverse),label="")
       Canvas(Modifier.fillMaxWidth().height(300.dp)){drawRect(Brush.radialGradient(listOf(color.copy(pulse),Color.Transparent),Offset(size.width*.85f,0f),size.width*.84f))}
      }
      key(page){
       Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
        line{
         if(page=="Главная"){
          val scale=if(motion)rememberInfiniteTransition(label="Логотип").animateFloat(.92f,1f,infiniteRepeatable(tween(1900),RepeatMode.Reverse),label="Логотип").value else 1f
          Image(androidx.compose.ui.res.painterResource(R.drawable.hub),null,Modifier.size(42.dp).scale(scale).clip(RoundedCornerShape(14.dp)))
         }else IconButton({page=stack.removeLastOrNull()?:"Главная"}){Icon(Icons.Default.ArrowBack,"Назад")}
         Text(if(page=="Главная")"Sq Hub" else page,Modifier.weight(1f),fontSize=24.sp,fontWeight=FontWeight.Bold)
         IconButton({go("Поиск")}){Icon(Icons.Default.Search,"Поиск")}
        }
        when(page){
         "Главная"->home()
         "Профиль"->profile()
         "Поиск","Разделы"->catalog()
         in groups.keys->groups[page]!!.split("|").forEach{link(it)}
         else->feature()
        }
        Spacer(Modifier.height(18.dp))
       }
      }
     }
    }
   }
  }
 }
 @Composable fun link(s:String,sub:String=""){
  panel(Modifier.clickable{go(s)}){line{
   val i=groups.keys.indexOf(s)
   if(i>=0)Icon(icons[i],null,tint=MaterialTheme.colorScheme.primary)
   Column(Modifier.weight(1f)){heading(s);if(sub!="")hint(sub)}
   Icon(Icons.Default.KeyboardArrowRight,null)
  }}
 }
 @Composable fun catalog(){
  var q by input()
  field("Найти функцию",q){q=it}
  val visible=groups.filter{get(it.key)!="0"}
  if(q.isBlank())visible.forEach{(n,v)->link(n,v.replace("|"," · "))}
  else {
   val found=(visible.keys+visible.values.flatMap{it.split("|")}).filter{it.contains(q,true)}
   if(found.isEmpty())hint("Ничего не найдено")
   found.forEach{link(it)}
  }
 }
 @Composable fun home(){
  var now by remember{mutableStateOf(LocalDateTime.now())}
  LaunchedEffect(active){while(active){now=LocalDateTime.now();delay(10000)}}
  hint(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM   •   HH:mm",Locale("ru"))))
  Text((when(now.hour){in 5..11->"Доброе утро";in 12..17->"Добрый день";in 18..22->"Добрый вечер";else->"Доброй ночи"})+", "+get("name","Антон")+"!",fontSize=28.sp,fontWeight=FontWeight.Bold)
  for(w in get("order",widgets.joinToString("|")).split("|"))if(get("show$w")!="0")key(w){
   when(w){
    "Сегодня","Цели"->{
     val k=if(w=="Сегодня")"Задачи" else w
     val list=data(k).filter{it.date==today()||(!it.done&&it.date<today())}
     val n=list.count{it.done}
     panel{
      dayProgress(w,k,n,list.size)
      list.take(4).forEach{i->line{Checkbox(i.done,{save(i.copy(done=it))});Text(i.name)}}
     }
    }
    "Быстрый доступ"->choices(listOf("Фокус","Калькулятор","QR-коды","Расписание","Баланс")){go(it)}
    "Музыка"->if(get("Sq Music")!="0")mini()
    "Погода"->weather()
    "Заметки"->panel{var note by input();field("Быстрая заметка",note){note=it};line{btn("Сохранить"){if(note.isNotBlank()){save(Item(w,note));note=""}};btn("Все"){go(w)}};data(w).firstOrNull()?.let{Text(it.name,maxLines=2)}}
    else->link(w,rows.filter{it.kind in listOf("События","Экзамены","Расписание")&&it.date>=today()}.minByOrNull{it.date}?.let{it.date+"   "+it.name}?:"Запланировать событие")
   }
  }
 }
 @Composable fun profile(){
  avatar()
  var name by input(get("name","Антон"))
  panel{field("Имя",name){name=it};btn("Применить"){if(name.isNotBlank())set("name",name)}
   hint("Запусков · "+get("visits"))
   stats()
  }
  panel{
   heading("Оформление")
   listOf("light" to "Светлая тема","simple" to "Меньше эффектов","haptic" to "Вибрация").forEach{(k,n)->line{Text(n,Modifier.weight(1f));Switch(get(k,if(k=="haptic")"1" else "0")=="1",{set(k,if(it)"1" else "0")})}}
   line{accents.forEachIndexed{i,c->Box(Modifier.size(42.dp).clip(CircleShape).background(Color(c)).clickable{set("color","$i")})}}
   hint("Кнопка со звездой");choices(listOf("Фокус","Задачи","Sq Music","Sq Study","Sq Games")){set("shortcut",it)}
  }
  panel{heading("Главная")
   val list=get("order",widgets.joinToString("|")).split("|")
   list.forEachIndexed{i,w->line{Checkbox(get("show$w")!="0",{set("show$w",if(it)"1" else "0")});Text(w,Modifier.weight(1f));if(i>0)btn("↑"){set("order",list.toMutableList().apply{add(i-1,removeAt(i))}.joinToString("|"))}}}
  }
  panel{heading("Разделы каталога");groups.keys.forEach{k->line{Checkbox(get(k)!="0",{set(k,if(it)"1" else "0")});Text(k)}}}
  backup()
 }
}
@Composable fun Hub.dayProgress(w:String,k:String,n:Int,count:Int){
 val color=MaterialTheme.colorScheme.primary
 val ratio=n.toFloat()/count.coerceAtLeast(1)
 val shown by animateFloatAsState(ratio,animationSpec=tween(if(get("simple")=="1")0 else 520),label="Прогресс")
 line{
  Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
   heading(w)
   hint(if(count==0)"Пока нет планов" else if(n==count)"Всё выполнено!" else "Выполнено $n из $count")
   btn("+  Добавить"){go(k)}
  }
  Box(Modifier.size(94.dp).clickable{go(k)},contentAlignment=Alignment.Center){
   Canvas(Modifier.size(76.dp)){
    val style=androidx.compose.ui.graphics.drawscope.Stroke(8.dp.toPx(),cap=StrokeCap.Round)
    drawCircle(color.copy(.13f),style=style)
    if(shown>0)drawArc(Brush.sweepGradient(listOf(color,Color(0xffad81fb),color)),-90f,360f*shown,false,style=style)
    repeat(36){val a=it*Math.PI/18;val r=size.width*.61f
     drawCircle(color.copy(.5f),1.dp.toPx(),Offset(center.x+r*kotlin.math.cos(a).toFloat(),center.y+r*kotlin.math.sin(a).toFloat()))}
   }
   heading("${(ratio*100).toInt()}%")
  }
 }
}
