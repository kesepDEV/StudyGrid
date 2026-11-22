package app.studygrid

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import java.io.File
import java.time.LocalDate
import java.util.UUID

private class ProbeApplication(base: Context): Application() {
    private val prefix = "test-" + UUID.randomUUID() + "-"
    private val preferences = mutableSetOf<String>()
    init {
        attachBaseContext(object: ContextWrapper(base) {
            override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences {
                preferences += name
                return base.getSharedPreferences(prefix + name, mode)
            }
            override fun getDatabasePath(name: String): File = base.getDatabasePath(prefix + name)
        })
    }
    fun clean() {
        preferences.forEach { baseContext.deleteSharedPreferences(prefix + it) }
        baseContext.deleteDatabase(prefix + "focus.db")
    }
}

internal fun checkPlannerPersistence(base: Context) {
    val app = ProbeApplication(base)
    val models = ViewModelStore()
    fun model() = ViewModelProvider.create(models, ViewModelProvider.AndroidViewModelFactory(app))[GridViewModel::class]
    try {
        val vm = model()
        vm.storeSubject(null, "검수 과목", "#789ABC")
        val subject = vm.grid.subjects.last()
        vm.storeSubject(subject, "한국사", "#82C4DB")
        val day = LocalDate.of(2026, 6, 14)
        val draft = newPlan("시대 구분", subject.id, day, 20, 40)
        vm.updatePlan(draft)
        vm.updatePlan(draft.copy(title = "시대 구분 복습", estimate = 25, progress = 12))
        vm.updatePlan(vm.plans.single().copy(day = day.plusDays(1), carriedFrom = day, done = true))
        vm.goal(subject.id, 50)
        vm.paint(day.toString(), 4, subject.id)
        check(vm.display.millis(day.toString())[subject.id] == 300000L)
        vm.paint(day.toString(), 4, null)
        vm.paint(day.toString(), 5, subject.id)
        vm.ambientBrightness(35)
        vm.ambientItem("spotify", true)
        models.clear()
        val restored = model()
        val p = restored.plans.single()
        check(p.id == draft.id && p.title == "시대 구분 복습" && p.done && p.progress == 12 && p.estimate == 25)
        check(p.day == day.plusDays(1) && p.carriedFrom == day)
        check(restored.grid.subjects.single { it.id == subject.id }.color == "#82C4DB")
        check(restored.goals[subject.id] == 50 && restored.brightness == 35 && restored.visible["spotify"] == true)
        check(restored.grid.cells[key(day.toString(), 4)]?.subject == null)
        check(restored.display.millis(day.toString())[subject.id] == 300000L)
    } finally {
        models.clear()
        app.clean()
    }
}
