package app.studygrid

import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.*
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TodayFocus(vm:GridViewModel, now:Long, quick:(String)->Unit, open:()->Unit){
 val today=LocalDate.now()
 val totals=vm.todayMillis()
 val ms=totals.values.sum();val minutes=ms/60000
 val goal=vm.dailyTarget
 val plans=vm.plans.filter {it.day==today}
 val next=plans.filter{!it.done}.sortedBy{it.startTime?:"99"}.firstOrNull()
 val active=vm.plans.firstOrNull { it.id==vm.running?.planId }
 val run=vm.running
 val subject=vm.grid.subjects.find{it.id==(run?.subject?:next?.subject)}
 // Same "next" card as the iPad's Today Stack: ring, what's next (or running), one start button, quick subjects.
 Glass{
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
   TodayRing(vm.grid.subjects.filter{(totals[it.id]?:0L)>=60000L}.map{color(it.color) to (totals[it.id]?:0L)/60000L},goal.toLong(),hm(minutes),"",size=96.dp,width=9.dp)
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
    Text(when{run!=null->"집중 중 · "+(subject?.name?:"");next!=null->"다음 계획"+(next.startTime?.let{" · $it"}?:"");plans.isNotEmpty()->"오늘 계획을 모두 마쳤어요";else->"자유 집중"},fontSize=11.sp,fontWeight=FontWeight.Bold,color=violetInk,letterSpacing=0.04.em)
    Text(active?.title?:if(run!=null)"자유 집중" else next?.title?:"무엇을 공부할까요?",fontSize=17.sp,lineHeight=22.sp,fontWeight=FontWeight.Bold,color=ink,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    val p=active?:next
    Text(when{run!=null->stopwatchText(vm.elapsed(run)+0*now)+" 경과"+(active?.let{" · 계획 ${it.estimate}분"}?:"")
     p!=null->listOfNotNull(subject?.name,"${p.estimate}분",if(p.target>0)"진도 ${p.progress}/${p.target}" else null).joinToString(" · ")
     else->"과목을 고르면 바로 시작돼요"},fontSize=12.sp,color=muted,maxLines=1)
    Text(if(goal>0)"오늘 목표 ${hm(goal.toLong())}의 ${ms/600/goal}%" else "오늘 목표 미설정",fontSize=12.sp,color=faint)
   }
  }
  vm.remoteFocus?.takeIf{run==null}?.let{r->SubjectChip("다른 기기에서 "+(vm.grid.subjects.find{it.id==r.subject}?.name?:"공부")+" 집중 중 · "+java.time.Instant.ofEpochMilli(r.start).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)+"부터",androidx.compose.ui.graphics.Color(0xFF4ADE80))}
  when{
   run!=null->PrimaryButton("집중 화면 열기",open)
   next!=null->PrimaryButton("이 계획 시작"){vm.startPlan(next);open()}
  }
  if(run==null)Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
   vm.grid.subjects.filterNot{it.archived}.forEach{s->SubjectChip(s.name,color(s.color)){quick(s.id)}}
  }
 }
}

/** The one light, full-width button of a card (start this plan, open focus). */
@Composable internal fun PrimaryButton(text:String,onClick:()->Unit){
 Row(Modifier.fillMaxWidth().height(46.dp).clip(CircleShape).background(ink).clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=onClick),
  verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.CenterHorizontally)){
  PlayGlyph(Color(0xFF15122A),14.dp);Text(text,fontSize=15.sp,fontWeight=FontWeight.Bold,color=Color(0xFF15122A))
 }
}

