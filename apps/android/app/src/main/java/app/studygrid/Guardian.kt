package app.studygrid

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class GuardianLink(val guardian:String,val child:String,val guardianName:String,val childName:String)
internal data class ChildView(val link:GuardianLink,val grid:GridState,val plans:List<Plan>,val goals:Map<String,Int>,val presence:JSONObject?,val last:Long)

/** Guardian (parent) links, same rules as the PWA (apps/web/lib/guardian.ts). An account with a child runs in parent mode. */
internal class Guardians(private val google:GoogleSession,private val sync:DeviceSync){
 private val http=OkHttpClient()
 private val base="https://qexmwbgaeoheojtwdqwc.supabase.co"
 var links by mutableStateOf<List<GuardianLink>>(emptyList());private set
 var children by mutableStateOf<Map<String,ChildView>>(emptyMap());private set
 val me get()=google.user?.optString("id")
 val childLinks get()=links.filter{it.guardian==me}
 val guardianLinks get()=links.filter{it.child==me}
 val parent get()=childLinks.isNotEmpty()

 internal fun token()=google.saved()?.takeIf{it.optLong("expires_at")>System.currentTimeMillis()/1000+30}?.getString("access_token")?:error("signin")
 /** Refreshes an expired session first: the app may have been closed for hours. */
 private suspend fun access()=google.fresh()?:error("signin")
 private suspend fun send(path:String,method:String="GET",body:String?=null):String{val bearer=access();return withContext(Dispatchers.IO){
  val r=Request.Builder().url(base+path).header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).header("Authorization","Bearer "+bearer)
  when(method){"POST"->r.post((body?:"{}").toRequestBody("application/json".toMediaType()));"DELETE"->r.delete()}
  http.newCall(r.build()).execute().use{res->val text=res.body?.string().orEmpty()
   if(!res.isSuccessful)error(runCatching{JSONObject(text).optString("error")}.getOrNull()?.ifBlank{null}?:("HTTP "+res.code));text}
 }}
 private suspend fun call(body:JSONObject)=JSONObject(send("/functions/v1/guardian","POST",body.toString()))

 suspend fun refresh(){
  if(me==null){links=emptyList();children=emptyMap();return}
  val rows=JSONArray(send("/rest/v1/guardian_links?select=*&order=created_at"))
  links=(0 until rows.length()).map{rows.getJSONObject(it).let{r->GuardianLink(r.getString("guardian_id"),r.getString("child_id"),r.optString("guardian_name"),r.optString("child_name"))}}
  children=children.filterKeys{id->childLinks.any{it.child==id}}
 }
 suspend fun invite():Pair<String,Long>{val r=call(JSONObject().put("action","invite"));return r.getString("code") to Instant.parse(r.getString("expires_at")).toEpochMilli()}
 suspend fun preview(code:String)=call(JSONObject().put("action","preview").put("code",code)).getJSONObject("guardian").let{it.optString("name") to it.optString("email")}
 suspend fun accept(code:String){call(JSONObject().put("action","accept").put("code",code));refresh()}
 /** LIVE (supabase/functions/live): the newest request still ringing or waiting for me, and my answer to it. */
 suspend fun pendingLive():JSONObject?{
  val since=java.time.Instant.now().minusSeconds(150).toString()
  val rows=JSONArray(send("/rest/v1/live_requests?select=*&child_id=eq.$me&state=in.(ringing,wait)&created_at=gt.$since&order=created_at.desc&limit=1"))
  val r=rows.optJSONObject(0)?:return null
  val now=System.currentTimeMillis()
  val expired=r.optString("state")=="ringing"&&now-Instant.parse(r.getString("created_at")).toEpochMilli()>30_000||r.optString("state")=="wait"&&now>runCatching{Instant.parse(r.getString("wait_until")).toEpochMilli()}.getOrDefault(0L)
  return if(expired)null else r
 }
 suspend fun respondLive(id:String,answer:String)=JSONObject(send("/functions/v1/live","POST",JSONObject().put("action","respond").put("id",id).put("answer",answer).toString()))
 suspend fun unlink(l:GuardianLink){send("/rest/v1/guardian_links?guardian_id=eq.${l.guardian}&child_id=eq.${l.child}","DELETE");refresh()}

 /** Rebuilds each child's data from their change log with the same reconcile() the sync engine uses. */
 suspend fun loadChildren(){
  for(link in childLinks){
   val events=JSONArray();var cursor=""
   while(true){val page=JSONArray(send("/rest/v1/studygrid_changes?select=*&order=change_id&limit=1000&user_id=eq."+link.child+cursor))
    for(i in 0 until page.length())events.put(page.getJSONObject(i))
    if(page.length()<1000)break;cursor="&change_id=gt."+page.getJSONObject(page.length()-1).getString("change_id")}
   var presence:JSONObject?=null;var at=""
   for(i in 0 until events.length()){val e=events.getJSONObject(i);if(e.optString("kind")=="workbook"&&e.optString("entity_id")=="focus-presence"&&e.optString("modified_at")>at){at=e.optString("modified_at");presence=e.optJSONObject("payload")}}
   children=children+(link.child to parse(link,sync.reconcileEvents(events),presence))
  }
 }
 private fun parse(link:GuardianLink,d:JSONObject,presence:JSONObject?):ChildView{
  val s=d.getJSONArray("subjects");val subjects=(0 until s.length()).map{s.getJSONObject(it).let{x->Subject(x.getString("id"),x.getString("name"),x.getString("color"),x.optBoolean("archived"))}}
  val r=d.getJSONArray("manualRecords");val cells=(0 until r.length()).map{r.getJSONObject(it)}.associate{c->key(c.getString("day"),c.getInt("slot")) to Cell(c.getString("day"),c.getInt("slot"),if(c.isNull("subject"))null else c.getString("subject"),c.optLong("updatedAt"))}
  val ss=d.getJSONArray("sessions");val sessions=(0 until ss.length()).map{ss.getJSONObject(it).let{x->val sp=x.getJSONArray("spans");Session(x.getString("id"),x.getString("subject"),if(x.isNull("plan"))null else x.getString("plan"),(0 until sp.length()).map{n->sp.getJSONArray(n).let{a->Span(a.getLong(0),a.getLong(1))}})}}
  val p=d.getJSONArray("plans");val plans=(0 until p.length()).mapNotNull{runCatching{p.getJSONObject(it).let{x->Plan(x.getString("id"),x.getString("title"),x.getString("subject"),LocalDate.parse(x.getString("day")),x.getInt("estimate"),x.optLong("actualSeconds"),x.optBoolean("done"),x.optInt("progress"),x.optInt("target"),null,x.optString("startTime").ifBlank{null})}}.getOrNull()}
  val g=d.optJSONObject("goals")?:JSONObject()
  return ChildView(link,GridState(subjects,cells).project(sessions),plans,g.keys().asSequence().associateWith{g.optInt(it)},presence,sessions.maxOfOrNull{s->s.spans.maxOfOrNull{it.start+it.ms}?:0L}?:0L)
 }
}

