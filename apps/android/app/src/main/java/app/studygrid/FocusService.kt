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
 private val refresh=object:Runnable{override fun run(){vm.running?.let{warnLong(it);if(!it.paused)getSystemService(NotificationManager::class.java).notify(241,notification(it))};tick.postDelayed(this,60_000)}}
 private var warned=0L
 /** Once per long stretch: a timer running for four hours without a pause is probably forgotten. */
 private fun warnLong(r:Running){
  if(r.paused||warned==r.start||!vm.forgotten())return
  warned=r.start
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("timer-check","오래 켜진 타이머 확인",NotificationManager.IMPORTANCE_DEFAULT))
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
  nm.notify(243,Notification.Builder(this,"timer-check").setSmallIcon(R.drawable.focus_status).setContentTitle("아직 공부 중이에요?")
   .setContentText("타이머가 4시간 넘게 쉬지 않고 돌고 있어요. 눌러서 끝난 시각을 정할 수 있어요.").setContentIntent(open).setAutoCancel(true).build())
 }
 override fun onCreate(){super.onCreate();tick.postDelayed(refresh,60_000)}
 override fun onDestroy(){tick.removeCallbacks(refresh);super.onDestroy()}

 /**
  * The focus notification doubles as an Android 16 Live Update: status-bar chip with the running time and, on
  * Galaxy (One UI 8+), the lock-screen Now Bar. Samsung only promotes allowlisted apps unless the user turns on
  * Developer options > "Live notifications for all apps". It carries what the iPad Live Activity does: subject,
  * plan and time left, the plan's progress (else today toward the goal, one segment per subject), what's next.
  */
 private fun notification(r:Running):Notification{
  val nm=getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("focus","집중 타이머",NotificationManager.IMPORTANCE_DEFAULT).apply{setSound(null,null);enableVibration(false)})
  nm.cancel(242)
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
  val t=TodayGlance.compute(this,vm)
  val accent=runCatching{android.graphics.Color.parseColor(t.color)}.getOrDefault(0xFF8B5CF6.toInt())
  val plan=t.plan
  val left=t.planLeft?.let{if(it>0)"남은 "+hm(it) else "계획 시간 넘김"}
  val next=t.next?.let{"다음 "+(it.time?.let{x->hhmm(x)+" "}?:"")+it.title}
  val event=t.upcoming.firstOrNull{it.event}?.let{"일정 "+hhmm(it.time)+" "+it.title}
  val summary="오늘 "+hm(t.minutes)+if(t.goal>0)" (${t.percent}%)" else ""
  val text=listOfNotNull(plan?.title,if(r.paused)elapsedText(t.elapsed)+" 집중함" else left).joinToString(" · ").ifEmpty{summary}
  val n=Notification.Builder(this,"focus").setSmallIcon(R.drawable.focus_status)
   .setContentTitle(if(r.paused)"${t.subject} · 일시정지" else "${t.subject} 집중 중")
   .setContentText(text)
   .setSubText(next?:summary)
   .setLargeIcon(TodayGlance.ring(this,48,6f,listOf((t.planFraction?:t.fraction) to accent)))
   .setStyle(Notification.BigTextStyle().bigText(listOfNotNull(text,next,event,summary).distinct().joinToString("\n")))
   .setContentIntent(open).setOnlyAlertOnce(true).setColor(accent)
   .setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STOPWATCH)
   .setShowWhen(!r.paused).setWhen(System.currentTimeMillis()-t.elapsed).setUsesChronometer(!r.paused)
  if(Build.VERSION.SDK_INT>=31)n.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
  if(Build.VERSION.SDK_INT>=36){
   // Notification.EXTRA_REQUEST_PROMOTED_ONGOING (its builder setter is API 36.1).
   n.addExtras(Bundle().apply{putBoolean("android.requestPromotedOngoing",true)})
   if(r.paused)n.setShortCriticalText("정지")
   if(plan!=null&&t.planStart!=null){
    // The plan as one bar in the subject's colour; the tracker moves as time is spent on it.
    val total=maxOf(plan.estimate,1);val spent=((t.now-t.planStart)/60000).toInt().coerceIn(0,total)
    n.setStyle(Notification.ProgressStyle().setStyledByProgress(false)
     .setProgressSegments(listOf(Notification.ProgressStyle.Segment(total).setColor(accent)))
     .setProgress(spent).setProgressTrackerIcon(android.graphics.drawable.Icon.createWithResource(this,R.drawable.focus_status)))
   }else n.setStyle(TodayGlance.progress(this,t).setProgressTrackerIcon(android.graphics.drawable.Icon.createWithResource(this,R.drawable.focus_status)))
  }
  fun action(key:String,title:String){
   val intent=Intent(this,FocusService::class.java).setAction(key).setData(android.net.Uri.parse("studygrid:focus/"+r.id+"/"+key)).putExtra("id",r.id)
   n.addAction(Notification.Action.Builder(null,title,PendingIntent.getService(this,0,intent,PendingIntent.FLAG_IMMUTABLE)).build())
  }
  if(getSharedPreferences("integration",0).getBoolean("actions",true)){if(r.paused)action("resume","재개") else action("pause","일시정지");action("finish","종료")}
  return n.build()
 }
}

