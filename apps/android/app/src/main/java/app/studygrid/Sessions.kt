package app.studygrid

import java.time.Instant
import java.time.ZoneId

data class Span(val start:Long,val ms:Long)
data class Session(val id:String,val subject:String,val plan:String?,val spans:List<Span>){
 val ms get()=spans.sumOf{it.ms}
}
internal fun Running.openMs(wall:Long,tick:Long,boot:Int):Long =
 if(paused)0 else if(boot==epoch && anchor>=0)(tick-anchor).coerceAtLeast(0) else (wall-start).coerceAtLeast(0)
internal fun Running.finish(wall:Long,tick:Long,boot:Int)=Session(id,subject,planId,parts+listOfNotNull(openMs(wall,tick,boot).takeIf{it>0}?.let{Span(start,it)}))
/** When this session first started, even after pauses moved [Running.start]. */
internal val Running.origin get()=parts.firstOrNull()?.start?:start
internal fun Running.flip(wall:Long,tick:Long,boot:Int)=if(paused)copy(start=wall,anchor=tick,epoch=boot,paused=false) else copy(parts=finish(wall,tick,boot).spans,paused=true)

// Paused rows do not need a clock anchor. Reserve one value so recovery survives another process restart.
internal const val RECOVERY_ANCHOR = -2L

internal fun Running.recover(wall: Long, tick: Long, boot: Int, stoppedAt: Long?): Running {
 if (paused) return this
 if (epoch >= 0 && epoch != boot) return copy(paused = true, anchor = RECOVERY_ANCHOR)
 if (stoppedAt == null || stoppedAt !in start..wall) return this
 val untilStop = (stoppedAt - start).coerceAtMost(openMs(wall, tick, boot))
 val confirmed = if (untilStop > 0) parts + Span(start, untilStop) else parts
 return copy(paused = true, anchor = RECOVERY_ANCHOR, parts = confirmed)
}
/** One owner per millisecond: where sessions overlap, the one that started later wins (an older timer
 * was probably left running). `until` keeps the original span end that manual edits are compared to. */
internal data class Piece(val session:Session,val start:Long,val ms:Long,val until:Long)
internal fun exclusive(history:List<Session>):List<Piece>{
 val spans=history.flatMap{s->s.spans.filter{it.ms>0}.map{Triple(s,it.start,it.start+it.ms)}}.sortedWith(compareBy({it.second},{it.first.id}))
 val cuts=spans.flatMap{listOf(it.second,it.third)}.distinct().sorted()
 val out=mutableListOf<Piece>();val active=mutableListOf<Triple<Session,Long,Long>>();var next=0
 for(i in 0 until cuts.size-1){
  val a=cuts[i];val b=cuts[i+1]
  while(next<spans.size&&spans[next].second<=a)active.add(spans[next++])
  active.removeAll{it.third<=a}
  val win=active.lastOrNull()?:continue
  val last=out.lastOrNull()
  if(last!=null&&last.session===win.first&&last.until==win.third&&last.start+last.ms==a)out[out.size-1]=last.copy(ms=last.ms+(b-a))
  else out.add(Piece(win.first,a,b-a,win.third))
 }
 return out
}
internal fun GridState.project(history:List<Session>,zone:ZoneId=ZoneId.systemDefault()):GridState{
 val result=cells.toMutableMap()
 val contributions=mutableMapOf<String,MutableMap<String,Long>>()
 val covered=mutableMapOf<String,Long>()
 for(piece in exclusive(history)){
  val session=piece.session
  var t=piece.start;val end=t+piece.ms
  while(t<end){
   val local=Instant.ofEpochMilli(t).atZone(zone);val day=local.toLocalDate().toString();val slot=local.hour*12+local.minute/5
   val stop=minOf(end,t+300000-(local.minute%5*60000+local.second*1000+local.nano/1000000))
   val k=key(day,slot);val manual=cells[k]
   if(manual==null||manual.updatedAt<piece.until){
    val remaining=stop-maxOf(t,covered[k]?:t);if(remaining<=0){t=stop;continue};covered[k]=stop
    val shares=contributions.getOrPut(k){mutableMapOf()};shares[session.subject]=(shares[session.subject]?:0)+remaining
    val counted=shares.toMutableMap()
    manual?.subject?.let{counted[it]=(counted[it]?:0)+(300000-shares.values.sum()).coerceAtLeast(0)}
    result[k]=Cell(day,slot,counted.maxBy{it.value}.key,maxOf(piece.until,manual?.updatedAt?:0),counted)
   }
   t=stop
  }
 }
 return copy(cells=result)
}
internal fun GridState.millis(from:String,to:String=from):Map<String,Long>{
 val sums=mutableMapOf<String,Long>()
 cells.values.filter{it.day in from..to}.forEach{c->c.shares.forEach{(id,ms)->sums[id]=(sums[id]?:0)+ms}}
 return sums
}
internal fun elapsedText(ms:Long):String{
 val s=ms/1000
 return listOfNotNull((s/3600).takeIf{it>0}?.let{"${it}시간"},((s/60)%60).takeIf{it>0}?.let{"${it}분"},(s%60).takeIf{it>0||s==0L}?.let{"${it}초"}).joinToString(" ")
}


/** Adds the part of [start, end) that falls on [day] to [subject]'s total: a running session counts while it runs. */
internal fun Map<String,Long>.plusSpan(subject:String?,day:java.time.LocalDate,start:Long,end:Long,zone:ZoneId=ZoneId.systemDefault()):Map<String,Long>{
 if(subject.isNullOrBlank())return this
 val from=day.atStartOfDay(zone).toInstant().toEpochMilli();val to=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
 val ms=minOf(end,to)-maxOf(start,from)
 return if(ms>0)this+(subject to (this[subject]?:0L)+ms) else this
}
