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
internal fun Plans(vm: GridViewModel, day: LocalDate, today: Boolean, choose: (LocalDate) -> Unit = {}, cal: CalendarLink? = null, onFocus: (Plan) -> Unit) {
 // 0 일간 · 1 주간 · 2 월간 (the month grid picks the day whose plans are listed under it)
 var mode by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
 val week = mode == 1
 var title by remember { mutableStateOf("") }
 var subject by remember { mutableStateOf("") }
 var time by remember{mutableStateOf("")}
 var estimate by remember { mutableStateOf("30") }
 var target by remember { mutableStateOf("") }
 var editor by remember { mutableStateOf(false) }
 var editing by remember { mutableStateOf<Plan?>(null) }
 var planDay by remember { mutableStateOf(day) }
 var confirm by remember { mutableStateOf(false) }
 fun showEditor(p:Plan?){editing=p;planDay=p?.day?:day;time=p?.startTime.orEmpty();title=p?.title.orEmpty();subject=p?.subject.orEmpty();estimate=(p?.estimate?:30).toString();target=p?.target?.toString().orEmpty();editor=true}
 val selected = vm.grid.subjects.firstOrNull { it.id == subject } ?: vm.grid.subjects.firstOrNull{!it.archived}
 val start = if (week && !today) day.minusDays(day.dayOfWeek.value - 1L) else day
 val end = if (week && !today) start.plusDays(6) else start
 val plans = vm.plans.filter { it.day in start..end }.sortedWith(compareBy({ it.day }, { it.startTime ?: "99" }))
 Glass {
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
   SectionTitle(if(today)"오늘의 학습 계획" else "학습 계획")
   GlassButton("계획 추가",leading={LineGlyph("plus",ink,16.dp)}){showEditor(null)}
  }
  if (!today) Row(Modifier.fillMaxWidth().liquidGlass(CircleShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
   listOf("일간","주간","월간").forEachIndexed { i, label ->
    Box(Modifier.weight(1f).height(36.dp).clip(CircleShape).then(if (mode == i) Modifier.background(violet.copy(.28f)) else Modifier)
     .clickable(role = androidx.compose.ui.semantics.Role.Tab) { mode = i }, contentAlignment = androidx.compose.ui.Alignment.Center) {
     Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (mode == i) ink else muted)
    }
   }
  }
  if (!today) QuickAddBox(vm, day)
  if (!today && mode == 2) MonthPlans(vm, day, choose, cal)
  if (!today && mode == 2) Text(day.format(java.time.format.DateTimeFormatter.ofPattern("d일 EEEE", java.util.Locale.KOREAN)) + " · 계획 ${plans.size}" + (if (plans.isNotEmpty()) " · 완료 ${plans.count { it.done }}" else "") + " · " + hm(vm.display.millis(day.toString()).values.sum() / 60000), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(top = 4.dp))
  if(plans.isNotEmpty()&&mode!=2)Text("${plans.count{it.done}} / ${plans.size} 완료",color=muted,fontSize=14.sp)
  if (plans.isEmpty()) Text(if(today)"오늘 등록된 계획이 없어요." else "선택한 기간에 계획이 없어요.",color=muted)

  plans.forEach { plan ->
   val course = vm.grid.subjects.find { it.id == plan.subject }
   val tone = course?.let { color(it.color) } ?: violet
   Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(.04f)).border(1.dp,Color.White.copy(.08f),RoundedCornerShape(20.dp)).padding(horizontal=14.dp,vertical=12.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Box(Modifier.size(28.dp).clip(CircleShape).then(if(plan.done)Modifier.background(tone) else Modifier.border(2.dp,tone,CircleShape)).clickable(role=androidx.compose.ui.semantics.Role.Checkbox){vm.updatePlan(plan.copy(done=!plan.done))}.semantics{contentDescription=if(plan.done)"미완료로 변경" else "완료"},contentAlignment=androidx.compose.ui.Alignment.Center){if(plan.done)LineGlyph("check",Color.Black,14.dp)}
    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
     Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Box(Modifier.size(8.dp).background(tone,CircleShape));Text(plan.title,fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=if(plan.done)muted else ink,textDecoration=if(plan.done)TextDecoration.LineThrough else null)}
     val spent=vm.planSeconds(plan)/60
     Text(listOfNotNull(if(today||!week) null else plan.day.format(java.time.format.DateTimeFormatter.ofPattern("M/d E",java.util.Locale.KOREAN)),plan.startTime,course?.name,"${plan.estimate}분",if(spent>0)"${spent}분 함" else null).joinToString(" · "),fontSize=13.sp,color=muted)
     if (plan.target > 0) Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
      LinearProgressIndicator(progress={(plan.progress.toFloat()/plan.target).coerceIn(0f,1f)},modifier=Modifier.weight(1f).height(5.dp).clip(CircleShape),color=tone,trackColor=Color.White.copy(.12f),drawStopIndicator={})
      GlassCircle("진도 하나 빼기",32.dp,onClick={vm.updatePlan(plan.copy(progress=(plan.progress-1).coerceAtLeast(0)))}){LineGlyph("minus",ink,14.dp)}
      Text("${plan.progress}/${plan.target}",fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=ink,modifier=Modifier.widthIn(min=44.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
      GlassCircle("진도 하나 더하기",32.dp,onClick={vm.updatePlan(plan.copy(progress=(plan.progress+1).coerceAtMost(plan.target)))}){LineGlyph("plus",ink,14.dp)}
     }
     Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
      if(!today)Text("수정",fontSize=13.sp,color=muted,modifier=Modifier.clickable{showEditor(plan)}.padding(vertical=6.dp))
      if (!plan.done) Text("다음 날로 이월",fontSize=13.sp,color=muted,modifier=Modifier.clickable{vm.updatePlan(plan.copy(day = plan.day.plusDays(1), carriedFrom = plan.day))}.padding(vertical=6.dp))
     }
    }
    val canStart=!plan.done && vm.running?.planId!=plan.id
    Box(Modifier.size(44.dp).liquidGlass(CircleShape,true).then(if(canStart)Modifier.clickable(role=androidx.compose.ui.semantics.Role.Button){onFocus(plan)} else Modifier.alpha(.4f)).semantics{contentDescription=plan.title+" 집중 시작"},contentAlignment=androidx.compose.ui.Alignment.Center){PlayGlyph()}
   }
  }
 }
 if(editor) StudioSheet(if(editing==null)"계획 추가" else "계획 수정",{editor=false}){

  CalendarChoice(planDay,vm.display){planDay=it}
  StudyInput(title, { title = it.take(100) }, label = { Text("과제 또는 문제집") }, singleLine = true)
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   vm.grid.subjects.filter{!it.archived || it.id==editing?.subject}.forEach { item -> FilterChip(item.id == selected?.id, { subject = item.id }, { Text(item.name) }) }
  }
  StudyInput(time,{time=it.take(5)},label={Text("시작 시간 (선택 · HH:mm)")})
  StudyInput(estimate, { estimate = it.filter(Char::isDigit).take(4) }, label = { Text("예상 시간(분)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  StudyInput(target, { target = it.filter(Char::isDigit).take(6) }, label = { Text("문제 수 또는 페이지 수 (선택)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
  val minutes = estimate.toIntOrNull() ?: 0
  val quantity = target.toIntOrNull() ?: 0
  Button(onClick = { selected?.let { vm.updatePlan((editing?.copy(title=title.trim(),subject=it.id,estimate=minutes,target=quantity,progress=minOf(editing!!.progress,quantity))?:newPlan(title, it.id, planDay, minutes, quantity)).copy(day=planDay,startTime=time.ifBlank{null}));editor=false } },
   enabled = (time.isEmpty()||Regex("([01][0-9]|2[0-3]):[0-5][0-9]").matches(time)) && selected != null && title.isNotBlank() && minutes in 1..1440 && quantity in 0..100000) { Text("저장") }
  editing?.let { p ->
   TextButton({ confirm = true }) { Text("계획 삭제", color = danger) }
   if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("계획 삭제") }, text = { Text("'${p.title}' 계획을 삭제할까요? 이 계획으로 공부한 기록은 남아요.") },
    confirmButton = { TextButton({ vm.removePlan(p.id); confirm = false; editor = false }) { Text("삭제", color = danger) } }, dismissButton = { TextButton({ confirm = false }) { Text("취소") } })
  }
 }
 if(!today) Glass {
  Text("과목별 일일 목표", style = MaterialTheme.typography.titleMedium)
  vm.grid.subjects.filterNot { it.archived }.forEach { item ->
   StudyInput((vm.goals[item.id] ?: 0).toString(), { value ->
    if (value.isEmpty() || value.toIntOrNull() != null) vm.goal(item.id, (value.toIntOrNull() ?: 0).coerceIn(0, 1440))
   }, label = { Text("${item.name} 목표 시간(분)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
  }
 }
}

@Composable internal fun AmbientPreferences(vm: GridViewModel) {
 Glass {
  Text("Ambient Mode 설정", style = MaterialTheme.typography.titleMedium)
  Text("연결된 음악과 일정만 표시해요. 이 설정은 이 기기에만 적용돼요.")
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

/**
 * The month at a glance: each day shows up to three plans as subject-coloured bars (dim until done), a check when
 * every plan of a past day is done, and today ringed. Tapping a day lists its plans below.
 */
@Composable internal fun MonthPlans(vm: GridViewModel, day: LocalDate, choose: (LocalDate) -> Unit, cal: CalendarLink? = null) {
 var month by remember { mutableStateOf(java.time.YearMonth.from(day)) }
 LaunchedEffect(day) { if (java.time.YearMonth.from(day) != month) month = java.time.YearMonth.from(day) }
 val today = LocalDate.now()
 val first = month.atDay(1); val lead = first.dayOfWeek.value % 7 // Sunday first
 val inMonth = vm.plans.filter { java.time.YearMonth.from(it.day) == month }
 val byDay = inMonth.groupBy { it.day }
 // /sg Calendar plans share the cells with the app's own plans.
 val events = cal?.let { loadAgenda(it, month.atDay(1), true, month.plusMonths(1).atDay(1)) }.orEmpty()
 val calDays = events.mapNotNull { e -> studySubject(e.title, vm.grid.subjects)?.let { java.time.Instant.ofEpochMilli(e.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate() to it } }.groupBy({ it.first }, { it.second })
 val colors = vm.grid.subjects.associate { it.id to color(it.color) }
 val studied = remember(vm.display, month) { (1..month.lengthOfMonth()).sumOf { vm.display.millis(month.atDay(it).toString()).values.sum() } / 60000 }
 Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
   GlassCircle("이전 달", 36.dp, onClick = { month = month.minusMonths(1) }) { Text("‹", fontSize = 20.sp, color = ink) }
   Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
    Text("${month.year}년 ${month.monthValue}월", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ink)
    Text("계획 ${inMonth.size}개 · 완료 ${inMonth.count { it.done }} · 공부 ${hm(studied)}", fontSize = 11.sp, color = muted)
   }
   GlassCircle("다음 달", 36.dp, onClick = { month = month.plusMonths(1) }) { Text("›", fontSize = 20.sp, color = ink) }
  }
  Row(Modifier.fillMaxWidth()) {
   listOf("일","월","화","수","목","금","토").forEachIndexed { i, d -> Text(d, Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = when (i) { 0 -> Color(0xFFF87171); 6 -> Color(0xFF93C5FD); else -> muted }, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
  }
  val weeks = (lead + month.lengthOfMonth() + 6) / 7
  repeat(weeks) { w ->
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
    repeat(7) { c ->
     val n = w * 7 + c - lead + 1
     if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(56.dp)) else {
      val date = month.atDay(n); val plans = byDay[date].orEmpty().sortedBy { it.startTime ?: "99" }
      val picked = date == day; val isToday = date == today
      val allDone = plans.isNotEmpty() && plans.all { it.done }
      Column(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp))
       .then(if (picked) Modifier.background(violet.copy(.16f)).border(1.5.dp, violetInk.copy(.7f), RoundedCornerShape(12.dp)) else Modifier)
       .clickable(role = androidx.compose.ui.semantics.Role.Button) { choose(date) }
       .semantics { contentDescription = "${month.monthValue}월 ${n}일 계획 ${plans.size + calDays[date].orEmpty().size}개" + if (allDone) " 모두 완료" else "" }
       .padding(horizontal = 5.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
       Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).then(if (isToday) Modifier.background(violet) else Modifier), contentAlignment = androidx.compose.ui.Alignment.Center) {
         Text("$n", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = when { isToday -> Color(0xFF15122A); c == 0 -> Color(0xFFF87171); c == 6 -> Color(0xFF93C5FD); else -> ink })
        }
        if (allDone && date <= today) { Spacer(Modifier.weight(1f)); LineGlyph("check", Color(0xFF86EFAC), 11.dp) }
       }
       val cals = calDays[date].orEmpty().take(3)
       cals.forEach { s -> Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(color(s.color).copy(.8f))) }
       plans.take(3 - cals.size).forEach { p -> Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background((colors[p.subject] ?: violet).copy(if (p.done) 1f else .55f))) }
      }
     }
    }
   }
  }
 }
}
