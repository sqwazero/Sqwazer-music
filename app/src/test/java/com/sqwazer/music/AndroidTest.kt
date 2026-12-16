package com.sqwazer.music
import android.os.Looper
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h800dp")
class AndroidTest {
 @Test fun qrRoundTrip(){assertEquals("Привет, Антон!",readQr(qr("Привет, Антон!")))}
 @Test fun database()=runBlocking{
  val db=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),Db::class.java).build()
  try{
   val r=db.records();val a=Item("Задачи","Книга")
   r.put(a);assertEquals(a,r.all().first().single())
   r.put(a.copy(done=true));assertTrue(r.all().first().single().done)
   r.remove(a);assertTrue(r.all().first().isEmpty())
  }finally{db.close()}
 }
 @Test fun screens(){
  org.robolectric.shadows.ShadowChoreographer.setPaused(true)
  org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
  val c=Robolectric.buildActivity(Hub::class.java).setup()
  val hub=c.get()
  val main=Shadows.shadowOf(Looper.getMainLooper())
  main.idleFor(Duration.ofMillis(150))
  assertTrue(hub.window.decorView.isShown)
  val pages=listOf("Главная","Разделы","Профиль","Поиск")+groups.keys+groups.values.flatMap{it.split("|")}.distinct().filter{it!="Плеер"}
  for(s in pages){
   hub.go(s,true)
   main.idleFor(Duration.ofMillis(100))
   assertEquals(s,hub.page)
  }
  c.pause().stop().destroy()
 }
}
