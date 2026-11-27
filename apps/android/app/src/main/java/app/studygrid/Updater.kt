package app.studygrid

import android.app.ActivityManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Silent self-update. CI publishes each new versionCode to the public `app` bucket (supabase/functions/app-release)
 * and pushes {type:update} to Android devices. The app then downloads the APK, checks its SHA-256 and installs it
 * with PackageInstaller, only while the app is not on screen and no focus timer is running.
 * Android asks the user once: "allow installs from StudyGrid", and on the first self-update (the app is not yet its
 * own installer of record). After that, Android 12+ installs updates without any prompt.
 */
internal object Updater{
 private const val BASE="https://qexmwbgaeoheojtwdqwc.supabase.co/storage/v1/object/public/app/"
 private val http=OkHttpClient.Builder().readTimeout(60,TimeUnit.SECONDS).build()
 data class Release(val code:Int,val name:String,val url:String,val sha256:String)

 /** Checks now (app start, update push) and every 12 hours, on any network. */
 fun schedule(context:Context,now:Boolean=true){
  val net=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
  val wm=WorkManager.getInstance(context)
  wm.enqueueUniquePeriodicWork("studygrid-update",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<UpdateWorker>(12,TimeUnit.HOURS).setConstraints(net).build())
  if(now)wm.enqueueUniqueWork("studygrid-update-now",ExistingWorkPolicy.KEEP,
   OneTimeWorkRequestBuilder<UpdateWorker>().setConstraints(net).setBackoffCriteria(BackoffPolicy.LINEAR,15,TimeUnit.MINUTES).build())
 }

 suspend fun latest():Release?=withContext(Dispatchers.IO){
  http.newCall(Request.Builder().url(BASE+"latest.json?t="+System.currentTimeMillis()).header("Cache-Control","no-cache").build()).execute().use{res->
   if(!res.isSuccessful)return@use null
   val j=JSONObject(res.body?.string().orEmpty())
   Release(j.getInt("versionCode"),j.optString("versionName"),j.getString("url"),j.getString("sha256").lowercase())
    .takeIf{it.code>BuildConfig.VERSION_CODE&&it.url.startsWith(BASE)}
  }
 }

 suspend fun download(context:Context,r:Release):File=withContext(Dispatchers.IO){
  val file=File(context.cacheDir,"update-${r.code}.apk")
  context.cacheDir.listFiles{f->f.name.startsWith("update-")&&f!=file}?.forEach{it.delete()}
  val digest=MessageDigest.getInstance("SHA-256")
  http.newCall(Request.Builder().url(r.url).build()).execute().use{res->
   check(res.isSuccessful){"download "+res.code}
   res.body!!.byteStream().use{input->file.outputStream().use{out->
    val buf=ByteArray(64*1024);while(true){val n=input.read(buf);if(n<0)break;digest.update(buf,0,n);out.write(buf,0,n)}}}
  }
  val hash=digest.digest().joinToString(""){"%02x".format(it)}
  if(hash!=r.sha256){file.delete();error("checksum")}
  file
 }

 fun install(context:Context,file:File){
  val installer=context.packageManager.packageInstaller
  val params=PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply{
   setAppPackageName(context.packageName)
   if(Build.VERSION.SDK_INT>=31)setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
  }
  val id=installer.createSession(params)
  installer.openSession(id).use{s->
   file.inputStream().use{input->s.openWrite("base.apk",0,file.length()).use{out->input.copyTo(out);s.fsync(out)}}
   val done=PendingIntent.getBroadcast(context,id,Intent(context,UpdateReceiver::class.java),PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
   s.commit(done.intentSender)
  }
 }

 /** True while any StudyGrid screen is visible, so an install never closes the app in front of the user. */
 fun onScreen(context:Context):Boolean{
  val me=ActivityManager.RunningAppProcessInfo();ActivityManager.getMyMemoryState(me)
  return me.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
 }
}

internal class UpdateWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
 override suspend fun doWork():Result{
  val context=applicationContext
  val release=runCatching{Updater.latest()}.getOrElse{return Result.retry()}?:return Result.success()
  // Without "allow installs from StudyGrid" Android would refuse; the settings row asks for it.
  if(!context.packageManager.canRequestPackageInstalls())return Result.success()
  val focusing=withContext(Dispatchers.Main){(context as StudyApp).model.running!=null}
  if(focusing||Updater.onScreen(context))return Result.retry()
  return runCatching{Updater.install(context,Updater.download(context,release))}.fold({Result.success()},{Result.retry()})
 }
}

/** Install result. Only the first self-update needs a tap; that confirmation goes out as a notification. */
internal class UpdateReceiver:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){
  if(intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)!=PackageInstaller.STATUS_PENDING_USER_ACTION)return
  val confirm=(if(Build.VERSION.SDK_INT>=33)intent.getParcelableExtra(Intent.EXTRA_INTENT,Intent::class.java) else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT))?:return
  Push.channel(context)
  val tap=PendingIntent.getActivity(context,7,confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  val n=android.app.Notification.Builder(context,"update").setSmallIcon(R.drawable.ic_launcher).setContentTitle("StudyGrid 업데이트")
   .setContentText("한 번만 눌러서 설치해 주세요. 다음부터는 자동으로 업데이트돼요.").setAutoCancel(true).setContentIntent(tap).build()
  runCatching{context.getSystemService(NotificationManager::class.java).notify(7,n)}
 }
}
