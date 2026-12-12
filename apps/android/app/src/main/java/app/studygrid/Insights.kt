package app.studygrid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable internal fun Insights(vm:GridViewModel,day:LocalDate,period:Int,select:(Int)->Unit){
 WeeklyReport(vm)
 Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(1 to "일간",7 to "주간",30 to "월간").forEach{(n,label)->FilterChip(period==n,{select(n)},{Text(label)})}}
 val start=day.minusDays(period-1L)
 val stats=vm.display.millis(start.toString(),day.toString());val total=stats.values.sum()
 val plans=vm.plans.filter{it.day in start..day}
 if(plans.isNotEmpty()){Text("계획 완료 ${plans.count{it.done}}/${plans.size}"+if(plans.any{it.target>0})"   ·   문제집 ${plans.sumOf{it.progress}}/${plans.sumOf{it.target}}" else "",color=muted)}
 if(total==0L){Glass{SectionTitle("학습 기록이 없어요");Text("선택한 기간에 기록한 시간이 여기에 표시돼요.",color=muted)};return}
 val goal=vm.dailyTarget*period
 Glass{Text("총 학습 시간",color=muted);Text(elapsedText(total),style=MaterialTheme.typography.headlineLarge);Text("일평균 ${elapsedText(total/period)}"+if(goal>0)"   ·   목표 달성 ${total/600/goal}%" else "")}
 val hours=LongArray(24)
 vm.display.cells.values.filter{it.subject!=null && it.day in start.toString()..day.toString()}.forEach{hours[it.slot/12]+=it.shares.values.sum()}
 val series=if(period==1)hours.toList() else (0 until period).map{vm.display.millis(start.plusDays(it.toLong()).toString()).values.sum()}
 var point by remember(day,period){mutableIntStateOf(series.indices.maxBy{series[it]})}
 fun label(i:Int)=if(period==1)"${i}시" else start.plusDays(i.toLong()).let{"${it.monthValue}/${it.dayOfMonth}"}
 Glass{SectionTitle("학습 추세");Text("${label(point)}  ·  ${elapsedText(series[point])}",color=accent)
 Row(Modifier.fillMaxWidth().height(86.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.Bottom){
 series.forEachIndexed{i,v->val fraction by animateFloatAsState(v.toFloat()/series.max().coerceAtLeast(1),label="학습 시간")
 Box(Modifier.weight(1f).fillMaxHeight().clickable{point=i},contentAlignment=Alignment.BottomCenter){Box(Modifier.fillMaxWidth().height((2+82*fraction).dp).background(if(i==point)accent else Color(0xFF776F86),RoundedCornerShape(3.dp)))}}
 };Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(label(0),color=muted);Text(label(series.lastIndex),color=muted)}}
 Glass{SectionTitle("과목별 비중");vm.grid.subjects.filter{(stats[it.id]?:0)>0}.sortedByDescending{stats[it.id]}.forEach{s->val mins=stats.getValue(s.id);Text("${s.name}   ${elapsedText(mins)} · ${mins*100/total}%");LinearProgressIndicator(progress={mins.toFloat()/total},modifier=Modifier.fillMaxWidth(),color=color(s.color))}}
 val peak=hours.indices.maxBy{hours[it]};Text("가장 집중한 시간대   ${peak}시 · ${elapsedText(hours[peak])}",color=muted)
}


/**
 * This week so far against the same days last week (mirrors apps/web/app/WeeklyReport.tsx).
 * The Sunday-night push (supabase/functions/weekly-report) sends the full-week numbers.
 */
@Composable internal fun WeeklyReport(vm:GridViewModel){
 val today=LocalDate.now();val monday=today.minusDays((today.dayOfWeek.value-1).toLong());val upto=today.dayOfWeek.value-1
 fun on(d:LocalDate)=(if(d==today)vm.todayMillis() else vm.display.millis(d.toString())).values.sum()/60000
 val per=(0..6).map{on(monday.plusDays(it.toLong()))};val last=(0..6).map{on(monday.plusDays(it-7L))}
 val week=per.sum();val diff=week-last.take(upto+1).sum()
 val subjects=vm.display.millis(monday.toString(),monday.plusDays(6).toString())
 val top=vm.grid.subjects.filter{(subjects[it.id]?:0)>=60000}.sortedByDescending{subjects[it.id]}.take(3)
 val max=maxOf(1L,per.max(),last.max());val names="월화수목금토일"
 Glass{
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){SectionTitle("이번 주 리포트");Text("${monday.monthValue}월 ${monday.dayOfMonth}일 – ${monday.plusDays(6).monthValue}월 ${monday.plusDays(6).dayOfMonth}일",color=muted,fontSize=13.sp)}
  Text(hm(week),style=MaterialTheme.typography.headlineLarge)
  Text(if(week==0L&&last.sum()==0L)"첫 주예요" else "지난주 같은 기간보다 "+(if(diff>=0)"+" else "−")+hm(kotlin.math.abs(diff)),color=if(diff>=0)Color(0xFF86EFAC) else Color(0xFFFCA5A5),fontSize=14.sp)
  Row(Modifier.fillMaxWidth().height(130.dp).padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
   per.forEachIndexed{i,m->Column(Modifier.weight(1f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally){
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White.copy(.05f))){
     Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(m.toFloat()/max).clip(RoundedCornerShape(10.dp)).background(violet.copy(alpha=if(i>upto).45f else 1f)))
     if(last[i]>0)Box(Modifier.align(Alignment.BottomCenter).offset(y=-(maxHeight*(last[i].toFloat()/max))).fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(.55f)))
    }
    Text(names[i].toString(),fontSize=12.sp,color=if(i==upto)violetInk else muted,modifier=Modifier.padding(top=6.dp))
   }}
  }
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
   val best=per.indices.maxBy{per[it]}
   listOf("공부한 날" to "${per.count{it>0}}일","가장 많이 한 날" to (if(per[best]>0)"${names[best]}요일 · ${hm(per[best])}" else "–"),"지난주 전체" to hm(last.sum())).forEach{(k,v)->
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.05f)).padding(10.dp)){Text(k,fontSize=11.sp,color=muted);Text(v,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=2)}}
  }
  if(top.isNotEmpty())Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){top.forEach{s->Row(Modifier.clip(CircleShape).background(Color.White.copy(.06f)).padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(8.dp).clip(CircleShape).background(color(s.color)));Text(" ${s.name} ${hm((subjects[s.id]?:0)/60000)}",fontSize=12.sp)}}}
 }
}
