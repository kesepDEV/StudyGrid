package app.studygrid

import android.app.*
import android.content.*
import android.os.*
import androidx.compose.runtime.*
import androidx.lifecycle.*

internal class StudyApp:Application(),ViewModelStoreOwner{
 override val viewModelStore=ViewModelStore()
 val model:GridViewModel by lazy{ViewModelProvider(this,ViewModelProvider.AndroidViewModelFactory.getInstance(this))[GridViewModel::class.java]}
}
internal class FocusService:Service(){
 private val vm get()=(application as StudyApp).model
 override fun onBind(intent:Intent?)=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  val r=vm.running
  if(r==null || r.anchor==RECOVERY_ANCHOR){stopSelf(startId);return START_NOT_STICKY}
  startForeground(241,notification(r))
  if(intent?.getStringExtra("id")==r.id && vm.failure.isEmpty()){
   when(intent.action){
    "pause"->if(!r.paused)vm.pauseResume()
    "resume"->if(r.paused)vm.pauseResume()
    "finish"->vm.toggle(null)
   }
  }
  if(vm.running==null){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return START_NOT_STICKY}
  if(vm.running!=r)getSystemService(NotificationManager::class.java).notify(241,notification(vm.running!!))
  return START_STICKY
 }
 private fun notification(r:Running):Notification{
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("focus","집중 타이머",NotificationManager.IMPORTANCE_DEFAULT).apply{setSound(null,null);enableVibration(false)})
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
  val subject=vm.grid.subjects.find{it.id==r.subject}?.name?:"공부"
  val elapsed=vm.elapsed(r)
  val n=Notification.Builder(this,"focus").setSmallIcon(R.drawable.focus_status).setContentTitle(subject+" · "+if(r.paused)"일시정지" else "집중 중")
   .setContentText(if(r.paused)elapsedText(elapsed) else "집중 타이머").setContentIntent(open).setOnlyAlertOnce(true)
   .setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).setCategory(Notification.CATEGORY_SERVICE)
   .setShowWhen(!r.paused).setWhen(System.currentTimeMillis()-elapsed).setUsesChronometer(!r.paused)
  if(Build.VERSION.SDK_INT>=31)n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
  if(Build.VERSION.SDK_INT>=36)n.addExtras(Bundle().apply{putBoolean("android.requestPromotedOngoing",true)})
  fun action(key:String,title:String){
   val intent=Intent(this,FocusService::class.java).setAction(key).setData(android.net.Uri.parse("studygrid:focus/"+r.id+"/"+key)).putExtra("id",r.id)
   n.addAction(Notification.Action.Builder(null,title,PendingIntent.getService(this,0,intent,PendingIntent.FLAG_IMMUTABLE)).build())
  }
  if(getSharedPreferences("integration",0).getBoolean("actions",true)){if(r.paused)action("resume","재개") else action("pause","일시정지");action("finish","종료")}
  return n.build()
 }
}

