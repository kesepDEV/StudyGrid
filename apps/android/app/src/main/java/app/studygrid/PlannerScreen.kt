package app.studygrid

import androidx.compose.foundation.layout.*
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
 var estimate by remember { mutableStateOf("30") }
 var target by remember { mutableStateOf("") }
 var editor by remember { mutableStateOf(false) }
 var editing by remember { mutableStateOf<Plan?>(null) }
 fun showEditor(p:Plan?){editing=p;title=p?.title.orEmpty();subject=p?.subject.orEmpty();estimate=(p?.estimate?:30).toString();target=p?.target?.toString().orEmpty();editor=true}
 val selected = vm.grid.subjects.firstOrNull { it.id == subject } ?: vm.grid.subjects.firstOrNull()
 val start = if (week && !today) day.minusDays(day.dayOfWeek.value - 1L) else day
 val end = if (week && !today) start.plusDays(6) else start
 val plans = vm.plans.filter { it.day in start..end }.sortedBy { it.day }
 Glass {
  Text(if (today) "오늘의 학습 계획" else "학습 계획", style = MaterialTheme.typography.titleLarge)
  if (!today) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   FilterChip(!week, { week = false }, { Text("일간") })
   FilterChip(week, { week = true }, { Text("주간") })
  }
  Text("$start ~ $end · ${plans.count { it.done }}/${plans.size} 완료")
  if (plans.isEmpty()) Text("선택한 기간에 등록된 학습 계획이 없어요.")
  if(!today) Button(onClick={showEditor(null)}){Text("＋ 계획 추가")}
  plans.forEach { plan ->
   HorizontalDivider(Modifier.padding(vertical = 12.dp))
   val course = vm.grid.subjects.find { it.id == plan.subject }
   Text("● ${course?.name.orEmpty()}", color = course?.let { color(it.color) } ?: Color.White)
   Text(plan.title, style = MaterialTheme.typography.titleMedium)
   Text("${plan.day} · 예상 ${plan.estimate}분 · 실제 ${plan.actualSeconds/60}분 ${plan.actualSeconds%60}초")
   if (plan.target > 0) {
    StudyInput(
     value = plan.progress.toString(),
     onValueChange = { value -> if (value.isEmpty() || value.toIntOrNull() != null) vm.updatePlan(plan.copy(progress = (value.toIntOrNull() ?: 0).coerceIn(0, plan.target))) },
     label = { Text("문제집 진도 (목표 ${plan.target})") }, singleLine = true,
     keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
   }
   Row(Modifier.horizontalScroll(rememberScrollState())) {
    if(!today)TextButton(onClick={showEditor(plan)}){Text("수정")}
    TextButton(onClick = { onFocus(plan) }, enabled = vm.running == null && !plan.done) { Text("집중 시작") }
    TextButton(onClick = { vm.updatePlan(plan.copy(done = !plan.done)) }) { Text(if (plan.done) "미완료로 변경" else "완료") }
    if (!plan.done) TextButton(onClick = { vm.updatePlan(plan.copy(day = plan.day.plusDays(1), carriedFrom = plan.day)) }) { Text("다음 날로 이월") }
   }
  }
 }
 if(editor) ModalBottomSheet(onDismissRequest={editor=false},containerColor=Color(0xFF222226),contentColor=Color.White){Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
  Text("$day 에 추가", style = MaterialTheme.typography.titleMedium)
  StudyInput(title, { title = it.take(100) }, label = { Text("과제 또는 문제집") }, singleLine = true)
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   vm.grid.subjects.forEach { item -> FilterChip(item.id == selected?.id, { subject = item.id }, { Text(item.name) }) }
  }
  StudyInput(estimate, { estimate = it.filter(Char::isDigit).take(4) }, label = { Text("예상 시간(분)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  StudyInput(target, { target = it.filter(Char::isDigit).take(6) }, label = { Text("문제 수 또는 페이지 수 (선택)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  val minutes = estimate.toIntOrNull() ?: 0
  val quantity = target.toIntOrNull() ?: 0
  Button(onClick = { selected?.let { vm.updatePlan(editing?.copy(title=title.trim(),subject=it.id,estimate=minutes,target=quantity,progress=minOf(editing!!.progress,quantity))?:newPlan(title, it.id, day, minutes, quantity));editor=false } },
   enabled = selected != null && title.isNotBlank() && minutes in 1..1440 && quantity in 0..100000) { Text("저장") }
 }}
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
  Text("목표 달성률", style = MaterialTheme.typography.titleMedium)
  val totals = vm.grid.totals(day.toString())
  if (vm.goals.values.none { it > 0 }) Text("계획 탭에서 과목별 목표를 설정할 수 있어요.")
  vm.grid.subjects.forEach { subject ->
   val goal = vm.goals[subject.id] ?: 0
   val actual = totals[subject.id] ?: 0
   if (goal > 0) Text("${subject.name} · $actual/$goal 분 · ${(actual*100.0/goal).let { kotlin.math.round(it).toInt() }}%")
  }
 }
}

@Composable internal fun AmbientPreferences(vm: GridViewModel) {
 Glass {
  Text("Ambient Mode 설정", style = MaterialTheme.typography.titleMedium)
  Text("Spotify와 Google Calendar 항목은 데모로 표시합니다.")
  Text("텍스트 밝기 ${vm.brightness}%")
  var slider by remember(vm.brightness) { mutableFloatStateOf(vm.brightness.toFloat()) }
  Slider(value = slider, onValueChange = { slider = it }, onValueChangeFinished = { vm.ambientBrightness(slider.toInt()) }, valueRange = 5f..100f, steps = 94)
  ambientItems.forEach { (id, label) ->
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    Text(label)
    Switch(checked = vm.visible[id] == true, onCheckedChange = { vm.ambientItem(id, it) })
   }
  }
 }
}
