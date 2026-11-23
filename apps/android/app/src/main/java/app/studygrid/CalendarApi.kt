package app.studygrid

import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import org.json.JSONObject

internal data class CalendarChoiceInfo(val id: String, val name: String, val primary: Boolean,val role:String="reader",val color:String="#999999")
internal class CalendarHttpError(val status: Int) : IOException("Calendar HTTP $status")

internal fun agendaSlots(day: LocalDate, zone: ZoneId, events: List<Agenda>): List<List<Agenda>> {
    if (events.isEmpty()) return emptyList()
    return List(288) { slot ->
        val local = day.atStartOfDay().plusMinutes(5L * slot)
        val starts = zone.rules.getValidOffsets(local).map { local.toInstant(it).toEpochMilli() }
        events.filter { event -> starts.any { event.end > it && event.start < it + 300000L } }
    }
}

internal class CalendarApi(private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(20, java.util.concurrent.TimeUnit.SECONDS).build()) {
    private fun pages(path: List<String>, parameters: Map<String, String>, token: String): List<JSONObject> {
        val items = mutableListOf<JSONObject>()
        var page = ""
        do {
            val url = "https://www.googleapis.com/calendar/v3/".toHttpUrl().newBuilder()
            path.forEach(url::addPathSegment)
            parameters.forEach(url::addQueryParameter)
            if (page.isNotEmpty()) url.addQueryParameter("pageToken", page)
            val request = Request.Builder().url(url.build()).header("Authorization", "Bearer $token").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw CalendarHttpError(response.code)
                val json = JSONObject(response.body?.string() ?: throw IOException("Empty calendar response"))
                json.optJSONArray("items")?.let { rows ->
                    repeat(rows.length()) { index -> items.add(rows.getJSONObject(index)) }
                }
                page = json.optString("nextPageToken")
            }
        } while (page.isNotEmpty())
        return items
    }

    fun calendars(token: String): List<CalendarChoiceInfo> =
        pages(listOf("users", "me", "calendarList"), emptyMap(), token).map {
            CalendarChoiceInfo(it.getString("id"), it.optString("summary", "캘린더"), it.optBoolean("primary"),it.optString("accessRole"),it.optString("backgroundColor","#999999"))
        }

    fun events(ids: List<String>, day: LocalDate, zone: ZoneId, token: String,until:LocalDate=day.plusDays(1)): List<Agenda> {
        val parameters = mapOf(
            "timeMin" to day.atStartOfDay(zone).toInstant().toString(),
            "timeMax" to until.atStartOfDay(zone).toInstant().toString(),
            "timeZone" to zone.id,
            "singleEvents" to "true",
            "orderBy" to "startTime"
        )
        fun instant(value: JSONObject): Long = if (value.has("date")) {
            LocalDate.parse(value.getString("date")).atStartOfDay(zone).toInstant().toEpochMilli()
        } else {
            OffsetDateTime.parse(value.getString("dateTime")).toInstant().toEpochMilli()
        }
        return ids.flatMap { id ->
            pages(listOf("calendars", id, "events"), parameters, token)
                .filter { it.optString("status") != "cancelled" }
                .map { event ->
                    val start = event.getJSONObject("start")
                    Agenda(event.optString("summary", "일정"), instant(start), instant(event.getJSONObject("end")), start.has("date"), id,event.optString("id"),event.optString("etag"),event.optString("recurringEventId"),event.optString("location"),event.optString("description"),start.optString("timeZone",zone.id))
                }
        }.sortedBy { it.start }
    }
 fun request(token:String,source:String,id:String,method:String,body:JSONObject?,etag:String):JSONObject{
  val url="https://www.googleapis.com/calendar/v3/calendars/".toHttpUrl().newBuilder().addPathSegment(source).addPathSegment("events")
  if(id.isNotEmpty())url.addPathSegment(id)
  val req=Request.Builder().url(url.build()).header("Authorization","Bearer "+token)
  if(etag.isNotEmpty())req.header("If-Match",etag)
  req.method(method,body?.toString()?.toRequestBody("application/json".toMediaType()))
  return http.newCall(req.build()).execute().use{if(!it.isSuccessful)throw CalendarHttpError(it.code);JSONObject(it.body?.string().orEmpty().ifBlank{"{}"})}
 }
}
