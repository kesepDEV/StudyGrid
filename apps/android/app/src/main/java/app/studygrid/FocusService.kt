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
 // Refreshes today's total and the progress bar once a minute; the timer itself is a system chronometer.
 private val tick=Handler(Looper.getMainLooper())
 private val refresh=object:Runnable{override fun run(){vm.running?.let{if(!it.paused)getSystemService(NotificationManager::class.java).notify(241,notification(it))};tick.postDelayed(this,60_000)}}
 override fun onCreate(){super.onCreate();tick.postDelayed(refresh,60_000)}
 override fun onDestroy(){tick.removeCallbacks(refresh);super.onDestroy()}

 /**
  * The focus notification doubles as an Android 16 Live Update: status-bar chip with the running time and, on
  * Galaxy (One UI 8+), the lock-screen Now Bar. Samsung only promotes allowlisted apps unless the user turns on
  * Developer options > "Live notifications for all apps". Progress shows today's study toward the daily goal,
  * one coloured segment per subject.
  */
 private fun notification(r:Running):Notification{
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("focus","집중 타이머",NotificationManager.IMPORTANCE_DEFAULT).apply{setSound(null,null);enableVibration(false)})
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
  val subjects=vm.grid.subjects
  val current=subjects.find{it.id==r.subject}
  val subject=current?.name?:"공부"
  val plan=vm.plans.find{it.id==r.planId}?.title
  val elapsed=vm.elapsed(r)
  val totals=vm.display.millis(java.time.LocalDate.now().toString())
  val today=totals.values.sum()/60000L
  val goal=vm.dailyTarget.toLong()
  val summary="오늘 "+hm(today)+if(goal>0)" · 목표 "+(today*100/goal).coerceAtMost(999)+"%" else ""
  val accent=runCatching{android.graphics.Color.parseColor(current?.color)}.getOrDefault(0xFF8B5CF6.toInt())
  val n=Notification.Builder(this,"focus").setSmallIcon(R.drawable.focus_status)
   .setContentTitle(if(r.paused)"$subject · 일시정지" else "$subject 집중 중")
   .setContentText(listOfNotNull(plan,if(r.paused)elapsedText(elapsed)+" 집중함" else null,summary).joinToString(" · "))
   .setContentIntent(open).setOnlyAlertOnce(true).setColor(accent)
   .setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STOPWATCH)
   .setShowWhen(!r.paused).setWhen(System.currentTimeMillis()-elapsed).setUsesChronometer(!r.paused)
  if(Build.VERSION.SDK_INT>=31)n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
  if(Build.VERSION.SDK_INT>=36){
   // Notification.EXTRA_REQUEST_PROMOTED_ONGOING (its builder setter is API 36.1).
   n.addExtras(Bundle().apply{putBoolean("android.requestPromotedOngoing",true)})
   if(r.paused)n.setShortCriticalText("정지")
   val studied=subjects.mapNotNull{s->((totals[s.id]?:0L)/60000L).takeIf{it>0}?.let{s to it.toInt()}}
   val max=maxOf(goal,today,1L).toInt()
   val segments=studied.map{(s,m)->Notification.ProgressStyle.Segment(m).setColor(runCatching{android.graphics.Color.parseColor(s.color)}.getOrDefault(accent))}.toMutableList()
   if(max>studied.sumOf{it.second})segments+=Notification.ProgressStyle.Segment(max-studied.sumOf{it.second}).setColor(0x33FFFFFF)
   n.setStyle(Notification.ProgressStyle().setStyledByProgress(false).setProgressSegments(segments).setProgress(today.toInt().coerceAtMost(max))
    .setProgressTrackerIcon(android.graphics.drawable.Icon.createWithResource(this,R.drawable.focus_status)))
  }
  fun action(key:String,title:String){
   val intent=Intent(this,FocusService::class.java).setAction(key).setData(android.net.Uri.parse("studygrid:focus/"+r.id+"/"+key)).putExtra("id",r.id)
   n.addAction(Notification.Action.Builder(null,title,PendingIntent.getService(this,0,intent,PendingIntent.FLAG_IMMUTABLE)).build())
  }
  if(getSharedPreferences("integration",0).getBoolean("actions",true)){if(r.paused)action("resume","재개") else action("pause","일시정지");action("finish","종료")}
  return n.build()
 }
}

