package com.sqwazer.music
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

val Context.settings by preferencesDataStore("hub")
fun today()=LocalDate.now().toString()
@Entity
data class Item(val kind:String,val name:String,val detail:String="",val date:String=today(),val done:Boolean=false,@PrimaryKey val id:String=UUID.randomUUID().toString(),val created:Long=System.currentTimeMillis())
@Dao interface Records {
 @Query("SELECT * FROM Item ORDER BY created DESC") fun all():Flow<List<Item>>
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(vararg item:Item)
 @Delete suspend fun remove(item:Item)
}
@Database(entities=[Item::class],version=1,exportSchema=false)
abstract class Db:RoomDatabase(){abstract fun records():Records}
