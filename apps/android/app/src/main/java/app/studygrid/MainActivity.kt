package app.studygrid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import java.time.LocalDate

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent {MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFC6A7FF),onPrimary=Color(0xFF24113C),background=Color.Black,onBackground=Color(0xFFF5F4F8),onSurface=Color(0xFFF5F4F8),onSurfaceVariant=Color(0xFFC4C1CB),surface=Color(0xFF151517),secondaryContainer=Color(0xFF392851),onSecondaryContainer=Color(0xFFF3E7FF))){StudyGrid()}}}
}
internal fun color(hex:String)=runCatching {Color(android.graphics.Color.parseColor(hex))}.getOrDefault(Color.Gray)

@Composable internal fun Glass(content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF19191C),Color(0xFF151517)))).border(1.dp,Color(0xFF39383E),RoundedCornerShape(24.dp)).padding(20.dp),content=content)
}
@Composable fun StudyGrid(vm:GridViewModel=viewModel()) {
 val context=androidx.compose.ui.platform.LocalContext.current
 var tab by remember {mutableIntStateOf(0)}
 var day by remember {mutableStateOf(LocalDate.now())}
 var selected by remember {mutableStateOf<String?>("math")}
 var newSubject by remember {mutableStateOf("")}
 var email by remember {mutableStateOf("")};var password by remember {mutableStateOf("")}
 var period by remember {mutableIntStateOf(1)}
 var now by remember {mutableLongStateOf(System.currentTimeMillis())}
 LaunchedEffect(Unit){while(true){now=System.currentTimeMillis();delay(1000)}}
 val grid=vm.grid
 val daily=grid.totals(day.toString())
 var ambient by remember { mutableStateOf(false) }
 if(ambient){AmbientDisplay(vm,now){ambient=false};return}
 Scaffold(
  contentColor=Color(0xFFF5F4F8),
  containerColor=Color.Transparent,
  bottomBar={
   NavigationBar(containerColor=Color(0xED222226),modifier=Modifier.border(1.dp,Color(0x334F4E55),RoundedCornerShape(16.dp))){
    listOf("◉ 오늘","▤ 계획","▦ 기록","◷ 분석","⚙ 설정").forEachIndexed {i,label->
     NavigationBarItem(selected=tab==i,onClick={if(i==0)day=LocalDate.now();tab=i},icon={Text(label.take(1),fontSize=23.sp)},label={Text(label.drop(2))})
    }
   }
  }
 ){insets->
  Column(Modifier.fillMaxSize().background(Color.Black).padding(insets).verticalScroll(key(tab){ rememberScrollState() }).padding(18.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("▦ StudyGrid",fontSize=25.sp,fontWeight=FontWeight.Bold);TextButton(onClick=vm::sync,enabled=vm.user!=null&&!vm.busy){Text(if(vm.busy)"동기화 중" else "동기화")}}
   Text(listOf("오늘","계획","시간 기록","학습 분석","설정")[tab],fontSize=25.sp,fontWeight=FontWeight.SemiBold)
   if(tab==4 || vm.busy) Text(vm.message,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
   if(tab in 1..3)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){TextButton(onClick={day=day.minusDays(1)}){Text("이전")};TextButton(onClick={android.app.DatePickerDialog(context,{_,year,month,date->day=LocalDate.of(year,month+1,date)},day.year,day.monthValue-1,day.dayOfMonth).show()}){Text(day.toString(),fontWeight=FontWeight.SemiBold)};TextButton(onClick={day=day.plusDays(1)}){Text("다음")};TextButton(onClick={day=LocalDate.now()}){Text("오늘")}}
   when(tab){
    0,1->{
     if(tab==0){TodayFocus(vm,now){tab=2}}
     Plans(vm, if(tab==0)LocalDate.now() else day, tab==0){plan->selected=plan.subject;vm.startPlan(plan);tab=2}
     if(tab==0){Goals(vm,LocalDate.now());TextButton(onClick={tab=1}){Text("계획 관리")}}
    }
    2->{
     Glass {
      Text("FOCUS TIMER",fontSize=12.sp,color=MaterialTheme.colorScheme.primary)
      Spacer(Modifier.height(8.dp));Text(vm.running?.let {timer->grid.subjects.find{it.id==timer.subject}?.name+" 집중 중"}?:"지금, 하나에 집중해요",fontWeight=FontWeight.SemiBold)
      val seconds=vm.running?.let {((now-it.start).coerceAtLeast(0)/1000).toInt()}?:0
      Text("%02d:%02d:%02d".format(seconds/3600,seconds/60%60,seconds%60),fontSize=42.sp,modifier=Modifier.align(Alignment.CenterHorizontally).padding(22.dp))
      Button(onClick={vm.toggle(selected)},modifier=Modifier.fillMaxWidth()){Text(if(vm.running==null)"집중 시작" else "종료하고 기록")}
      Text("완료한 5분만 기록 · 시작한 시각의 칸부터 채워요",fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
     }
     Glass {
      Text("어떤 공부를 할까요?",fontWeight=FontWeight.SemiBold)
      Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){grid.subjects.forEach {s->FilterChip(selected=selected==s.id,onClick={selected=s.id},label={Text(s.name)},leadingIcon={Box(Modifier.size(10.dp).background(color(s.color),RoundedCornerShape(5.dp)))})};FilterChip(selected=selected==null,onClick={selected=null},label={Text("지우개")})}
      Row(verticalAlignment=Alignment.CenterVertically){StudyInput(value=newSubject,onValueChange={newSubject=it.take(40)},label={Text("새 과목")},singleLine=true,modifier=Modifier.weight(1f));TextButton(onClick={vm.addSubject(newSubject);newSubject=""},enabled=newSubject.isNotBlank()){Text("추가")}}
     }
     Glass {
      Text("계획 ${vm.plans.filter {it.day==day}.sumOf {it.estimate}}분 · 기록 ${daily.values.sum()}분");Text("하루의 기록",fontSize=18.sp,fontWeight=FontWeight.SemiBold)
      Text("한 칸 5분 · 과목을 고른 뒤 칸을 눌러요",fontSize=12.sp,modifier=Modifier.padding(vertical=8.dp))
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){Text("시",fontSize=10.sp,modifier=Modifier.width(24.dp));repeat(12){Text("%02d".format(it*5),fontSize=9.sp,modifier=Modifier.weight(1f))}}
      repeat(24){hour->
       Row(Modifier.fillMaxWidth().padding(vertical=2.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
        Text("%02d".format(hour),fontSize=11.sp,modifier=Modifier.width(24.dp))
        repeat(12){minute->val slot=hour*12+minute;val subject=grid.subjects.find {it.id==grid.cells[key(day.toString(),slot)]?.subject}
         Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(4.dp)).background(subject?.let{color(it.color)}?:Color(0xFF2A2233)).semantics {contentDescription="${hour}시 ${minute*5}분 ${subject?.name?:"미기록"}"}.clickable {vm.paint(day.toString(),slot,selected)})
        }
       }
      }
      Spacer(Modifier.height(14.dp));Text("오늘의 집중  ${duration(daily.values.sum())}",fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.primary)
     }
    }
    3->{ val inPeriod=vm.plans.filter { it.day in day.minusDays(period.toLong()-1)..day };Glass { Text("계획 완료 ${inPeriod.count { it.done }}/${inPeriod.size}");Text("문제집 진도 ${inPeriod.sumOf {it.progress}}/${inPeriod.sumOf {it.target}}");Trend(vm,day,period) }; Goals(vm,day); Glass {
     Text("학습 리포트",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf(1,7,30).forEach {p->FilterChip(selected=period==p,onClick={period=p},label={Text(if(p==1)"하루" else "${p}일")})}}
     val stats=grid.totals(day.minusDays(period.toLong()-1).toString(),day.toString());val total=stats.values.sum()
     Text("${day.minusDays(period.toLong()-1)} ~ $day",fontSize=12.sp)
     Text(duration(total),fontSize=36.sp,modifier=Modifier.padding(vertical=24.dp))
     grid.subjects.forEach {s->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(s.name);Text(duration(stats[s.id]?:0))};LinearProgressIndicator(progress={if(total>0)(stats[s.id]?:0).toFloat()/total else 0f},color=color(s.color),modifier=Modifier.fillMaxWidth().padding(top=8.dp,bottom=20.dp))}
    }
    }
    4->{ Glass {Text("StudyGrid · Phase 1.5"); Text("Spotify · 미연결    Google Calendar · 미연결"); TextButton(onClick={tab=2}){Text("과목 선택 및 추가")};Button(onClick={ambient=true}){Text("Ambient 열기")} }; AmbientPreferences(vm); Glass {
     Text("계정 및 동기화",fontSize=20.sp,fontWeight=FontWeight.SemiBold)
     if(vm.user==null){
      Text(if(vm.configured)"이메일로 로그인해 기기 간 기록을 이어가세요." else "현재 로컬 모드입니다. local.properties에 Supabase 설정을 추가하면 로그인할 수 있습니다.",fontSize=14.sp,modifier=Modifier.padding(vertical=16.dp))
      StudyInput(value=email,onValueChange={email=it},label={Text("이메일")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email),singleLine=true,modifier=Modifier.fillMaxWidth())
      Spacer(Modifier.height(12.dp));StudyInput(value=password,onValueChange={password=it},label={Text("비밀번호 (8자 이상)")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),singleLine=true,modifier=Modifier.fillMaxWidth())
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.padding(top=16.dp)){Button(onClick={vm.login(email,password,false);password=""},enabled=vm.configured&&!vm.busy&&email.contains('@')&&password.length>=8){Text("로그인")};OutlinedButton(onClick={vm.login(email,password,true);password=""},enabled=vm.configured&&!vm.busy&&email.contains('@')&&password.length>=8){Text("회원가입")}}
     }else{Text("계정이 연결되어 있습니다.",modifier=Modifier.padding(vertical=20.dp));Button(onClick=vm::sync,enabled=!vm.busy){Text("지금 동기화")};TextButton(onClick=vm::logout,enabled=!vm.busy){Text("로그아웃")}}
     Spacer(Modifier.height(16.dp));Text("로그인 중 앱이 열려 있으면 30초마다 동기화합니다. 게스트 기록과 계정 기록은 분리해 저장합니다.",fontSize=12.sp)
    }
   }
   }

  }
 }
}
