package app.studygrid

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.*
import org.json.JSONArray

internal class SessionDatabase(context:Context,name:String="focus.db"):SQLiteOpenHelper(context,name,null,1){
 override fun onCreate(db:SQLiteDatabase){db.execSQL("CREATE TABLE focus(owner TEXT NOT NULL,id TEXT NOT NULL,subject TEXT NOT NULL,plan TEXT,start INTEGER,anchor INTEGER,epoch INTEGER,paused INTEGER,spans TEXT NOT NULL,closed INTEGER NOT NULL,PRIMARY KEY(owner,id))");db.execSQL("CREATE UNIQUE INDEX active_focus ON focus(owner) WHERE closed=0")}
 override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int)=Unit
 override fun onOpen(db:SQLiteDatabase){super.onOpen(db);db.execSQL("CREATE TABLE IF NOT EXISTS restored(owner TEXT PRIMARY KEY,grid TEXT NOT NULL,planner TEXT NOT NULL)")}
 fun document(owner:String,column:String):String?{
  require(column=="grid"||column=="planner")
  return readableDatabase.query("restored",arrayOf(column),"owner=?",arrayOf(owner),null,null,null).use{if(it.moveToFirst())it.getString(0) else null}
 }
 fun updateDocument(owner:String,column:String,value:String):Boolean{
  require(column=="grid"||column=="planner")
  return writableDatabase.update("restored",ContentValues().apply{put(column,value)},"owner=?",arrayOf(owner))>0
 }
 fun restoreAll(owner:String,data:org.json.JSONObject){
  val db=writableDatabase
  val cells=data.getJSONArray("manualRecords")
  repeat(cells.length()){val c=cells.getJSONObject(it);c.put("updated_at",c.getLong("updatedAt"))}
  val grid=org.json.JSONObject().put("subjects",data.getJSONArray("subjects")).put("cells",cells)
  val planner=data.getJSONObject("settings").put("plans",data.getJSONArray("plans")).put("goals",data.getJSONObject("goals")).put("calendarLinks",data.getJSONArray("calendarLinks"))
  db.beginTransaction()
  try{
   check(rows(owner,false).isEmpty()){"진행 중인 타이머를 종료하세요"}
   db.delete("focus","owner=? AND closed=1",arrayOf(owner))
   db.delete("restored","owner=?",arrayOf(owner))
   db.insertOrThrow("restored",null,ContentValues().apply{put("owner",owner);put("grid",grid.toString());put("planner",planner.toString())})
   val sessions=data.getJSONArray("sessions")
   repeat(sessions.length()){val s=sessions.getJSONObject(it);val spans=s.getJSONArray("spans")
    val parts=(0 until spans.length()).map{n->val span=spans.getJSONArray(n);Span(span.getLong(0),span.getLong(1))}
    put(owner,Running(parts.firstOrNull()?.start?:0,s.getString("subject"),if(s.isNull("plan"))null else s.getString("plan"),s.getString("id"),paused=true,parts=parts),true)
   };db.setTransactionSuccessful()
  }finally{db.endTransaction()}
 }
 fun removeClosed(owner:String,id:String)=writableDatabase.delete("focus","owner=? AND id=? AND closed=1",arrayOf(owner,id))
 fun replaceSpans(owner:String,id:String,parts:List<Span>){
  val spans=JSONArray();parts.forEach{spans.put(JSONArray().put(it.start).put(it.ms))}
  writableDatabase.update("focus",ContentValues().apply{put("spans",spans.toString())},"owner=? AND id=? AND closed=1",arrayOf(owner,id))
 }
 fun put(owner:String,r:Running,closed:Boolean){
  val spans=JSONArray();r.parts.forEach{spans.put(JSONArray().put(it.start).put(it.ms))}
  val v=ContentValues().apply{put("owner",owner);put("id",r.id);put("subject",r.subject);put("plan",r.planId);put("start",r.start);put("anchor",r.anchor);put("epoch",r.epoch);put("paused",if(r.paused)1 else 0);put("spans",spans.toString());put("closed",if(closed)1 else 0)}
  val db=writableDatabase;db.beginTransaction()
  try{val exists=db.rawQuery("SELECT closed FROM focus WHERE owner=? AND id=?",arrayOf(owner,r.id)).use{if(it.moveToFirst())it.getInt(0) else null}
   if(exists==null)db.insertOrThrow("focus",null,v) else if(exists==0)check(db.update("focus",v,"owner=? AND id=?",arrayOf(owner,r.id))==1)
   db.setTransactionSuccessful()
  }finally{db.endTransaction()}
 }
 fun rows(owner:String,closed:Boolean):List<Running> = readableDatabase.rawQuery("SELECT id,subject,plan,start,anchor,epoch,paused,spans FROM focus WHERE owner=? AND closed=?",arrayOf(owner,if(closed)"1" else "0")).use{c->buildList{
 while(c.moveToNext()){val j=JSONArray(c.getString(7));add(Running(c.getLong(3),c.getString(1),c.getString(2),c.getString(0),c.getLong(4),c.getInt(5),c.getInt(6)!=0,(0 until j.length()).map{val a=j.getJSONArray(it);Span(a.getLong(0),a.getLong(1))}))}
 }}
}
