package app.studygrid

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ModelTest {
 @Test fun fullDay(){var s=GridState();repeat(288){s=s.paint("2026-11-21",it,"math",1)};assertEquals(1440,s.totals("2026-11-21")["math"])}
 @Test fun deletionWins(){val old=GridState().paint("2026-11-21",0,"math",100);val erased=old.paint("2026-11-21",0,null,200);assertNull(old.merge(erased).cells[key("2026-11-21",0)]?.subject);assertNull(erased.merge(old).cells[key("2026-11-21",0)]?.subject)}
 @Test fun serverWinsTies(){val local=GridState().paint("2026-11-21",0,"math",100);val server=GridState().paint("2026-11-21",0,"english",100);assertEquals("english",local.merge(server).cells[key("2026-11-21",0)]?.subject)}
 @Test fun midnightTimer(){val start=LocalDateTime.of(2026,11,21,23,55).toInstant(ZoneOffset.UTC).toEpochMilli();val s=GridState().stop(Running(start,"math"),start+660000,ZoneOffset.UTC);assertEquals(5,s.totals("2026-11-21")["math"]);assertEquals(5,s.totals("2026-11-22")["math"])}
 @Test(expected=IllegalArgumentException::class) fun invalidSlot(){GridState().paint("2026-11-21",288,"math")}
}
