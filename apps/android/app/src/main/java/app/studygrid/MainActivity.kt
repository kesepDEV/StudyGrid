package app.studygrid

import androidx.compose.ui.graphics.rememberGraphicsLayer
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.combinedClickable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity:ComponentActivity(){
 /** A widget's ▶ or the resting notification's button: start that plan. */
 private fun handle(intent:android.content.Intent?){
  val id=intent?.getStringExtra("startPlan")?:return;intent.removeExtra("startPlan")
  val vm=(application as StudyApp).model;vm.plans.find{it.id==id}?.let(vm::startPlan)
 }
 override fun onNewIntent(intent:android.content.Intent){super.onNewIntent(intent);setIntent(intent);handle(intent)}
 override fun onResume(){super.onResume();TodayGlance.soon(this,(application as StudyApp).model)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);handle(intent);setContent {MaterialTheme(typography=premiumTypography(),colorScheme=darkColorScheme(primary=Color(0xFFA78BFA),onPrimary=Color.White,background=Color.Black,onBackground=Color(0xFFF5F5F7),onSurface=Color(0xFFF5F5F7),onSurfaceVariant=Color(0xFFA1A1AA),surface=Color(0xFF151519),surfaceContainerHigh=Color(0xFF1C1C22),secondaryContainer=Color(0x47A78BFA),onSecondaryContainer=Color.White,outline=Color(0x33FFFFFF),outlineVariant=Color(0x1FFFFFFF))){StudyGrid((application as StudyApp).model)}}}
}
/** Off only in UI screenshot tests, whose clock would otherwise never go idle. */
@JvmField internal var backgroundLoops=true
internal fun color(hex:String)=runCatching {Color(android.graphics.Color.parseColor(hex))}.getOrDefault(Color.Gray)