/** Today's study by subject against each goal, and the day's 288 cells as one strip with a "now" mark. */
@Composable internal fun TodayStudy(vm:GridViewModel,now:Long){
 val today=LocalDate.now();val day=today.toString()
 val totals=vm.todayMillis()
 val courses=vm.grid.subjects.filterNot{it.archived}.filter{(totals[it.id]?:0L)>=60000L||(vm.goals[it.id]?:0)>0}.sortedByDescending{totals[it.id]?:0L}
 val set=courses.filter{(vm.goals[it.id]?:0)>0}
 Glass{
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text("오늘 공부",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   Text(if(set.isNotEmpty())"과목별 목표 ${set.count{(totals[it.id]?:0L)/60000>=(vm.goals[it.id]?:0)}} / ${set.size}" else hm(totals.values.sum()/60000),fontSize=13.sp,color=muted)
  }
  if(courses.isEmpty())Text("아직 기록이 없어요. 계획 탭에서 과목별 목표를 정할 수 있어요.",fontSize=13.sp,color=muted)
  courses.forEach{s->
   val goal=vm.goals[s.id]?:0;val m=(totals[s.id]?:0L)/60000;val tone=color(s.color)
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
    Row(Modifier.width(72.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){Box(Modifier.size(8.dp).background(tone,CircleShape));Text(s.name,fontSize=13.sp,color=ink,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)}
    Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Color.White.copy(.08f))){
     val f=if(goal>0)(m.toFloat()/goal).coerceIn(0f,1f) else (m.toFloat()/maxOf(1L,totals.values.sum()/60000)).coerceIn(0f,1f)
     Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(tone))
    }
    Text(stopwatchMinutes(m)+if(goal>0)" / "+stopwatchMinutes(goal.toLong()) else "",Modifier.widthIn(min=78.dp),fontSize=12.sp,color=if(goal>0&&m>=goal)Color(0xFF4ADE80) else muted,textAlign=androidx.compose.ui.text.style.TextAlign.End,maxLines=1)
   }
  }
  val colors=vm.grid.subjects.associate{it.id to color(it.color)}
  val cells=vm.display.cells
  val local=java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
  val slot=local.hour*12+local.minute/5f
  Canvas(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(.07f)).semantics{contentDescription="오늘의 288칸"}){
   val w=size.width/288f
   for(i in 0 until 288){val c=cells[key(day,i)]?.subject?.let(colors::get)?:continue;drawRect(c,Offset(i*w,0f),androidx.compose.ui.geometry.Size(w+.6f,size.height))}
   drawRect(Color.White,Offset(slot*w-1.dp.toPx()/2,0f),androidx.compose.ui.geometry.Size(1.dp.toPx(),size.height))
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){listOf("00","06","12","18","24").forEach{Text(it,fontSize=10.sp,color=faint)}}
 }
}
/** 142 → "2:22". */
internal fun stopwatchMinutes(m:Long)="${m/60}:"+"%02d".format(m%60)

