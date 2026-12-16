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
 @Test fun music(){
  org.robolectric.shadows.ShadowChoreographer.setPaused(true)
  org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
  val c=Robolectric.buildActivity(MainActivity::class.java).setup()
  assertTrue(c.get().window.decorView.isShown)
  c.pause().stop().destroy()
 }
 @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
 @Test fun screens(){
  org.robolectric.shadows.ShadowChoreographer.setPaused(true)
  org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
  val c=Robolectric.buildActivity(Hub::class.java).setup()
  val hub=c.get()
  if(!hub.window.decorView.isAttachedToWindow){
   val root=hub.window.decorView.parent
   root.javaClass.getDeclaredMethod("performTraversals").apply{isAccessible=true}.invoke(root)
  }
  assertTrue(hub.window.decorView.isAttachedToWindow)
  val main=Shadows.shadowOf(Looper.getMainLooper())
  main.idleFor(Duration.ofMillis(150))
  assertTrue(hub.window.decorView.isShown)
  val pages=listOf("Главная","Разделы","Профиль","Поиск")+groups.keys+groups.values.flatMap{it.split("|")}.distinct().filter{it!="Плеер"}
  for(s in pages){
   hub.go(s,true)
   main.idleFor(Duration.ofMillis(100))
   assertEquals(s,hub.page)
   val v=hub.window.decorView
   val density=hub.resources.displayMetrics.density
   val width=(360*density).toInt()
   val height=(800*density).toInt()
   fun exact(n:Int)=android.view.View.MeasureSpec.makeMeasureSpec(n,android.view.View.MeasureSpec.EXACTLY)
   v.measure(exact(width),exact(height))
   v.layout(0,0,width,height)
   main.idleFor(Duration.ofMillis(48))
   assertTrue(v.width>0&&v.height>0)
   val path=System.getenv("HUB_PREVIEW")
   if(s=="Главная"&&path!=null){
    val b=android.graphics.Bitmap.createBitmap(v.width,v.height,android.graphics.Bitmap.Config.ARGB_8888)
    v.draw(android.graphics.Canvas(b))
    java.io.File(path).outputStream().use{b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
   }
  }
  c.pause().stop().destroy()
 }
}
