package app.studygrid
import org.junit.Test
import org.junit.Assert.*
class CalendarPlanTest{
 @Test fun matchesRegisteredSubjects(){val courses=listOf(Subject("a","화학","#123456"),Subject("b","화학 II","#abcdef"))
  assertEquals("b",studySubject("/sg화학 II 복습",courses)?.id)
  assertNull(studySubject("화학 복습",courses));assertNull(studySubject("/sg물리",courses))
 }
}
