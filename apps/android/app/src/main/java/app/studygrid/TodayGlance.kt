package app.studygrid

import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.RemoteViews
import java.time.*
import java.time.format.DateTimeFormatter

/**
 * Today at a glance, shared by the Home Screen widgets, the resting ("오늘") notification and the focus
 * notification, so all three say the same thing as the iPad widgets and Live Activity.
 */
internal data class Upcoming(val time:Long?,val title:String,val color:String,val event:Boolean,val detail:String,val planId:String?)
internal data class SubjectToday(val name:String,val color:String,val minutes:Long,val goal:Int)
internal data class Today(
 val now:Long,val minutes:Long,val goal:Long,val subjects:List<SubjectToday>,val upcoming:List<Upcoming>,
 val runs:List<Triple<Int,Int,String>>,val plansDone:Int,val plansTotal:Int,
 val running:Running?,val subject:String,val color:String,val plan:Plan?,val elapsed:Long,val planStart:Long?,val planEnd:Long?
){
 val percent get()=if(goal>0)(minutes*100/goal).toInt() else 0
 val fraction get()=if(goal>0)(minutes.toFloat()/goal).coerceIn(0f,1f) else 0f
 val planFraction get()=if(planStart!=null&&planEnd!=null&&planEnd>planStart)((now-planStart).toFloat()/(planEnd-planStart)).coerceIn(0f,1f) else null
 val planLeft get()=planEnd?.let{maxOf(0L,(it-now)/60000)}
 val next get()=upcoming.firstOrNull()
 val dayLeft:Long get(){val z=ZoneId.systemDefault();val end=LocalDate.now(z).plusDays(1).atStartOfDay(z).toInstant().toEpochMilli();return maxOf(0L,(end-now)/60000)}
 val dayFraction get()=1f-dayLeft/1440f
}

private val clockFormat=DateTimeFormatter.ofPattern("HH:mm")
internal fun hhmm(ms:Long?)=ms?.let{Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(clockFormat)}?:"–"
private fun shortHM(m:Long)="${m/60}:"+"%02d".format(m%60)

internal object TodayGlance{
 fun compute(context:Context,vm:GridViewModel):Today{
  val now=System.currentTimeMillis();val zone=ZoneId.systemDefault();val today=LocalDate.now(zone);val day=today.toString()
  val totals=vm.todayMillis(now);val minutes=totals.values.sum()/60000
  val subjects=vm.grid.subjects.filterNot{it.archived}
  val list=subjects.map{SubjectToday(it.name,it.color,(totals[it.id]?:0L)/60000,vm.goals[it.id]?:0)}.filter{it.minutes>0||it.goal>0}.sortedByDescending{it.minutes}
  val r=vm.running;val sub=subjects.find{it.id==r?.subject}?:vm.grid.subjects.find{it.id==r?.subject}
  val plan=vm.plans.find{it.id==r?.planId}
  val elapsed=r?.let{vm.elapsed(it)}?:0L
  val planStart=plan?.let{now-(vm.planSeconds(it)*1000+elapsed)}
  val planEnd=planStart?.let{it+plan.estimate*60000L}
  val todays=vm.plans.filter{it.day==today}
  val ups=mutableListOf<Upcoming>()
  todays.filter{!it.done&&it.id!=r?.planId}.forEach{p->
   val s=vm.grid.subjects.find{it.id==p.subject}
   val time=p.startTime?.let{t->runCatching{LocalTime.parse(t).atDate(today).atZone(zone).toInstant().toEpochMilli()}.getOrNull()}
   val detail=listOfNotNull(s?.name,hm(p.estimate.toLong()),if(p.target>0)"${p.progress}/${p.target}" else null).joinToString(" · ")
   ups+=Upcoming(time,p.title,s?.color?:"#6366f1",false,detail,p.id)
  }
  events(context,vm.user?:"guest",day).filter{!it.allDay&&it.end>now}.forEach{ups+=Upcoming(it.start,it.title,"#f472b6",true,"일정",null)}
  val upcoming=ups.filter{u->u.time==null||(if(u.event)u.time+1800000>now else u.time+3600000>now)}.sortedBy{it.time?:Long.MAX_VALUE}.take(8)
  // The day's 288 cells as runs of one colour, with the running session painted up to now.
  val colors=vm.grid.subjects.associate{it.id to it.color}
  val display=vm.display
  val cell=Array<String?>(288){display.cells[key(day,it)]?.subject?.let(colors::get)}
  if(r!=null&&!r.paused){val nowSlot=LocalTime.now(zone).let{it.hour*12+it.minute/5};val from=maxOf(0,nowSlot-(elapsed/300000).toInt());for(i in from..nowSlot)cell[i]=colors[r.subject]}
  val runs=mutableListOf<Triple<Int,Int,String>>()
  cell.forEachIndexed{i,c->if(c!=null){val last=runs.lastOrNull();if(last!=null&&last.second==i&&last.third==c)runs[runs.size-1]=Triple(last.first,i+1,c) else runs+=Triple(i,i+1,c)}}
  return Today(now,minutes,vm.dailyTarget.toLong(),list,upcoming,runs,todays.count{it.done},todays.size,r,sub?.name?:"공부",sub?.color?:"#6366f1",plan,elapsed,planStart,planEnd)
 }