private fun qr(text:String):Bitmap{
 val m=QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,480,480)
 return Bitmap.createBitmap(m.width,m.height,Bitmap.Config.RGB_565).apply{for(x in 0 until width)for(y in 0 until height)setPixel(x,y,if(m[x,y])0xFF0B0A12.toInt() else 0xFFFFFFFF.toInt())}
}
private fun codeOf(text:String)=Regex("guardian=(\\d{6})").find(text)?.groupValues?.get(1)?:text.filter(Char::isDigit).takeIf{it.length==6}

/** Settings sheet: add a child (parent side) and connect a guardian (child side). */
@Composable internal fun GuardianSettings(activity:Activity,g:Guardians,inviteOnly:Boolean=false){
 val scope=rememberCoroutineScope()
 var message by remember{mutableStateOf("")};var code by remember{mutableStateOf("")};var asking by remember{mutableStateOf<Pair<String,String>?>(null)}
 var own by remember{mutableStateOf<Pair<String,Long>?>(null)};var now by remember{mutableLongStateOf(System.currentTimeMillis())}
 LaunchedEffect(Unit){runCatching{g.refresh()}}
 LaunchedEffect(own){val o=own?:return@LaunchedEffect;val before=g.childLinks.size
  while(System.currentTimeMillis()<o.second){delay(1000);now=System.currentTimeMillis();if(now/1000%4==0L){runCatching{g.refresh()};if(g.childLinks.size>before){message=g.childLinks.last().childName+" 님이 자녀로 연결됐어요.";own=null;return@LaunchedEffect}}}
  own=null}
 fun check(value:String){val c=codeOf(value);if(c==null){message="6자리 코드를 확인해 주세요.";return}
  scope.launch{runCatching{g.preview(c)}.onSuccess{asking=it;code=c;message=""}.onFailure{message=if(it.message=="self")"내가 만든 코드예요. 자녀 기기에서 입력해 주세요." else "코드가 만료됐거나 올바르지 않아요."}}}
 if(g.me==null){Text("Google로 로그인하면 보호자·자녀를 연결할 수 있어요.",color=muted);return}
 if(message.isNotEmpty())Text(message,color=violetInk,fontSize=14.sp)
 SectionTitle("자녀 추가")
 Text("자녀를 추가하면 이 계정은 부모 모드로 바뀌어, 홈에서 자녀의 공부 상태와 통계를 보여줘요. 자녀 기록은 보기만 할 수 있어요.",color=muted,fontSize=14.sp)
 val o=own
 if(o!=null)Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
  val bitmap=remember(o.first){qr("https://stdgrid.vercel.app/?guardian="+o.first).asImageBitmap()}
  Image(bitmap,"자녀 연결 QR",Modifier.size(220.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp))
  Text(o.first.take(3)+" "+o.first.drop(3),fontSize=34.sp,fontWeight=FontWeight.Light,letterSpacing=6.sp,color=ink)
  val left=((o.second-now)/1000).coerceAtLeast(0)
  Text("%d:%02d 후 만료 · 한 번만 쓸 수 있어요".format(left/60,left%60),fontSize=13.sp,color=muted)
  Text("자녀 기기 StudyGrid 설정 → 보호자 연결에서 QR을 찍거나 코드를 입력해요.",fontSize=13.sp,color=muted,textAlign=TextAlign.Center)
  TextButton(onClick={own=null}){Text("닫기")}
 } else GlassButton("＋ 자녀 추가",tinted=true){scope.launch{runCatching{g.invite()}.onSuccess{own=it;now=System.currentTimeMillis()}.onFailure{message="코드를 만들지 못했어요. 잠시 후 다시 시도해 주세요."}}}
 g.childLinks.forEach{l->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(l.childName.ifBlank{"자녀"},fontWeight=FontWeight.SemiBold);Text("자녀",fontSize=12.sp,color=muted)};TextButton(onClick={scope.launch{runCatching{g.unlink(l)}}}){Text("해제")}}}
 if(inviteOnly)return
 HorizontalDivider()
 SectionTitle("보호자 연결")
 val a=asking
 if(a!=null){
  Text(a.first.ifBlank{"보호자"}+"  "+a.second,fontWeight=FontWeight.SemiBold,color=ink)
  Text("이 계정이 내 공부 상태, 오늘·주간 공부 시간과 목표, 계획 완료 여부와 기록을 볼 수 있게 돼요. 카메라·소리·음악·캘린더 일정·설정은 보이지 않아요.",fontSize=14.sp,color=muted)
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){GlassButton("거절"){asking=null;code=""};GlassButton("연결하기",tinted=true){scope.launch{runCatching{g.accept(code)}.onSuccess{asking=null;code="";message="보호자와 연결됐어요."}.onFailure{message="연결하지 못했어요. 코드가 만료됐을 수 있어요."}}}}
 }else{
  OutlinedTextField(code,{code=it.take(7)},Modifier.fillMaxWidth(),label={Text("6자리 코드")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
   GlassButton("확인"){check(code)}
   GlassButton("QR 찍기"){GmsBarcodeScanning.getClient(activity).startScan().addOnSuccessListener{b->check(b.rawValue.orEmpty())}.addOnFailureListener{message="QR을 읽지 못했어요. 코드를 입력해 주세요."}}
  }
 }
 g.guardianLinks.forEach{l->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(l.guardianName.ifBlank{"보호자"},fontWeight=FontWeight.SemiBold);Text("보호자 · 내 기록을 볼 수 있어요",fontSize=12.sp,color=muted)};TextButton(onClick={scope.launch{runCatching{g.unlink(l)}}}){Text("해제")}}}
}

