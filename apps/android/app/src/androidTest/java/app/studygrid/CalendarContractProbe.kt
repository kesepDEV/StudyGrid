package app.studygrid

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject

internal fun checkCalendarContract() {
    val zone = ZoneId.of("America/New_York")
    val day = LocalDate.of(2026, 3, 8)
    val midnight = day.atStartOfDay(zone).toInstant()
    val nextDay = day.plusDays(1).atStartOfDay(zone).toInstant()
    check(Duration.between(midnight, nextDay).toHours() == 23L)
    val event = JSONObject().put("summary", "복습").put("recurringEventId", "weekly-review")
        .put("start", JSONObject().put("dateTime", "2026-03-08T03:15:00-04:00"))
        .put("end", JSONObject().put("dateTime", "2026-03-08T04:15:00-04:00"))
    val allDay = JSONObject().put("summary", "모의고사")
        .put("start", JSONObject().put("date", day.toString()))
        .put("end", JSONObject().put("date", day.plusDays(1).toString()))
    val requests = mutableListOf<String>()
    val client = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        check(request.header("Authorization") == "Bearer test")
        val url = request.url
        val tail = url.pathSegments.last()
        requests += tail
        val page = JSONObject()
        var code = 200
        val items = when (tail) {
            "calendarList" -> JSONArray().put(JSONObject().put("id", "one").put("primary", true))
                .put(JSONObject().put("id", "two").put("summary", "학교"))
            "events" -> {
                check(url.queryParameter("timeMin") == midnight.toString() && url.queryParameter("timeMax") == nextDay.toString())
                check(url.queryParameter("singleEvents") == "true" && url.queryParameter("timeZone") == zone.id)
                when (url.pathSegments[url.pathSegments.lastIndex - 1]) {
                    "one" -> if (url.queryParameter("pageToken") == "page2") JSONArray().put(event)
                        else { page.put("nextPageToken", "page2"); JSONArray().put(JSONObject().put("status", "cancelled")) }
                    "two" -> JSONArray().put(allDay)
                    else -> { code = 403; JSONArray() }
                }
            }
            else -> error("Unexpected calendar endpoint")
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("fixture")
            .body(page.put("items", items).toString().toResponseBody()).build()
    }.build()
    val api = CalendarApi(client)
    check(api.calendars("test").map { it.id } == listOf("one", "two"))
    val rows = api.events(listOf("one","two"), day, zone, "test")
    check(rows.map { it.source } == listOf("two","one"))
    check(rows[0].start == midnight.toEpochMilli() && rows[0].end == nextDay.toEpochMilli() && rows[0].allDay)
    check(rows[1].end - rows[1].start == 3600000L && !rows[1].allDay)
    val slots = agendaSlots(day, zone, rows)
    check(slots.size == 288)
    check(slots[24].isEmpty() && slots[35].isEmpty())
    check(slots[39].size == 2 && slots[50].size == 2 && slots[51].size == 1)
    val fall = LocalDate.of(2026, 11, 1)
    val repeated = fall.atTime(1, 30)
    val duplicates = zone.rules.getValidOffsets(repeated).mapIndexed { index, offset ->
        val start = repeated.toInstant(offset).toEpochMilli()
        Agenda("반복 시간 $index", start, start + 300000L, false, "fixture")
    }
    check(agendaSlots(fall, zone, duplicates)[18].size == 2)
    check(requests.count { it == "events" } == 3)
    check((runCatching { api.events(listOf("forbidden"), day, zone, "test") }.exceptionOrNull() as CalendarHttpError).status == 403)
}
