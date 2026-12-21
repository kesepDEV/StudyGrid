package app.studygrid

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Renders the main screens to PNGs for design review. Runs only with -PuiShots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[32],qualifiers="w411dp-h891dp-xxhdpi")
class UiShotTest{
 @get:Rule val rule=createAndroidComposeRule<MainActivity>()
 @Before fun only(){assumeTrue(System.getProperty("uiShots")=="true")}
 init{backgroundLoops=false}
 private fun shot(name:String){
  rule.waitForIdle()
  val view=rule.activity.window.decorView
  val image=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
  view.draw(android.graphics.Canvas(image))
  val dir=File("build/ui-shots").apply{mkdirs()}
  File(dir,"$name.png").outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
 }
 private fun tab(label:String){rule.onAllNodesWithText(label).onLast().performClick();rule.waitForIdle()}
 @Test fun screens(){
  val vm=(rule.activity.application as StudyApp).model
  rule.runOnUiThread{
   val day=LocalDate.now().toString()
   (108 until 127).forEach{vm.paint(day,it,"math")};(132 until 140).forEach{vm.paint(day,it,"english")};(156 until 167).forEach{vm.paint(day,it,"korean")}
   vm.goal("math",180);vm.goal("english",120);vm.goal("korean",60)
   vm.updatePlan(newPlan("수능특강 수학Ⅱ 3단원","math",LocalDate.now(),60,30).copy(progress=12))
   vm.updatePlan(newPlan("영어 독해 20지문","english",LocalDate.now(),45,20).copy(progress=20,done=true))
  }
  shot("today")
  tab("계획");shot("plan")
  rule.onAllNodesWithText("월간").onFirst().performClick();rule.waitForIdle();shot("plan-month")
  rule.onAllNodesWithText("일간").onFirst().performClick();rule.waitForIdle()
  tab("기록");shot("record")
  tab("분석");shot("stats")
  tab("설정");shot("settings")
  // Settings sits in the tab pager; performScrollTo would swipe the pager, so trigger the row by its click action.
  rule.onNodeWithText("튜토리얼 다시 보기").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick);rule.mainClock.advanceTimeBy(800);shot("tutorial-role")
  rule.onAllNodesWithText("학생").onLast().performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-student-1")
  rule.onNodeWithText("다음").performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-student-2")
  rule.onNodeWithText("다음").performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-student-3")
  rule.onNodeWithText("이전").performClick();rule.mainClock.advanceTimeBy(800)
  rule.onNodeWithText("이전").performClick();rule.mainClock.advanceTimeBy(800)
  rule.onNodeWithText("이전").performClick();rule.mainClock.advanceTimeBy(800)
  rule.onAllNodesWithText("보호자").onLast().performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-parent-1")
  rule.onNodeWithText("다음").performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-parent-2")
  rule.onNodeWithText("다음").performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-parent-3")
  rule.onNodeWithText("다음").performClick();rule.mainClock.advanceTimeBy(800);shot("tutorial-parent-4")
  rule.onNodeWithText("건너뛰기").performClick();rule.mainClock.advanceTimeBy(800)
  tab("오늘")
  rule.onAllNodesWithContentDescription("집중 시작").onFirst().performClick();shot("focus")
  // Picking a subject in the sheet starts right away; closing the sheet leaves the mini bar.
  rule.onAllNodesWithText("영어").onLast().performClick();rule.mainClock.advanceTimeBy(3000);shot("focus-running")
  rule.onNodeWithText("Ambient").performClick();rule.mainClock.advanceTimeBy(65000);shot("ambient-focus");rule.runOnUiThread{rule.activity.onBackPressedDispatcher.onBackPressed()};rule.mainClock.advanceTimeBy(1000)
  rule.onNodeWithContentDescription("닫기").performClick();rule.mainClock.advanceTimeBy(1000);shot("mini-bar")
 }
}