private fun clock(ms:Long)=Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().let{"%02d:%02d".format(it.hour,it.minute)}

/** Parent-mode home: each child's live status and today; tapping opens a read-only detail. */
@Composable internal fun ParentHome(g:Guardians,now:Long,live:(GuardianLink,String)->Unit){
 var open by remember{mutableStateOf<String?>(null)}
 val today=LocalDate.now().toString()
 val sel=open?.let{g.children[it]}
 if(sel!=null){
  val running=sel.presence?.takeIf{it.optString("state")=="running"&&now-it.optLong("at")<12*3_600_000}
  // Like the child's own screen, today's total includes the session running now.
  val ms=sel.grid.millis(today).plusSpan(running?.optString("subject"),LocalDate.now(),running?.optLong("start")?:0L,if(running!=null)now/60000*60000 else 0L);val total=ms.values.sum()/60000;val goal=sel.goals.values.sum()
  val name={id:String?->sel.grid.subjects.find{it.id==id}?.name?:"공부"}
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   TextButton(onClick={open=null}){Text("‹ 자녀 목록")}
   GlassButton("LIVE로 확인",tinted=true){live(sel.link,(if(running!=null)name(running.optString("subject"))+" 집중 중 · "+hm((now-running.optLong("start"))/60000)+" 째 · " else "")+"오늘 "+hm(total))}
  }
  Glass{
   Text(sel.link.childName.ifBlank{"자녀"},fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=violetInk)
   Text(if(running!=null)name(running.optString("subject"))+" 집중 중" else "지금은 쉬는 중",fontSize=22.sp,fontWeight=FontWeight.Bold,color=ink)
   Text(if(running!=null)clock(running.optLong("start"))+"부터 · "+hm((now-running.optLong("start"))/60000)+" 째" else if(sel.last>0)"마지막 공부 "+clock(sel.last) else "아직 기록이 없어요",color=muted)
   Text("오늘 "+hm(total)+(if(goal>0)" · 목표 ${hm(goal.toLong())} 중 ${total*100/goal}%" else ""),fontWeight=FontWeight.SemiBold,color=ink)
  }
  Glass{
   Text("오늘 할 일",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   val plans=sel.plans.filter{it.day.toString()==today}.sortedBy{it.startTime?:"99"}
   if(plans.isEmpty())Text("오늘 계획이 없어요",color=muted)
   plans.forEach{p->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Text(p.startTime?:"–",Modifier.width(44.dp),color=muted,fontSize=13.sp);Text(if(p.done)"✓" else "○",color=if(p.done)Color(0xFF4ADE80) else muted);Column(Modifier.weight(1f)){Text(p.title,color=ink,fontWeight=FontWeight.SemiBold);Text(name(p.subject)+" · ${p.estimate}분",fontSize=12.sp,color=muted)}}}
  }
  Glass{
   val ahead=sel.plans.filter{it.day>LocalDate.now()}.sortedWith(compareBy({it.day},{it.startTime?:"99"}))
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("앞으로의 계획",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2);if(ahead.isNotEmpty())Text("${ahead.size}개",fontSize=13.sp,color=muted)}
   if(ahead.isEmpty())Text("예정된 계획이 없어요",color=muted)
   ahead.groupBy{it.day}.forEach{(day,list)->
    val n=java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(),day)
    Text("${day.monthValue}월 ${day.dayOfMonth}일 ${"월화수목금토일"[day.dayOfWeek.value-1]}요일"+(if(n==1L)" · 내일" else if(n<=7)" · ${n}일 뒤" else ""),fontSize=13.sp,fontWeight=FontWeight.SemiBold,color=violetInk,modifier=Modifier.padding(top=6.dp))
    list.forEach{p->val s=sel.grid.subjects.find{it.id==p.subject}
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){Text(p.startTime?:"–",Modifier.width(44.dp),color=muted,fontSize=13.sp);Box(Modifier.size(8.dp).clip(CircleShape).background(s?.let{color(it.color)}?:muted));Column(Modifier.weight(1f)){Text(p.title,color=ink,maxLines=2);Text((s?.name?:"공부")+" · "+hm(p.estimate.toLong()),fontSize=12.sp,color=muted)}}}
   }
  }
  Glass{
   Text("과목별 목표",fontSize=15.sp,fontWeight=FontWeight.SemiBold,color=ink2)
   sel.grid.subjects.filter{(sel.goals[it.id]?:0)>0}.forEach{s->val done=(ms[s.id]?:0L)/60000;val target=sel.goals[s.id]!!.toLong()
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(s.name,fontWeight=FontWeight.SemiBold);Text(hm(done)+" / "+hm(target),fontSize=13.sp,color=if(done>=target)Color(0xFF4ADE80) else muted)}
    LinearProgressIndicator(progress={(done.toFloat()/target).coerceIn(0f,1f)},Modifier.fillMaxWidth(),color=color(s.color),trackColor=Color.White.copy(.08f))}
   if(sel.goals.values.none{it>0})Text("과목별 목표가 없어요",color=muted)
  }
  return
 }
 if(g.childLinks.isEmpty())return
 g.childLinks.forEach{link->
  val c=g.children[link.child]
  Glass{
   Row(Modifier.fillMaxWidth().clickable(role=Role.Button,enabled=c!=null){open=link.child}.semantics{contentDescription=link.childName+" 자세히"},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Box(Modifier.size(44.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(violet,Color(0xFF4C1D95)))),contentAlignment=Alignment.Center){Text(link.childName.take(1).ifBlank{"자"},fontWeight=FontWeight.Bold,color=Color.White)}
    Column(Modifier.weight(1f)){
     Text(link.childName.ifBlank{"자녀"},fontSize=17.sp,fontWeight=FontWeight.Bold,color=ink)
     val running=c?.presence?.takeIf{it.optString("state")=="running"&&now-it.optLong("at")<12*3_600_000}
     Text(when{c==null->"불러오는 중";running!=null->"● "+(c.grid.subjects.find{it.id==running.optString("subject")}?.name?:"공부")+" 집중 중 · "+clock(running.optLong("start"))+"부터";c.last>0->"마지막 공부 "+hm((now-c.last)/60000)+" 전";else->"아직 기록이 없어요"},fontSize=13.sp,color=if(running!=null)Color(0xFF4ADE80) else muted)
    }
    Text("›",fontSize=22.sp,color=faint)
   }
   if(c!=null){val today2=LocalDate.now().toString();val live=c.presence?.takeIf{it.optString("state")=="running"&&now-it.optLong("at")<12*3_600_000};val total=c.grid.millis(today2).plusSpan(live?.optString("subject"),LocalDate.now(),live?.optLong("start")?:0L,if(live!=null)now/60000*60000 else 0L).values.sum()/60000;val goal=c.goals.values.sum();val plans=c.plans.filter{it.day.toString()==today2}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
     listOf("오늘" to hm(total),"목표" to (if(goal>0)"${total*100/goal}%" else "–"),"계획" to "${plans.count{it.done}} / ${plans.size}").forEach{(k,v)->
      Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.05f)).border(1.dp,Color.White.copy(.08f),RoundedCornerShape(16.dp)).padding(horizontal=12.dp,vertical=10.dp)){Text(k,fontSize=12.sp,color=muted);Text(v,fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=ink)}}
    }
    GlassButton("LIVE로 확인",Modifier.fillMaxWidth(),tinted=true){live(link,"오늘 "+hm(total))}}
  }
 }
 Text("자녀 기록은 보기만 할 수 있어요 · 자녀 추가와 해제는 설정에서",fontSize=13.sp,color=muted,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center)
}
