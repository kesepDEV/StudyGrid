package app.studygrid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Plans(vm: GridViewModel, day: LocalDate, today: Boolean, onFocus: (Plan) -> Unit) {
 var week by remember { mutableStateOf(false) }
 var title by remember { mutableStateOf("") }
 var subject by remember { mutableStateOf("") }
 var time by remember{mutableStateOf("")}
 var estimate by remember { mutableStateOf("30") }
 var target by remember { mutableStateOf("") }
 var editor by remember { mutableStateOf(false) }
 var editing by remember { mutableStateOf<Plan?>(null) }
 fun showEditor(p:Plan?){editing=p;time=p?.startTime.orEmpty();title=p?.title.orEmpty();subject=p?.subject.orEmpty();estimate=(p?.estimate?:30).toString();target=p?.target?.toString().orEmpty();editor=true}
 val selected = vm.grid.subjects.firstOrNull { it.id == subject } ?: vm.grid.subjects.firstOrNull{!it.archived}
 val start = if (week && !today) day.minusDays(day.dayOfWeek.value - 1L) else day
 val end = if (week && !today) start.plusDays(6) else start
 val plans = vm.plans.filter { it.day in start..end }.sortedBy { it.day }
 Glass {
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   SectionTitle(if(today)"오늘의 학습 계획" else "학습 계획")
   GlassButton("계획 추가",leading={LineGlyph("plus",ink,16.dp)}){showEditor(null)}
  }
  if (!today) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   FilterChip(!week, { week = false }, { Text("일간") })
   FilterChip(week, { week = true }, { Text("주간") })
  }
  if(plans.isNotEmpty())Text("${plans.count{it.done}} / ${plans.size} 완료",color=muted,fontSize=14.sp)
  if (plans.isEmpty()) Text(if(today)"오늘 등록된 계획이 없어요." else "선택한 기간에 계획이 없어요.",color=muted)

  plans.forEach { plan ->
   val course = vm.grid.subjects.find { it.id == plan.subject }
   val tone = course?.let { color(it.color) } ?: violet
   Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(.04f)).border(1.dp,Color.White.copy(.08f),RoundedCornerShape(20.dp)).padding(14.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Box(Modifier.size(28.dp).clip(CircleShape).then(if(plan.done)Modifier.background(tone) else Modifier.border(2.dp,tone,CircleShape)).clickable(role=androidx.compose.ui.semantics.Role.Checkbox){vm.updatePlan(plan.copy(done=!plan.done))}.semantics{contentDescription=if(plan.done)"미완료로 변경" else "완료"},contentAlignment=androidx.compose.ui.Alignment.Center){if(plan.done)LineGlyph("check",Color.Black,14.dp)}
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
     Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.size(8.dp).background(tone,CircleShape));Text(plan.title,fontSize=16.sp,fontWeight=FontWeight.SemiBold,color=if(plan.done)muted else ink,textDecoration=if(plan.done)TextDecoration.LineThrough else null)}
     Text((if(today)"" else "${plan.day} · ")+(plan.startTime?.let{"$it · "}?:"")+"${course?.name.orEmpty()} · 예상 ${plan.estimate}분 · 실제 ${vm.planSeconds(plan)/60}분 ${vm.planSeconds(plan)%60}초",fontSize=13.sp,color=muted)
     if (plan.target > 0) {
      LinearProgressIndicator(progress={(plan.progress.toFloat()/plan.target).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),color=tone,trackColor=Color.White.copy(.12f),drawStopIndicator={})
      StudyInput(
       value = plan.progress.toString(),
       onValueChange = { value -> if (value.isEmpty() || value.toIntOrNull() != null) vm.updatePlan(plan.copy(progress = (value.toIntOrNull() ?: 0).coerceIn(0, plan.target))) },
       label = { Text("진도 (목표 ${plan.target})") }, singleLine = true,
       keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
      )
     }
     Row(Modifier.horizontalScroll(rememberScrollState())) {
      if(!today)TextButton(onClick={showEditor(plan)}){Text("수정",color=muted)}
      if (!plan.done) TextButton(onClick = { vm.updatePlan(plan.copy(day = plan.day.plusDays(1), carriedFrom = plan.day)) }) { Text("다음 날로 이월",color=muted) }
     }
    }
    val canStart=!plan.done && vm.running?.planId!=plan.id
    Box(Modifier.size(44.dp).liquidGlass(CircleShape,true).then(if(canStart)Modifier.clickable(role=androidx.compose.ui.semantics.Role.Button){onFocus(plan)} else Modifier.alpha(.4f)).semantics{contentDescription=plan.title+" 집중 시작"},contentAlignment=androidx.compose.ui.Alignment.Center){PlayGlyph()}
   }
  }
 }
 if(editor) StudioSheet(if(editing==null)"과제 추가" else "계획 수정",{editor=false}){

  Text((editing?.day?:day).toString(),style=MaterialTheme.typography.bodySmall)
  StudyInput(title, { title = it.take(100) }, label = { Text("과제 또는 문제집") }, singleLine = true)
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   vm.grid.subjects.filter{!it.archived || it.id==editing?.subject}.forEach { item -> FilterChip(item.id == selected?.id, { subject = item.id }, { Text(item.name) }) }
  }
  StudyInput(time,{time=it.take(5)},label={Text("시작 시간 (선택 · HH:mm)")})
  StudyInput(estimate, { estimate = it.filter(Char::isDigit).take(4) }, label = { Text("예상 시간(분)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  StudyInput(target, { target = it.filter(Char::isDigit).take(6) }, label = { Text("문제 수 또는 페이지 수 (선택)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  val minutes = estimate.toIntOrNull() ?: 0
  val quantity = target.toIntOrNull() ?: 0
  Button(onClick = { selected?.let { vm.updatePlan((editing?.copy(title=title.trim(),subject=it.id,estimate=minutes,target=quantity,progress=minOf(editing!!.progress,quantity))?:newPlan(title, it.id, day, minutes, quantity)).copy(startTime=time.ifBlank{null}));editor=false } },
   enabled = (time.isEmpty()||Regex("([01][0-9]|2[0-3]):[0-5][0-9]").matches(time)) && selected != null && title.isNotBlank() && minutes in 1..1440 && quantity in 0..100000) { Text("저장") }
 }
 if(!today) Glass {
  Text("과목별 일일 목표", style = MaterialTheme.typography.titleMedium)
  vm.grid.subjects.forEach { item ->
   StudyInput((vm.goals[item.id] ?: 0).toString(), { value ->
    if (value.isEmpty() || value.toIntOrNull() != null) vm.goal(item.id, (value.toIntOrNull() ?: 0).coerceIn(0, 1440))
   }, label = { Text("${item.name} 목표 시간(분)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
  }
 }
}

@Composable internal fun Goals(vm: GridViewModel, day: LocalDate) {
 Glass {
  val totals = vm.display.millis(day.toString())
  val set=vm.grid.subjects.filterNot{it.archived}.filter{(vm.goals[it.id]?:0)>0}
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   Text("과목별 목표",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   if(set.isNotEmpty())Text("${set.count{(totals[it.id]?:0L)/60000>=(vm.goals[it.id]?:0)}} / ${set.size} 달성",fontSize=13.sp,color=muted)
  }
  if (vm.dailyTarget==0) Text("계획 탭에서 과목별 목표를 설정할 수 있어요.",color=muted)
  vm.grid.subjects.filterNot{it.archived}.forEach { subject ->
   val goal = vm.goals[subject.id] ?: 0
   val actual = totals[subject.id] ?: 0
   if (goal > 0) Column(Modifier.padding(vertical=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
     Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.size(8.dp).background(color(subject.color),CircleShape));Text(subject.name,fontWeight=FontWeight.SemiBold,color=ink)}
     val done=actual.toLong()/60000>=goal
     Text((if(done)"✓ " else "")+hm(actual.toLong()/60000)+" / "+hm(goal.toLong()),fontSize=13.sp,color=if(done)Color(0xFF4ADE80) else muted)
    }
    LinearProgressIndicator(progress={(actual/60000f/goal).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),color=color(subject.color),trackColor=Color.White.copy(.12f),drawStopIndicator={})
   }
  }
 }
}

@Composable internal fun AmbientPreferences(vm: GridViewModel) {
 Glass {
  Text("Ambient Mode 설정", style = MaterialTheme.typography.titleMedium)
  Text("연결된 음악과 일정만 표시해요.")
  Text("텍스트 밝기 ${vm.brightness}%")
  var slider by remember(vm.brightness) { mutableFloatStateOf(vm.brightness.toFloat()) }
  Slider(value = slider, onValueChange = { slider = it }, onValueChangeFinished = { vm.ambientBrightness(slider.toInt()) }, valueRange = 5f..100f, steps = 94)
  ambientItems.forEach { (id, label) ->
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    Text(label)
    Switch(checked = vm.visible[id] == true, onCheckedChange = { vm.ambientItem(id, it) })
   }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) { Text("저전력 모드"); Text("1분마다 갱신 · 가장 낮은 주사율 · 위치 이동 끔", style = MaterialTheme.typography.bodySmall) }
   Switch(checked = vm.ambientLow, onCheckedChange = vm::ambientLow)
  }
 }
}
