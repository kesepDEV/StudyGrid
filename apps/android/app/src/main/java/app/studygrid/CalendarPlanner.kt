package app.studygrid
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import java.time.LocalDate

internal fun studySubject(title:String,subjects:List<Subject>):Subject?{
 if(!title.startsWith("/sg"))return null
 val rest=title.drop(3)
 return subjects.filter{!it.archived&&it.name.isNotEmpty()&&rest.startsWith(it.name)&&(rest.length==it.name.length||rest[it.name.length].isWhitespace())}.maxByOrNull{it.name.length}
}
@Composable internal fun CalendarPlanner(vm:GridViewModel,cal:CalendarLink,day:LocalDate,connect:()->Unit){
 var range by remember{mutableStateOf("일간")}
 val start=when(range){"주간"->day.minusDays(day.dayOfWeek.value-1L);"월간"->day.withDayOfMonth(1);else->day}
 val end=when(range){"주간"->start.plusWeeks(1);"월간"->start.plusMonths(1);else->start.plusDays(1)}
 val events=loadAgenda(cal,start,true,end)
 Glass{SectionTitle("캘린더 공부 계획");Text(cal.label,color=muted);TextButton(onClick=connect){Text("읽기 연결")}
 Row{listOf("일간","주간","월간").forEach{TextButton(onClick={range=it}){Text(it)}}}
 events.forEach{e->studySubject(e.title,vm.grid.subjects)?.let{s->Text(studyTitle(e.title,vm.grid.subjects));Text(java.time.Instant.ofEpochMilli(e.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()+" · "+agendaTime(e),color=muted)}}
 }
}

/** "/sg수학 수1" → "수학 · 수1"; other titles stay as they are. */
internal fun studyTitle(title:String,subjects:List<Subject>):String{
 if(!title.startsWith("/sg"))return title.ifBlank{"제목 없음"}
 val rest=title.drop(3).trim();val s=studySubject(title,subjects)?:return rest.ifBlank{"제목 없음"}
 val tail=rest.removePrefix(s.name).trim();return if(tail.isEmpty())s.name else s.name+" · "+tail
}
/** Grid label for a /sg event: one per event, on the hour row where it covers the most cells (earliest on a tie). */
internal data class PlanLabel(val hour:Int,val from:Int,val len:Int,val text:String,val color:String)
internal fun planLabels(slots:List<List<Agenda>>,subjects:List<Subject>):List<PlanLabel>{
 if(slots.isEmpty())return emptyList()
 val owner=slots.map{l->l.firstOrNull{studySubject(it.title,subjects)!=null}}
 val best=LinkedHashMap<Agenda,PlanLabel>()
 for(hour in 0 until 24){var m=0
  while(m<12){val e=owner.getOrNull(hour*12+m);if(e==null){m++;continue}
   var n=m;while(n<12&&owner.getOrNull(hour*12+n)==e)n++
   val cur=best[e];if(cur==null||n-m>cur.len){val s=studySubject(e.title,subjects)!!;val rest=e.title.drop(3).trim();val tail=(if(rest.startsWith(s.name))rest.drop(s.name.length) else rest).trim()
    best[e]=PlanLabel(hour,m,n-m,if(tail.isEmpty())s.name else s.name+" · "+tail,s.color)}
   m=n}}
 return best.values.toList()
}
