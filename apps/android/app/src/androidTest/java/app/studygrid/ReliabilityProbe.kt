package app.studygrid

import android.app.Instrumentation
import android.os.Bundle
import android.app.Activity
import java.util.UUID

class ReliabilityProbe:Instrumentation(){
 private var mode:String?=null
 override fun onCreate(arguments:Bundle?){super.onCreate(arguments);mode=arguments?.getString("mode");start()}
 override fun onStart(){
  val result=Bundle()
  try{
   if(mode in setOf("seedCalendar","restoreCalendar")){
    check(android.os.Build.FINGERPRINT.contains("generic") || android.os.Build.MODEL.contains("sdk",ignoreCase=true))
    check(Repository(targetContext.applicationContext as android.app.Application).user==null)
    val prefs=targetContext.getSharedPreferences("agenda-guest",0)
    val marker="studygrid.instrumentation.fixture"
    if(mode=="seedCalendar"){
     check(prefs.all.isEmpty()){"Existing calendar configuration preserved"}
     val zone=java.time.ZoneId.systemDefault()
     val day=java.time.LocalDate.now(zone)
     val ids=listOf("fixture")
     val key="day|"+day+"|"+zone.id+"|"+org.json.JSONArray(ids)
     val start=day.atStartOfDay(zone).toInstant().toEpochMilli()
     val events=org.json.JSONArray().put(org.json.JSONArray().put("검수용 예시 · 아침 복습").put(start).put(start+5400000).put(false).put("fixture"))
     check(prefs.edit().putBoolean(marker,true).putBoolean("enabled",true).putStringSet("selected",ids.toSet()).putString(key,events.toString()).commit())
    }else{
     check(prefs.getBoolean(marker,false) && !prefs.contains("identity")){"Refusing to touch account data"}
     check(prefs.edit().clear().commit())
    }
    result.putString("result","PASS "+mode);finish(Activity.RESULT_OK,result);return
   }
   if(mode=="backupRoundtrip"){
    val app=targetContext.applicationContext as android.app.Application
    val native=GridViewModel(app).backup()
    targetContext.openFileOutput("qa23-native.json",0).bufferedWriter().use{it.write(native.toString())}
    val data=org.json.JSONObject(targetContext.openFileInput("qa23-web.json").bufferedReader().use{it.readText()}).getJSONObject("data")
    val testFile="backup-probe-"+UUID.randomUUID()+".db"
    try{SessionDatabase(targetContext,testFile).use{db->
     db.restoreAll("fixture",data)
     val prior=db.rows("fixture",true)
     check(prior.any{it.parts.any{p->p.ms==12345L}})
     val grid=db.document("fixture","grid")
     db.writableDatabase.execSQL("CREATE TRIGGER reject_restore BEFORE INSERT ON focus BEGIN SELECT RAISE(ABORT,'test rollback'); END")
     check(runCatching{db.restoreAll("fixture",data)}.isFailure)
     check(db.rows("fixture",true)==prior && db.document("fixture","grid")==grid)
    }}finally{targetContext.deleteDatabase(testFile)}
    result.putString("result","PASS native export, web import, millisecond spans, SQLite rollback");finish(Activity.RESULT_OK,result);return
   }
   val owner="probe"
   val file="session-test-"+UUID.randomUUID()+".db"
   val active=Running(0,"math",id="retry",anchor=0,epoch=1)
   SessionDatabase(targetContext,file).use{db->
    db.put(owner,active,false)
    val stopped=active.copy(parts=active.finish(30000,30000,1).spans,paused=true)
    db.writableDatabase.execSQL("CREATE TRIGGER reject_update BEFORE UPDATE ON focus BEGIN SELECT RAISE(ABORT,'injected write failure'); END")
    check(runCatching{db.put(owner,stopped,true)}.isFailure)
    check(db.rows(owner,false).single().id==active.id && db.rows(owner,true).isEmpty())
    db.writableDatabase.execSQL("DROP TRIGGER reject_update")
    db.put(owner,stopped,true);db.put(owner,stopped,true)
    for(seconds in listOf(180,300,720)){val r=active.copy(id="duration-"+seconds);db.put(owner,r,false);db.put(owner,r.copy(parts=r.finish(1,seconds*1000L,1).spans),true)}
   }
   SessionDatabase(targetContext,file).use{db->check(db.rows(owner,false).isEmpty());check(db.rows(owner,true).map{r->r.parts.sumOf{it.ms}}.sorted()==listOf(30000L,180000L,300000L,720000L))}
   targetContext.deleteDatabase(file)
   checkCalendarContract()
   checkPlannerPersistence(targetContext)
   result.putString("result","PASS: SQLite rollback/retry/duplicate/reopen/durations; planner, subjects, cells and Ambient preferences restored; calendar HTTP fixture pagination, cancellation, two calendars, 23-hour DST day and 403")
   finish(Activity.RESULT_OK,result)
  }catch(e:Throwable){result.putString("error",e.stackTraceToString());finish(Activity.RESULT_CANCELED,result)}
 }
}
