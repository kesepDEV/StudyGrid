package app.studygrid

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class FocusPhase { Idle, Running, Paused, Finishing, Completed, RecoveryRequired }
class GridViewModel(app:Application):AndroidViewModel(app) {
 private val repo=Repository(app)
 var grid by mutableStateOf(repo.load());private set
 private val db=SessionDatabase(app)
 private val owner get()=repo.user?:"guest"
 var phase by mutableStateOf(FocusPhase.Idle);private set
 private val boot get()=android.provider.Settings.Global.getInt(getApplication<Application>().contentResolver,"boot_count",-1)
 private fun restore():Running?{
  repo.timer()?.let{db.put(owner,it.copy(id="legacy-"+it.start),false);repo.saveTimer(null)}
  val original=db.rows(owner,false).firstOrNull()
  val restored=original?.let {
   val ctx=getApplication<Application>()
   val stoppedAt=if(!it.paused && android.os.Build.VERSION.SDK_INT>=30)runCatching {
    ctx.getSystemService(android.app.ActivityManager::class.java)
     .getHistoricalProcessExitReasons(ctx.packageName,0,8)
     .firstOrNull { exit -> exit.processName==ctx.packageName && exit.reason==android.app.ApplicationExitInfo.REASON_USER_REQUESTED }?.timestamp
   }.getOrNull() else null
   it.recover(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot,stoppedAt)
  }
  if(restored!=null && restored!=original)db.put(owner,restored,false)
  phase=when{restored==null->FocusPhase.Idle;restored.anchor==RECOVERY_ANCHOR->FocusPhase.RecoveryRequired;restored.paused->FocusPhase.Paused;else->FocusPhase.Running}
  return restored
 }
 private fun sessions()=db.rows(owner,true).map{Session(it.id,it.subject,it.planId,it.parts)}
 private var history by mutableStateOf(sessions())
 internal val recordedSessions:List<Session> get()=history
 val display by derivedStateOf {grid.project(history)}
 fun planSeconds(p:Plan)=p.actualSeconds+history.filter{it.plan==p.id}.sumOf{it.ms}/1000
 /** Today's milliseconds per subject including the running session (its finished parts and the open span). */
 fun todayMillis(wall:Long=System.currentTimeMillis()):Map<String,Long>{
  val day=java.time.LocalDate.now();var m=display.millis(day.toString());val r=running?:return m
  r.parts.forEach{m=m.plusSpan(r.subject,day,it.start,it.start+it.ms)}
  val open=r.openMs(wall,android.os.SystemClock.elapsedRealtime(),boot)
  return m.plusSpan(r.subject,day,wall-open,wall)
 }
 fun elapsed(r:Running)=r.parts.sumOf{it.ms}+r.openMs(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot)
 var failure by mutableStateOf("");private set
 private var pending:Pair<Running,Boolean>?=null
 private fun persist(r:Running,closed:Boolean){pending=r to closed
  if(closed)phase=FocusPhase.Finishing
  try{db.put(owner,r,closed);if(closed)history=sessions();running=if(closed)null else r;phase=when{closed->FocusPhase.Completed;r.paused->FocusPhase.Paused;else->FocusPhase.Running};failure="";pending=null;refreshNotification()}
  catch(e:Exception){phase=FocusPhase.RecoveryRequired;failure="타이머 저장 실패 · 다시 시도해 주세요"}
 }
 fun retry(){pending?.let{persist(it.first,it.second)}}
 fun pauseResume(){running?.let{persist(it.flip(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot),false)}}
 /** When the person asked to stop a timer that had run for hours; null while nothing is being decided. */
 var endingAt by mutableStateOf<Long?>(null);private set
 fun askEnd(){if(running!=null)endingAt=System.currentTimeMillis()}
 fun cancelEnding(){endingAt=null}
 fun forgotten(now:Long=System.currentTimeMillis()):Boolean{val r=running?:return false;return !r.paused&&now-r.start>=LONG_RUN}
 /** Ending by hand: a timer left running for hours asks when the studying really stopped. */
 fun stop(){if(forgotten())askEnd() else toggle(null)}
 /** Ends the running session at [end], dropping whatever was counted after it. */
 fun finishAt(end:Long){val r=running?:return;endingAt=null
  persist(r.copy(parts=r.finish(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot).spans.trimTo(end),paused=true),true)}
 /** "아직 공부 중": closes the long stretch and opens a new one, so the question comes back only after another long run. */
 fun stillHere(){val r=running?:return;if(r.paused)return
  val wall=System.currentTimeMillis();val tick=android.os.SystemClock.elapsedRealtime();persist(r.flip(wall,tick,boot).flip(wall,tick,boot),false)}
 /** Moves the end of a saved session earlier. */
 fun trimSession(id:String,end:Long){val s=history.find{it.id==id}?:return
  val spans=s.spans.trimTo(end);if(busy||spans.isEmpty())return
  db.replaceSpans(owner,id,spans);history=sessions();TodayGlance.soon(getApplication(),this)}
 private fun begin(subject:String,plan:String?){persist(Running(System.currentTimeMillis(),subject,plan,anchor=android.os.SystemClock.elapsedRealtime(),epoch=boot),false)}
 var serviceIssue by mutableStateOf("");private set
 fun refreshNotification(){
  val ctx=getApplication<Application>();val command=android.content.Intent(ctx,FocusService::class.java)
  try{if(running==null || running?.anchor==RECOVERY_ANCHOR)ctx.stopService(command) else ctx.startForegroundService(command);serviceIssue=""}
  catch(e:RuntimeException){serviceIssue="진행 중 알림을 시작하지 못했어요. 앱에서 다시 시도해 주세요."}
  TodayGlance.soon(ctx,this)
 }
 var running by mutableStateOf(restore());private set
 var user by mutableStateOf(repo.user);private set
 var message by mutableStateOf("기기에 저장");private set
 var busy by mutableStateOf(false);private set
 var plans by mutableStateOf<List<Plan>>(emptyList()); private set
 var goals by mutableStateOf<Map<String,Int>>(emptyMap()); private set
 var brightness by mutableStateOf(30); private set
 var visible by mutableStateOf(defaultVisibility()); private set
 private fun defaultVisibility() = ambientItems.keys.associateWith { true }
 internal var calendarLinks by mutableStateOf(org.json.JSONArray());private set
 private fun loadPlanner() {
  val root = runCatching { PlannerStorage(getApplication(), user).read() }.getOrElse { org.json.JSONObject() }
  calendarLinks=root.optJSONArray("calendarLinks")?:org.json.JSONArray()
  val rows = root.optJSONArray("plans") ?: org.json.JSONArray()
  plans = (0 until rows.length()).mapNotNull { index -> runCatching {
   val p = rows.getJSONObject(index)
   Plan(p.getString("id"), p.getString("title"), p.getString("subject"), java.time.LocalDate.parse(p.getString("day")),
    p.getInt("estimate"), p.optLong("actualSeconds"), p.optBoolean("done"), p.optInt("progress"),
    p.optInt("target"), p.optString("carriedFrom").takeIf { it.isNotBlank() }?.let(java.time.LocalDate::parse),p.optString("startTime").ifBlank{null})
  }.getOrNull() }
  val g = root.optJSONObject("goals") ?: org.json.JSONObject()
  goals = g.keys().asSequence().associateWith { g.optInt(it) }
  // Ambient 밝기·표시 항목은 이 기기에만 저장한다 (웹·아이패드와 따로). 처음엔 기존 값을 이어받는다.
  val local=ambientLocal()
  brightness = if(local.contains("brightness")) local.getInt("brightness",30) else root.optInt("brightness", 30)
  val v = local.getString("visible",null)?.let{runCatching{org.json.JSONObject(it)}.getOrNull()} ?: root.optJSONObject("visible")
  visible = defaultVisibility().mapValues { (key, default) -> v?.optBoolean(key, default) ?: default }
 }
 private fun plannerJson():org.json.JSONObject {
  val rows = org.json.JSONArray()
  plans.forEach { p -> rows.put(org.json.JSONObject().put("id",p.id).put("title",p.title)
   .put("subject",p.subject).put("day",p.day.toString()).put("estimate",p.estimate)
   .put("actualSeconds",p.actualSeconds).put("done",p.done).put("progress",p.progress).put("target",p.target)
   .put("carriedFrom",p.carriedFrom?.toString()).put("startTime",p.startTime)) }
  return org.json.JSONObject().put("plans",rows)
   .put("goals",org.json.JSONObject(goals)).put("brightness",brightness).put("visible",org.json.JSONObject(visible)).put("calendarLinks",calendarLinks)
 }
 private fun savePlanner(){PlannerStorage(getApplication(),user).save(plannerJson());TodayGlance.soon(getApplication(),this)}
 internal fun selectGoogle(id:String?){
  if(user==id)return
  check(running==null&&!busy&&pending==null)
  val prefs=getApplication<android.app.Application>().getSharedPreferences("sync-owners",0)
  val seed=if(user==null&&id!=null&&!prefs.contains("guestOwner"))backup().getJSONObject("data") else null
  repo.selectOwner(id);user=id;grid=repo.load();history=sessions();loadPlanner();running=restore()
  if(seed!=null&&running==null&&history.isEmpty()&&grid.cells.isEmpty()&&plans.isEmpty()){restoreBackup(seed);prefs.edit().putString("guestOwner",id).commit()}
 }
 internal fun backup():org.json.JSONObject{
  val p=plannerJson()
  val subjects=org.json.JSONArray(grid.subjects.map{org.json.JSONObject().put("id",it.id).put("name",it.name).put("color",it.color).put("archived",it.archived)})
  val cells=org.json.JSONArray(grid.cells.values.map{org.json.JSONObject().put("day",it.day).put("slot",it.slot).put("subject",it.subject?:org.json.JSONObject.NULL).put("updatedAt",it.updatedAt)})
  val sessions=org.json.JSONArray(history.map{org.json.JSONObject().put("id",it.id).put("subject",it.subject).put("plan",it.plan?:org.json.JSONObject.NULL).put("spans",org.json.JSONArray(it.spans.map{s->org.json.JSONArray().put(s.start).put(s.ms)}))})
  val data=org.json.JSONObject().put("subjects",subjects).put("manualRecords",cells).put("sessions",sessions).put("plans",p.getJSONArray("plans")).put("goals",p.getJSONObject("goals")).put("calendarLinks",calendarLinks).put("settings",org.json.JSONObject().put("brightness",brightness).put("visible",org.json.JSONObject(visible)))
  return org.json.JSONObject().put("format","studygrid-backup").put("schemaVersion",1).put("exportedAt",java.time.Instant.now().toString()).put("sourcePlatform","android").put("data",data)
 }
 internal fun restoreBackup(data:org.json.JSONObject){check(running==null&&!busy&&pending==null);db.restoreAll(owner,data);grid=repo.load();history=sessions();loadPlanner()}
 fun updatePlan(plan:Plan) {
  plans = if(plans.any { it.id == plan.id }) plans.map { if(it.id == plan.id) plan else it } else plans+plan
  savePlanner()
 }
 fun removePlan(id:String){plans=plans.filterNot{it.id==id};savePlanner()}
 fun goal(id:String, minutes:Int) { goals = goals+(id to minutes); savePlanner() }
 fun ambientBrightness(value:Int) { brightness=value; ambientLocal().edit().putInt("brightness",value).apply(); savePlanner() }
 private fun ambientLocal()=getApplication<android.app.Application>().getSharedPreferences("ambient-local",0)
 private val motion=app.getSharedPreferences("ambient-motion",0)
 /** Ambient low-power mode, kept on this device only: once-a-minute redraws, the lowest refresh rate, no drift. */
 var ambientLow by mutableStateOf(motion.getBoolean("low",false));private set
 fun ambientLow(value:Boolean){ambientLow=value;motion.edit().putBoolean("low",value).apply()}
 fun ambientItem(id:String, value:Boolean) { visible=visible+(id to value); ambientLocal().edit().putString("visible",org.json.JSONObject(visible).toString()).apply(); savePlanner() }
 fun startPlan(plan:Plan) {
  if(plan.done || running?.planId==plan.id)return
  switchTo(plan.subject,plan.id)
 }
 /** Another device that is focusing, from the shared presence row; null when none. */
 var remoteFocus by mutableStateOf<RemoteFocus?>(null);internal set
 var handoff by mutableStateOf("");private set
 fun clearHandoff(){handoff=""}
 private fun closeCurrent(){val r=running?:return;val session=r.finish(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot);persist(r.copy(parts=session.spans,paused=true),true)}
 /** Starting another subject or plan ends the current session first: one session at a time, on every device. */
 fun switchTo(subject:String,plan:String?=null){closeCurrent();if(running==null)begin(subject,plan)}
 /** Another device started focusing at [stop]: end this session there, without the time after it. */
 internal fun endAt(stop:Long,by:String){val r=running?:return
  val wall=System.currentTimeMillis();val spans=r.finish(wall,android.os.SystemClock.elapsedRealtime(),boot).spans.mapNotNull{s->if(s.start>=stop)null else Span(s.start,minOf(s.ms,stop-s.start))}
  persist(r.copy(parts=spans,paused=true),true)
  val name=grid.subjects.find{it.id==r.subject}?.name?:"공부";val other=grid.subjects.find{it.id==by}?.name?:"공부"
  handoff="다른 기기에서 $other 집중을 시작해 이 기기의 $name 집중을 "+java.time.Instant.ofEpochMilli(stop).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)+"에 종료했어요."
 }
 val configured get()=repo.configured
 init {loadPlanner()}
 private fun update(value:GridState){grid=value;repo.save(value);TodayGlance.soon(getApplication(),this)}
 fun paint(day:String,slot:Int,subject:String?){update(grid.paint(day,slot,subject))}
 /** Deletes a finished session and the erasures made over it afterwards, so other sessions in that time show again. */
 fun deleteSession(id:String){
  val target=history.find{it.id==id}?:return
  if(running?.id==id||busy)return
  db.removeClosed(owner,id);history=sessions()
  val zone=java.time.ZoneId.systemDefault();val cleared=grid.cells.toMutableMap()
  target.spans.forEach{span->var t=span.start-span.start%300000;while(t<span.start+span.ms){val local=java.time.Instant.ofEpochMilli(t).atZone(zone);val k=key(local.toLocalDate().toString(),local.hour*12+local.minute/5);val c=cleared[k];if(c!=null&&c.subject==null&&c.updatedAt>=span.start)cleared.remove(k);t+=300000}}
  if(cleared.size!=grid.cells.size)update(grid.copy(cells=cleared))
 }
 val dailyTarget:Int get()=grid.subjects.filterNot{it.archived}.sumOf{goals[it.id]?:0}
 fun storeSubject(previous:Subject?,name:String,tint:String){
  if(name.isBlank())return
  val entry=Subject(previous?.id?:UUID.randomUUID().toString(),name.trim().take(40),tint,previous?.archived?:false)
  update(grid.copy(subjects=if(previous==null)grid.subjects+entry else grid.subjects.map{if(it.id==entry.id)entry else it}))

 }
 fun swap(first:Subject,second:Subject){
  update(grid.copy(subjects=grid.subjects.map{when(it.id){first.id->second;second.id->first;else->it}}))
 }
 fun toggle(subject:String?){endingAt=null;val r=running
  if(r!=null){val session=r.finish(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),boot);persist(r.copy(parts=session.spans,paused=true),true)}
  else if(subject!=null)begin(subject,null) else message="과목을 선택해 주세요."
 }
 override fun onCleared(){db.close();super.onCleared()}
 fun login(email:String,password:String,signup:Boolean){if(busy || running!=null){message="집중을 종료한 뒤 계정을 변경해 주세요";return};busy=true;viewModelScope.launch {try{val logged=repo.login(email,password,signup);if(logged){user=repo.user;grid=repo.load();history=sessions();running=restore();pending=null;failure="";loadPlanner();message="로그인 완료"}else message="인증 메일을 확인해 주세요."}catch(e:Exception){message=e.message?:"로그인 실패"}finally{busy=false}}}
 fun logout(){if(busy || running!=null){message="집중을 종료한 뒤 계정을 변경해 주세요";return};repo.logout();user=null;grid=repo.load();history=sessions();running=restore();pending=null;failure="";loadPlanner();message="기기에 저장"}
 fun sync(){if(user==null||busy)return;busy=true;viewModelScope.launch {try{val remote=repo.sync(grid);update(grid.merge(remote));message="동기화 완료"}catch(e:Exception){message="동기화 대기: ${e.message}"}finally{busy=false}}}
}
