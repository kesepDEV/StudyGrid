package app.studygrid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
 val next=vm.plans.firstOrNull { it.day==today && !it.done }
 val active=vm.plans.firstOrNull { it.id==vm.running?.planId }
 val plans=vm.plans.filter {it.day==today}
 val courses=vm.grid.subjects.filter{(totals[it.id]?:0L)>=60000L}
 val run=vm.running
 val subject=vm.grid.subjects.find{it.id==(run?.subject?:next?.subject)}
 // Same "now" card as the PWA: ring, what's next (or running), one start button and quick subjects.
 Glass{
  Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
   TodayRing(vm.grid.subjects.filter{(totals[it.id]?:0L)>=60000L}.map{color(it.color) to (totals[it.id]?:0L)/60000L},goal.toLong(),hm(minutes),"",size=108.dp,width=9.dp)
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Text(when{run!=null->"집중 중 · "+(subject?.name?:"");next!=null->"다음 계획"+(next.startTime?.let{" · $it"}?:"");plans.isNotEmpty()->"오늘 계획을 모두 마쳤어요";else->"자유 집중"},fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=violetInk,letterSpacing=0.04.em)
    Text(active?.title?:if(run!=null)"자유 집중" else next?.title?:"무엇을 공부할까요?",fontSize=18.sp,fontWeight=FontWeight.Bold,color=ink,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    Text(when{run!=null->stopwatchText(vm.elapsed(run)+0*now)+" 경과"+(active?.let{" · 계획 ${it.estimate}분"}?:"");next!=null->(subject?.name?:"")+" · 예상 ${next.estimate}분";else->"과목을 고르면 바로 시작돼요"},fontSize=13.sp,color=muted)
    Text(if(goal>0)"목표 ${hm(goal.toLong())} · ${ms/600/goal}%" else "목표 미설정",fontSize=12.sp,color=faint)
   }
  }
  vm.remoteFocus?.takeIf{run==null}?.let{r->SubjectChip("다른 기기에서 "+(vm.grid.subjects.find{it.id==r.subject}?.name?:"공부")+" 집중 중 · "+java.time.Instant.ofEpochMilli(r.start).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)+"부터",androidx.compose.ui.graphics.Color(0xFF4ADE80))}
  Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
   if(run!=null)GlassButton("집중 화면 열기",tinted=true,leading={PlayGlyph()},onClick=open)
   else{
    if(next!=null)GlassButton("이 계획 시작",tinted=true,leading={PlayGlyph()}){vm.startPlan(next);open()}
    vm.grid.subjects.filterNot{it.archived}.forEach{s->SubjectChip(s.name,color(s.color)){quick(s.id)}}
   }
  }
 }
}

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
  Box(Modifier.fillMaxSize().padding(pad)){
   if(v["clock"]==true)Column(Modifier.align(Alignment.TopStart).fillMaxWidth(half).offset(shift.dp,shift.dp)){
    Text(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),style=t.style(t.clock,FontWeight.ExtraLight,1f).copy(letterSpacing=(-.045).em,lineHeight=(t.clock*.92f).sp),maxLines=1)
    Spacer(Modifier.height((t.body*.55f).dp))
    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("M월 d일 EEEE",java.util.Locale.KOREAN)),style=t.meta())
   }
   if(v["calendarNow"]==true||v["calendarNext"]==true)Column(Modifier.align(Alignment.TopEnd).fillMaxWidth(half).offset((-shift).dp,shift.dp).padding(top=(t.body*.45f).dp),horizontalAlignment=Alignment.End){
    val upcoming=events.filter{it.end>now}
    val current=if(v["calendarNow"]==true)upcoming.firstOrNull{it.start<=now} else null
    val next=if(v["calendarNext"]==true)upcoming.firstOrNull{it.start>now} else null
    val lead=next?:current
    Text(if(lead!=null&&lead==current)"진행 중인 일정" else "다음 일정",style=t.label())
    if(lead==null)Text(when{calendarStatus=="연결됨"->"예정된 일정이 없어요";calendarStatus=="미연결"->"Google Calendar 미연결";else->calendarStatus},style=t.meta(),textAlign=TextAlign.End)
    else{
     Text(ambientTitle(lead),style=t.titleStyle(),textAlign=TextAlign.End,maxLines=if(narrow)3 else 2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=3.dp))
     Text(if(lead==current)clockText(lead.end)+"까지" else ambientWhen(lead,now),style=t.meta(),textAlign=TextAlign.End,modifier=Modifier.padding(top=4.dp))
     if(!compact&&next!=null&&current!=null)Text("지금 · "+ambientTitle(current),style=t.meta(.46f),textAlign=TextAlign.End,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=4.dp))
    }
   }
   if(v["spotify"]==true)Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(half).offset(shift.dp,(-shift).dp)){AmbientMusic(music,controls,now,t,shade,narrow)}
   Column(Modifier.align(Alignment.BottomEnd).fillMaxWidth(half).offset((-shift).dp,(-shift).dp),horizontalAlignment=Alignment.End){
    val minutes=studied/60000
    val unit=SpanStyle(fontSize=(t.amount*.36f).sp,fontWeight=FontWeight.Normal,color=ink.copy(alpha=.62f),letterSpacing=0.em)
    val amountStyle=t.style(t.amount,FontWeight.Light,1f).copy(letterSpacing=(-.035).em,lineHeight=t.amount.sp)
    val dot=@Composable{on:Boolean->Box(Modifier.size((t.body*.46f).dp).clip(CircleShape).background(if(on)Color(0xFFA78BFA).copy(alpha=(.35f+shade).coerceAtMost(1f)) else ink.copy(alpha=.3f)));Spacer(Modifier.width((t.body*.5f).dp))}
    if(run!=null&&v["focus"]==true){
     // While focusing, the running timer is the headline (seconds; minutes in low power) and today's total sits below.
     val ms=vm.elapsed(run)+0*now
     Row(verticalAlignment=Alignment.CenterVertically){dot(!run.paused);Text("지금 집중 · "+(vm.grid.subjects.find{s->s.id==run.subject}?.name?:"공부")+if(run.paused)" · 일시정지" else "",style=t.label(),maxLines=1,overflow=TextOverflow.Ellipsis)}
     Text(if(low)stopwatch(ms).substringBeforeLast(":")+(if(ms<3600000)"분" else "") else stopwatch(ms),style=amountStyle.copy(fontFeatureSettings="tnum"),modifier=Modifier.padding(vertical=4.dp),maxLines=1)
     Text("오늘 공부  "+hm(minutes),style=t.style(t.body,FontWeight.Medium,.75f),maxLines=1)
    }else{
     Text("오늘 공부",style=t.label())
     Text(buildAnnotatedString{
      if(minutes>=60){append("${minutes/60}");withStyle(unit){append("시간 ")}}
      append("${minutes%60}");withStyle(unit){append("분")}
     },style=amountStyle,modifier=Modifier.padding(vertical=4.dp),maxLines=1)
     if(v["focus"]==true)Row(verticalAlignment=Alignment.CenterVertically){dot(false);Text("집중 대기",style=t.style(t.body,FontWeight.Medium,1f),maxLines=1)}
    }
    if(!compact&&v["task"]==true&&run!=null)vm.plans.find{it.id==run.planId}?.title?.let{Text(it,style=t.meta(.46f),textAlign=TextAlign.End,maxLines=2,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=4.dp))}
    if(v["goal"]==true)Text(if(goal>0)"목표 ${studied/600/goal}%" else "목표 미설정",style=t.meta(.46f),modifier=Modifier.padding(top=4.dp))
   }
   if(controls){
    // Plain text controls in the empty center; no surface or card.
    val tool=Color.White.copy(alpha=.78f)
    Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
     CompositionLocalProvider(LocalContentColor provides tool){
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
