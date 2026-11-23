package app.studygrid

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.YearMonth

internal val muted=Color(0xFFA5A3B3)
internal val accent=Color(0xFFB8A5FF)
internal enum class Finish {Light,Regular,Dense}
internal fun Modifier.glassSkin(finish:Finish):Modifier=liquidGlass(RoundedCornerShape(when(finish){Finish.Light->14.dp;Finish.Regular->24.dp;Finish.Dense->28.dp}))
@Composable internal fun SectionTitle(text:String)=Text(text,fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=ink)
@Composable internal fun TopBar(status:String,click:()->Unit){
 Row(Modifier.fillMaxWidth().heightIn(min=42.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
  Row(verticalAlignment=Alignment.CenterVertically){Text("▦ ",color=accent,fontSize=19.sp);Text("StudyGrid",fontWeight=FontWeight.SemiBold,fontSize=16.sp)}
  Box(Modifier.glassSkin(Finish.Light).clickable(onClick=click).padding(horizontal=12.dp,vertical=7.dp)){Text("◌  "+status,style=MaterialTheme.typography.bodySmall)}
 }
}
@Composable internal fun MenuRow(title:String,detail:String="",click:()->Unit){
 Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=52.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Text(title,Modifier.weight(1f),fontSize=16.sp,color=ink);if(detail.isNotEmpty())Text(detail,color=muted,fontSize=15.sp);LineGlyph("chevron",faint,16.dp)
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun StudioSheet(title:String,close:()->Unit,body:@Composable ColumnScope.()->Unit){
 ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),shape=RoundedCornerShape(topStart=28.dp,topEnd=28.dp),containerColor=Color(0xF0151519),contentColor=Color.White,scrimColor=Color.Black.copy(.55f)){
  val window=(LocalView.current.parent as? DialogWindowProvider)?.window
  DisposableEffect(window){
   if(android.os.Build.VERSION.SDK_INT>=31 && window!=null){
    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
    window.attributes=window.attributes.apply{blurBehindRadius=28}
   }
   onDispose{}
  }
  CompositionLocalProvider(LocalHaze provides null){
   Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start=20.dp,end=20.dp,bottom=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Text(title,fontSize=22.sp,fontWeight=FontWeight.Bold,color=ink);body()
   }
  }
 }
}
@Composable internal fun CalendarChoice(day:LocalDate,grid:GridState,choose:(LocalDate)->Unit){
 var open by remember { mutableStateOf(false) }
 var month by remember(day){mutableStateOf(YearMonth.from(day))}
 TextButton(onClick={month=YearMonth.from(day);open=true},modifier=Modifier.liquidGlass(androidx.compose.foundation.shape.CircleShape)){ Text("${day.year}. ${day.monthValue}. ${day.dayOfMonth}.  "+day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT,java.util.Locale.KOREAN),fontWeight=FontWeight.SemiBold,color=ink) }
 if(open) StudioSheet("날짜 선택",{open=false}){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   TextButton(onClick={month=month.minusMonths(1)}){Text("이전 달")};Text("${month.year}년 ${month.monthValue}월");TextButton(onClick={month=month.plusMonths(1)}){Text("다음 달")}
  }
  Row{listOf("월","화","수","목","금","토","일").forEach{Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=muted)}}}
  val offset=month.atDay(1).dayOfWeek.value-1
  val recorded=remember(grid.cells){grid.cells.values.filter{it.subject!=null}.map{it.day}.toSet()}
  repeat((offset+month.lengthOfMonth()+6)/7){week->Row{repeat(7){col->val num=week*7+col-offset+1
   if(num !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f)) else {val date=month.atDay(num)
    Column(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if(day==date)Color(0xFF51415E) else Color.Transparent).clickable{choose(date);open=false},verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
     Text(num.toString());if(date.toString() in recorded)Box(Modifier.size(4.dp).background(accent,RoundedCornerShape(2.dp)))
    }
   }
  }}}
  TextButton(onClick={choose(LocalDate.now());open=false}){Text("오늘로 이동")}
 }
}
@Composable internal fun SubjectManager(vm:GridViewModel,close:()->Unit){
 var editing by remember{mutableStateOf<Subject?>(null)};var form by remember{mutableStateOf(false)}
 var name by remember{mutableStateOf("")};var tint by remember{mutableStateOf("#A78BFA")};var confirm by remember{mutableStateOf(false)}
 val courses=vm.grid.subjects.filterNot{it.archived}
 fun edit(course:Subject?){editing=course;name=course?.name.orEmpty();tint=course?.color?:"#A78BFA";form=true}
 StudioSheet(if(!form)"과목 관리" else if(editing==null)"과목 추가" else "과목 편집",if(form)({form=false}) else close){
  if(form){
   StudyInput(name,{name=it.take(40)},label={Text("과목 이름")})
   Text("과목 색상",color=muted)
   listOf("#A78BFA","#8B5CF6","#6366F1","#3B82F6","#38BDF8","#22D3EE","#2DD4BF","#34D399","#4ADE80","#A3E635","#FACC15","#FBBF24","#FB923C","#FB7185","#F87171","#F472B6","#E879F9","#C084FC","#94A3B8","#D4D4D8").chunked(5).forEach{line->Row{line.forEach{hex->
    Box(Modifier.size(44.dp).clickable{tint=hex}.semantics{contentDescription="색상 $hex"},contentAlignment=Alignment.Center){Box(Modifier.size(25.dp).background(color(hex),RoundedCornerShape(20.dp)),contentAlignment=Alignment.Center){if(tint==hex)Text("✓",color=Color.Black)}}
   }}}
   StudyInput(tint,{tint=it.uppercase().take(7)},label={Text("HEX · #RRGGBB")})
   Button(enabled=name.isNotBlank() && Regex("#[0-9A-Fa-f]{6}").matches(tint),onClick={vm.storeSubject(editing,name,tint);form=false}){Text("저장")}
   if(editing!=null)TextButton(enabled=courses.size>1 && vm.running?.subject!=editing?.id,onClick={confirm=true}){Text("과목 삭제")}
   if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("이 과목을 목록에서 삭제할까요?")},text={Text("기존 계획과 공부 기록에는 이름과 색상이 보존됩니다.")},confirmButton={TextButton(onClick={editing?.let{vm.storeSubject(it.copy(archived=true),it.name,it.color)};confirm=false;form=false}){Text("삭제")}},dismissButton={TextButton(onClick={confirm=false}){Text("취소")}})
  }else{
   courses.forEachIndexed{i,s->Row(verticalAlignment=Alignment.CenterVertically){Text("● ",color=color(s.color));Text(s.name,Modifier.weight(1f));TextButton(enabled=i>0,onClick={vm.swap(s,courses[i-1])}){Text("위")};TextButton(enabled=i<courses.lastIndex,onClick={vm.swap(s,courses[i+1])}){Text("아래")};TextButton(onClick={edit(s)}){Text("편집")}}}
   Button(onClick={edit(null)}){Text("＋ 과목 추가")}
  }
 }
}