@Composable internal fun Trend(vm:GridViewModel, day:LocalDate, period:Int){
 val values=(period-1 downTo 0).map {vm.grid.totals(day.minusDays(it.toLong()).toString()).values.sum()}
 val peak=values.maxOrNull()?.coerceAtLeast(1)?:1
 Row(Modifier.fillMaxWidth().height(62.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.Bottom){
  values.forEach { Box(Modifier.weight(1f).height((2+58*it/peak).dp).background(MaterialTheme.colorScheme.primary)) }
 }
 Text("${day.minusDays(period.toLong()-1)} ~ $day · 최대 ${peak.takeIf {values.any {it>0}}?:0}분")
}

@Composable internal fun AmbientDisplay(vm:GridViewModel,now:Long,music:SpotifyLink,events:List<Agenda>,calendarStatus:String,exit:()->Unit){
 val view=LocalView.current
 val activity=androidx.compose.ui.platform.LocalContext.current as android.app.Activity
 DisposableEffect(activity,view){
  val bars=androidx.core.view.WindowInsetsCompat.Type.systemBars()
  val saved=androidx.core.view.ViewCompat.getRootWindowInsets(view)
  val controller=androidx.core.view.WindowCompat.getInsetsController(activity.window,view)
  val behavior=controller.systemBarsBehavior
  controller.systemBarsBehavior=androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
  controller.hide(bars)
  onDispose{
   controller.systemBarsBehavior=behavior
   for(type in listOf(androidx.core.view.WindowInsetsCompat.Type.statusBars(),androidx.core.view.WindowInsetsCompat.Type.navigationBars())){
    if(saved?.isVisible(type)!=false)controller.show(type)
   }
  }
 }
 val prefs=view.context.getSharedPreferences("ambient-motion",0)
 var keep by remember{mutableStateOf(prefs.getBoolean("keep",true))}
 DisposableEffect(view,keep){val previous=view.keepScreenOn;view.keepScreenOn=keep;onDispose{view.keepScreenOn=previous}}
 BackHandler(onBack=exit)
 var controls by remember {mutableStateOf(false)}
 var interaction by remember {mutableIntStateOf(0)}
 var compact by remember {mutableStateOf(prefs.getBoolean("compact",false))}
 LaunchedEffect(controls,interaction){if(controls){kotlinx.coroutines.delay(6000);controls=false}}
 val shade=vm.brightness/100f
 val ink=Color(shade,shade,shade)
 var dimScreen by remember {mutableStateOf(prefs.getBoolean("dimScreen",false))}
 DisposableEffect(activity,dimScreen,shade){
  val original=activity.window.attributes.screenBrightness
  if(dimScreen)activity.window.attributes=activity.window.attributes.apply{screenBrightness=shade.coerceAtLeast(.05f)}
  onDispose{activity.window.attributes=activity.window.attributes.apply{screenBrightness=original}}
 }
 val today=LocalDate.now().toString()
 val goal=vm.dailyTarget
 val studied=vm.todayMillis(now/60000*60000).values.sum()
 val run=vm.running
 val v=vm.visible
 var drift by remember { mutableStateOf(prefs.getBoolean("drift",true)) }
 val low=vm.ambientLow
 val shift=if(drift&&!low) ((now/60000)%5).toInt() else 0
 LowestRefreshRate(activity,low)
 val family=MaterialTheme.typography.bodyLarge.fontFamily
 BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){controls=true;interaction++}.safeDrawingPadding()){
  // Same scale as the PWA (ambient.css): sizes follow the shorter side, padding follows width.
  val vmin=minOf(maxWidth.value,maxHeight.value)/100f
  val short=maxHeight<460.dp;val narrow=maxWidth<520.dp
  val t=AmbientType(ink,family,
   cap=(vmin*1.45f+4).coerceIn(11f,14f),body=(vmin*1.6f+6).coerceIn(13f,18f),title=(vmin*2f+7).coerceIn(15f,23f),
   clock=if(short)(vmin*15).coerceIn(40f,72f) else (vmin*12.5f).coerceIn(44f,136f),
   amount=if(short)(vmin*10).coerceIn(30f,52f) else (vmin*7.4f).coerceIn(34f,84f),
   art=if(short)(vmin*14).coerceIn(48f,64f) else (vmin*10.5f).coerceIn(56f,116f))
  val pad=(maxWidth.value*.042f).coerceIn(20f,56f).dp
  val half=if(narrow).47f else .45f
  // Living Grid (mirrors apps/web/app/ambient.tsx): the day as 288 five-minute cells, a hero number, quiet text.
  val day=LocalDate.now()
  val accent=run?.let{r->vm.grid.subjects.find{it.id==r.subject}?.color}?.let(::color)?:Color(0xFFA78BFA)
  val cells=remember(vm.display,run,now/300000){
   val out=arrayOfNulls<Color>(288)
   for(slot in 0 until 288){vm.display.cells[key(day.toString(),slot)]?.subject?.let{id->vm.grid.subjects.find{it.id==id}?.color?.let{out[slot]=color(it)}}}
   if(run!=null){val from=day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();val open=vm.elapsed(run);var t=maxOf(now-open,from)
    while(t<now){val z=java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault());if(z.toLocalDate()==day)out[z.hour*12+z.minute/5]=accent;t+=300000}}
   out.toList()
  }
  val dayEvents=events.filter{!it.allDay&&it.end>day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()&&it.start<day.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()}
  val minutes=studied/60000
  val on=run!=null&&v["focus"]==true
  val boxW=maxWidth.value
  val hero=(if(short)(vmin*30f).coerceIn(72f,150f) else if(narrow)(boxW*.34f).coerceIn(96f,190f) else minOf(vmin*30f,boxW*.23f).coerceIn(96f,320f))
  val heroStyle=t.style(hero,FontWeight.ExtraLight,1f).copy(letterSpacing=(-.06).em,lineHeight=(hero*.9f).sp)
  val unit=SpanStyle(fontSize=(t.amount*.4f).sp,fontWeight=FontWeight.Normal,color=ink.copy(alpha=.6f),letterSpacing=0.em)
  val amountStyle=t.style(t.amount,FontWeight.Light,1f).copy(letterSpacing=(-.035).em,lineHeight=t.amount.sp)
  val unitStyle=amountStyle.copy(fontSize=(t.amount*.4f).sp,fontWeight=FontWeight.Normal,color=ink.copy(alpha=.6f),letterSpacing=0.em)
  val amount=@Composable{Row{
   if(minutes>=60){RollText("${minutes/60}",amountStyle,Modifier.alignByBaseline());Text("시간 ",style=unitStyle,modifier=Modifier.alignByBaseline())}
   RollText("${minutes%60}",amountStyle,Modifier.alignByBaseline());Text("분",style=unitStyle,modifier=Modifier.alignByBaseline())
  }}
  val goalText=if(goal>0)"목표의 ${studied/600/goal}%" else "목표 미설정"
  val dateText=day.format(DateTimeFormatter.ofPattern("M월 d일 EEEE",java.util.Locale.KOREAN))
  val clockNow=LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
  val agenda=@Composable{
   val upcoming=events.filter{it.end>now}
   val current=if(v["calendarNow"]==true)upcoming.firstOrNull{it.start<=now} else null
   val next=if(v["calendarNext"]==true)upcoming.firstOrNull{it.start>now} else null
   val lead=next?:current
   Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
    Text(if(lead!=null&&lead==current)"지금 일정" else "다음",style=t.label())
    if(lead==null)Text(when{calendarStatus=="연결됨"->"예정된 일정이 없어요";calendarStatus=="미연결"->"Google Calendar 미연결";else->calendarStatus},style=t.meta())
    else{Text(ambientTitle(lead),style=t.titleStyle(),maxLines=2,overflow=TextOverflow.Ellipsis);Text(if(lead==current)clockText(lead.end)+"까지" else ambientWhen(lead,now),style=t.meta())}
   }
  }
  // A slow light in the subject's colour while focusing, a cool one otherwise; none in low power.
  if(!low){
   val breathe by rememberInfiniteTransition(label="aura").animateFloat(.75f,1f,infiniteRepeatable(tween(5000,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="aura")
   val glow=if(on)accent else Color(0xFF7888FF)
   Box(Modifier.fillMaxSize().drawBehind{
    val r=size.maxDimension*.62f*breathe
    val c=if(on)Offset(size.width*.08f,size.height*1.05f) else Offset(size.width*.95f,-size.height*.1f)
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(glow.copy(alpha=(.12f+shade*.32f)*breathe),glow.copy(alpha=.04f),Color.Transparent),center=c,radius=r),radius=r,center=c)
   })
  }
  Column(Modifier.fillMaxSize().padding(pad).offset(shift.dp,shift.dp),verticalArrangement=Arrangement.spacedBy((vmin*3f).coerceIn(12f,36f).dp)){
   val ribbon=@Composable{LivingRibbon(cells,dayEvents,now,t,night=low,showEvents=!short&&!narrow)}
   if(low){
    // Night: one dim red, the running time or the clock, the day as dots.
    val red=Color(0xFFB3261E).copy(alpha=(.45f+shade*.55f).coerceAtMost(1f))
    val nt=AmbientType(red,family,t.cap,t.body,t.title,t.clock,t.amount,t.art)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(clockNow,style=nt.style(t.title,FontWeight.Light,1f));if(on)Text((vm.grid.subjects.find{it.id==run!!.subject}?.name?:"공부")+" 집중 중",style=nt.meta())}
    Column(Modifier.weight(1f).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
     RollText(if(on)(vm.elapsed(run!!)/60000).let{"%d:%02d".format(it/60,it%60)} else clockNow,heroStyle.copy(color=red))
     Text("오늘 "+hm(minutes),style=nt.meta(),modifier=Modifier.padding(top=12.dp))
    }
    LivingRibbon(cells,emptyList(),now,nt,night=true,showEvents=false)
   }else if(on){
    val r=run!!
    val focusSide=@Composable{
     Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Text("오늘 공부",style=t.label());amount();if(v["goal"]==true)Text(goalText,style=t.meta())}
     if(v["calendarNow"]==true||v["calendarNext"]==true)agenda()
     if(v["spotify"]==true&&!short)AmbientMusic(music,controls,now,t,shade,true)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.Top){
     Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
      Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size((t.body*.55f).dp).clip(CircleShape).background(accent.copy(alpha=if(r.paused).4f else (.45f+shade).coerceAtMost(1f))));Spacer(Modifier.width((t.body*.6f).dp));Text((vm.grid.subjects.find{it.id==r.subject}?.name?:"공부")+(if(r.paused)" · 일시정지" else " 집중 중"),style=t.style(t.body,FontWeight.Medium,1f))}
      if(v["task"]==true)vm.plans.find{it.id==r.planId}?.title?.let{Text(it,style=t.meta(),maxLines=1,overflow=TextOverflow.Ellipsis)}
     }
     if(v["clock"]==true)Column(horizontalAlignment=Alignment.End){Text(clockNow,style=t.style((t.title*1.5f),FontWeight.Light,1f),maxLines=1);Text(dateText,style=t.meta())}
    }
    Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
     Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(14.dp)){
      val ms=vm.elapsed(r)+0*now;val sec=ms/1000
      Row(verticalAlignment=Alignment.Top){
       RollText("%d:%02d".format(sec/3600,sec%3600/60),heroStyle)
       RollText("%02d".format(sec%60),t.style(hero*.24f,FontWeight.Light,1f).copy(color=accent.copy(alpha=(.45f+shade).coerceAtMost(1f))),Modifier.padding(start=(hero*.08f).dp,top=(hero*.12f).dp))
      }
      vm.plans.find{it.id==r.planId}?.let{p->val pct=(ms/60000f/p.estimate.coerceAtLeast(1)).coerceIn(0f,1f)
       Box(Modifier.fillMaxWidth(.7f).height(3.dp).clip(CircleShape).background(ink.copy(alpha=.18f))){Box(Modifier.fillMaxWidth(pct).fillMaxHeight().background(accent))}
       Text("계획 ${hm(p.estimate.toLong())} 중 ${(pct*100).toInt()}%",style=t.meta())}
     }
     if(!narrow)Column(Modifier.width((boxW*.26f).coerceIn(200f,340f).dp),verticalArrangement=Arrangement.spacedBy((vmin*3.6f).coerceIn(14f,40f).dp)){focusSide()}
    }
    if(narrow&&!short)Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(20.dp)){focusSide()}
    ribbon()
   }else{
    val idleSide=@Composable{
      val monday=day.minusDays((day.dayOfWeek.value-1).toLong())
      val week=(0..6).map{i->val d=monday.plusDays(i.toLong());if(d==day)studied else vm.display.millis(d.toString()).values.sum()}
      val top=maxOf(1L,week.max())
      Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
       Text("이번 주 · "+hm(week.sum()/60000),style=t.label())
       Row(Modifier.fillMaxWidth().height((vmin*13f).coerceIn(56f,120f).dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.Bottom){
        week.forEachIndexed{i,m->val today=i==day.dayOfWeek.value-1
         Column(Modifier.weight(1f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Bottom){
          Box(Modifier.fillMaxWidth().fillMaxHeight((m.toFloat()/top*.8f).coerceAtLeast(.03f)).clip(RoundedCornerShape(5.dp)).background(ink.copy(alpha=if(today).95f else .28f)))
          Text("월화수목금토일"[i].toString(),style=t.style(t.cap,FontWeight.Normal,if(today).9f else .45f),modifier=Modifier.padding(top=4.dp))
         }}
       }
      }
      if(v["calendarNow"]==true||v["calendarNext"]==true)agenda()
      if(v["spotify"]==true&&!short)AmbientMusic(music,controls,now,t,shade,true)
    }
    Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
     Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
      Text(dateText,style=t.meta())
      RollText(clockNow,heroStyle)
      Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(28.dp)){Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Text("오늘 공부",style=t.label());amount()};if(v["goal"]==true)Text(goalText,style=t.meta())}
     }
     if(!narrow)Column(Modifier.width((boxW*.26f).coerceIn(200f,340f).dp),verticalArrangement=Arrangement.spacedBy((vmin*3.6f).coerceIn(14f,40f).dp)){idleSide()}
    }
    if(narrow&&!short)Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(20.dp)){idleSide()}
    ribbon()
   }
  }
  Box(Modifier.fillMaxSize().padding(pad)){
   // The touch menu fades in and out; it starts or ends focus too.
   androidx.compose.animation.AnimatedVisibility(controls,Modifier.align(Alignment.Center),enter=androidx.compose.animation.fadeIn(tween(400)),exit=androidx.compose.animation.fadeOut(tween(400))){
    val tool=Color.White.copy(alpha=.78f)
    Column(horizontalAlignment=Alignment.CenterHorizontally){
     CompositionLocalProvider(LocalContentColor provides tool){
      if(run!=null){
       val name=vm.grid.subjects.find{it.id==run.subject}?.name?:"공부"
       Row(Modifier.clip(CircleShape).background(Color.White.copy(.08f)).clickable{vm.toggle(null);controls=false}.padding(horizontal=18.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFF87171)));Spacer(Modifier.width(8.dp));Text("$name 집중 종료",color=tool)}
      }else{
       Text("집중 시작",color=tool.copy(alpha=.6f),fontSize=13.sp)
       Row(Modifier.padding(top=8.dp).horizontalScroll(rememberScrollState()).padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        vm.grid.subjects.filterNot{it.archived}.forEach{sub->
         Row(Modifier.clip(CircleShape).background(Color.White.copy(.08f)).clickable{vm.toggle(sub.id);controls=false}.padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
          Box(Modifier.size(8.dp).clip(CircleShape).background(color(sub.color)));Spacer(Modifier.width(8.dp));Text(sub.name,color=tool)}
        }
       }
      }
      Spacer(Modifier.height(14.dp))
      AmbientToggle("화면 켜짐 유지",keep,tool){interaction++;keep=it;prefs.edit().putBoolean("keep",it).apply()}
      AmbientToggle("화면도 어둡게",dimScreen,tool){interaction++;dimScreen=it;prefs.edit().putBoolean("dimScreen",it).apply()}
      AmbientToggle("간결하게",compact,tool){interaction++;compact=it;prefs.edit().putBoolean("compact",it).apply()}
      if(!low)AmbientToggle("위치 미세 이동",drift,tool){interaction++;drift=it;prefs.edit().putBoolean("drift",it).apply()}
      TextButton(onClick=exit){Text("Ambient 종료",color=tool)}
     }
    }
   }
  }
 }
}

