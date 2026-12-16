package com.sqwazer.music
import java.time.YearMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import kotlin.math.*

fun cents(s:String)=runCatching{s.trim().replace(',','.').toBigDecimal().movePointRight(2).longValueExact().also{require(it in 1..99999999999999L)}}.getOrDefault(0L)
fun rub(x:Long)=java.math.BigDecimal.valueOf(x,2).toPlainString()+" ₽"
fun List<Item>.sumMoney()=sumOf{cents(it.detail)}
@Composable fun Hub.money(){
 var month by remember{mutableStateOf(YearMonth.now())}
 val k=page
 fun list(n:String)=data(n).filter{it.date.startsWith(month.toString())}
 val expenses=list("Расходы");val income=list("Доходы")
 val out=expenses.sumMoney()
 if(k!="Копилка")line{btn("‹"){month=month.minusMonths(1)};heading(month.toString());btn("›"){month=month.plusMonths(1)}}
 if(k=="Баланс"){
  var budget by key(month){input(get("budget$month"))}
  panel{
   hint("Доходы минус расходы");heading(rub(income.sumMoney()-out))
   Text("Доходы  + "+rub(income.sumMoney()));Text("Расходы  − "+rub(out))
   field("Бюджет на месяц, ₽",budget){budget=it}
   btn("Сохранить"){if(cents(budget)>0)set("budget$month",budget) else say("Проверьте сумму")}
   if(cents(budget)>0)Text("Остаток бюджета  "+rub(cents(budget)-out))
  }
  choices(listOf("Расходы","Доходы","Копилка")){go(it)}
  panel{heading("По категориям")
   expenses.groupBy{it.name}.forEach{(n,g)->Text(n+"   "+rub(g.sumMoney()));LinearProgressIndicator(progress={g.sumMoney().toFloat()/out.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())}
   if(expenses.isEmpty())hint("Пока нет расходов")
  }
  panel{heading("За полгода");repeat(6){val m=month.minusMonths(it.toLong()).toString();Text(m+"   − "+rub(data("Расходы").filter{it.date.startsWith(m)}.sumMoney()))}}
  return
 }
 var amount by input();var name by input()
 val items=if(k=="Копилка")data() else list(k)
 if(k=="Копилка"){
  var goal by input(get("goal"));var per by input(get("per"))
  panel{heading("Накоплено  "+rub(items.sumMoney()))
   field("Цель, ₽",goal){goal=it};field("В месяц, ₽",per){per=it}
   btn("Сохранить план"){set("goal",goal);set("per",per)}
   if(cents(per)>0&&cents(goal)>0)Text("Месяцев до цели · "+ceil(max(0L,cents(goal)-items.sumMoney()).toDouble()/cents(per)).toLong())
  }
 }
 panel{
  if(k=="Расходы")choices(listOf("Еда","Транспорт","Учёба","Досуг","Дом")){name=it}
  field("Категория",name){name=it};field("Сумма, ₽",amount){amount=it}
  btn("Добавить"){if(cents(amount)==0L)say("Введите положительную сумму до копеек") else{
   save(Item(k,name.ifBlank{"Прочее"},amount,if(month==YearMonth.now())today() else month.atDay(1).toString()));amount=""
  }}
 }
 items.forEach{i->panel{Text(i.name+" · "+rub(cents(i.detail)));hint(i.date);TextButton({remove(i)}){Text("Удалить")}}}
}
