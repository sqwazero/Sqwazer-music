package com.sqwazer.music
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LogicTest {
 @Test fun encryption(){
  val key=pinKey("682417",ByteArray(16){it.toByte()})
  val a="данные".toByteArray()
  val msg=seal(key,a)
  assertArrayEquals(a,unseal(key,msg))
  assertFalse(msg.contentEquals(seal(key,a)))
  assertTrue(runCatching{unseal(pinKey("111111",ByteArray(16){it.toByte()}),msg)}.isFailure)
  msg[msg.lastIndex]=(msg.last()+1).toByte()
  assertTrue(runCatching{unseal(key,msg)}.isFailure)
 }
 @Test fun mergesOnce(){
  val a=listOf(2,2,2,2,4,4,8,0)+List(8){0}
  assertEquals(listOf(4,4,0,0,8,8,0,0),slide(a,"←").take(8))
  assertEquals(listOf(0,0,4,4,0,0,8,8),slide(a,"→").take(8))
 }
 @Test fun conservesTiles(){
  repeat(100){
   val a=List(16){listOf(0,2,4,8).random()}
   for(d in listOf("↑","↓","←","→"))assertEquals(a.sum(),slide(a,d).sum())
  }
 }
 @Test fun noWrap(){assertFalse(adjacent(3,4,4));assertTrue(adjacent(3,7,4))}
 @Test fun puzzleParity(){
  repeat(50){
   val a=puzzle()
   assertEquals((0..15).toList(),a.sorted())
   val inv=a.indices.sumOf{i->a.drop(i+1).count{it>0&&it<a[i]}}
   assertEquals(1,(inv+4-a.indexOf(0)/4)%2)
  }
 }
 @Test fun diagonalWin(){
  assertTrue(won(List(9){if(it%4==0)"X" else ""}))
  assertFalse(won(List(9){""}))
 }
 @Test fun streakBoundary(){
  val d=LocalDate.of(2026,1,1)
  assertEquals(2,streak(setOf("2025-12-30","2025-12-31","2025-12-27"),d))
  assertEquals(0,streak(emptySet(),d))
 }
 @Test fun moneyPrecision(){assertEquals(29L,cents("0,29"));assertEquals("0.30 ₽",rub(cents("0.10")+cents("0.20")))}
 @Test fun moneyRejects(){listOf("NaN","-2","0.001","1e100","").forEach{assertEquals(0L,cents(it))}}
 @Test fun math(){assertEquals(10.0,calculate("sqrt(81)+sin(pi÷2)"),.00001);assertEquals(5.0,calculate("2,5×2"),0.0)}
 @Test fun invalidMath(){assertTrue(runCatching{calculate("2/0")}.isFailure)}
 @Test fun catalog(){assertEquals(8,groups.size);assertEquals(10,groups.getValue("Sq Games").split("|").distinct().size)}
}
