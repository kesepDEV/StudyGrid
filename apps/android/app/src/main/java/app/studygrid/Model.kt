package app.studygrid

import java.time.Instant
import java.time.ZoneId

data class Subject(val id:String,val name:String,val color:String,val archived:Boolean=false)
data class Cell(val day:String,val slot:Int,val subject:String?,val updatedAt:Long,val shares:Map<String,Long> = subject?.let{mapOf(it to 300000L)}?:emptyMap())
data class RemoteFocus(val subject:String,val start:Long)
data class Running(val start:Long,val subject:String,val planId:String?=null,val id:String=java.util.UUID.randomUUID().toString(),val anchor:Long=-1,val epoch:Int=-1,val paused:Boolean=false,val parts:List<Span> = emptyList())
data class GridState(val subjects:List<Subject> = listOf(Subject("math","수학","#6366f1"),Subject("english","영어","#0d9488"),Subject("korean","국어","#db7c30")),val cells:Map<String,Cell> = emptyMap())
fun key(day:String,slot:Int)="$day:$slot"
fun GridState.paint(day:String,slot:Int,subject:String?,now:Long=System.currentTimeMillis()):GridState {
 require(slot in 0..287)
 return copy(cells=cells+(key(day,slot) to Cell(day,slot,subject,now)))
}
fun GridState.merge(remote:GridState):GridState {
 val merged=cells.toMutableMap()
 remote.cells.forEach { (key,value)->if((merged[key]?.updatedAt?:0)<=value.updatedAt)merged[key]=value }
 return copy(subjects=subjects+remote.subjects.filter {remoteSubject->subjects.none {it.id==remoteSubject.id}},cells=merged)
}
fun GridState.stop(timer:Running,end:Long=System.currentTimeMillis(),zone:ZoneId=ZoneId.systemDefault()):GridState {
 var result=this
 val blocks=((end-timer.start).coerceAtLeast(0)/300000).toInt()
 val first=timer.start/300000*300000
 repeat(blocks){ i-> val d=Instant.ofEpochMilli(first+i*300000L).atZone(zone);result=result.paint(d.toLocalDate().toString(),d.hour*12+d.minute/5,timer.subject,end) }
 return result
}
fun GridState.totals(from:String,to:String=from):Map<String,Int> = cells.values.filter { it.day>=from&&it.day<=to&&it.subject!=null }.groupingBy { it.subject!! }.eachCount().mapValues { it.value*5 }
fun duration(minutes:Int)="${minutes/60}시간 ${minutes%60}분"