@Composable private fun AmbientToggle(label:String,on:Boolean,tool:Color,set:(Boolean)->Unit){
 Row(Modifier.heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically){Text(label,color=tool,modifier=Modifier.padding(end=12.dp));Switch(checked=on,onCheckedChange=set)}
}

/** A number whose changed digits cross-fade in place, so a ticking timer changes quietly. */
@Composable internal fun RollText(text:String,style:androidx.compose.ui.text.TextStyle,modifier:Modifier=Modifier){
 Row(modifier){
  text.forEachIndexed{i,c->androidx.compose.runtime.key(i){
   androidx.compose.animation.AnimatedContent(c,transitionSpec={
    if(!initialState.isDigit()||initialState==targetState)androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
    else androidx.compose.animation.fadeIn(tween(700)) togetherWith androidx.compose.animation.fadeOut(tween(700))
   },label="digit"){ch->Text(ch.toString(),style=style,maxLines=1,softWrap=false)}
  }}
 }
}

/** Today's 288 five-minute cells with a now cursor and today's events as brackets; 96 dots at night. */
@Composable internal fun LivingRibbon(cells:List<Color?>,events:List<Agenda>,now:Long,t:AmbientType,night:Boolean,showEvents:Boolean){
 val z=java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault());val slot=z.hour*12+z.minute/5f
 if(night){
  Row(Modifier.fillMaxWidth().height(6.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
   for(i in 0 until 96){val lit=(0..2).any{cells.getOrNull(i*3+it)!=null};Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(t.ink.copy(alpha=if(lit).85f else .16f)))}
  }
  return
 }
 val dayStart=z.toLocalDate().atStartOfDay(z.zone).toInstant().toEpochMilli()
 Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
  if(showEvents&&events.isNotEmpty())BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp)){
   events.forEach{e->val from=((e.start-dayStart)/300000f).coerceIn(0f,288f);val to=((e.end-dayStart)/300000f).coerceIn(0f,288f)
    if(to>from)Box(Modifier.offset(x=maxWidth*(from/288f)).width(maxWidth*((to-from)/288f)).fillMaxHeight().border(1.dp,t.ink.copy(alpha=.4f),RoundedCornerShape(topStart=6.dp,topEnd=6.dp))){
     Text(ambientTitle(e),style=t.style(11f,FontWeight.Medium,.66f),maxLines=1,modifier=Modifier.padding(start=7.dp,top=2.dp))}}
  }
  val glow by rememberInfiniteTransition(label="cursor").animateFloat(.4f,1f,infiniteRepeatable(tween(2250,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="cursor")
  Canvas(Modifier.fillMaxWidth().height(40.dp)){
   val w=size.width/288f
   for(i in 0 until 288){val c=cells[i];drawRect(c?.copy(alpha=.92f)?:t.ink.copy(alpha=if(i<slot).08f else .035f),topLeft=Offset(i*w,0f),size=androidx.compose.ui.geometry.Size((w-1f).coerceAtLeast(1f),size.height))}
   // Neon cursor: a soft glow that breathes slowly, never blinks.
   val x=slot*w
   for(k in 3 downTo 1)drawRect(t.ink.copy(alpha=.07f*glow),topLeft=Offset(x-1f-k*2.5f,-6f),size=androidx.compose.ui.geometry.Size(2f+k*5f,size.height+12f))
   drawRect(t.ink.copy(alpha=.7f+.3f*glow),topLeft=Offset(x-1f,-6f),size=androidx.compose.ui.geometry.Size(2f,size.height+12f))
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){listOf("00","06","12","18","24").forEach{Text(it,style=t.style(11f,FontWeight.Normal,.4f))}}
 }
}

