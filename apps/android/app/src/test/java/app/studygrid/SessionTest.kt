package app.studygrid
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneOffset
class SessionTest{
 private val r=Running(0,"math",anchor=100,epoch=1)
 @Test fun recoverAcrossBoot(){val active=r.copy(parts=listOf(Span(-4000,4000)));val safe=active.recover(600000,2000,2,null);assertTrue(safe.paused);assertEquals(RECOVERY_ANCHOR,safe.anchor);assertEquals(4000L,safe.finish(610000,12000,2).ms);assertEquals(safe,safe.recover(610000,12000,2,null))}
 @Test fun recoverUserStop(){val active=r.copy(start=100000);val safe=active.recover(180000,80100,1,115000);assertEquals(15000L,safe.finish(200000,100100,1).ms);assertTrue(safe.paused);assertEquals(active,active.recover(180000,80100,1,90000));assertEquals(active,active.recover(180000,80100,1,null))}
 @Test fun durationBoundaries(){for(seconds in listOf(30,180,300,720)){val s=r.finish(99999999,100+seconds*1000L,1);assertEquals(seconds*1000L,s.ms);assertEquals(s.ms,GridState().project(listOf(s),ZoneOffset.UTC).millis("1970-01-01").values.sum())}}
 @Test fun pausedGaps(){val p=r.flip(30000,30100,1);assertEquals(30000L,p.finish(99999,99999,1).ms);val resumed=p.flip(120000,120100,1);assertEquals(45000L,resumed.finish(135000,135100,1).ms)}
 @Test fun midnight(){val s=Session("a","math",null,listOf(Span(86390000,30000)));val g=GridState().project(listOf(s),ZoneOffset.UTC);assertEquals(10000L,g.millis("1970-01-01")["math"]);assertEquals(20000L,g.millis("1970-01-02")["math"])}
 @Test fun trimmed(){val s=listOf(Span(0,1000),Span(5000,1000));assertEquals(listOf(Span(0,1000),Span(5000,500)),s.trimTo(5500));assertEquals(listOf(Span(0,300)),s.trimTo(300))}
 @Test fun sharedSlot(){val sessions=listOf("math","english","math").mapIndexed{i,id->Session("s$i",id,null,listOf(Span(i*30000L,30000)))};val g=GridState().paint("1970-01-01",2,"math",0).project(sessions,ZoneOffset.UTC);assertEquals(360000L,g.millis("1970-01-01")["math"]);assertEquals(30000L,g.millis("1970-01-01")["english"])}
}
