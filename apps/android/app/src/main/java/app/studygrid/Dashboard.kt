package app.studygrid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Focus as a sheet over the current tab. Dragging the handle down past a threshold collapses it into the mini bar. */
@Composable internal fun FocusSheet(close:()->Unit,content:@Composable ()->Unit){
 var drag by remember{mutableFloatStateOf(0f)}
 Box(Modifier.fillMaxSize()){
  Box(Modifier.fillMaxSize().background(Color.Black.copy(.55f)).clickable(interactionSource=remember{MutableInteractionSource()},indication=null,onClick=close))
  Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.96f).offset{IntOffset(0,drag.roundToInt())}
   .clip(RoundedCornerShape(topStart=32.dp,topEnd=32.dp)).border(1.dp,Color.White.copy(.16f),RoundedCornerShape(topStart=32.dp,topEnd=32.dp))){
   content()
   Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(28.dp).pointerInput(Unit){
    detectVerticalDragGestures(onDragEnd={if(drag>220f)close();drag=0f},onDragCancel={drag=0f}){_,dy->drag=(drag+dy).coerceAtLeast(0f)}
   }.semantics{contentDescription="아래로 밀어 접기"},contentAlignment=Alignment.Center){Box(Modifier.size(40.dp,5.dp).background(Color.White.copy(.35f),CircleShape))}
  }
 }
}