/** Shared type scale for the four Ambient corners (mirrors apps/web/app/ambient.css). */
internal class AmbientType(val ink:Color,val family:androidx.compose.ui.text.font.FontFamily?,val cap:Float,val body:Float,val title:Float,val clock:Float,val amount:Float,val art:Float){
 fun style(size:Float,weight:FontWeight,alpha:Float)=TextStyle(fontFamily=family,fontSize=size.sp,fontWeight=weight,color=ink.copy(alpha=alpha),lineHeight=(size*1.3f).sp,letterSpacing=(-.01).em,fontFeatureSettings="tnum")
 fun label()=style(cap,FontWeight.SemiBold,.5f).copy(letterSpacing=.02.em)
 fun meta(alpha:Float=.66f)=style(body,FontWeight.Normal,alpha)
 fun titleStyle()=style(title,FontWeight.Medium,1f).copy(letterSpacing=(-.018).em,lineHeight=(title*1.22f).sp)
}
private fun clockText(ms:Long)=java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
/** Asks for the display mode with the lowest refresh rate at the current resolution while [on]; restores it after. */
@Composable private fun LowestRefreshRate(activity:android.app.Activity,on:Boolean){
 DisposableEffect(activity,on){
  val window=activity.window;val before=window.attributes.preferredDisplayModeId
  if(on){@Suppress("DEPRECATION") val display=activity.windowManager.defaultDisplay
   val current=display.mode
   display.supportedModes.filter{it.physicalWidth==current.physicalWidth&&it.physicalHeight==current.physicalHeight}.minByOrNull{it.refreshRate}
    ?.let{mode->window.attributes=window.attributes.apply{preferredDisplayModeId=mode.modeId}}}
  onDispose{if(on)window.attributes=window.attributes.apply{preferredDisplayModeId=before}}
 }
}
internal fun stopwatch(ms:Long):String{val s=ms/1000;val h=s/3600;val m=s%3600/60;val sec=s%60;return if(h>0)"%d:%02d:%02d".format(h,m,sec) else "%d:%02d".format(m,sec)}
internal fun ambientTitle(e:Agenda)=(if(e.title.startsWith("/sg"))e.title.drop(3).trim() else e.title).ifBlank{"제목 없음"}
internal fun ambientWhen(e:Agenda,now:Long):String{
 val zone=java.time.ZoneId.systemDefault()
 val day=java.time.Instant.ofEpochMilli(e.start).atZone(zone).toLocalDate();val today=java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
 val prefix=when(day){today->"";today.plusDays(1)->"내일 ";else->"${day.monthValue}. ${day.dayOfMonth}. "}
 if(e.allDay)return prefix.ifEmpty{"오늘 "}+"종일"
 val min=(e.start-now+59999)/60000
 val until=if(min<60)"${min}분 후" else "${min/60}시간"+(if(min%60>0)" ${min%60}분" else "")+" 후"
 // Far-off events read better as a date and time than as "25시간 후".
 return prefix+clockText(e.start)+" – "+clockText(e.end)+(if(day==today)" · "+until else "")
}

