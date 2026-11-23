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
 private val wake=Channel<Unit>(Channel.CONFLATED)
 var status by mutableStateOf("기기에 저장");private set
 fun retry(){wake.trySend(Unit)}
 fun close(){engine.destroy();wake.close()}
 private suspend fun eval(expr:String):JSONObject{
  val raw=suspendCancellableCoroutine<String>{c->engine.evaluateJavascript("JSON.stringify((function(){"+script+";return "+expr+"})())"){if(c.isActive)c.resume(it)}}
  return JSONObject(JSONTokener(raw).nextValue() as String)
 }
 private suspend fun request(token:String,query:String,body:JSONArray?=null)=withContext(Dispatchers.IO){
  val r=Request.Builder().url("https://qexmwbgaeoheojtwdqwc.supabase.co/rest/v1/studygrid_changes?"+query)
   .header("apikey",BuildConfig.GOOGLE_SUPABASE_KEY).header("Authorization","Bearer "+token)
  if(body!=null)r.header("Prefer","resolution=ignore-duplicates,return=minimal").post(body.toString().toRequestBody("application/json".toMediaType()))
  http.newCall(r.build()).execute().use{check(it.isSuccessful){"Supabase "+it.code};it.body?.string().orEmpty()}
 }
 suspend fun loop(){
  try{google.restore()}catch(e:CancellationException){throw e}catch(e:Exception){status="계정 확인 대기"}
  while(currentCoroutineContext().isActive){
   try{if(activity.hasWindowFocus())cycle()}catch(e:CancellationException){throw e}catch(e:java.io.IOException){status="오프라인 · 재연결 대기"}catch(e:Exception){status="동기화 오류 · "+e.message}
   withTimeoutOrNull(8000){wake.receive()}
  }
 }
 private suspend fun cycle(){
  val id=google.user?.optString("id")
  if(vm.running!=null||vm.busy)return
  vm.selectGoogle(id)
  if(id==null){status="기기에 저장";return}
  val session=google.saved()?:return
  if(session.optLong("expires_at")<=System.currentTimeMillis()/1000+60){google.restore();return}
  val token=session.getString("access_token")
  status="동기화 중"
  val local=vm.backup().getJSONObject("data").toString()
  val journal=prefs.getString(id,"{}")
  val collected=eval("collect("+local+","+journal+",()=>crypto.randomUUID())".replace("crypto.randomUUID()","'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g,c=>{const n=crypto.getRandomValues(new Uint8Array(1))[0]&15;return(c==='x'?n:(n&3)|8).toString(16)})"))
  check(prefs.edit().putString(id,collected.toString()).commit())
  val pending=collected.getJSONArray("pending")
  for(i in 0 until pending.length() step 100){val batch=JSONArray();for(n in i until minOf(i+100,pending.length()))batch.put(pending.getJSONObject(n));request(token,"on_conflict=user_id,change_id",batch)}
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
  status="마지막 동기화 "+java.time.LocalTime.now().withNano(0)
 }
}
