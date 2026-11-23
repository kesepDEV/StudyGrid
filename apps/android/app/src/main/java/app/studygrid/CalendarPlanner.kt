package app.studygrid
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter

@Composable internal fun CalendarPlanner(vm:GridViewModel,cal:CalendarLink,day:LocalDate,connect:()->Unit){
 var range by remember{mutableStateOf("일간")}
 val from=when(range){"주간"->day.minusDays(day.dayOfWeek.value-1L);"월간"->day.withDayOfMonth(1);"내일"->LocalDate.now().plusDays(1);else->day}
 val until=when(range){"주간"->from.plusWeeks(1);"월간"->from.plusMonths(1);else->from.plusDays(1)}
 val rows=loadAgenda(cal,from,true,until)
 var edit by remember{mutableStateOf<Agenda?>(null)}
 var editor by remember{mutableStateOf(false)}
 var remove by remember{mutableStateOf<Agenda?>(null)}
 var plan by remember(day){mutableStateOf<Plan?>(null)}
 var subject by remember{mutableStateOf(vm.grid.subjects.first().id)}
 var msg by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 fun run(action:suspend ()->Unit){if(busy)return;busy=true;scope.launch{try{action()}catch(e:Exception){msg="요청 실패 · "+(e.message?:"권한을 확인하세요.")}finally{busy=false}}}
 val links=(0 until vm.calendarLinks.length()).map{vm.calendarLinks.getJSONObject(it)}
 fun attach(p:Plan,c:String,id:String,start:Long,end:Long,etag:String){vm.linkPlan(JSONObject().put("plan",p.id).put("calendar",c).put("event",id).put("state","linked").put("etag",etag).put("start",start).put("end",end).put("updatedAt",System.currentTimeMillis()));plan=null}
 Glass{
  SectionTitle("Google Calendar");Text(cal.label,color=muted)
  Row{TextButton(onClick={cal.requestWrite=false;connect()}){Text("읽기 연결")};if(cal.enabled)TextButton(onClick={cal.requestWrite=true;connect()}){Text("편집 권한 요청")}}
  if(cal.enabled){
   cal.details.forEach{c->val write=c.role in listOf("owner","writer");Row{Checkbox(c.id in cal.selected,{cal.select(c.id,it)});TextButton(enabled=write,onClick={cal.destination(c.id)}){Text((if(c.id==cal.dest)"★ " else "")+c.name+if(write)"" else " · 읽기 전용",color=color(c.color))}}}
   Row{listOf("일간","내일","주간","월간").forEach{TextButton(onClick={range=it}){Text(it)}}}
   SectionTitle("연결할 계획")
   vm.plans.filter{it.day==day && links.none{l->l.getString("plan")==it.id}}.forEach{p->FilterChip(plan?.id==p.id,{plan=if(plan==p)null else p},{Text(p.title)})}
   if(plan==null)vm.grid.subjects.filterNot{it.archived}.forEach{s->FilterChip(subject==s.id,{subject=s.id},{Text(s.name)})}
   TextButton(enabled=cal.writing&&cal.dest.isNotBlank(),onClick={edit=null;editor=true}){Text(if(plan==null)"일정 생성" else "선택한 계획을 일정으로 등록")}
   rows.forEach{e->
    HorizontalDivider();Text(e.title);Text(Instant.ofEpochMilli(e.start).atZone(ZoneId.systemDefault()).toLocalDate().toString()+" · "+agendaTime(e)+(if(e.series.isBlank())"" else " · 반복"),color=muted)
    if(e.location.isNotBlank())Text(e.location);if(e.description.isNotBlank())Text(e.description)
    val linked=links.find{it.getString("calendar")==e.source&&it.getString("event")==e.id}
    vm.plans.filter{it.id!=linked?.optString("plan")}.forEach{p->
     val l=links.find{it.optString("plan")==p.id}
     val begin=p.startTime?.let{p.day.atTime(java.time.LocalTime.parse(it)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()}?:l?.getLong("start")
     if(begin!=null){val finish=if(p.startTime!=null)begin+p.estimate*60000L else l!!.getLong("end")
      val overlap=minOf(e.end,finish)-maxOf(e.start,begin);if(overlap>0)Text(p.title+" · "+((overlap+59999)/60000)+"분 충돌 · 계획 시간을 조정하세요",color=accent)}
    }
    if(linked!=null)Text(if(linked.getLong("start")==e.start&&linked.getLong("end")==e.end && (linked.optString("etag").isBlank()||linked.optString("etag")==e.etag))"계획 연결됨" else "원본 일정 변경 확인",color=muted)
    else if(e.id.isNotEmpty())TextButton(onClick={val p=plan?:newPlan(e.title,subject,Instant.ofEpochMilli(e.start).atZone(ZoneId.systemDefault()).toLocalDate(),((e.end-e.start)/60000).coerceIn(1,1440).toInt(),0).copy(startTime=DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(e.start).atZone(ZoneId.systemDefault())));if(plan==null)vm.updatePlan(p);attach(p,e.source,e.id,e.start,e.end,e.etag)}){Text("공부 계획 연결")}
    if(cal.writing&&e.etag.isNotEmpty()&&cal.details.any{it.id==e.source&&it.role in listOf("writer","owner")}){
     Row{TextButton(onClick={edit=e;editor=true}){Text("일정 수정")};TextButton(onClick={remove=e}){Text("일정 삭제")}}
     if(e.series.isNotEmpty())TextButton(onClick={run{val master=cal.request(e.source,e.series,"GET",null);fun epoch(w:JSONObject)=if(w.has("date"))LocalDate.parse(w.getString("date")).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() else OffsetDateTime.parse(w.getString("dateTime")).toInstant().toEpochMilli()
      edit=e.copy(id=e.series,series="",title=master.optString("summary"),start=epoch(master.getJSONObject("start")),end=epoch(master.getJSONObject("end")),etag=master.getString("etag"),location=master.optString("location"),description=master.optString("description"));editor=true}}){Text("시리즈 수정")}
    }
   }
  };if(msg.isNotEmpty())Text(msg)
 }
 if(editor){
  val e=edit;val zone=ZoneId.of(e?.zone?:ZoneId.systemDefault().id)
  val fmt=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
  val default=(plan?.day?:day).atTime(LocalTime.parse(plan?.startTime?:"09:00")).atZone(zone).toInstant().toEpochMilli()
  var title by remember{mutableStateOf(e?.title?:plan?.title.orEmpty())}
  var start by remember{mutableStateOf(fmt.format(Instant.ofEpochMilli(e?.start?:default).atZone(zone)))}
  var end by remember{mutableStateOf(fmt.format(Instant.ofEpochMilli(e?.end?:default+(plan?.estimate?:60)*60000L).atZone(zone)))}
  var loc by remember{mutableStateOf(e?.location.orEmpty())};var desc by remember{mutableStateOf(e?.description.orEmpty())}
  StudioSheet("Google 일정",{editor=false}){
   StudyInput(title,{title=it},label={Text("제목")});StudyInput(start,{start=it},label={Text("시작 · YYYY-MM-DD HH:mm")});StudyInput(end,{end=it},label={Text("종료")});StudyInput(loc,{loc=it},label={Text("장소")});StudyInput(desc,{desc=it},label={Text("설명")})
   if(e!=null&&e.series.isEmpty())TextButton(onClick={editor=false;remove=e}){Text("선택한 일정 또는 시리즈 삭제")}
   Text(msg);Button(enabled=!busy&&title.isNotBlank(),onClick={run{
    val a=LocalDateTime.parse(start,fmt).atZone(zone);val b=LocalDateTime.parse(end,fmt).atZone(zone);require(b>a)
    fun whenJson(v:ZonedDateTime)=if(e?.allDay==true)JSONObject().put("date",v.toLocalDate().toString()) else JSONObject().put("dateTime",v.toOffsetDateTime().toString()).put("timeZone",zone.id)
    val body=JSONObject().put("summary",title).put("start",whenJson(a)).put("end",whenJson(b)).put("location",loc).put("description",desc)
    val source=e?.source?:cal.dest
    if(e==null&&plan!=null)body.put("id",java.util.UUID.nameUUIDFromBytes(plan!!.id.toByteArray()).toString().replace("-",""))
    val result=cal.request(source,e?.id.orEmpty(),if(e==null)"POST" else "PATCH",body,e?.etag.orEmpty())
    if(e==null)plan?.let{attach(it,source,result.getString("id"),a.toInstant().toEpochMilli(),b.toInstant().toEpochMilli(),result.optString("etag"))}
    editor=false;msg="일정을 저장했어요."
   }}){Text("Google에 저장")}
  }
 }
 remove?.let{e->AlertDialog(onDismissRequest={remove=null},title={Text("선택한 일정을 삭제할까요?")},text={Text(e.title)},confirmButton={TextButton(onClick={remove=null;run{cal.request(e.source,e.id,"DELETE",null,e.etag)}}){Text("삭제")}},dismissButton={TextButton(onClick={remove=null}){Text("취소")}})}
}
