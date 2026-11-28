package app.studygrid

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Receives StudyGrid pushes (FCM data messages) and shows them; the token is registered by [Push.register]. */
class PushService:FirebaseMessagingService(){
 override fun onNewToken(token:String){getSharedPreferences("studygrid-push",0).edit().putString("pending",token).apply()}
 override fun onMessageReceived(message:RemoteMessage){
  val data=message.data
  // A new APK was published: update quietly in the background, no notification.
  if(data["type"]=="update"){Updater.schedule(this);return}
  if(data["type"]=="live"){Push.live(this,data["live"]?:return,data["title"]?:"LIVE 요청",data["body"]?:return);return}
  Push.notify(this,data["title"]?:"StudyGrid",data["body"]?:return,data["type"]?:"message")
 }
}

internal object Push{
 private val http=OkHttpClient()
 fun channel(context:Context){
  context.getSystemService(NotificationManager::class.java).createNotificationChannel(
   NotificationChannel("guardian","보호자 알림",NotificationManager.IMPORTANCE_HIGH).apply{description="보호자 요청과 확인 알림"})
  context.getSystemService(NotificationManager::class.java).createNotificationChannel(
   NotificationChannel("live","LIVE 요청",NotificationManager.IMPORTANCE_HIGH).apply{description="보호자의 LIVE 요청 (워치에도 표시)";enableVibration(true);vibrationPattern=longArrayOf(0,600,300,600,300,600)})
  context.getSystemService(NotificationManager::class.java).createNotificationChannel(
   NotificationChannel("update","앱 업데이트",NotificationManager.IMPORTANCE_DEFAULT).apply{description="처음 한 번 업데이트 설치 확인"})
 }
 fun notify(context:Context,title:String,body:String,type:String){
  channel(context)
  val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("push",type),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  val n=android.app.Notification.Builder(context,"guardian").setSmallIcon(R.drawable.ic_launcher).setContentTitle(title).setContentText(body).setAutoCancel(true).setContentIntent(open)
   .setCategory(android.app.Notification.CATEGORY_MESSAGE).build()
  runCatching{context.getSystemService(NotificationManager::class.java).notify(type.hashCode(),n)}
 }
 /**
  * LIVE request: its own loud channel, and 거절 / 잠시만요 buttons that answer without opening the app, so they also
  * work from a Galaxy Watch. 수락 opens the app, which needs the camera.
  */
 fun live(context:Context,id:String,title:String,body:String){
  channel(context)
  val open=PendingIntent.getActivity(context,1,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("push","live"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  fun answer(code:Int,answer:String,label:String)=android.app.Notification.Action.Builder(null,label,
   PendingIntent.getBroadcast(context,code,Intent(context,LiveAnswerReceiver::class.java).putExtra("id",id).putExtra("answer",answer),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
  val n=android.app.Notification.Builder(context,"live").setSmallIcon(R.drawable.ic_launcher).setContentTitle(title).setContentText(body)
   .setCategory(android.app.Notification.CATEGORY_CALL).setAutoCancel(true).setContentIntent(open).setTimeoutAfter(60_000)
   .addAction(answer(2,"decline","거절")).addAction(answer(3,"wait","잠시만요"))
   .addAction(android.app.Notification.Action.Builder(null,"수락",open).build()).build()
  runCatching{context.getSystemService(NotificationManager::class.java).notify(LIVE_NOTIFICATION,n)}
 }
 const val LIVE_NOTIFICATION=4201
 /** Ties this device's FCM token to the signed-in account (moves it if another account used this device). */
 suspend fun register(access:String)=withContext(Dispatchers.IO){
  val token=FirebaseMessaging.getInstance().token.await()
  call(access,JSONObject().put("action","register").put("token",token).put("platform","android"))
 }
 suspend fun test(access:String)=withContext(Dispatchers.IO){call(access,JSONObject().put("action","test"))}
 private fun call(access:String,body:JSONObject):JSONObject{
  val r=Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/functions/v1/push").header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).header("Authorization","Bearer "+access)
   .post(body.toString().toRequestBody("application/json".toMediaType())).build()
  return http.newCall(r).execute().use{JSONObject(it.body?.string().orEmpty().ifBlank{"{}"})}
 }
}

/** 거절 / 잠시만요 from the LIVE notification (phone or watch). */
class LiveAnswerReceiver:android.content.BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){
  val id=intent.getStringExtra("id")?:return;val answer=intent.getStringExtra("answer")?:return
  val pending=goAsync()
  kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch{
   runCatching{
    val token=GoogleSession(context.applicationContext).fresh()?:error("signin")
    val r=Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/functions/v1/live").header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).header("Authorization","Bearer "+token)
     .post(JSONObject().put("action","respond").put("id",id).put("answer",answer).toString().toRequestBody("application/json".toMediaType())).build()
    OkHttpClient().newCall(r).execute().close()
   }
   context.getSystemService(NotificationManager::class.java).cancel(Push.LIVE_NOTIFICATION)
   pending.finish()
  }
 }
}