@Composable private fun AmbientMusic(link:SpotifyLink,controls:Boolean,now:Long,t:AmbientType,shade:Float,narrow:Boolean){
 val state=link.player;val track=state?.track
 if(state==null||track==null){
  Column{Text("Spotify",style=t.label());Text(when(link.label){"미연결"->"연결되지 않음";"연결됨"->"재생 중인 곡이 없어요";else->link.label},style=t.meta(),modifier=Modifier.padding(top=4.dp))}
  return
 }
 val pos=remember(state,now){(state.playbackPosition+if(state.isPaused)0L else (android.os.SystemClock.elapsedRealtime()-link.observed).coerceAtLeast(0)).coerceAtMost(track.duration.coerceAtLeast(0))}
 val art=@Composable{
  Box(Modifier.size(t.art.dp).clip(RoundedCornerShape((t.art*.07f).coerceIn(4f,8f).dp)).background(Color(0xFF0D0D0D)).alpha(.25f+shade*.75f)){
   link.cover?.let{Image(it.asImageBitmap(),"앨범 표지",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
  }
 }
 val text=@Composable{m:Modifier->
  Column(m){
   Text(track.name,style=t.titleStyle(),maxLines=1,overflow=TextOverflow.Ellipsis)
   Text(track.artist+if(state.isPaused)" · 일시정지" else "",style=t.meta(),maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=2.dp))
   Box(Modifier.padding(top=(t.body*.7f).dp).fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)).background(t.ink.copy(alpha=.26f))){
    Box(Modifier.fillMaxHeight().fillMaxWidth(if(track.duration>0)(pos.toFloat()/track.duration).coerceIn(0f,1f) else 0f).background(t.ink))
   }
   Row(Modifier.fillMaxWidth().padding(top=2.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(stopwatch(pos),style=t.style(t.cap,FontWeight.Normal,.46f));Text("-"+stopwatch(track.duration-pos),style=t.style(t.cap,FontWeight.Normal,.46f))}
  }
 }
 Column{
  if(narrow){art();Spacer(Modifier.height(12.dp));text(Modifier.fillMaxWidth())}
  else Row(verticalAlignment=Alignment.Bottom){art();Spacer(Modifier.width((t.body*.9f).dp));text(Modifier.weight(1f))}
  if(controls){
   val tool=Color.White.copy(alpha=.72f)
   Row(Modifier.padding(top=8.dp)){
    TextButton(enabled=state.prev,onClick={link.control("prev")}){Text("이전 곡",color=tool)}
    TextButton(onClick={link.control("play")}){Text(if(state.isPaused)"재생" else "일시정지",color=tool)}
    TextButton(enabled=state.next,onClick={link.control("next")}){Text("다음 곡",color=tool)}
   }
   if(!state.next||!state.prev)Text("곡 이동은 Spotify 재생 권한에 따라 제한돼요.",style=t.meta(.46f))
  }
 }
}


