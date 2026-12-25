package app.studygrid

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** First-run tutorial: pick 학생 or 보호자, then the few setup steps that matter for that role. */
internal object Onboarding{
 private const val PREFS="studygrid-onboarding"
 fun done(activity:Activity)=activity.getSharedPreferences(PREFS,0).getBoolean("done",false)
 fun finish(activity:Activity,role:String?){activity.getSharedPreferences(PREFS,0).edit().putBoolean("done",true).apply{if(role!=null)putString("role",role)}.apply()}
}

private enum class Step{Welcome,Sync,Spotify,StudentDone,ParentSync,Invite,Updates,ParentDone}
private val student=listOf(Step.Welcome,Step.Sync,Step.Spotify,Step.StudentDone)
private val parent=listOf(Step.ParentSync,Step.Invite,Step.Updates,Step.ParentDone)

@Composable internal fun OnboardingScreen(activity:Activity,google:GoogleSession,music:MediaLink,guardians:Guardians,visible:Boolean,close:()->Unit){
 var role by remember{mutableStateOf<String?>(null)};var index by remember{mutableIntStateOf(0)}
 val steps=if(role=="parent")parent else student
 fun finish(){Onboarding.finish(activity,role);close()}
 BackHandler{if(role==null)finish() else if(index>0)index-- else role=null}
 Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1D1830),Color(0xFF07060C)))).clickable(enabled=false){}){
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=24.dp)){
   Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically){
    if(role!=null)Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){steps.indices.forEach{i->Box(Modifier.height(6.dp).width(if(i==index)22.dp else 6.dp).clip(CircleShape).background(if(i<=index)violet else Color.White.copy(.18f)))}}
    Spacer(Modifier.weight(1f))
    Text("건너뛰기",color=muted,fontSize=15.sp,modifier=Modifier.clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button){finish()}.padding(10.dp))
   }
   AnimatedContent(role to index,Modifier.weight(1f),label="onboarding",transitionSpec={(slideInHorizontally{it/4}+fadeIn()).togetherWith(slideOutHorizontally{-it/4}+fadeOut())}){(r,i)->
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top=36.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
     if(r==null)ChooseRole{role=it;index=0}
     else when((if(r=="parent")parent else student)[i]){
      Step.Welcome->Page("👋","StudyGrid에 온 걸 환영해요","공부한 시간을 5분 칸으로 칠하고, 집중 타이머로 오늘을 쌓아가요.\n시작하기 전에 두 가지만 연결해 둘게요."){
       Tip("▦","하루의 기록","5분 한 칸씩, 공부한 과목 색으로 칠해져요.");Tip("◉","집중 타이머","오른쪽 아래 버튼으로 시작하고, 잠금 화면에서도 보여요.");Tip("☾","Ambient Mode","책상 위에 세워두는 시계 화면이에요.")}
      Step.Sync,Step.ParentSync->Page("🔐","Google 계정으로 로그인",if(r=="parent")"자녀와 연결하려면 로그인이 필요해요. 자녀가 쓰는 계정과 다른, 보호자 본인 계정으로 로그인해 주세요." else "로그인하면 휴대폰·태블릿·PC 어디서든 같은 기록을 이어서 볼 수 있어요. 기기를 바꿔도 그대로예요."){
       Card{GoogleAccount(activity,google)}
       if(google.user!=null)Done("로그인했어요")}
      Step.Spotify->Page("🎧","음악 연결","멜론, 유튜브 뮤직, Spotify 등 지금 듣는 음악을 StudyGrid 안에서 보고 넘길 수 있어요. 다음 화면에서 StudyGrid의 알림 접근을 켜주세요. 알림 내용은 읽지 않아요. 지금 안 해도 설정 › 연동 서비스에서 켤 수 있어요."){
       Card{Text(music.label,color=ink2);GlassButton(if(music.enabled)"권한 설정 열기" else "음악 연결",tinted=!music.enabled){music.stop();music.start(true)}}
       if(music.enabled)Done("음악이 연결됐어요")}
      Step.StudentDone->Page("🚀","준비 끝!","오른쪽 아래 집중 버튼을 눌러 오늘 첫 집중을 시작해 보세요.\n보호자와 연결하려면 설정 › 보호자에서 QR을 찍으면 돼요."){}
      Step.Invite->Page("👨‍👩‍👧","자녀 추가하기","① 아래에서 ‘자녀 추가’를 누르면 QR과 6자리 코드가 나와요.\n② 자녀 휴대폰 StudyGrid에서 설정 › 보호자 › QR 찍기.\n③ 자녀가 공유 내용을 확인하고 ‘연결하기’를 누르면 끝.\n코드는 10분 동안 한 번만 쓸 수 있어요."){
       Card{GuardianSettings(activity,guardians,inviteOnly=true)}
       if(guardians.childLinks.isNotEmpty())Done("자녀와 연결됐어요 · 이 계정은 부모 모드로 바뀌어요")}
      Step.Updates->{
       // Re-read when coming back from the system screen.
       val allowed=remember(visible){activity.packageManager.canRequestPackageInstalls()}
       Page("⟳","자동 업데이트 켜기","한 번만 허용해 두면 새 버전이 나올 때 앱이 알아서 조용히 업데이트돼요. 매번 파일을 받아 설치할 필요가 없어요."){
        Card{
         Text(if(allowed)"설치 권한이 켜져 있어요" else "‘이 출처 허용’을 켜고 돌아와 주세요",color=ink2)
         if(!allowed)GlassButton("설치 권한 허용하기",tinted=true){activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}
        }
        if(allowed){Done("자동 업데이트가 켜졌어요");LaunchedEffect(Unit){Updater.schedule(activity)}}
        Text("첫 업데이트 때만 ‘설치’ 확인 알림이 한 번 와요.",color=muted,fontSize=13.sp)}}
      Step.ParentDone->Page("✅","준비 끝!","자녀가 공부를 시작하면 홈에서 바로 보여요. ‘LIVE로 확인’은 자녀가 수락할 때만 영상으로 열려요."){}
     }
    }
   }
   if(role!=null){
    val last=index==steps.lastIndex
    Row(Modifier.fillMaxWidth().padding(bottom=16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
     GlassButton("이전",Modifier.weight(1f)){if(index>0)index-- else role=null}
     GlassButton(if(last)"시작하기" else "다음",Modifier.weight(2f),tinted=true){if(last)finish() else index++}
    }
   }
  }
 }
}