 /** Today's calendar as last fetched by the app (CalendarLink keeps it per day). */
 private fun events(context:Context,owner:String,day:String):List<Agenda> = runCatching{
  val prefs=context.getSharedPreferences("agenda-$owner",0)
  val raw=prefs.all.entries.filter{it.key.startsWith("day|$day|")}.maxByOrNull{(it.value as? String)?.length?:0}?.value as? String?:return emptyList()
  val rows=org.json.JSONArray(raw)
  (0 until rows.length()).map{val row=rows.getJSONArray(it);Agenda(row.getString(0),row.getLong(1),row.getLong(2),row.getBoolean(3),row.getString(4))}
 }.getOrDefault(emptyList())

 // MARK: lines

 /** The assistant's line for the moment; the same pick for a half hour, then the next. */
 fun line(t:Today):String{
  val local=Instant.ofEpochMilli(t.now).atZone(ZoneId.systemDefault());val h=local.hour
  val goalLeft=maxOf(0L,t.goal-t.minutes);val next=t.next
  val soon=next?.time?.let{it-t.now in 0..45*60000L}==true
  val pool:List<String> = when{
   t.running!=null && t.running.paused -> listOf("잠깐 쉬는 중이에요. 다시 시작할 땐 천천히.","쉬는 것도 계획이에요. 5분 뒤에 이어가요.")
   t.running!=null -> listOf("${t.subject} 집중 중. 이 흐름 그대로 가요.","지금 잘 되고 있어요. 물 한 잔은 챙겨요.","${t.subject} ${hm(t.elapsed/60000)}째예요. 끝나면 5분 쉬어요.")
   soon && next!=null -> listOf("곧 ${hhmm(next.time)} ${next.title}. 미리 준비해둘까요?","${hhmm(next.time)} ${next.title}까지 조금 남았어요. 짧게 복습 하나?")
   t.goal>0 && goalLeft==0L && h>=12 -> listOf("오늘 목표 달성! 남은 시간은 여유 있게.","목표 끝냈어요. 오늘은 가볍게 복습만 해도 충분해요.")
   h<5 -> listOf("늦었어요. 오늘은 여기까지 하고 자요.","잠도 공부예요. 내일 아침에 이어가요.")
   h<9 -> listOf("좋은 아침이에요. 첫 블록은 가볍게 시작해요.","아침 머리가 제일 맑아요. 어려운 과목 먼저 해볼까요?")
   h<12 -> listOf("오전이 아직 남았어요. 한 블록 더 할 수 있어요.","점심 전에 한 과목 끝내볼까요?")
   h<14 -> listOf("점심 지났어요. 오후 첫 블록 시작해볼까요?","식곤증 오기 전에 가벼운 과목부터 해요.")
   h<18 -> listOf("오후가 길어요. "+(next?.let{"${it.title} 한 블록이면 딱이에요."}?:"한 블록이면 딱이에요."),"하루의 절반이 지났어요. 남은 시간 충분해요.")
   h<21 -> if(goalLeft>0)listOf("저녁이에요. 오늘 목표까지 ${hm(goalLeft)} 남았어요.","저녁 먹고 한 번 더 집중해봐요.") else listOf("저녁이에요. 오늘 한 만큼 잘하고 있어요.","저녁엔 복습이 잘 들어가요.")
   h<23 -> if(goalLeft>0&&goalLeft<=t.dayLeft-60)listOf("목표까지 ${hm(goalLeft)}. 오늘 안에 충분히 끝나요.","조금만 더 하면 오늘 목표예요.") else if(goalLeft>0)listOf("목표는 내일로 넘겨도 괜찮아요. 오늘 한 만큼 잘했어요.","남은 건 내일 계획에 옮겨둘까요?") else listOf("오늘 정말 잘했어요. 이제 정리할 시간.","오늘 기록 한 번 보고 마무리해요.")
   else -> listOf("오늘 수고했어요. 내일 계획만 잡고 자요.","자정까지 ${hm(t.dayLeft)}. 오늘은 여기서 마무리해요.")
  }
  return pool[((t.now/1800000)%pool.size).toInt()]
 }
 /** Big headline for the large widget. */
 fun headline(t:Today):String=when{
  t.goal>0 && t.minutes<t.goal -> "목표까지 ${hm(t.goal-t.minutes)}"
  t.goal>0 -> "오늘 목표 달성"
  else -> "오늘 ${hm(t.minutes)}"
 }

