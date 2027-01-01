package app.studygrid

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A timer that ran this long without a pause was probably forgotten (same rule as the web and iPad). */
internal const val LONG_RUN=4*3_600_000L
/** The same spans ending at [end]. */
internal fun List<Span>.trimTo(end:Long)=mapNotNull{s->minOf(s.ms,end-s.start).takeIf{it>0}?.let{Span(s.start,it)}}

/** Cuts a session that ran on after the studying stopped: a forgotten timer before it is saved, or a saved record. */
@Composable internal fun EndTimeSheet(title:String,subject:String,start:Long,end:Long,save:(Long)->Unit,all:(()->Unit)?,close:()->Unit){
 val total=((end-start)/60000).toInt().coerceAtLeast(1)
 var minutes by remember(start,end){mutableIntStateOf(total)}
 val picked=if(minutes>=total)end else start+minutes*60000L
 val stamp={ms:Long->Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(if(end-start>=86_400_000L)"M/d HH:mm" else "HH:mm"))}
 StudioSheet(title,close){
  Text("$subject · ${stamp(start)}에 시작 · ${hm(total.toLong())} 지남",fontSize=14.sp,color=muted)
  Text("${stamp(picked)}까지 · ${hm(minutes.toLong())}",fontSize=24.sp,fontWeight=FontWeight.Bold,color=ink)
  if(total>1)Slider(value=minutes.toFloat(),onValueChange={minutes=it.toInt().coerceIn(1,total)},valueRange=1f..total.toFloat())
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
   GlassButton("−5분"){minutes=(minutes-5).coerceAtLeast(1)}
   GlassButton("+5분"){minutes=(minutes+5).coerceAtMost(total)}
   listOf(1,2,3).filter{it*60<total}.forEach{h->GlassButton("${h}시간"){minutes=h*60}}
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
   GlassButton(if(all!=null)"전부 기록" else "취소",Modifier.weight(1f),big=true,onClick=all?:close)
   GlassButton("이 시각까지만",Modifier.weight(1f),tinted=true,big=true){save(picked)}
  }
 }
}

/** Shown over every screen while the person decides when a long-running timer really ended. */
@Composable internal fun TimerGuardSheet(vm:GridViewModel){
 val run=vm.running;val at=vm.endingAt
 if(run!=null&&at!=null)EndTimeSheet("언제까지 공부했어요?",vm.grid.subjects.find{it.id==run.subject}?.name?:"공부",run.origin,at,{vm.finishAt(it)},{vm.toggle(null)},vm::cancelEnding)
}

@Composable internal fun LongRunCard(vm:GridViewModel,now:Long){
 val run=vm.running?:return
 if(!vm.forgotten(now))return
 Glass{
  Text("${vm.grid.subjects.find{it.id==run.subject}?.name?:"공부"} 타이머가 ${hm((now-run.start)/60000)}째 쉬지 않고 돌고 있어요. 아직 공부 중인가요?",fontSize=15.sp,color=ink)
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){GlassButton("공부 중",onClick=vm::stillHere);GlassButton("끝난 시각 정하기",tinted=true,onClick=vm::askEnd)}
 }
}
