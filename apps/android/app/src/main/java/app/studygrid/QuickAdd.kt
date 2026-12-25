package app.studygrid

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal data class QuickItem(val title:String,val subject:String?,val day:LocalDate,val startTime:String,val estimate:Int,val target:Int)

/**
 * One line → plans, read by the plan-parse Edge Function (the same rules as the web app; the free AI model only
 * when the rules can't tell the subject and the user is signed in). Signed out still works, rules only.
 */
internal object QuickAddApi{
 private val http=okhttp3.OkHttpClient.Builder().callTimeout(25,java.util.concurrent.TimeUnit.SECONDS).build()
 suspend fun read(context:android.content.Context,text:String,subjects:List<Subject>,day:LocalDate):Pair<List<QuickItem>,Boolean>{
  val bearer=runCatching{GoogleSession(context.applicationContext).fresh()}.getOrNull()
  val now=java.time.LocalTime.now()
  val body=JSONObject().put("text",text).put("today",LocalDate.now().toString()).put("day",day.toString()).put("now",now.hour*60+now.minute)
   .put("subjects",JSONArray(subjects.filterNot{it.archived}.map{JSONObject().put("id",it.id).put("name",it.name)}))
  return withContext(Dispatchers.IO){
   val req=okhttp3.Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/functions/v1/plan-parse")
    .header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).apply{if(bearer!=null)header("Authorization","Bearer $bearer")}
    .post(body.toString().toRequestBody("application/json".toMediaType())).build()
   http.newCall(req).execute().use{res->
    val json=JSONObject(res.body?.string().orEmpty().ifBlank{"{}"});if(!res.isSuccessful)error(json.optString("error","HTTP "+res.code))
    val items=json.optJSONArray("items")?:JSONArray()
    (0 until items.length()).mapNotNull{i->runCatching{items.getJSONObject(i).let{o->
     QuickItem(o.getString("title"),o.optString("subject").takeIf{s->s.isNotBlank()&&s!="null"&&subjects.any{it.id==s}},LocalDate.parse(o.getString("day")),
      o.optString("startTime"),o.optInt("estimate",30).coerceIn(1,1440),o.optInt("target",0).coerceIn(0,100000))}}.getOrNull()} to (json.optString("via")=="ai")
   }
  }
 }
}

@Composable internal fun QuickAddBox(vm:GridViewModel,day:LocalDate){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var text by remember{mutableStateOf("")}
 var items by remember{mutableStateOf<List<QuickItem>?>(null)}
 var busy by remember{mutableStateOf(false)}
 var ai by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf("")}
 val subjects=vm.grid.subjects.filterNot{it.archived}
 Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   StudyInput(text,{text=it.take(300);items=null;error=""},Modifier.weight(1f),label={Text("한 줄로 추가 · 예: 내일 7시 수학 2시간")},singleLine=true)
   GlassButton(if(busy)"읽는 중" else "읽기",tinted=true){
    if(busy||text.isBlank())return@GlassButton
    busy=true;error=""
    scope.launch{try{val (list,viaAi)=QuickAddApi.read(context,text,subjects,day);items=list;ai=viaAi}
     catch(e:Exception){error="읽지 못했어요. 인터넷 연결을 확인하거나 ‘계획 추가’로 직접 넣어 주세요."}finally{busy=false}}
   }
  }
  if(error.isNotEmpty())Text(error,color=muted,fontSize=13.sp)
  items?.let{list->
   if(list.isEmpty())Text("계획으로 읽을 내용이 없어요. 과목이나 할 일을 넣어 주세요.",color=muted,fontSize=13.sp)
   list.forEachIndexed{i,p->
    Column(Modifier.fillMaxWidth().liquidGlass(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
     Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
      StudyInput(p.title,{v->items=list.mapIndexed{j,x->if(j==i)x.copy(title=v.take(100)) else x}},Modifier.weight(1f),label={Text("할 일")},singleLine=true)
      TextButton(onClick={items=list.filterIndexed{j,_->j!=i}}){Text("빼기",color=danger)}
     }
     Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
      subjects.forEach{s->FilterChip(p.subject==s.id,{items=list.mapIndexed{j,x->if(j==i)x.copy(subject=s.id) else x}},{Text(s.name)})}
     }
     Text(listOf(p.day.format(java.time.format.DateTimeFormatter.ofPattern("M/d (E)",java.util.Locale.KOREAN)),p.startTime,"${p.estimate}분",if(p.target>0)"${p.target}개" else "")
      .filter{it.isNotBlank()}.joinToString(" · ")+if(p.subject==null)" · 과목을 골라 주세요" else "",color=if(p.subject==null)accent else muted,fontSize=13.sp)
    }
   }
   if(list.isNotEmpty())Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
    Text(if(ai)"AI가 읽었어요 · 틀리면 고쳐요" else "날짜·시간·과목을 확인해요",color=muted,fontSize=12.sp,modifier=Modifier.weight(1f))
    TextButton(onClick={items=null}){Text("취소")}
    val ready=list.all{it.subject!=null&&it.title.isNotBlank()}
    Button(enabled=ready,onClick={
     list.forEach{p->vm.updatePlan(newPlan(p.title,p.subject!!,p.day,p.estimate,p.target).copy(startTime=p.startTime.ifBlank{null}))}
     items=null;text=""
    }){Text("${list.size}개 추가")}
   }
  }
 }
}

/** Testers' notes → the feedback table (insert-only through the API). Works signed out too. */
@Composable internal fun FeedbackForm(){
 val context=LocalContext.current;val scope=rememberCoroutineScope()
 var text by remember{mutableStateOf("")}
 var state by remember{mutableStateOf("")}
 Text("불편한 점, 버그, 있었으면 하는 기능을 적어 주세요. 개발자에게 바로 전달돼요.",color=muted,fontSize=14.sp)
 StudyInput(text,{text=it.take(2000);state=""},label={Text("의견")},singleLine=false)
 Button(enabled=text.isNotBlank()&&state!="보내는 중…",onClick={
  state="보내는 중…"
  scope.launch{state=runCatching{
   val bearer=runCatching{GoogleSession(context.applicationContext).fresh()}.getOrNull()
   val body=JSONObject().put("message",text.trim()).put("platform","android").put("version",BuildConfig.VERSION_NAME).toString()
   withContext(Dispatchers.IO){okhttp3.OkHttpClient().newCall(okhttp3.Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/rest/v1/feedback")
    .header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).apply{if(bearer!=null)header("Authorization","Bearer $bearer")}.header("Prefer","return=minimal")
    .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use{if(!it.isSuccessful)error("HTTP "+it.code)}}
   text="";"고마워요! 잘 받았어요."
  }.getOrElse{"보내지 못했어요. 인터넷 연결을 확인해 주세요."}}
 }){Text("의견 보내기")}
 if(state.isNotEmpty()&&state!="보내는 중…")Text(state,color=muted,fontSize=13.sp)
}