/** The collapsed sheet: shown above the navigation while a session runs. */
@Composable internal fun MiniFocus(vm:GridViewModel,now:Long,open:()->Unit){
 val run=vm.running?:return
 val subject=vm.grid.subjects.find{it.id==run.subject}
 val plan=vm.plans.find{it.id==run.planId}
 Row(Modifier.padding(horizontal=16.dp).padding(bottom=8.dp).fillMaxWidth().height(60.dp).clip(CircleShape).background(Color(0xFF1E1A30)).border(1.dp,violetInk.copy(.4f),CircleShape)
  .clickable(role=Role.Button,onClick=open).semantics{contentDescription="집중 시트 열기"}.padding(start=18.dp,end=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
  Box(Modifier.size(10.dp).background(subject?.let{color(it.color)}?:violet,CircleShape))
  Column(Modifier.weight(1f)){
   Text(plan?.title?:"자유 집중",fontSize=14.sp,fontWeight=FontWeight.SemiBold,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
   Text((subject?.name?:"공부")+(if(run.paused)" · 일시정지" else " · 눌러서 열기"),fontSize=12.sp,color=muted,maxLines=1)
  }
  Text(stopwatchText(vm.elapsed(run)+0*now),fontSize=20.sp,fontWeight=FontWeight.Light,color=ink)
  GlassCircle(if(run.paused)"재개" else "일시정지",onClick=vm::pauseResume){if(run.paused)PlayGlyph(ink,16.dp) else LineGlyph("pause",ink,16.dp)}
 }
}

private data class Line(val minute:Int?,val plan:Plan?=null,val event:Agenda?=null,val tomorrow:Boolean=false)

/** Today's plans and Calendar events on one time line with a marker at the current time (same as the PWA). */
@Composable internal fun TodayTimeline(vm:GridViewModel,events:List<Agenda>,calendar:String,now:Long,add:()->Unit,start:(Plan)->Unit){
 val zone=ZoneId.systemDefault();val today=LocalDate.now()
 val midnight=today.atStartOfDay(zone).toInstant().toEpochMilli();val day=86_400_000L
 val plans=vm.plans.filter{it.day==today}
 val shown=events.filter{it.end>midnight&&it.start<midnight+2*day&&!it.title.startsWith("/sg")}.distinctBy{it.source+it.id+it.start}
 val todays=shown.filter{it.start<midnight+day}
 val later=shown.filter{it.start>=midnight+day}.minByOrNull{it.start}
 val minute={t:String?->t?.split(":")?.let{p->runCatching{p[0].toInt()*60+p[1].toInt()}.getOrNull()}}
 val lines=(plans.map{Line(minute(it.startTime),plan=it)}+todays.map{Line(if(it.allDay)0 else ((it.start-midnight).coerceAtLeast(0)/60000).toInt(),event=it)})
  .sortedBy{it.minute?:Int.MAX_VALUE}+listOfNotNull(later?.let{Line(null,event=it,tomorrow=true)})
 val nowMin=((now-midnight)/60000).toInt()
 val marker=lines.indexOfFirst{!it.tomorrow&&it.minute!=null&&it.minute>nowMin}.let{if(it<0)lines.indexOfFirst{l->l.minute==null||l.tomorrow} else it}.let{if(it<0)lines.size else it}
 val next=plans.filter{!it.done}.sortedBy{minute(it.startTime)?:Int.MAX_VALUE}.firstOrNull()
 val active=vm.running?.planId
 val clock={ms:Long->Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let{"%02d:%02d".format(it.hour,it.minute)}}
 Glass{
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text("오늘 할 일",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   TextButton(onClick=add){Text("계획 추가",color=violetInk)}
  }
  Text((if(plans.isEmpty())"오늘 계획이 없어요" else "계획 ${plans.count{it.done}}/${plans.size} 완료")+when(calendar){"연결됨"->" · 일정 ${todays.size}";"미연결"->"";else->" · $calendar"},fontSize=13.sp,color=muted)
  if(lines.isEmpty())Text("계획을 추가하거나 Google Calendar를 연결하면 여기 시간순으로 모여요.",color=muted)
  lines.forEachIndexed{i,line->
   if(i==marker)NowLine(clock(now))
   val e=line.event
   if(e!=null){
    val past=!line.tomorrow&&e.end<=now
    TimelineRow(if(line.tomorrow)"내일" else if(e.allDay)"종일" else clock(e.start),dim=past,highlight=false,lead={LineGlyph("calendar",muted,16.dp)},title=e.title.ifBlank{"제목 없음"},
     meta="Google Calendar · "+when{e.allDay->if(line.tomorrow)"내일 종일" else "종일";line.tomorrow->"내일 "+clock(e.start);else->clock(e.start)+" – "+clock(e.end)},done=false,action=null)
   }else{
    val p=line.plan!!;val course=vm.grid.subjects.find{it.id==p.subject};val tone=course?.let{color(it.color)}?:violet
    val isActive=p.id==active;val isNext=p.id==next?.id&&active==null
    TimelineRow(p.startTime?:"–",dim=p.done,highlight=isActive||isNext,
     lead={Box(Modifier.size(24.dp).clip(CircleShape).then(if(p.done)Modifier.background(tone) else Modifier.border(2.dp,tone,CircleShape)).clickable(role=Role.Checkbox){vm.updatePlan(p.copy(done=!p.done))}.semantics{contentDescription=p.title+if(p.done)" 미완료로 변경" else " 완료"},contentAlignment=Alignment.Center){if(p.done)LineGlyph("check",Color.Black,14.dp)}},
     title=p.title,meta=(course?.name?:"")+" · ${p.estimate}분"+(if(p.target>0)" · ${p.progress}/${p.target}" else "")+when{isActive->" · 집중 중";isNext->" · 다음 계획";p.done->" · 완료";else->""},done=p.done,
     action=if(p.done||isActive)null else ({GlassCircle(p.title+" 집중 시작",42.dp,tinted=isNext,onClick={start(p)}){PlayGlyph(Color.White,15.dp)}}))
   }
  }
  if(lines.isNotEmpty()&&marker>=lines.size)NowLine(clock(now))
 }
}

@Composable private fun NowLine(time:String){
 Row(Modifier.fillMaxWidth().padding(vertical=2.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Text(time,Modifier.width(44.dp),fontSize=12.sp,fontWeight=FontWeight.Bold,color=violetInk,textAlign=androidx.compose.ui.text.style.TextAlign.End)
  Box(Modifier.size(8.dp).background(violetInk,CircleShape))
  Box(Modifier.weight(1f).height(1.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(violetInk,Color.Transparent))))
 }
}

@Composable private fun TimelineRow(time:String,dim:Boolean,highlight:Boolean,lead:@Composable ()->Unit,title:String,meta:String,done:Boolean,action:(@Composable ()->Unit)?){
 val shape=RoundedCornerShape(16.dp)
 Row(Modifier.fillMaxWidth().clip(shape).then(if(highlight)Modifier.background(violet.copy(.1f)).border(1.dp,violetInk.copy(.28f),shape) else Modifier).padding(vertical=8.dp).padding(end=8.dp)
  .then(if(dim)Modifier.alpha(.5f) else Modifier),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Text(time,Modifier.width(44.dp),fontSize=13.sp,color=muted,textAlign=androidx.compose.ui.text.style.TextAlign.End,maxLines=1)
  Box(Modifier.size(24.dp),contentAlignment=Alignment.Center){lead()}
  Column(Modifier.weight(1f)){
   Text(title,fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis,textDecoration=if(done)TextDecoration.LineThrough else null)
   Text(meta,fontSize=13.sp,color=muted,maxLines=1,overflow=TextOverflow.Ellipsis)
  }
  action?.invoke()
 }
}


/** Hour columns stacked by subject colour from 06 (or the first studied hour) to 24, like the PWA. */
@Composable internal fun DayHours(vm:GridViewModel,now:Long){
 val day=LocalDate.now().toString()
 val hours=Array(24){mutableMapOf<String,Long>()}
 vm.display.cells.values.filter{it.day==day}.forEach{c->c.shares.forEach{(id,ms)->hours[c.slot/12][id]=(hours[c.slot/12][id]?:0L)+ms}}
 val first=minOf(6,hours.indexOfFirst{it.isNotEmpty()}.let{if(it<0)24 else it})
 val peak=hours.indices.maxByOrNull{hours[it].values.sum()}?:0
 val current=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
 Glass{
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   Text("시간대별 학습",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   if(hours[peak].values.sum()>0)Text("집중 피크 ${peak}시",fontSize=13.sp,color=muted)
  }
  Row(Modifier.fillMaxWidth().height(56.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
   for(h in first until 24){
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Color.White.copy(.05f)).then(if(h==current)Modifier.border(1.dp,violetInk.copy(.8f),RoundedCornerShape(5.dp)) else Modifier),
     verticalArrangement=Arrangement.spacedBy(1.dp,Alignment.Bottom)){
     hours[h].entries.forEach{(id,ms)->val f=(ms/3_600_000f).coerceIn(0f,1f);if(f>0f)Box(Modifier.fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(3.dp)).background(vm.grid.subjects.find{it.id==id}?.let{color(it.color)}?:faint))}
    }
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
   (listOf(first)+listOf(9,12,15,18,21).filter{it>first+1}+24).forEach{Text("%02d".format(it),fontSize=12.sp,color=faint)}
  }
 }
}
