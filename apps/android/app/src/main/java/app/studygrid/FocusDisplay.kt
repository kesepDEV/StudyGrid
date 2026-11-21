package app.studygrid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
 val minutes=vm.grid.totals(today.toString()).values.sum()
 val goal=vm.goals.values.sum()
 val next=vm.plans.firstOrNull { it.day==today && !it.done }
 val active=vm.plans.firstOrNull { it.id==vm.running?.planId }
 Glass {
  Text(when(LocalTime.now().hour){in 0..11->"좋은 아침이에요";in 12..17->"좋은 오후예요";else->"좋은 저녁이에요"},style=MaterialTheme.typography.titleLarge)
  Text(today.toString(),color=MaterialTheme.colorScheme.onSurfaceVariant)
  Text(duration(minutes),fontSize=36.sp)
  if(goal>0) LinearProgressIndicator(progress={ (minutes.toFloat()/goal).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
  Text(if(goal>0)"오늘 목표 ${goal}분 · ${minutes*100/goal}%" else "일일 목표 미설정")
  Text(active?.let{"현재 과제 · ${it.title}"}?:next?.let{"다음 계획 · ${it.title}"}?:"다음 계획이 없어요")
  Button(onClick={if(vm.running==null){if(next!=null)vm.startPlan(next) else vm.toggle(vm.grid.subjects.firstOrNull()?.id)};open()}){Text(if(vm.running==null)"집중 시작" else "타이머 열기")}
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

@Composable internal fun AmbientDisplay(vm:GridViewModel,now:Long,exit:()->Unit){
 val view=LocalView.current
 DisposableEffect(view){val previous=view.keepScreenOn;view.keepScreenOn=true;onDispose{view.keepScreenOn=previous}}
 BackHandler(onBack=exit)
 var controls by remember {mutableStateOf(false)}
 val shade=vm.brightness/100f
 val ink=Color(shade,shade,shade)
 val today=LocalDate.now().toString()
 val goal=vm.goals.values.sum()
 val fields=mapOf("clock" to LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")), "task" to (vm.plans.find{it.id==vm.running?.planId}?.title?:"진행 중인 과제 없음"),"focus" to "${vm.running?.let{(now-it.start).coerceAtLeast(0)/60000}?:0}분","goal" to (if(goal>0)"${vm.grid.totals(today).values.sum()*100/goal}%" else "목표 미설정"),"spotify" to "데모 · 재생 정보 예시","calendarNow" to "데모 · 개인 학습","calendarNext" to "데모 · 복습")
 Column(Modifier.fillMaxSize().background(Color.Black).clickable{controls=!controls}.safeDrawingPadding().padding(28.dp),verticalArrangement=Arrangement.Center){
  fields.filterKeys { vm.visible[it]==true }.forEach {(id,value)->Text(ambientItems[id].orEmpty(),color=ink,fontSize=13.sp);Text(value,color=ink,fontSize=23.sp);Spacer(Modifier.height(12.dp))}
  if(controls)Button(onClick=exit){Text("Ambient 종료")}
 }
}