@Composable internal fun SessionTimeline(vm:GridViewModel,day:LocalDate){
 val zone=java.time.ZoneId.systemDefault()
 val start=day.atStartOfDay(zone).toInstant().toEpochMilli()
 val end=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
 val rows=remember(vm.recordedSessions,day){vm.recordedSessions.flatMap{session->session.spans.filter{it.start<end && it.start+it.ms>start}.map{session to it}}.sortedBy{it.second.start}}
 var confirm by remember{mutableStateOf<Session?>(null)}
 var expanded by remember(day){mutableStateOf(false)}
 fun stamp(ms:Long)=java.time.Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
 Glass{
  SectionTitle("집중 기록")
  if(rows.isEmpty())Text("이날의 집중 기록이 없어요.",color=muted)
  (if(expanded)rows else rows.take(3)).forEach{(session,span)->val id=session.subject
   val from=maxOf(start,span.start);val to=minOf(end,span.start+span.ms)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Column{Text(vm.grid.subjects.find{it.id==id}?.name?:"과목");Text(stamp(from)+" – "+stamp(to),color=muted,style=MaterialTheme.typography.bodySmall)};Row(verticalAlignment=Alignment.CenterVertically){Text(elapsedText(to-from),color=accent);TextButton(onClick={confirm=session}){Text("삭제",color=danger)}}}
  }
  if(rows.size>3)TextButton(onClick={expanded=!expanded}){Text(if(expanded)"접기" else "전체 기록 보기")}
 }
 confirm?.let{s->AlertDialog(onDismissRequest={confirm=null},title={Text("집중 기록 삭제")},text={Text((vm.grid.subjects.find{it.id==s.subject}?.name?:"이")+" 기록("+s.spans.sumOf{it.ms}/60000+"분)을 삭제할까요? 이 기록 때문에 지웠던 칸도 함께 되돌려 다른 기록이 다시 보이게 됩니다.")},confirmButton={TextButton(onClick={vm.deleteSession(s.id);confirm=null}){Text("삭제",color=danger)}},dismissButton={TextButton(onClick={confirm=null}){Text("취소")}})}
}
