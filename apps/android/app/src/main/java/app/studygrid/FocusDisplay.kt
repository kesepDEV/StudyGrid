package app.studygrid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable internal fun TodayFocus(vm:GridViewModel, now:Long, open:()->Unit){
 val today=LocalDate.now()
 val ms=vm.display.millis(today.toString()).values.sum();val minutes=ms/60000
 val goal=vm.dailyTarget
 val next=vm.plans.firstOrNull { it.day==today && !it.done }
 val active=vm.plans.firstOrNull { it.id==vm.running?.planId }
 val plans=vm.plans.filter {it.day==today}
 val hour=LocalTime.now().hour
 val greeting=when {
  vm.running!=null -> "집중하고 있어요"
  goal>0 && minutes>=goal -> "오늘 목표를 달성했어요"
  plans.isNotEmpty() && next==null -> "계획을 모두 마쳤어요"
  ms>0 -> "잠시 숨을 고를 시간이에요"
  hour<5 || hour>=23 -> "늦은 밤이에요"
  hour<12 -> "좋은 아침이에요"
  hour<18 -> "좋은 오후예요"
  else -> "좋은 저녁이에요"
 }
 Column {
  Text(greeting,style=MaterialTheme.typography.headlineMedium)
  Text(today.format(DateTimeFormatter.ofPattern("M월 d일 EEEE",java.util.Locale.KOREAN)),style=MaterialTheme.typography.bodySmall)
 }
 Glass {
  Text("오늘 공부한 시간",style=MaterialTheme.typography.bodySmall)
  Text(elapsedText(ms),style=MaterialTheme.typography.headlineLarge)
  Row(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalArrangement=Arrangement.SpaceBetween){Text("완료한 계획",color=muted);Text("${plans.count{it.done}} / ${plans.size}",color=accent)}
  if(goal>0) LinearProgressIndicator(progress={ (ms.toFloat()/(goal*60000f)).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
  if(goal>0)Text("오늘 목표 ${goal}분 · ${ms/600/goal}%")
  (active?.let{"현재 과제 · ${it.title}"}?:next?.let{"다음 계획 · ${it.title}"})?.let{Text(it,color=muted)}
  Button(onClick={if(vm.running==null){if(next!=null)vm.startPlan(next) else vm.toggle(vm.grid.subjects.firstOrNull{!it.archived}?.id)};open()}){Text(if(vm.running==null)"집중 시작" else "타이머 열기")}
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
 val hasTrack=vm.visible["spotify"]==true && music.player?.track!=null
 val today=LocalDate.now().toString()
 val goal=vm.dailyTarget
 val fields=mutableMapOf("clock" to LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), "task" to (vm.plans.find{it.id==vm.running?.planId}?.title?:"진행 중인 과제 없음"),"focus" to (vm.running?.let{(vm.grid.subjects.find{s->s.id==it.subject}?.name?:"공부")+" · "+(if(it.paused)"일시정지 " else "집중 중 ")+elapsedText(vm.elapsed(it))}?:"대기 중"),"goal" to (if(goal>0)"${vm.display.millis(today).values.sum()/600/goal}%" else "목표 미설정"))
 events.firstOrNull{it.start<=now && it.end>now}?.let{fields["calendarNow"]=it.title}
 events.firstOrNull{it.start>now}?.let{fields["calendarNext"]=agendaTime(it)+" · "+it.title}
 var drift by remember { mutableStateOf(prefs.getBoolean("drift",true)) }
 val shift=if(drift) ((now/60000)%5).toInt() else 0
 Box(Modifier.fillMaxSize().background(Color.Black).clickable{controls=true;interaction++}.safeDrawingPadding().padding(if(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=700)48.dp else 18.dp)){
  if(vm.visible["clock"]==true)Column(Modifier.align(Alignment.TopStart).fillMaxWidth(.47f).offset(shift.dp,shift.dp)){
   Text(fields.getValue("clock"),color=ink,fontSize=44.sp);Text(LocalDate.now().format(DateTimeFormatter.ofPattern("M월 d일 E",java.util.Locale.KOREAN)),color=ink);Text(java.time.ZoneId.systemDefault().id,color=ink,style=MaterialTheme.typography.bodySmall)
  }
  if(vm.visible["calendarNow"]==true||vm.visible["calendarNext"]==true)Column(Modifier.align(Alignment.TopEnd).fillMaxWidth(.46f).offset((-shift).dp,shift.dp),horizontalAlignment=Alignment.End){
   Text("Calendar · "+calendarStatus,color=ink);events.filter{it.end>now && (if(it.start<=now)vm.visible["calendarNow"]==true else vm.visible["calendarNext"]==true)}.take(if(compact)1 else 3).forEach{Text((if(it.start<=now)"진행 중" else "${(it.start-now+59999)/60000}분 후")+" · "+it.title,maxLines=2,color=ink)}
  }
  Column(Modifier.align(Alignment.BottomEnd).fillMaxWidth(.47f).offset((-shift).dp,(-shift).dp),horizontalAlignment=Alignment.End){
   Text("오늘 "+elapsedText(vm.display.millis(today).values.sum()),color=ink,fontSize=24.sp)
   listOf("focus","goal","task").filter{vm.visible[it]==true&&(!compact||it!="task")}.forEach{Text(fields[it].orEmpty(),color=ink)}
  }
  if(vm.visible["spotify"]==true)Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(.48f).offset(shift.dp,(-shift).dp).alpha(shade)){if(hasTrack)CompositionLocalProvider(LocalContentColor provides Color.White){MusicRow(music,controls,now,ambient=true)} else Text("Spotify · "+music.label,color=Color.White)}
  if(controls)Surface(modifier=Modifier.align(Alignment.BottomCenter),shape=androidx.compose.foundation.shape.RoundedCornerShape(20.dp)){
   Column(Modifier.padding(10.dp)){
    Row(verticalAlignment=Alignment.CenterVertically){Text("화면 켜짐 유지");Switch(keep,{interaction++;keep=it;prefs.edit().putBoolean("keep",it).apply()})}
    Row(verticalAlignment=Alignment.CenterVertically){Text("화면도 어둡게");Switch(dimScreen,{dimScreen=it;interaction++;prefs.edit().putBoolean("dimScreen",it).apply()})}
    Row(verticalAlignment=Alignment.CenterVertically){Text("간결하게");Switch(compact,{compact=it;interaction++;prefs.edit().putBoolean("compact",it).apply()})}
    Text("위치 미세 이동");Switch(checked=drift,onCheckedChange={interaction++;drift=it;prefs.edit().putBoolean("drift",it).apply()})
    TextButton(onClick=exit){Text("Ambient 종료")}
   }
  }
 }
}


@Composable internal fun SessionTimeline(vm:GridViewModel,day:LocalDate){
 val zone=java.time.ZoneId.systemDefault()
 val start=day.atStartOfDay(zone).toInstant().toEpochMilli()
 val end=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
 val rows=remember(vm.recordedSessions,day){vm.recordedSessions.flatMap{session->session.spans.filter{it.start<end && it.start+it.ms>start}.map{session.subject to it}}.sortedBy{it.second.start}}
 var expanded by remember(day){mutableStateOf(false)}
 fun stamp(ms:Long)=java.time.Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
 Glass{
  SectionTitle("집중 기록")
  if(rows.isEmpty())Text("이날의 집중 기록이 없어요.",color=muted)
  (if(expanded)rows else rows.take(3)).forEach{(id,span)->
   val from=maxOf(start,span.start);val to=minOf(end,span.start+span.ms)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Column{Text(vm.grid.subjects.find{it.id==id}?.name?:"과목");Text(stamp(from)+" – "+stamp(to),color=muted,style=MaterialTheme.typography.bodySmall)};Text(elapsedText(to-from),color=accent)}
  }
  if(rows.size>3)TextButton(onClick={expanded=!expanded}){Text(if(expanded)"접기" else "전체 기록 보기")}
 }
}