@Composable internal fun Glass(content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().glassSkin(Finish.Regular).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun StudyGrid(vm:GridViewModel) {
 val context=androidx.compose.ui.platform.LocalContext.current
 var tab by remember {mutableIntStateOf(0)}
 var day by remember {mutableStateOf(LocalDate.now())}
 var selected by remember {mutableStateOf<String?>("math")}
 var settingsPage by remember {mutableStateOf("")}
 androidx.activity.compose.BackHandler(settingsPage.isNotEmpty()){settingsPage=""}
 var email by remember {mutableStateOf("")};var password by remember {mutableStateOf("")}
 var period by remember {mutableIntStateOf(1)}
 var now by remember {mutableLongStateOf(System.currentTimeMillis())}
 val activity=context as androidx.activity.ComponentActivity
 val google=remember(activity){GoogleSession(activity)}
 val sync=remember(activity,vm){DeviceSync(activity,vm,google)}
 val guardians=remember(google,sync){Guardians(google,sync)}
 val scope=rememberCoroutineScope()
 var liveScreen by remember{mutableStateOf<String?>(null)}
 val parentMode=guardians.parent
 // Links follow the signed-in account; a parent's children refresh every 15 s while the app is visible.
 LaunchedEffect(google.user?.optString("id")){if(backgroundLoops)launch{while(true){delay(60_000);runCatching{guardians.refresh()}}};runCatching{guardians.refresh()}
  // This device receives pushes (guardian requests) for whoever is signed in.
  if(backgroundLoops)google.fresh()?.let{runCatching{Push.register(it)}}}
 LaunchedEffect(parentMode){if(parentMode)while(true){if(activity.hasWindowFocus())runCatching{guardians.loadChildren()};kotlinx.coroutines.delay(15000)}}
 DisposableEffect(sync){onDispose{sync.close()}}
 LaunchedEffect(sync){if(backgroundLoops)sync.loop()}
 LaunchedEffect(Unit){if(backgroundLoops)Updater.schedule(activity)}
 // First-run tutorial (학생/보호자); tests (backgroundLoops=false) skip it.
 var tutorial by remember{mutableStateOf(backgroundLoops&&!Onboarding.done(activity))}
 LaunchedEffect(vm.grid.subjects){kotlinx.coroutines.delay(450);sync.retry()}
 val visible=foreground(activity)
 val permission=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){vm.refreshNotification()}
 val prefs=context.getSharedPreferences("integration",0)
 var askNotifications by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
 LaunchedEffect(vm.running?.id,visible){if(vm.running!=null && visible){vm.refreshNotification();if(android.os.Build.VERSION.SDK_INT>=33 && !prefs.getBoolean("asked",false) && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)askNotifications=true}}
 fun dismissPrompt(){askNotifications=false;prefs.edit().putBoolean("asked",true).apply()}
 if(askNotifications && vm.running!=null)AlertDialog(onDismissRequest=::dismissPrompt,title={Text("집중 타이머 알림")},text={Text("화면을 잠가도 알림에서 시간을 확인하고 집중을 일시정지하거나 종료할 수 있어요.")},confirmButton={TextButton(onClick={dismissPrompt();permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)}){Text("알림 허용")}},dismissButton={TextButton(onClick=::dismissPrompt){Text("나중에")}})
 androidx.activity.compose.BackHandler(tab!=0 && settingsPage.isEmpty()){tab=0;day=LocalDate.now()}
 val grid=vm.display
 val courses=grid.subjects.filterNot{it.archived}
 LaunchedEffect(courses){if(selected!=null && courses.none{it.id==selected})selected=courses.firstOrNull()?.id}
 val daily=grid.millis(day.toString())
 var ambient by remember { mutableStateOf(false) }
 // The root clock ticks every second only while something shows seconds (a running session, Ambient);
 // otherwise once a minute, so an idle Today screen is not recomposed sixty times a minute.
 LaunchedEffect(visible,ambient,vm.ambientLow,vm.running!=null){if(visible&&backgroundLoops)while(true){now=System.currentTimeMillis();delay(if(ambient&&vm.ambientLow||!ambient&&vm.running==null)60000-now%60000 else 1000)}}
 var focusOpen by remember { mutableStateOf(false) }
 val haze=remember{dev.chrisbanes.haze.HazeState()}
 val music=remember(activity){MediaLink(activity)}
 DisposableEffect(music){onDispose{music.dispose()}}
 LaunchedEffect(music,visible){music.visibility(visible)}
 val cal=remember(activity,vm.user){CalendarLink(activity,vm.user?:"guest")}
 val connect=authorizeCalendar(cal,visible)
 // Ask for Calendar read access right after sign-in so it does not need a separate connection step.
 LaunchedEffect(cal,vm.user,visible){if(visible&&vm.user!=null&&!cal.enabled&&!cal.declined)connect()}
 val agendaDay=if(ambient||tab==0)LocalDate.now() else day
 val events=loadAgenda(cal,agendaDay,visible && (ambient || tab==0 || tab==2 && cal.overlay))
 val tomorrow=loadAgenda(cal,LocalDate.now().plusDays(1),visible && (ambient||tab==0))
 var detail by remember{mutableStateOf(emptyList<Agenda>())}
 if(detail.isNotEmpty())AgendaDetail(detail){detail=emptyList()}
 if(vm.failure.isNotBlank())AlertDialog(onDismissRequest={},title={Text("저장 확인")},text={Text(vm.failure)},confirmButton={TextButton(onClick=vm::retry){Text("재시도")}})
 if(vm.handoff.isNotEmpty())AlertDialog(onDismissRequest=vm::clearHandoff,title={Text("집중 전환")},text={Text(vm.handoff)},confirmButton={TextButton(onClick=vm::clearHandoff){Text("확인")}})
 // LIVE requests and the LIVE screen sit above everything, Ambient Mode included.
 val liveOverlay=@Composable{
  if(backgroundLoops)LiveInbox(guardians,visible&&liveScreen==null){id->liveScreen=liveUrl("role" to "child","id" to id)}
  liveScreen?.let{url->LiveWebView(url,{runCatching{guardians.token()}.getOrNull()}){liveScreen=null}}
 }
 if(ambient){Box(Modifier.fillMaxSize()){AmbientDisplay(vm,now,music,(events+tomorrow).distinct(),cal.label){ambient=false};liveOverlay()};return}
 val scene=rememberGraphicsLayer()
 var origin by remember {mutableStateOf(Offset.Zero)}
 Box(Modifier.fillMaxSize()){
 Scaffold(
  contentColor=Color(0xFFF5F4F8),
  containerColor=Color.Black,
  modifier=Modifier.imePadding(),
  bottomBar={
   Column{
    if(!parentMode&&vm.running!=null&&!focusOpen)MiniFocus(vm,now){focusOpen=true}
    Row(verticalAlignment=Alignment.Bottom){
     Box(Modifier.weight(1f)){LiquidNavigation(tab,scene,origin,if(parentMode)listOf(0,4) else listOf(0,1,2,3,4),if(parentMode)mapOf(0 to "자녀") else emptyMap()){ index -> if(index==0)day=LocalDate.now();tab=index }}
     if(!parentMode&&vm.running==null)Box(Modifier.navigationBarsPadding().padding(end=16.dp,bottom=10.dp)){FocusOrb(false,0L){focusOpen=true}}
    }
   }
  }
 ){insets->
  CompositionLocalProvider(LocalHaze provides haze){Box(Modifier.fillMaxSize().onGloballyPositioned{origin=it.positionInRoot()}.drawWithContent{scene.record{this@drawWithContent.drawContent()};drawLayer(scene)}){
  LightField(Modifier.matchParentSize().hazeSource(haze))
  Column(Modifier.fillMaxSize().padding(top=insets.calculateTopPadding()).verticalScroll(key(tab){ rememberScrollState() }).padding(bottom=insets.calculateBottomPadding()).padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
   LaunchedEffect(parentMode,tab){if(parentMode&&tab in 1..3)tab=0}
   // The assistant's line changes with the half hour, today's goal and what is next (same rules as the widgets).
   val line=if(tab==0&&!parentMode)remember(now/60000,vm.running,vm.plans,vm.grid){runCatching{TodayGlance.line(TodayGlance.compute(context,vm))}.getOrNull()} else null
   ScreenHeader(if(tab==0)(if(parentMode)"부모 모드" else todayCaption()) else null,if(tab==0)(if(parentMode)"자녀" else greeting(vm)) else listOf("오늘","계획","기록","분석","설정")[tab],if(vm.user==null)"기기에 저장" else sync.status,{tab=4;settingsPage="계정"},line){if(tab==0&&!parentMode)GlassCircle("Ambient Mode",40.dp,onClick={ambient=true}){LineGlyph("moon",ink,19.dp)}}
   if(vm.serviceIssue.isNotEmpty())TextButton(onClick=vm::refreshNotification){Text(vm.serviceIssue)}
   if(vm.phase==FocusPhase.RecoveryRequired && vm.failure.isEmpty())Text("집중 세션을 일시정지 상태로 복구했어요. 기록에서 시간을 확인한 뒤 재개하거나 종료해 주세요.")
   if((tab==4 && vm.message!="기기에 저장") || vm.busy) Text(vm.message,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
   if(tab in 1..3)CalendarChoice(day,grid){day=it}
   when(tab){
    0,1->if(tab==0&&parentMode)ParentHome(guardians,now){link,status->liveScreen=liveUrl("role" to "guardian","child" to link.child,"name" to link.childName.ifBlank{"자녀"},"status" to status)} else {
     if(tab==0){TodayFocus(vm,now,{id->selected=id;vm.toggle(id);focusOpen=true}){focusOpen=true}}
     if(tab==0 && music.player?.isPaused==false)MusicRow(music,false,now)
     if(tab==0)TodayStudy(vm,now)
     if(tab==0)TodayTimeline(vm,(events+tomorrow).distinct(),cal.label,now,{tab=1;day=LocalDate.now()}){plan->selected=plan.subject;vm.startPlan(plan);focusOpen=true}
     else Plans(vm,day,false,{day=it}){plan->selected=plan.subject;vm.startPlan(plan);focusOpen=true}
     if(tab==0 && events.any{studySubject(it.title,grid.subjects)!=null})Glass{SectionTitle("캘린더 공부 계획");events.filter{studySubject(it.title,grid.subjects)!=null}.forEach{Text(agendaTime(it)+" · "+it.title.drop(3))}}
     if(tab==1)CalendarPlanner(vm,cal,day,connect)
    }
    2->{
     Column {
      Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){courses.forEach {s->SubjectChip(s.name,color(s.color),selected=selected==s.id){selected=s.id}};SubjectChip("지우개",faint,selected=selected==null){selected=null}}

     }
     Glass {
      SectionTitle("하루의 기록");Text("계획 ${vm.plans.filter {it.day==day}.sumOf {it.estimate}}분   ·   기록 ${elapsedText(daily.values.sum())}",style=MaterialTheme.typography.bodySmall,color=muted)
      Text("한 칸 5분",style=MaterialTheme.typography.bodySmall,color=muted)
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){Text("시",fontSize=10.sp,modifier=Modifier.width(24.dp));repeat(12){Text("%02d".format(it*5),fontSize=9.sp,modifier=Modifier.weight(1f))}}
      if(cal.overlay && events.isNotEmpty())TextButton(onClick={detail=events}){Text("▧ Google Calendar · ${events.size}개 일정")}
      val zone=java.time.ZoneId.systemDefault()
      val slots=remember(day,zone,events,cal.overlay){agendaSlots(day,zone,if(cal.overlay)events else emptyList())}
      val labels=remember(slots,grid.subjects){planLabels(slots,grid.subjects)}
      repeat(24){hour->
       Box(Modifier.fillMaxWidth()){
       Row(Modifier.fillMaxWidth().padding(vertical=2.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
        Text("%02d".format(hour),fontSize=11.sp,modifier=Modifier.width(24.dp))
        repeat(12){minute->val slot=hour*12+minute;val subject=grid.subjects.find {it.id==grid.cells[key(day.toString(),slot)]?.subject}
         val overlap=slots.getOrNull(slot).orEmpty()
         Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF29282D)).drawWithContent{val c=grid.cells[key(day.toString(),slot)];var x=0f;c?.shares?.forEach{(id,ms)->val w=(ms/300000f).coerceIn(0f,1f)*size.width;drawRect(color(grid.subjects.find{it.id==id}?.color?:"#999999"),androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Size(w.coerceAtLeast(1f),size.height));x+=w};if(c?.subject==null)overlap.firstNotNullOfOrNull{studySubject(it.title,grid.subjects)}?.let{drawRect(color(it.color).copy(alpha=.30f))};drawContent()}.semantics {contentDescription="${hour}시 ${minute*5}분 ${subject?.name?:"미기록"}"} .then(if(overlap.isEmpty())Modifier.clickable{vm.paint(day.toString(),slot,selected)} else Modifier.combinedClickable(onClick={detail=overlap},onLongClick={vm.paint(day.toString(),slot,selected)})))
        }
       }
       // /sg 계획 이름을 칸 위에 겹쳐 표시 (터치는 아래 칸으로 통과)
       labels.filter{it.hour==hour}.forEach{l->
        BoxWithConstraints(Modifier.matchParentSize().padding(vertical=2.dp)){
         val cw=(maxWidth-24.dp-36.dp)/12
         Box(Modifier.offset(x=27.dp+(cw+3.dp)*l.from).width(cw*l.len+3.dp*(l.len-1)).fillMaxHeight(),contentAlignment=Alignment.Center){
          Text(l.text,fontSize=10.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,color=Color.White.copy(alpha=.92f),modifier=Modifier.padding(horizontal=4.dp))
         }
        }
       }
       }
      }
      Spacer(Modifier.height(14.dp));Text("오늘의 집중  ${elapsedText(daily.values.sum())}",fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.primary)
     }
     SessionTimeline(vm,day)
    }
    3->Insights(vm,day,period){period=it}
    4->{
     // A parent account has no study data of its own, so its subjects and Ambient settings stay hidden.
     if(!parentMode)GroupLabel("학습 환경")
     if(!parentMode)Glass{MenuRow("과목 관리",(courses.size.toString()+"개")){settingsPage="과목 관리"};HorizontalDivider();MenuRow("Ambient Mode",""){settingsPage="Ambient Mode"}}
     GroupLabel("계정 및 연결")
     Glass{MenuRow("보호자",if(parentMode)"부모 모드 · 자녀 ${guardians.childLinks.size}명" else if(guardians.guardianLinks.isNotEmpty())"보호자 ${guardians.guardianLinks.size}명" else ""){settingsPage="보호자"}}
     if(settingsPage=="보호자")StudioSheet("보호자",{settingsPage=""}){GuardianSettings(activity,guardians)
      HorizontalDivider();var pushResult by remember{mutableStateOf("")}
      TextButton(onClick={if(android.os.Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)activity.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),7);scope.launch{pushResult=runCatching{val token=google.saved()!!.getString("access_token");Push.register(token);val r=Push.test(token);if(r.optInt("sent")>0)"이 기기로 테스트 알림을 보냈어요" else "보내지 못했어요 · "+r.optString("error","알 수 없음")}.getOrElse{"보내지 못했어요 · "+it.message}}}){Text("푸시 알림 테스트")}
      if(pushResult.isNotEmpty())Text(pushResult,fontSize=13.sp,color=muted)}
     Glass{MenuRow("계정",""){settingsPage="계정"};HorizontalDivider();MenuRow("연동 서비스","음악 · Calendar"){settingsPage="연동 서비스"}}
     Glass{MenuRow("데이터 관리","JSON 백업 · 복원"){settingsPage="데이터 관리"}}
     if(settingsPage=="데이터 관리")StudioSheet("데이터 관리",{settingsPage=""}){BackupMenu(vm)}
     // Silent updates need "allow installs from StudyGrid" once; re-read when the user comes back from Settings.
     val canInstall=remember(visible){activity.packageManager.canRequestPackageInstalls()}
     Glass{MenuRow("자동 업데이트",if(canInstall)"켜짐" else "설치 권한 허용 필요"){
      if(canInstall)Updater.schedule(activity) else activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+activity.packageName)))}}
     if(android.os.Build.VERSION.SDK_INT>=36)Glass{NowBarRow(activity,visible)}
     Glass{MenuRow("의견 보내기","버그 · 불편한 점 · 원하는 기능"){settingsPage="의견 보내기"};HorizontalDivider();MenuRow("튜토리얼 다시 보기",""){tutorial=true}}
     if(settingsPage=="의견 보내기")StudioSheet("의견 보내기",{settingsPage=""}){FeedbackForm()}
     Text("StudyGrid "+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.bodySmall,color=muted)
     if(settingsPage=="연동 서비스")StudioSheet("연동 서비스",{settingsPage=""}){LinksMenu(activity,music,cal,connect,vm)}
     if(settingsPage=="과목 관리")SubjectManager(vm){settingsPage=""}
     if(settingsPage=="Ambient Mode")StudioSheet("Ambient Mode",{settingsPage=""}){Button(onClick={settingsPage="";ambient=true}){Text("Ambient 열기")};AmbientPreferences(vm)}
     if(settingsPage=="계정")StudioSheet("계정",{settingsPage=""}){

     GoogleAccount(activity,google)
     Text(sync.status);TextButton(onClick={sync.retry()}){Text("동기화 다시 시도")}
    }
   }
   }

  }
  }}
 }
 if(focusOpen)FocusSheet({focusOpen=false}){FocusScreen(vm,now,selected,{selected=it},music,{focusOpen=false},{ambient=true})}
 if(tutorial)OnboardingScreen(activity,google,music,guardians,visible){tutorial=false}
 liveOverlay()
 }
}
