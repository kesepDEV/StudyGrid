package app.studygrid

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.*
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.LocalDate
import java.time.ZoneId

internal data class Agenda(val title: String, val start: Long, val end: Long, val allDay: Boolean, val source: String,val id:String="",val etag:String="",val series:String="",val location:String="",val description:String="",val zone:String=ZoneId.systemDefault().id)

internal class CalendarLink(activity: Activity, owner: String) {
    private val prefs = activity.getSharedPreferences("agenda-$owner", 0)
    private val client = Identity.getAuthorizationClient(activity)
    private val api = CalendarApi()
    private var token: String? = null
    private var generation = 0
    private var pendingConsent = -1
    private var checkingAccount = false
    private var automatic = false
    var enabled by mutableStateOf(prefs.getBoolean("enabled", false)); private set
    /** The user cancelled consent or disconnected; do not ask again automatically after login. */
    var declined by mutableStateOf(prefs.getBoolean("declined", false)); private set
    var label by mutableStateOf(if (enabled) "연결 확인 중" else "미연결"); private set
    var choices by mutableStateOf(emptyMap<String, String>()); private set
    var selected by mutableStateOf(prefs.getStringSet("selected", emptySet()).orEmpty().toSet()); private set
    var revision by mutableIntStateOf(0); private set
    var overlay by mutableStateOf(prefs.getBoolean("overlay", true)); private set

    var details by mutableStateOf(emptyList<CalendarChoiceInfo>());private set
    var dest by mutableStateOf(prefs.getString("dest","").orEmpty());private set
    fun destination(id:String){dest=id;prefs.edit().putString("dest",id).apply()}
    var requestWrite=false
    var writing by mutableStateOf(false);private set
    suspend fun request(source:String,id:String,method:String,body:org.json.JSONObject?,etag:String=""):org.json.JSONObject{
     val access=requireNotNull(token)
     check(enabled && writing && details.any{it.id==source && it.role in listOf("writer","owner")})
     val result=withContext(Dispatchers.IO){api.request(access,source,id,method,body,etag)}
     if(method!="GET")calendarLoad++
     return result
    }
    fun overlay(on: Boolean) {
        overlay = on
        prefs.edit().putBoolean("overlay", on).apply()
    }

    fun select(id: String, on: Boolean) {
        selected = if (on) selected + id else selected - id
        prefs.edit().putStringSet("selected", selected).apply()
    }

    fun authorize(interactive: Boolean, resolve: (PendingIntent) -> Unit) {
        if (pendingConsent >= 0 && !interactive) return
        val key = ++generation
        automatic = !interactive
        val scopes = listOf("calendar.calendarlist.readonly", "calendar.events.readonly")
            .map { Scope("https://www.googleapis.com/auth/$it") }
        client.authorize(AuthorizationRequest.builder().setRequestedScopes(scopes).build())
            .addOnSuccessListener { result ->
                if (key != generation) return@addOnSuccessListener
                if (!result.hasResolution()) accept(result)
                else if (interactive && result.pendingIntent != null) {
                    pendingConsent = key
                    resolve(result.pendingIntent!!)
                } else label = "다시 연결이 필요해요"
            }
            .addOnFailureListener {
                if (key == generation) label = "인증 실패 · Google Play 서비스와 OAuth 등록을 확인해 주세요"
            }
    }

    fun result(data: Intent?) {
        if (pendingConsent != generation) return
        pendingConsent = -1
        runCatching { client.getAuthorizationResultFromIntent(data) }.onSuccess(::accept).onFailure {
            label = "연결이 취소됐거나 권한이 부족해요"
            declined = true
            prefs.edit().putBoolean("declined", true).apply()
        }
    }

    private fun accept(result: AuthorizationResult) {
        val access = result.accessToken
        if (access.isNullOrBlank()) { label = "일정 접근 권한을 확인해 주세요"; return }
        generation++
        if (declined) { declined = false; prefs.edit().remove("declined").apply() }
        writing=result.grantedScopes.contains("https://www.googleapis.com/auth/calendar.events")
        token = access
        checkingAccount = true
        enabled = true
        label = "캘린더 확인 중"
        revision++
    }

