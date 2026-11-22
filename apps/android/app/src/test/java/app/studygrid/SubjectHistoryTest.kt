package app.studygrid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubjectHistoryTest {
 @Test fun archivedSubjectsKeepTheirHistoryAndOrderAfterMerge(){
  val english=Subject("english","영어 독해","#446688")
  val math=Subject("math","수학","#A78BFA",archived=true)
  val local=GridState(listOf(english,math)).paint("2026-11-22",18,math.id,100)
  val merged=local.merge(GridState())
  assertEquals(listOf("english","math","korean"),merged.subjects.map{it.id})
  assertTrue(merged.subjects[1].archived)
  assertEquals(5,merged.totals("2026-11-22")[math.id])
  assertEquals(english,merged.subjects.first())
 }
}
