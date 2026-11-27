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
  Push.notify(this,data["title"]?:"StudyGrid",data["body"]?:return,data["type"]?:"message")
 }
}

internal object Push{
 private val http=OkHttpClient()
 fun channel(context:Context){
  context.getSystemService(NotificationManager::class.java).createNotificationChannel(
   NotificationChannel("guardian","보호자 알림",NotificationManager.IMPORTANCE_HIGH).apply{description="보호자 요청과 확인 알림"})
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
