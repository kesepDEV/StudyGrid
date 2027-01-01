package app.studygrid

import android.app.Activity
import android.webkit.WebView
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import kotlin.coroutines.resume

internal class DeviceSync(val activity:Activity,val vm:GridViewModel,val google:GoogleSession){
 private val prefs=activity.getSharedPreferences("studygrid-sync",0)
 private val engine=WebView(activity).apply{settings.javaScriptEnabled=true;settings.blockNetworkLoads=true;settings.allowFileAccess=false;settings.allowContentAccess=false}
 private val script=activity.assets.open("sync.js").bufferedReader().use{it.readText()}
 private val http=OkHttpClient()
 /** Newest change id, and when everything was last read, after a complete sync of this account. */
 private var seen:Triple<String,String,Long>?=null
 private val wake=Channel<Unit>(Channel.CONFLATED)
 var status by mutableStateOf("기기에 저장");private set
 private val device=prefs.getString("device",null)?:java.util.UUID.randomUUID().toString().also{prefs.edit().putString("device",it).apply()}
 fun retry(){wake.trySend(Unit)}
 fun close(){engine.destroy();wake.close()}
 private suspend fun eval(expr:String):JSONObject{
  val raw=suspendCancellableCoroutine<String>{c->engine.evaluateJavascript("JSON.stringify((function(){"+script+";return "+expr+"})())"){if(c.isActive)c.resume(it)}}
  return JSONObject(JSONTokener(raw).nextValue() as String)
 }
 /** A read-only rebuild of another account's data (a guardian's linked child) from its change log. */
 internal suspend fun reconcileEvents(events:JSONArray):JSONObject=
  eval("reconcile({subjects:[],plans:[],goals:{},sessions:[],manualRecords:[],calendarLinks:[],settings:{}},"+events+").data")
 private suspend fun request(token:String,query:String,body:JSONArray?=null)=withContext(Dispatchers.IO){
  val r=Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/rest/v1/studygrid_changes?"+query)
   .header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).header("Authorization","Bearer "+token)
  if(body!=null)r.header("Prefer","resolution=ignore-duplicates,return=minimal").post(body.toString().toRequestBody("application/json".toMediaType()))
  http.newCall(r.build()).execute().use{check(it.isSuccessful){"Supabase "+it.code};it.body?.string().orEmpty()}
 }
 suspend fun loop()=coroutineScope{
  try{google.restore()}catch(e:CancellationException){throw e}catch(e:Exception){status="계정 확인 대기"}
  // Starting or stopping a timer tells the other devices right away instead of at the next poll.
  launch{snapshotFlow{vm.running?.id}.collect{wake.trySend(Unit)}}
  while(isActive){
   try{if(activity.hasWindowFocus())cycle()}catch(e:CancellationException){throw e}catch(e:java.io.IOException){status="오프라인 · 재연결 대기"}catch(e:Exception){status="동기화 오류 · "+e.message}
   withTimeoutOrNull(8000){wake.receive()}
  }
 }
 private suspend fun cycle(){
  val id=google.user?.optString("id")
  if(vm.busy)return
  if(id!=null&&vm.user==id)google.saved()?.takeIf{it.optLong("expires_at")>System.currentTimeMillis()/1000+60}?.let{
   try{presence(id,it.getString("access_token"))}catch(e:CancellationException){throw e}catch(e:Exception){}
  }
  if(vm.running!=null)return
  vm.selectGoogle(id)
  if(id==null){status="기기에 저장";return}
  val session=google.saved()?:return
  if(session.optLong("expires_at")<=System.currentTimeMillis()/1000+60){google.fresh();return}
  val token=session.getString("access_token")
  val local=vm.backup().getJSONObject("data").toString()
  val journal=prefs.getString(id,"{}")
  val collected=eval("collect("+local+","+journal+",()=>crypto.randomUUID())".replace("crypto.randomUUID()","'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g,c=>{const n=crypto.getRandomValues(new Uint8Array(1))[0]&15;return(c==='x'?n:(n&3)|8).toString(16)})"))
  check(prefs.edit().putString(id,collected.toString()).commit())
  val pending=collected.getJSONArray("pending")
  for(i in 0 until pending.length() step 100){val batch=JSONArray();for(n in i until minOf(i+100,pending.length()))batch.put(pending.getJSONObject(n));request(token,"on_conflict=user_id,change_id",batch)}
  // Most cycles find nothing new: ask for the newest change only, and read the whole history when it moved
  // (or every ten minutes, in case two devices' writes landed out of order).
  val head=JSONArray(request(token,"select=change_id&user_id=eq."+id+"&order=received_at.desc&limit=1")).optJSONObject(0)?.optString("change_id").orEmpty()
  if(pending.length()==0&&seen?.let{it.first==id&&it.second==head&&System.currentTimeMillis()-it.third<600_000}==true){status="동기화됨";return}
  val events=JSONArray()
  var cursor=""
  while(true){val page=JSONArray(request(token,"select=*&user_id=eq."+id+"&order=change_id&limit=500"+cursor))
   for(i in 0 until page.length())events.put(page.getJSONObject(i))
   if(page.length()<500)break
   cursor="&change_id=gt."+page.getJSONObject(page.length()-1).getString("change_id")
  }
  val result=eval("reconcile("+local+","+events+")")
  if(vm.running!=null||google.user?.optString("id")!=id||vm.user!=id||vm.backup().getJSONObject("data").toString()!=local)return
  val remote=result.getJSONObject("journal")
  if(eval("({different:JSON.stringify(canonical("+collected.getJSONObject("base")+"))!==JSON.stringify(canonical("+remote.getJSONObject("base")+"))})").getBoolean("different")){
   if(vm.running!=null||google.user?.optString("id")!=id||vm.backup().getJSONObject("data").toString()!=local)return
   vm.restoreBackup(result.getJSONObject("data"))
   remote.put("base",eval("flatten("+vm.backup().getJSONObject("data")+")"))
  }
  check(prefs.edit().putString(id,result.getJSONObject("journal").toString()).commit())
  seen=Triple(id,head,System.currentTimeMillis())
  status="동기화됨"
 }
 /**
  * Which device is focusing, shared through studygrid_changes rows of kind "workbook" (ignored by sync.js).
  * The newest row wins; the PWA follows the same rules (apps/web/lib/presence.ts).
  */
 private suspend fun presence(id:String,token:String){
  val rows=JSONArray(request(token,"select=payload&user_id=eq.$id&kind=eq.workbook&entity_id=eq.focus-presence&order=modified_at.desc&limit=1"))
  val p=if(rows.length()>0)rows.getJSONObject(0).optJSONObject("payload") else null
  val r=vm.running;val key=r?.let{device+":"+it.id}
  val otherRunning=p?.optString("state")=="running"&&p.optString("device")!=device
  if(r!=null){
   if(otherRunning&&p!!.optLong("start")>=r.origin){vm.endAt(p.optLong("start"),p.optString("subject"));vm.remoteFocus=RemoteFocus(p.optString("subject"),p.optLong("start"));return}
   if(otherRunning||p?.optString("key")!=key||p?.optString("state")!="running")announce(token,JSONObject().put("state","running").put("key",key).put("subject",r.subject).put("plan",r.planId?:JSONObject.NULL).put("start",r.origin))
   vm.remoteFocus=null
  }else if(otherRunning)vm.remoteFocus=RemoteFocus(p!!.optString("subject"),p.optLong("start",p.optLong("at")))
  else{vm.remoteFocus=null;if(p?.optString("state")=="running")announce(token,JSONObject().put("state","idle").put("key",p.optString("key")))}
 }
 private suspend fun announce(token:String,payload:JSONObject){
  payload.put("device",device).put("at",System.currentTimeMillis())
  request(token,"on_conflict=user_id,change_id",JSONArray().put(JSONObject().put("change_id",java.util.UUID.randomUUID().toString()).put("kind","workbook").put("entity_id","focus-presence").put("parent_ids",JSONArray()).put("modified_at",java.time.Instant.now().toString()).put("deleted",false).put("payload",payload)))
 }
}
