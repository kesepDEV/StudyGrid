package app.studygrid

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable internal fun foreground(activity:androidx.activity.ComponentActivity):Boolean{
 var visible by remember{mutableStateOf(activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
 DisposableEffect(activity){val listener=LifecycleEventObserver{_,_->visible=activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
 activity.lifecycle.addObserver(listener);onDispose{activity.lifecycle.removeObserver(listener)}}
 return visible
}

@Composable internal fun LinksMenu(activity:Activity,music:MediaLink,cal:CalendarLink,connect:()->Unit,vm:GridViewModel){
 val prefs=activity.getSharedPreferences("integration",0)
 var actions by remember{mutableStateOf(prefs.getBoolean("actions",true))}
 var today by remember{mutableStateOf(prefs.getBoolean("today",true))}
 SectionTitle("음악");Text(if(music.enabled)(if(music.player!=null)music.player!!.track.name+" · "+music.source else "켜짐 · 멜론, 유튜브 뮤직, Spotify 등 어떤 앱이든 보여요") else "꺼짐 · 알림 접근 권한을 켜면 재생 중인 곡이 보여요")
 Row{TextButton(onClick={music.stop();music.start(true)}){Text(if(music.enabled)"권한 설정 열기" else "음악 연결")}}
 HorizontalDivider();SectionTitle("Google Calendar");Text(cal.label)
 Text("선택한 캘린더의 일정을 읽어 기록 위에 표시해요.",color=muted)
 Row{TextButton(onClick=connect){Text(if(cal.enabled)"다시 연결" else "Google 계정 연결")};if(cal.enabled)TextButton(onClick=cal::unlink){Text("연결 해제")}}
 if(cal.enabled){cal.choices.forEach{(id,name)->Row{Checkbox(id in cal.selected,{cal.select(id,it)});Text(name)}}
 Row{Checkbox(cal.overlay,{cal.overlay(it)});Text("기록 위에 일정 표시")}}
 HorizontalDivider();SectionTitle("집중 알림")
 Row{Switch(actions,{actions=it;prefs.edit().putBoolean("actions",it).apply();vm.refreshNotification()});Text("  알림에서 타이머 조작")}
 Row{Switch(today,{today=it;prefs.edit().putBoolean("today",it).apply();vm.refreshNotification()});Text("  쉬는 중에도 오늘 계획 알림 (Now Bar)")}
 TextButton(onClick={activity.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,activity.packageName))}){Text("시스템 알림 설정")}
}
internal fun agendaTime(e:Agenda):String{
 if(e.allDay)return "종일"
 val format=DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
 return format.format(Instant.ofEpochMilli(e.start))+"–"+format.format(Instant.ofEpochMilli(e.end))
}
@Composable internal fun AgendaDetail(events:List<Agenda>,close:()->Unit){
 StudioSheet("Google Calendar 일정",close){events.forEach{Text(it.title,style=MaterialTheme.typography.titleMedium);Text(agendaTime(it),color=muted);HorizontalDivider()}}
}

@Composable internal fun authorizeCalendar(cal:CalendarLink,visible:Boolean):()->Unit{
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){cal.result(it.data)}
 LaunchedEffect(cal,visible){if(visible && cal.enabled)cal.authorize(false){}}
 LaunchedEffect(cal,cal.revision,visible){if(visible && cal.enabled)cal.calendars()}
 return {cal.authorize(true){launcher.launch(IntentSenderRequest.Builder(it).build())}}
}
@Composable internal fun loadAgenda(cal:CalendarLink,day:LocalDate,visible:Boolean,until:LocalDate=day.plusDays(1)):List<Agenda>{
 var rows by remember(cal,day,until,cal.selected,cal.enabled){mutableStateOf(emptyList<Agenda>())}
 LaunchedEffect(cal,day,until,visible,cal.revision,cal.calendarLoad,cal.selected,cal.enabled){
  if(visible && cal.enabled){while(true){rows=cal.events(day,until);delay(300000)}}
 };return rows
}