@Composable private fun ChooseRole(pick:(String)->Unit){
 Text("StudyGrid",color=violetInk,fontWeight=FontWeight.SemiBold,fontSize=15.sp)
 Text("누가 사용하나요?",color=ink,fontSize=32.sp,fontWeight=FontWeight.Bold,lineHeight=38.sp)
 Text("고른 쪽에 맞춰 꼭 필요한 설정만 안내해 드릴게요.",color=muted,fontSize=15.sp)
 Spacer(Modifier.height(8.dp))
 RoleCard("🎒","학생","공부 시간을 기록하고 집중해요"){pick("student")}
 RoleCard("👨‍👩‍👧","보호자","자녀의 공부를 함께 확인해요"){pick("parent")}
}

@Composable private fun RoleCard(icon:String,title:String,body:String,click:()->Unit){
 Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(Color.White.copy(.13f),Color.White.copy(.05f)))).border(1.dp,Color.White.copy(.14f),RoundedCornerShape(26.dp))
  .clickable(role=Role.Button,onClick=click).padding(22.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
  Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(violet.copy(.18f)),contentAlignment=Alignment.Center){Text(icon,fontSize=28.sp)}
  Column(Modifier.weight(1f)){Text(title,color=ink,fontSize=20.sp,fontWeight=FontWeight.Bold);Text(body,color=muted,fontSize=14.sp)}
  Text("›",color=muted,fontSize=26.sp)
 }
}

@Composable private fun Page(icon:String,title:String,body:String,content:@Composable ColumnScope.()->Unit){
 Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(violet.copy(.18f)),contentAlignment=Alignment.Center){Text(icon,fontSize=30.sp,color=violetInk)}
 Text(title,color=ink,fontSize=28.sp,fontWeight=FontWeight.Bold,lineHeight=34.sp)
 Text(body,color=ink2,fontSize=15.sp,lineHeight=23.sp)
 Spacer(Modifier.height(4.dp))
 Column(verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}

@Composable private fun Card(content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(.07f)).border(1.dp,Color.White.copy(.12f),RoundedCornerShape(24.dp)).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}

@Composable private fun Tip(icon:String,title:String,body:String){
 Row(horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
  Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.08f)),contentAlignment=Alignment.Center){Text(icon,color=violetInk,fontSize=18.sp)}
  Column{Text(title,color=ink,fontWeight=FontWeight.SemiBold);Text(body,color=muted,fontSize=13.sp)}
 }
}

@Composable private fun Done(text:String){
 Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
  Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF15803D)),contentAlignment=Alignment.Center){Text("✓",color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold)}
  Text(text,color=Color(0xFF86EFAC),fontWeight=FontWeight.SemiBold,fontSize=14.sp)
 }
}

/**
 * Settings row for the lock-screen Live Update (Android 16+). Galaxy keeps third-party Live Updates out of the
 * Now Bar unless Developer options > "Live notifications for all apps" is on; other phones have a per-app switch.
 */
@Composable internal fun NowBarRow(activity:Activity,visible:Boolean){
 if(android.os.Build.VERSION.SDK_INT<36)return
 val samsung=android.os.Build.MANUFACTURER.equals("samsung",true)
 val allowed=remember(visible){activity.getSystemService(android.app.NotificationManager::class.java).canPostPromotedNotifications()}
 var help by remember{mutableStateOf(false)}
 MenuRow(if(samsung)"나우바에 집중 표시" else "실시간 알림(Live Update)",when{!allowed->"꺼짐";samsung->"설정 방법";else->"켜짐"}){
  if(!allowed)runCatching{activity.startActivity(Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS").putExtra(Settings.EXTRA_APP_PACKAGE,activity.packageName))}
  else if(samsung)help=!help
 }
 if(samsung&&help)Column(Modifier.padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("갤럭시는 허용된 앱만 나우바에 보여줘요. 한 번만 켜두면 집중할 때 잠금화면 나우바와 상단 칩에 타이머가 떠요.",color=ink2,fontSize=14.sp,lineHeight=21.sp)
  Text("① 설정 › 휴대전화 정보 › 소프트웨어 정보 › 빌드번호 7번 누르기\n② 설정 › 개발자 옵션 › ‘모든 앱의 실시간 알림(Live notifications for all apps)’ 켜기\n③ 설정 › 잠금화면 › 나우바에서 실시간 알림 켜기",color=muted,fontSize=13.sp,lineHeight=20.sp)
  GlassButton("개발자 옵션 열기",tinted=true){
   runCatching{activity.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))}.onFailure{activity.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))}
  }
 }
}
