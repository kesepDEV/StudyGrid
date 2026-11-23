package app.studygrid

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class Repository(private val context:Context) {
 private val prefs=context.getSharedPreferences("studygrid",Context.MODE_PRIVATE)
 private val client=OkHttpClient.Builder().callTimeout(30,TimeUnit.SECONDS).build()
 var user:String?=prefs.getString("user",null);private set
 private var access=prefs.getString("access",null)
 private var refresh=prefs.getString("refresh",null)
 val configured get()=BuildConfig.SUPABASE_URL.isNotBlank()&&BuildConfig.SUPABASE_KEY.isNotBlank()
 fun load():GridState=runCatching { decode(JSONObject(SessionDatabase(context).use{it.document(user?:"guest","grid")}?:prefs.getString("data-${user?:"guest"}","{}")!!)) }.getOrDefault(GridState())
 fun save(state:GridState){if(SessionDatabase(context).use{it.updateDocument(user?:"guest","grid",encode(state).toString())})return;prefs.edit().putString("data-${user?:"guest"}",encode(state).toString()).apply()}
 fun timer():Running?=runCatching { JSONObject(prefs.getString("timer-${user?:"guest"}",null)!!).let { Running(it.getLong("start"),it.getString("subject"),it.optString("planId").ifBlank { null }) } }.getOrNull()
 fun saveTimer(timer:Running?){val name="timer-${user?:"guest"}";prefs.edit().apply { if(timer==null)remove(name) else putString(name,JSONObject().put("start",timer.start).put("subject",timer.subject).put("planId",timer.planId).toString()) }.apply()}
 fun selectOwner(id:String?){user=id;prefs.edit().putString("user",id).apply()}
 fun logout(){user=null;access=null;refresh=null;prefs.edit().remove("user").remove("access").remove("refresh").apply()}
 private fun session(json:JSONObject){access=json.getString("access_token");refresh=json.getString("refresh_token");user=json.getJSONObject("user").getString("id");prefs.edit().putString("user",user).putString("access",access).putString("refresh",refresh).apply()}
 private fun request(path:String,method:String="GET",body:String?=null,auth:Boolean=true,prefer:String?=null):String {
  check(configured){"local.properties에 Supabase를 설정해 주세요."}
  val b=Request.Builder().url(BuildConfig.SUPABASE_URL.trimEnd('/')+path).header("apikey",BuildConfig.SUPABASE_KEY).header("Content-Type","application/json")
  if(auth&&access!=null)b.header("Authorization","Bearer $access")
  if(prefer!=null)b.header("Prefer",prefer)
  if(method!="GET")b.method(method,(body?:"{}").toRequestBody("application/json".toMediaType()))
  return client.newCall(b.build()).execute().use { response->val text=response.body?.string().orEmpty();check(response.isSuccessful){runCatching{JSONObject(text).optString("msg",JSONObject(text).optString("message",text))}.getOrDefault("서버 오류 ${response.code}")};text }
 }
 suspend fun login(email:String,password:String,signup:Boolean):Boolean=withContext(Dispatchers.IO){
  val body=JSONObject().put("email",email).put("password",password).toString()
  val data=JSONObject(request(if(signup)"/auth/v1/signup" else "/auth/v1/token?grant_type=password","POST",body,false))
  if(data.has("access_token")){session(data);true}else false
 }
 suspend fun sync(local:GridState):GridState=withContext(Dispatchers.IO){
  val uid=requireNotNull(user)
  // Refresh before sync; a revoked or expired refresh token is reported to the UI.
  refresh?.let {session(JSONObject(request("/auth/v1/token?grant_type=refresh_token","POST",JSONObject().put("refresh_token",it).toString(),false)))}
  val subjects=JSONArray();local.subjects.forEach { subjects.put(JSONObject().put("user_id",uid).put("id",it.id).put("name",it.name).put("color",it.color)) }
  request("/rest/v1/subjects?on_conflict=user_id,id","POST",subjects.toString(),prefer="resolution=merge-duplicates")
  local.cells.values.chunked(500).forEach { chunk->
   val cells=JSONArray();chunk.forEach {cells.put(JSONObject().put("user_id",uid).put("day",it.day).put("slot",it.slot).put("subject",it.subject?:JSONObject.NULL).put("updated_at",it.updatedAt))}
   request("/rest/v1/rpc/merge_cells","POST",JSONObject().put("items",cells).toString())
  }
  val all=JSONArray();var offset=0
  while(true){val page=JSONArray(request("/rest/v1/cells?select=day,slot,subject,updated_at&order=day.asc,slot.asc&offset=$offset&limit=1000"));repeat(page.length()){all.put(page.getJSONObject(it))};if(page.length()<1000)break;offset+=1000}
  decode(JSONObject().put("subjects",JSONArray(request("/rest/v1/subjects?select=id,name,color"))).put("cells",all))
 }
 private fun encode(s:GridState):JSONObject {
  val subjects=JSONArray();s.subjects.forEach {subjects.put(JSONObject().put("archived",it.archived).put("id",it.id).put("name",it.name).put("color",it.color))}
  val cells=JSONArray();s.cells.values.forEach {cells.put(JSONObject().put("day",it.day).put("slot",it.slot).put("subject",it.subject?:JSONObject.NULL).put("updated_at",it.updatedAt))}
  return JSONObject().put("subjects",subjects).put("cells",cells)
 }
 private fun decode(j:JSONObject):GridState {
  if(!j.has("subjects"))return GridState()
  val subjects=j.getJSONArray("subjects");val cells=j.getJSONArray("cells")
  return GridState((0 until subjects.length()).map {subjects.getJSONObject(it).let {s->Subject(s.getString("id"),s.getString("name"),s.getString("color"),s.optBoolean("archived",false))}},(0 until cells.length()).map {cells.getJSONObject(it).let {c->Cell(c.getString("day"),c.getInt("slot"),if(c.isNull("subject"))null else c.getString("subject"),c.getLong("updated_at"))}}.associateBy {key(it.day,it.slot)})
 }
}