 // MARK: drawing

 private fun dark(context:Context)=(context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES
 private fun parse(hex:String,fallback:Int=0xFF6366F1.toInt())=runCatching{Color.parseColor(hex)}.getOrDefault(fallback)
 /** Subject colours a step lighter on the dark backdrop, as on the iPad. */
 fun tint(context:Context,hex:String):Int{val c=parse(hex);if(!dark(context))return c
  return Color.rgb((Color.red(c)+(255-Color.red(c))*0.28f).toInt(),(Color.green(c)+(255-Color.green(c))*0.28f).toInt(),(Color.blue(c)+(255-Color.blue(c))*0.28f).toInt())}
 private fun ink(context:Context)=if(dark(context))0xFFF2F0FF.toInt() else 0xFF1C1B2E.toInt()

 fun ring(context:Context,dp:Int,stroke:Float,rings:List<Pair<Float,Int>>):Bitmap{
  val d=context.resources.displayMetrics.density;val size=(dp*d).toInt().coerceAtLeast(1)
  val b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val c=Canvas(b)
  val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=stroke*d;strokeCap=Paint.Cap.ROUND}
  rings.forEachIndexed{i,(value,color)->
   val inset=stroke*d/2+i*(stroke+2)*d
   val rect=RectF(inset,inset,size-inset,size-inset)
   p.color=color;p.alpha=if(dark(context))46 else 38;c.drawArc(rect,0f,360f,false,p)
   p.alpha=255;if(value>0.002f)c.drawArc(rect,-90f,360f*value.coerceAtMost(1f),false,p)
  }
  return b
 }
 fun ribbon(context:Context,t:Today,widthDp:Int,heightDp:Int):Bitmap{
  val d=context.resources.displayMetrics.density;val w=(widthDp*d).toInt();val h=(heightDp*d).toInt()
  val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val c=Canvas(b);val p=Paint(Paint.ANTI_ALIAS_FLAG)
  val path=Path().apply{addRoundRect(RectF(0f,0f,w.toFloat(),h.toFloat()),6*d,6*d,Path.Direction.CW)};c.clipPath(path)
  p.color=ink(context);p.alpha=if(dark(context))22 else 16;c.drawRect(0f,0f,w.toFloat(),h.toFloat(),p);p.alpha=255
  val cw=w/288f
  t.runs.forEach{(a,z,hex)->p.color=tint(context,hex);c.drawRect(a*cw,0f,maxOf(z*cw,a*cw+1.5f*d),h.toFloat(),p)}
  val local=LocalTime.now();val slot=local.hour*12+local.minute/5f
  p.color=ink(context);c.drawRect(slot*cw-d,0f,slot*cw+d,h.toFloat(),p)
  return b
 }
 /** "4시간 13분" with the numbers large and the units small. */
 fun big(m:Long):CharSequence{
  val s=SpannableStringBuilder()
  fun unit(text:String){val a=s.length;s.append(text);s.setSpan(RelativeSizeSpan(0.42f),a,s.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)}
  if(m<60){s.append("$m");unit("분");return s}
  s.append("${m/60}");unit("시간 ");if(m%60>0){s.append("${m%60}");unit("분")};return s
 }

