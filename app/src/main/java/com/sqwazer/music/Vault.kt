package com.sqwazer.music
import android.hardware.biometrics.BiometricPrompt
import android.os.*
import android.security.keystore.*
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File
import java.security.*
import javax.crypto.*
import javax.crypto.spec.*

private fun device(alias:String,bio:Boolean,create:Boolean):SecretKey{
 val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
 if(store.containsAlias(alias))return store.getKey(alias,null) as SecretKey
 require(create)
 val spec=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
  .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setUserAuthenticationRequired(bio)
 return KeyGenerator.getInstance("AES","AndroidKeyStore").apply{init(spec.build())}.generateKey()
}
private fun cipher(key:SecretKey,src:ByteArray?=null)=Cipher.getInstance("AES/GCM/NoPadding").apply{
 if(src==null)init(Cipher.ENCRYPT_MODE,key) else init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,src,0,12))
}
internal fun seal(key:SecretKey,msg:ByteArray)=cipher(key).run{iv+doFinal(msg)}
internal fun unseal(key:SecretKey,src:ByteArray)=cipher(key,src).doFinal(src,12,src.size-12)
internal fun pinKey(pin:String,salt:ByteArray)=SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(),salt,210000,256)).encoded,"AES")
private fun fresh(n:Int)=ByteArray(n).also{SecureRandom().nextBytes(it)}
private fun unlock(dir:File,pin:String):SecretKey{
 val f=File(dir,"pin")
 val dev=device("hub-device",false,!f.exists())
 if(!f.exists()){
  val salt=fresh(16);val key=fresh(32)
  val tmp=File(dir,"setup")
  tmp.writeBytes(seal(dev,salt+seal(pinKey(pin,salt),key)))
  check(tmp.renameTo(f))
  return SecretKeySpec(key,"AES")
 }
 val a=unseal(dev,f.readBytes())
 return SecretKeySpec(unseal(pinKey(pin,a.copyOf(16)),a.copyOfRange(16,a.size)),"AES")
}
private fun Hub.biometric(file:File,key:SecretKey?,signal:CancellationSignal,ok:(SecretKey)->Unit){
 if(Build.VERSION.SDK_INT<28)return
 runCatching{
  val bytes=if(key==null)file.readBytes() else null
  val c=cipher(device("hub-finger",true,key!=null),bytes)
  BiometricPrompt.Builder(this).setTitle("Sq Vault").setNegativeButton("Отмена",mainExecutor){_,_->}.build().authenticate(BiometricPrompt.CryptoObject(c),signal,mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
   override fun onAuthenticationError(code:Int,msg:CharSequence){say(msg.toString())}
   override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
    runCatching{
     val op=result.cryptoObject!!.cipher!!
     if(bytes==null){file.writeBytes(op.iv+op.doFinal(key!!.encoded));say("Биометрия включена")}
     else if(active&&!signal.isCanceled)ok(SecretKeySpec(op.doFinal(bytes,12,bytes.size-12),"AES"))
    }.onFailure{say("Используйте PIN")}
   }
  })
 }.onFailure{say("Биометрия недоступна. Используйте PIN.")}
}
@Composable fun Hub.vault(){
 var source by remember{mutableStateOf<android.net.Uri?>(null)}
 var destination by remember{mutableStateOf<android.net.Uri?>(null)}
 var outgoing by remember{mutableStateOf<File?>(null)}
 val pick=rememberLauncherForActivityResult(OpenDocument()){source=it}
 val export=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){destination=it}
 if(!active)return
 val dir=remember{File(noBackupFilesDir,"safe").apply{mkdirs()}}
 val bio=File(dir,"biometric")
 val signal=remember{CancellationSignal()}
 val scope=rememberCoroutineScope()
 var master by remember{mutableStateOf<SecretKey?>(null)}
 var pin by input();var confirm by input();var busy by remember{mutableStateOf(false)}
 DisposableEffect(Unit){
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  onDispose{signal.cancel();master=null;window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)}
 }
 val key=master
 if(key==null){
  val new=!File(dir,"pin").exists()
  panel{heading(if(new)"Создайте PIN из 6–12 цифр" else "Хранилище закрыто")
   hint("Ключ привязан к телефону. Удаление приложения или потеря PIN может привести к потере данных.")
   OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(12)},label={Text("PIN")},visualTransformation=PasswordVisualTransformation())
   if(new)OutlinedTextField(confirm,{confirm=it},label={Text("Повторите PIN")},visualTransformation=PasswordVisualTransformation())
   Button({
    val p=pin;pin="";confirm="";busy=true
    scope.launch{try{master=withContext(Dispatchers.IO){unlock(dir,p)}}catch(e:Exception){delay(1200);say("Проверьте PIN и ключ устройства")}finally{busy=false}}
   },enabled=pin.length>=6&&(!new||pin==confirm)&&!busy){Text(if(new)"Создать" else "Открыть")}
   if(bio.exists())btn("Биометрия"){biometric(bio,null,signal){master=it}}
  }
  return
 }
 var list by remember{mutableStateOf(dir.listFiles()?.filter{it.extension=="sq"}?.sortedByDescending{it.name}.orEmpty())}
 var note by input()
 var opened by remember{mutableStateOf<ByteArray?>(null)}
 var file by remember{mutableStateOf<File?>(null)}
 fun add(type:Int,read:()->ByteArray){
  scope.launch{try{
   val f=withContext(Dispatchers.IO){
    val a=read();require(a.size<=12*1024*1024)
    File(dir,"${System.currentTimeMillis()}.sq").apply{writeBytes(seal(key,byteArrayOf(type.toByte())+a))}
   };list=listOf(f)+list;note=""
  }catch(e:Exception){say("Не удалось сохранить файл. Лимит 12 МБ.")}}
 }
 LaunchedEffect(source,key){
  val u=source
  if(u!=null){source=null;add(1){
  contentResolver.openInputStream(u)!!.use{stream->
   val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
   while(true){val n=stream.read(buf);if(n<0)break;require(out.size()+n<=12*1024*1024);out.write(buf,0,n)}
   out.toByteArray()
  }
 }}}
 LaunchedEffect(destination,key){
  val u=destination;val f=outgoing
  if(u!=null&&f!=null){destination=null;outgoing=null
   job{val a=unseal(key,f.readBytes());contentResolver.openOutputStream(u)!!.use{it.write(a,1,a.size-1)}}
  }
 }
 panel{
  btn("Заблокировать"){master=null}
  if(Build.VERSION.SDK_INT>=28)btn("Настроить биометрию"){biometric(bio,key,signal){}}
  field("Защищённая заметка",note){note=it}
  btn("Сохранить"){val text=note;if(text.isNotBlank())add(0){text.toByteArray()}}
  hint("После выбора файла снова откройте сейф. Оригинал останется на телефоне. Выбирайте локальные файлы до 12 МБ.")
  btn("Добавить фото или документ"){pick.launch(arrayOf("*/*"))}
 }
 list.forEachIndexed{idx,f->panel{
  btn("Запись ${list.size-idx}  ·  ${java.text.SimpleDateFormat("dd.MM HH:mm",java.util.Locale.ROOT).format(java.util.Date(f.lastModified()))}"){
   scope.launch{runCatching{withContext(Dispatchers.IO){unseal(key,f.readBytes())}}.onSuccess{file=f;opened=it}.onFailure{say("Не удалось открыть")}}
  }
  val a=opened
  if(file==f&&a!=null){
   if(a[0].toInt()==0)Text(String(a,1,a.size-1,Charsets.UTF_8))
   else{
    val pic=remember(a){val opts=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeByteArray(a,1,a.size-1,opts)
     while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>1024)opts.inSampleSize*=2
     opts.inJustDecodeBounds=false;android.graphics.BitmapFactory.decodeByteArray(a,1,a.size-1,opts)}
    if(pic!=null)Image(pic.asImageBitmap(),null,Modifier.heightIn(max=300.dp))
    else hint("Документ · ${a.size-1} байт")
    btn("Сохранить открытую копию"){outgoing=f;export.launch("document.bin")}
   }
   var sure by remember{mutableStateOf(false)}
   TextButton({if(sure){if(f.delete()){list=list-f;opened=null}}else sure=true}){Text(if(sure)"Удалить навсегда?" else "Удалить")}
  }
 }}
}