    fun unlink() {
        generation++
        pendingConsent = -1
        token = null
        checkingAccount = false
        writing=false;requestWrite=false;details=emptyList()
        enabled = false
        label = "미연결"
        selected = emptySet()
        choices = emptyMap()
        overlay = true
        prefs.edit().clear().putBoolean("declined", true).apply()
        declined = true
        revision++
    }

    private fun authError(error: Exception) =
        error is CalendarHttpError && error.status in setOf(401, 403)

    suspend fun calendars() {
        val auth = token ?: return
        val key = generation
        try {
            val list = withContext(Dispatchers.IO) { api.calendars(auth) }
            if (key != generation) return
            val primary = list.firstOrNull { it.primary }?.id
            val old = prefs.getString("identity", null)
            if (primary != old || primary == null) {
                prefs.edit().clear().apply()
                selected = emptySet()
            }
            details=list
            destination(prefs.getString("dest",null)?.takeIf{id->list.any{it.id==id && it.role in listOf("writer","owner")}}?:list.firstOrNull{it.primary&&it.role in listOf("writer","owner")}?.id.orEmpty())
            choices = list.associate { it.id to it.name }
            selected = if (prefs.contains("selected")) selected.intersect(choices.keys) else setOfNotNull(primary)
            prefs.edit().putBoolean("enabled", true).putString("identity", primary)
                .putBoolean("overlay", overlay).putStringSet("selected", selected).apply()
            checkingAccount = false
            label = "연결됨"
            calendarLoad++
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (key != generation) return
            label = if (authError(error)) "캘린더 접근 권한을 다시 확인해 주세요" else "목록 조회 실패 · 연결 상태를 확인해 주세요"
            if (automatic && !authError(error) && prefs.contains("identity")) {
                token = null
                checkingAccount = false
                label = "오프라인 · 마지막으로 연결한 계정의 저장된 일정"
                calendarLoad++
            }
        }
    }

    var calendarLoad by mutableIntStateOf(0); private set

    suspend fun events(day: LocalDate,until:LocalDate=day.plusDays(1)): List<Agenda> {
        if (!enabled || selected.isEmpty() || checkingAccount) return emptyList()
        val zone = ZoneId.systemDefault()
        val ids = selected.sorted()
        val cache = "day|$day|$until|${zone.id}|${JSONArray(ids)}"
        val key = generation
        fun cached(): List<Agenda> = runCatching {
            val rows = JSONArray(prefs.getString(cache, "[]"))
            (0 until rows.length()).map {
                val row = rows.getJSONArray(it)
                Agenda(row.getString(0), row.getLong(1), row.getLong(2), row.getBoolean(3), row.getString(4))
            }
        }.getOrDefault(emptyList())

        val auth = token ?: return cached()
        try {
            val rows = withContext(Dispatchers.IO) { api.events(ids, day, zone, auth,until) }
            if (key != generation || ids != selected.sorted()) return emptyList()
            val encoded = JSONArray()
            rows.forEach { encoded.put(JSONArray().put(it.title).put(it.start).put(it.end).put(it.allDay).put(it.source)) }
            val edit = prefs.edit().putString(cache, encoded.toString())
            prefs.all.keys.filter { it.startsWith("day|") && it != cache }.sorted().dropLast(29).forEach(edit::remove)
            edit.apply()
            label = "연결됨"
            return rows
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (key != generation || ids != selected.sorted()) return emptyList()
            if (authError(error) || error is CalendarHttpError && error.status == 404) {
                writing=false
                prefs.edit().remove(cache).apply()
                label = "일정 접근 권한을 다시 확인해 주세요"
                return emptyList()
            }
            label = "일정 조회 실패 · 저장된 일정 표시"
            return cached()
        }
    }
}
