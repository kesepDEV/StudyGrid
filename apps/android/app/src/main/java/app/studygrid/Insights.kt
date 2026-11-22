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
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable internal fun Insights(vm:GridViewModel,day:LocalDate,period:Int,select:(Int)->Unit){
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