 // MARK: widgets

 private val kinds=listOf(SmallWidget::class.java,MediumWidget::class.java,LargeWidget::class.java,RemainingBarWidget::class.java,RemainingRingWidget::class.java)

 fun open(context:Context,plan:String?=null):PendingIntent{
  val i=Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
  if(plan!=null)i.putExtra("startPlan",plan).setData(android.net.Uri.parse("studygrid:start/$plan"))
  return PendingIntent.getActivity(context,plan?.hashCode()?:0,i,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
 }

 private val main=android.os.Handler(android.os.Looper.getMainLooper())
 private var queued:Runnable?=null
 /** After a change in the app: coalesced, so painting a run of cells redraws once. */
 fun soon(context:Context,vm:GridViewModel){
  queued?.let(main::removeCallbacks)
  val job=Runnable{queued=null;refresh(context.applicationContext,vm)};queued=job;main.postDelayed(job,600)
 }
 /** Redraws every StudyGrid widget and the resting notification. Called on each change and once a minute. */
 fun refresh(context:Context,model:GridViewModel?=null){
  val vm=model?:(context.applicationContext as? StudyApp)?.model?:return
  val t=runCatching{compute(context,vm)}.getOrNull()?:return
  val manager=AppWidgetManager.getInstance(context);var any=false
  kinds.forEach{k->
   val ids=manager.getAppWidgetIds(ComponentName(context,k));if(ids.isEmpty())return@forEach;any=true
   val views=when(k){SmallWidget::class.java->small(context,t);MediumWidget::class.java->medium(context,t);LargeWidget::class.java->large(context,t)
    RemainingBarWidget::class.java->remainingBar(context,t);else->remainingRing(context,t)}
   manager.updateAppWidget(ids,views)
  }
  val resting=restingNotification(context,t)
  Ticker.schedule(context,any||resting)
 }

 private fun ups(context:Context,v:RemoteViews,t:Today,rows:Int,detail:Boolean){
  val ids=listOf(Triple(R.id.up1,R.id.up1_time,R.id.up1_title),Triple(R.id.up2,R.id.up2_time,R.id.up2_title),Triple(R.id.up3,R.id.up3_time,R.id.up3_title))
  val bars=listOf(R.id.up1_bar,R.id.up2_bar,R.id.up3_bar);val plays=listOf(R.id.up1_play,R.id.up2_play,R.id.up3_play);val details=listOf(R.id.up1_detail,R.id.up2_detail,R.id.up3_detail)
  val list=t.upcoming.take(rows)
  v.setViewVisibility(R.id.up_empty,if(list.isEmpty())View.VISIBLE else View.GONE)
  ids.forEachIndexed{i,(row,time,title)->
   val u=list.getOrNull(i)
   v.setViewVisibility(row,if(u==null)View.GONE else View.VISIBLE);if(u==null)return@forEachIndexed
   v.setTextViewText(time,hhmm(u.time));v.setTextViewText(title,u.title)
   v.setInt(bars[i],"setColorFilter",tint(context,u.color))
   v.setTextViewText(details[i],u.detail);v.setViewVisibility(details[i],if(detail)View.VISIBLE else View.GONE)
   if(u.planId!=null&&t.running?.planId!=u.planId){v.setViewVisibility(plays[i],View.VISIBLE);v.setOnClickPendingIntent(plays[i],open(context,u.planId))}
   else v.setViewVisibility(plays[i],View.GONE)
  }
 }
 private fun timer(v:RemoteViews,id:Int,t:Today){
  val r=t.running
  v.setChronometer(id,SystemClock.elapsedRealtime()-t.elapsed,null,r!=null&&!r.paused)
 }

 fun small(context:Context,t:Today)=RemoteViews(context.packageName,R.layout.widget_small).apply{
  setOnClickPendingIntent(R.id.root,open(context))
  val focus=t.running!=null
  setViewVisibility(R.id.rest,if(focus)View.GONE else View.VISIBLE);setViewVisibility(R.id.focus,if(focus)View.VISIBLE else View.GONE)
  if(!focus){
   setImageViewBitmap(R.id.ring,ring(context,30,4f,listOf(t.fraction to tint(context,"#6366f1"))))
   setViewVisibility(R.id.ring,if(t.goal>0)View.VISIBLE else View.INVISIBLE)
   setTextViewText(R.id.big,big(t.minutes))
   setTextViewText(R.id.goal,if(t.goal>0)"목표 ${hm(t.goal)}의 ${t.percent}%" else "오늘 공부")
   setTextViewText(R.id.next,t.next?.let{"다음  "+(it.time?.let{x->hhmm(x)+" "}?:"")+it.title}?:"오늘 남은 계획 없음")
  }else{
   setImageViewBitmap(R.id.dot,ring(context,8,4f,listOf(1f to tint(context,t.color))))
   setTextViewText(R.id.subject,t.subject+if(t.running!!.paused)" · 일시정지" else "")
   setTextViewText(R.id.plan,t.plan?.title?:"자유 공부")
   timer(this,R.id.timer,t)
   setProgressBar(R.id.bar,1000,((t.planFraction?:t.fraction)*1000).toInt(),false)
   if(Build.VERSION.SDK_INT>=31)setColorStateList(R.id.bar,"setProgressTintList",android.content.res.ColorStateList.valueOf(tint(context,t.color)))
   setTextViewText(R.id.bar_left,if(t.planFraction!=null)"계획 진행" else "오늘 ${t.percent}%")
   setTextViewText(R.id.bar_right,t.planLeft?.let{if(it>0)"남은 ${hm(it)}" else "시간 넘김"}?:hm(t.minutes))
  }
 }

 fun medium(context:Context,t:Today)=RemoteViews(context.packageName,R.layout.widget_medium).apply{
  setOnClickPendingIntent(R.id.root,open(context))
  val focus=t.running!=null
  setViewVisibility(R.id.rest,if(focus)View.GONE else View.VISIBLE);setViewVisibility(R.id.focus,if(focus)View.VISIBLE else View.GONE)
  if(!focus){
   val rings=t.subjects.take(4).map{s->(if(s.goal>0)s.minutes.toFloat()/s.goal else if(t.minutes>0)s.minutes.toFloat()/t.minutes else 0f) to tint(context,s.color)}
   setImageViewBitmap(R.id.rings,ring(context,112,6f,rings.ifEmpty{listOf(t.fraction to tint(context,"#6366f1"))}))
   setTextViewText(R.id.total,shortHM(t.minutes));setTextViewText(R.id.total_pct,if(t.goal>0)"${t.percent}%" else "")
   ups(context,this,t,3,false)
  }else{
   setImageViewBitmap(R.id.focus_ring,ring(context,112,8f,listOf((t.planFraction?:t.fraction) to tint(context,t.color))))
   timer(this,R.id.focus_timer,t)
   setTextViewText(R.id.focus_subject,t.subject+if(t.running!!.paused)" 일시정지" else " 집중 중")
   setTextColor(R.id.focus_subject,tint(context,t.color))
   setTextViewText(R.id.focus_plan,t.plan?.title?:"자유 공부")
   setTextViewText(R.id.focus_detail,listOfNotNull(t.planFraction?.let{"계획 ${(it*100).toInt()}%"},t.planLeft?.let{if(it>0)"남은 ${hm(it)}" else "시간 넘김"},t.plan?.takeIf{it.target>0}?.let{"${it.progress}/${it.target}"}).joinToString(" · ").ifEmpty{"오늘 ${hm(t.minutes)}"})
   setTextViewText(R.id.focus_next,t.next?.let{"다음  "+(it.time?.let{x->hhmm(x)+" "}?:"")+it.title}?:"오늘 ${hm(t.minutes)} · 목표의 ${t.percent}%")
  }
 }

 fun large(context:Context,t:Today)=RemoteViews(context.packageName,R.layout.widget_large).apply{
  setOnClickPendingIntent(R.id.root,open(context))
  val date=Instant.ofEpochMilli(t.now).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M월 d일 EEEE",java.util.Locale.KOREAN))
  setTextViewText(R.id.date,"$date · 오늘 ${hm(t.minutes)}")
  setTextViewText(R.id.headline,headline(t));setTextViewText(R.id.line,line(t))
  val focus=t.running!=null
  setViewVisibility(R.id.focus_row,if(focus)View.VISIBLE else View.GONE)
  if(focus){
   setImageViewBitmap(R.id.dot,ring(context,8,4f,listOf(1f to tint(context,t.color))))
   setTextViewText(R.id.focus_label,t.subject+" · "+(t.plan?.title?:"집중 중"));timer(this,R.id.timer,t)
  }
  setImageViewBitmap(R.id.ribbon,ribbon(context,t,300,22))
  val cells=listOf(Triple(R.id.s1,R.id.s1_name,R.id.s1_time),Triple(R.id.s2,R.id.s2_name,R.id.s2_time),Triple(R.id.s3,R.id.s3_name,R.id.s3_time),Triple(R.id.s4,R.id.s4_name,R.id.s4_time))
  val dots=listOf(R.id.s1_dot,R.id.s2_dot,R.id.s3_dot,R.id.s4_dot)
  cells.forEachIndexed{i,(cell,name,time)->
   val s=t.subjects.getOrNull(i);setViewVisibility(cell,if(s==null)View.INVISIBLE else View.VISIBLE);if(s==null)return@forEachIndexed
   setInt(dots[i],"setColorFilter",tint(context,s.color));setTextViewText(name,s.name)
   setTextViewText(time,shortHM(s.minutes)+if(s.goal>0)" / "+shortHM(s.goal.toLong()) else "")
  }
  setViewVisibility(R.id.subjects,if(t.subjects.isEmpty())View.GONE else View.VISIBLE)
  ups(context,this,t,if(focus)2 else 3,true)
 }

 fun remainingBar(context:Context,t:Today)=RemoteViews(context.packageName,R.layout.widget_remaining_bar).apply{
  setOnClickPendingIntent(R.id.root,open(context))
  setTextViewText(R.id.big,big(t.dayLeft))
  setProgressBar(R.id.bar,1000,(t.dayFraction*1000).toInt(),false)
  setTextViewText(R.id.now,"지금 "+hhmm(t.now));setTextViewText(R.id.line,line(t))
 }
 fun remainingRing(context:Context,t:Today)=RemoteViews(context.packageName,R.layout.widget_remaining_ring).apply{
  setOnClickPendingIntent(R.id.root,open(context))
  val late=t.dayLeft<120
  setImageViewBitmap(R.id.ring,ring(context,92,8f,listOf((t.dayLeft/1440f) to tint(context,if(late)"#f472b6" else "#8b5cf6"))))
  setTextViewText(R.id.left,shortHM(t.dayLeft));setTextViewText(R.id.line,line(t))
 }

 // MARK: resting notification

 /** "오늘" on the Lock Screen and Now Bar while not focusing, like the iPad's idle Live Activity. */
 private fun restingNotification(context:Context,t:Today):Boolean{
  val nm=context.getSystemService(NotificationManager::class.java)
  val on=context.getSharedPreferences("integration",0).getBoolean("today",true)
  if(!on||t.running!=null||t.upcoming.isEmpty()){nm.cancel(242);return false}
  nm.createNotificationChannel(NotificationChannel("today","오늘 계획",NotificationManager.IMPORTANCE_LOW).apply{setShowBadge(false)})
  val next=t.upcoming.first();val event=t.upcoming.firstOrNull{it.event}
  val n=Notification.Builder(context,"today").setSmallIcon(R.drawable.focus_status)
   .setContentTitle("오늘 계획 ${t.plansDone}/${t.plansTotal} · ${hm(t.minutes)}")
   .setContentText(listOfNotNull("다음 "+(next.time?.let{hhmm(it)+" "}?:"")+next.title,event?.takeIf{it!==next}?.let{"일정 "+hhmm(it.time)+" "+it.title}).joinToString(" · "))
   .setSubText(if(t.goal>0)"목표의 ${t.percent}%" else "오늘")
   .setLargeIcon(ring(context,48,6f,listOf((if(t.plansTotal>0)t.plansDone.toFloat()/t.plansTotal else t.fraction) to 0xFFA78BFA.toInt())))
   .setContentIntent(open(context)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setColor(0xFF8B5CF6.toInt())
   .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STATUS)
  if(Build.VERSION.SDK_INT>=36){
   n.addExtras(Bundle().apply{putBoolean("android.requestPromotedOngoing",true)})
   n.setShortCriticalText((next.time?.let{hhmm(it)+" "}?:"")+next.title.take(8))
   n.setStyle(progress(context,t))
  }
  if(next.planId!=null)n.addAction(Notification.Action.Builder(null,"▶ "+next.title.take(14)+" 시작",open(context,next.planId)).build())
  nm.notify(242,n.build());return true
 }
 /** Today toward the goal, one segment per subject (API 36). */
 fun progress(context:Context,t:Today):Notification.ProgressStyle{
  val studied=t.subjects.filter{it.minutes>0}
  val max=maxOf(t.goal,t.minutes,1L).toInt()
  val segments=studied.map{Notification.ProgressStyle.Segment(it.minutes.toInt()).setColor(parse(it.color))}.toMutableList()
  val used=studied.sumOf{it.minutes}.toInt()
  if(max>used)segments+=Notification.ProgressStyle.Segment(max-used).setColor(0x33FFFFFF)
  return Notification.ProgressStyle().setStyledByProgress(false).setProgressSegments(segments).setProgress(t.minutes.toInt().coerceAtMost(max))
 }
}

/** Once a minute while a widget or the resting notification is showing (inexact, so it rides other wakeups). */
internal class Ticker:BroadcastReceiver(){
 override fun onReceive(context:Context,intent:Intent){TodayGlance.refresh(context)}
 companion object{
  private var scheduled:Boolean?=null
  fun schedule(context:Context,on:Boolean){
   if(scheduled==on)return;scheduled=on
   val am=context.getSystemService(AlarmManager::class.java)
   val pi=PendingIntent.getBroadcast(context,0,Intent(context,Ticker::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
   if(on){val next=(System.currentTimeMillis()/60000+1)*60000;am.setRepeating(AlarmManager.RTC,next,60000,pi)} else am.cancel(pi)
  }
 }
}

internal open class TodayWidget:AppWidgetProvider(){
 override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){TodayGlance.refresh(context)}
 override fun onAppWidgetOptionsChanged(context:Context,manager:AppWidgetManager,id:Int,options:Bundle){TodayGlance.refresh(context)}
 override fun onDisabled(context:Context){TodayGlance.refresh(context)}
}
internal class SmallWidget:TodayWidget()
internal class MediumWidget:TodayWidget()
internal class LargeWidget:TodayWidget()
internal class RemainingBarWidget:TodayWidget()
internal class RemainingRingWidget:TodayWidget()
