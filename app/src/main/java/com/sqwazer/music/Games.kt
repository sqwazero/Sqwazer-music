package com.sqwazer.music
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

fun slide(grid:List<Int>,dir:String):List<Int>{
 val out=grid.toMutableList()
 repeat(4){r->
  val ids=List(4){c->when(dir){"←"->4*r+c;"→"->4*r+3-c;"↑"->c*4+r;else->(3-c)*4+r}}
  val a=ids.map{grid[it]}.filter{it!=0}
  var i=0
  for(id in ids)out[id]=if(i>=a.size)0 else if(a[i]==a.getOrNull(i+1)){i+=2;a[i-2]*2}else a[i++]
 }
 return out
}
fun adjacent(a:Int,b:Int,n:Int)=abs(a%n-b%n)+abs(a/n-b/n)==1
fun won(a:List<String>)=listOf("012","345","678","036","147","258","048","246").any{r->val v=r.map{a[it-'0']};v[0]!=""&&v.distinct().size==1}
fun puzzle():List<Int>{
 val a=MutableList(16){(it+1)%16}
 repeat(200){val z=a.indexOf(0);val i=a.indices.filter{adjacent(it,z,4)}.random();a[z]=a[i];a[i]=0}
 return a
}
@Composable fun board(n:Int,labels:List<String>,pick:(Int)->Unit){
 val colors=MaterialTheme.colorScheme
 Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(3.dp)){
  repeat(labels.size/n){r->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
   repeat(n){c->val i=r*n+c;val t=labels[i]
    Box(Modifier.weight(1f).aspectRatio(1f).background(when{
     t=="●"||t=="X"->colors.primary.copy(.55f)
     t=="◆"||t=="O"->Color(0x99cc68ad)
     t.isEmpty()->colors.primary.copy(.07f)
     else->colors.primary.copy(.22f)
    },RoundedCornerShape((24/n).dp)).clickable{pick(i)},contentAlignment=Alignment.Center){Text(t,fontSize=(if(n>8)12 else if(n>5)16 else 22).sp,maxLines=1)}
   }
  }}
 }
}
@Composable fun controls(f:(String)->Unit){line{listOf("←","↑","↓","→").forEach{FilledTonalButton({f(it)},Modifier.weight(1f),contentPadding=PaddingValues(0.dp)){Text(it,fontSize=20.sp)}}}}
@Composable fun Hub.stats(){
 val games=data("Игра");val xp=games.sumOf{it.detail.toIntOrNull()?:0}+rows.count{it.done}*5
 heading("Уровень ${xp/100+1}  ·  $xp опыта")
 LinearProgressIndicator(progress={xp%100/100f})
 if(games.isNotEmpty())hint("★ Первый результат")
 if(games.map{it.name}.distinct().size>=5)hint("★ Пять дисциплин")
 if(xp>=500)hint("★ Мастер")
 games.groupBy{it.name}.forEach{(n,g)->hint("$n  ·  рекорд ${g.maxOf{it.detail.toIntOrNull()?:0}}")}
}
@Composable fun Hub.game(){
 var round by remember{mutableIntStateOf(0)}
 key(round){
  var end by input()
  var score by remember{mutableIntStateOf(0)}
  fun finish(points:Int,msg:String="Готово!"){
   if(end!="")return
   score=points.coerceAtLeast(0);end=msg
   if(score>0)save(Item("Игра",page,score.toString()))
  }
  val best=data("Игра").filter{it.name==page}.maxOfOrNull{it.detail.toIntOrNull()?:0}?:0
  hint("Рекорд  $best     •     Очки  $score")
  if(end!="")panel{heading(end);Text("+$score опыта")}
  else when(page){
   "Крестики-нолики"->{
    val a=remember{mutableStateListOf<String>().apply{repeat(9){add("")}}}
    val t=if(a.count{it==""}%2==1)"X" else "O"
    heading("Игра вдвоём · ход $t")
    board(3,a){if(a[it]==""){a[it]=t;if(won(a))finish(10,"Победа $t") else if("" !in a)finish(5,"Ничья")}}
   }
   "2048"->{
    var a by remember{mutableStateOf((listOf(2,2)+List(14){0}).shuffled())}
    board(4,a.map{if(it==0)"" else "$it"}){}
    controls{d->val b=slide(a,d).toMutableList()
     if(a!=b){b[b.indices.filter{b[it]==0}.random()]=if(Random.nextInt(10)==0)4 else 2;a=b;score=b.max()
      if(score>=2048)finish(score,"Победа!") else if(listOf("↑","↓","←","→").all{slide(b,it)==b})finish(score,"Нет ходов")
     }}
    btn("Завершить партию"){finish(score)}
   }
   "Пятнашки"->{
    val a=remember{puzzle().toMutableStateList()};var turns by remember{mutableIntStateOf(0)}
    hint("Ходов · $turns")
    board(4,a.map{if(it==0)"" else "$it"}){i->val z=a.indexOf(0);if(adjacent(z,i,4)){a[z]=a[i];a[i]=0;turns++;if(a.indices.all{a[it]==(it+1)%16})finish(max(10,300-turns))}}
   }
   "Судоку"->{
    val digits=remember{(1..9).shuffled()}
    val solution=remember{List(81){digits[(it%9+it/9*3+it/27)%9].toString()}}
    val a=remember{solution.mapIndexed{i,s->if(i in setOf(0,4,8,11,13,16,19,21,24,27,32,34,37,39,44,47,49,51,54,57,61,65,68,71,73,76,78))"" else s}.toMutableStateList()}
    var num by input("1")
    hint("Выберите цифру и коснитесь пустой клетки · $num")
    choices(digits.sorted().map{it.toString()}){num=it}
    board(9,a){if(a[it]==""){if(solution[it]==num){a[it]=num;score+=5;if("" !in a)finish(score)}else say("Попробуйте другую цифру")}}
   }
   "Сапёр"->{
    val mines=remember{(0..63).shuffled().take(9)}
    var flag by remember{mutableStateOf(false)}
    val a=remember{List(64){""}.toMutableStateList()}
    btn(if(flag)"Режим флага" else "Открывать клетки"){flag=!flag}
    hint("9 мин. Нажмите кнопку выше для смены режима.")
    board(8,a){i->
     if(flag){if(a[i]=="")a[i]="⚑" else if(a[i]=="⚑")a[i]=""}
     else if(a[i]==""){
      if(i in mines)finish(score,"Мина") else{
       fun reveal(j:Int){
        if(a[j]!="")return
        val around=a.indices.filter{it!=j&&abs(it%8-j%8)<=1&&abs(it/8-j/8)<=1}
        val m=around.count{it in mines};a[j]="$m";score++
        if(m==0)around.forEach{reveal(it)}
       };reveal(i);if(score==55)finish(100,"Поле очищено")
      }
     }
    }
   }
   "Память"->{
    val deck=remember{("★●◆▲♥☀☂♣".repeat(2)).toList().shuffled()}
    val open=remember{mutableStateListOf<Int>()}
    var first by remember{mutableIntStateOf(-1)};var second by remember{mutableIntStateOf(-1)}
    var tries by remember{mutableIntStateOf(0)}
    LaunchedEffect(second){if(second>=0){delay(650);if(deck[first]==deck[second]){open.add(first);open.add(second)};first=-1;second=-1;if(open.size==16)finish(max(10,120-tries*3))}}
    board(4,deck.mapIndexed{i,t->if(i==first||i==second||i in open)t.toString() else "?"}){i->if(second<0&&i!=first&&i !in open){if(first<0)first=i else{second=i;tries++}}}
   }
   "Реакция"->{
    var at by remember{mutableLongStateOf(0)}
    LaunchedEffect(active){if(active){at=0;delay(Random.nextLong(1400,4500));at=android.os.SystemClock.elapsedRealtime()}}
    Button({val t=android.os.SystemClock.elapsedRealtime()-at;if(at==0L)finish(0,"Рано!") else finish(max(1,1000-t.toInt()),"$t мс")},Modifier.fillMaxWidth().height(220.dp),colors=ButtonDefaults.buttonColors(containerColor=if(at==0L)Color.DarkGray else Color(0xff47cf93))){Text(if(at==0L)"Ждите…" else "Сейчас!")}
   }
   "Викторина"->{
    val q=remember{listOf("Столица Канады?|Оттава|Торонто|Монреаль","Сколько граней у куба?|6|8|12","Автор «Ревизора»?|Гоголь|Чехов|Пушкин","Символ вольфрама?|W|V|Fe","Ближайшая к Солнцу планета?|Меркурий|Венера|Марс","Корень из 169?|13|17|14","Самый большой океан?|Тихий|Атлантический|Индийский","В каком году полетел Гагарин?|1961|1957|1969").shuffled()}
    var index by remember{mutableIntStateOf(0)}
    val a=q[index].split("|")
    heading(a[0])
    remember(index){a.drop(1).shuffled()}.forEach{v->btn(v){if(v==a[1])score+=10 else say("Верно · "+a[1]);if(index==q.lastIndex)finish(score) else index++}}
   }
   else->{
    val snake=page=="Змейка"
    var running by remember{mutableStateOf(false)}
    var direction by remember{mutableIntStateOf(1)}
    val body=remember{mutableStateListOf(65,64,63)}
    var food by remember{mutableIntStateOf(69)}
    var bat by remember{mutableIntStateOf(4)}
    var x by remember{mutableIntStateOf(6)};var y by remember{mutableIntStateOf(5)}
    var dx by remember{mutableIntStateOf(1)};var dy by remember{mutableIntStateOf(-1)}
    LaunchedEffect(running,active){
     while(running&&active&&end==""){
      delay(if(snake)260L else 175L)
      if(snake){
       val next=body.first()+direction
       if(next !in 0..143||!adjacent(next,body.first(),12)||next in body.dropLast(1)){finish(score,"Столкновение");break}
       body.add(0,next)
       if(next==food){score+=10;if(body.size==144){finish(score);break};food=(0..143).filter{it !in body}.random()}else body.removeAt(body.lastIndex)
      }else{
       if(x+dx !in 0..11)dx*=-1
       if(y==0)dy=1
       if(y==10&&dy>0){if(x+dx !in bat..bat+3){finish(score,"Мяч пропущен");break};dy=-1;score+=5}
       x+=dx;y+=dy
      }
     }
    }
    board(12,List(144){i->if(snake)when(i){food->"◆";in body->"●";else->""}else when(i){12*y+x->"◆";in 132+bat..135+bat->"●";else->""}}){}
    if(snake)controls{val d=mapOf("←" to -1,"→" to 1,"↑" to -12,"↓" to 12).getValue(it);if(body.first()+d!=body[1])direction=d}
    else line{btn("←"){bat=max(0,bat-1)};btn("→"){bat=min(8,bat+1)}}
    btn(if(running)"Пауза" else "Старт"){running=!running}
   }
  }
  btn("Новая игра"){round++}
 }
}
