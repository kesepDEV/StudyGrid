package app.studygrid

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant

/**
 * The LIVE screen itself is the PWA's /live page in a WebView, so both platforms run one WebRTC
 * implementation. The page borrows the session through window.StudyGridHost and asks for the camera
 * only on the child's side (video only; the microphone is never requested).
 */
private const val LIVE_HOST="stdgrid.vercel.app"

@SuppressLint("SetJavaScriptEnabled")
@Composable internal fun LiveWebView(url:String,token:()->String?,close:()->Unit){
 BackHandler(onBack=close)
 val main=remember{Handler(Looper.getMainLooper())}
 AndroidView({context->WebView(context).apply{
  settings.javaScriptEnabled=true;settings.domStorageEnabled=true;settings.mediaPlaybackRequiresUserGesture=false
  setBackgroundColor(android.graphics.Color.BLACK)
  // The session is lent only to StudyGrid's own page: other sites never load here, and token() answers
  // only while the page on screen is stdgrid.vercel.app (the bridge is called off the main thread).
  val trusted=java.util.concurrent.atomic.AtomicBoolean(false)
  webViewClient=object:WebViewClient(){
   override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=request.url.let{it.scheme!="https"||it.host!=LIVE_HOST}
   override fun onPageStarted(view:WebView,url:String?,favicon:android.graphics.Bitmap?){trusted.set(android.net.Uri.parse(url.orEmpty()).let{it.scheme=="https"&&it.host==LIVE_HOST})}
  }
  addJavascriptInterface(object{
   @JavascriptInterface fun token():String=if(trusted.get())token().orEmpty() else ""
   @JavascriptInterface fun close(){main.post(close)}
  },"StudyGridHost")
  webChromeClient=object:WebChromeClient(){
   override fun onPermissionRequest(request:PermissionRequest){
    val video=request.resources.filter{it==PermissionRequest.RESOURCE_VIDEO_CAPTURE}.toTypedArray()
    val allowed=context.checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED
    main.post{if(video.isNotEmpty()&&allowed&&request.origin.scheme=="https"&&request.origin.host==LIVE_HOST)request.grant(video) else request.deny()}
   }
  }
  loadUrl(url)
 }},Modifier.fillMaxSize().background(Color.Black),onRelease={it.destroy()})
}

private fun mmss(ms:Long)=(ms.coerceAtLeast(0)/1000).let{"%d:%02d".format(it/60,it%60)}

/** Child side: watches for guardian requests and handles 거절 / 잠시만요 / 수락, then opens the LIVE screen. */
@Composable internal fun LiveInbox(g:Guardians,visible:Boolean,open:(String)->Unit){
 val scope=rememberCoroutineScope();val context=LocalContext.current
 var req by remember{mutableStateOf<JSONObject?>(null)};var now by remember{mutableLongStateOf(System.currentTimeMillis())};var accepting by remember{mutableStateOf<String?>(null)}
 val camera=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->val id=accepting;accepting=null
  if(id!=null&&granted)scope.launch{runCatching{g.respondLive(id,"accept")}.onSuccess{req=null;open(id)}.onFailure{req=null}}}
 // Polls whenever the app is in front and signed in, so a request shows here as well as in the notification.
 LaunchedEffect(visible,g.me){
  if(!visible||g.me==null)return@LaunchedEffect
  while(true){runCatching{g.pendingLive()}.onSuccess{p->req=p?:req?.takeIf{it.optString("state")=="wait"&&System.currentTimeMillis()<runCatching{Instant.parse(it.getString("wait_until")).toEpochMilli()}.getOrDefault(0L)}};repeat(3){now=System.currentTimeMillis();delay(1000)}}
 }
 // The sheet itself buzzes too, so a request is hard to miss while the screen is on (Ambient Mode).
 val ringing=req?.takeIf{it.optString("state")=="ringing"}?.getString("id")
 LaunchedEffect(ringing){
  if(ringing==null){context.getSystemService(android.app.NotificationManager::class.java).cancel(Push.LIVE_NOTIFICATION);return@LaunchedEffect}
  val vibrator=context.getSystemService(android.os.Vibrator::class.java)
  repeat(3){runCatching{vibrator?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0,500,250,500),-1))};delay(4000)}
 }
 val r=req?:return
 val id=r.getString("id");val name=r.optString("guardian_name").ifBlank{"보호자"}
 fun accept(){if(context.checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)scope.launch{runCatching{g.respondLive(id,"accept")}.onSuccess{req=null;open(id)}.onFailure{req=null}} else {accepting=id;camera.launch(Manifest.permission.CAMERA)}}
 if(r.optString("state")=="wait"){
  val left=runCatching{Instant.parse(r.getString("wait_until")).toEpochMilli()}.getOrDefault(now)-now
  Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),contentAlignment=Alignment.TopCenter){
   Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xF51E1A30)).border(1.dp,Color.White.copy(.16f),RoundedCornerShape(24.dp)).padding(start=16.dp,end=8.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
    Text("✋",fontSize=20.sp)
    Column(Modifier.weight(1f)){Text("\"잠시만요\" 보냄",fontWeight=FontWeight.SemiBold,color=ink);Text("준비되면 눌러요 · ${mmss(left)} 남음",fontSize=12.sp,color=muted)}
    GlassButton("LIVE 시작",tinted=true){accept()}
   }
  }
  return
 }
 Box(Modifier.fillMaxSize().background(Color.Black.copy(.55f)).clickable(enabled=false){},contentAlignment=Alignment.BottomCenter){
  Column(Modifier.navigationBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(0xF5221C3A)).border(1.dp,Color.White.copy(.16f),RoundedCornerShape(32.dp)).padding(horizontal=20.dp,vertical=26.dp),
   horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
   Box(Modifier.size(72.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFF472B6),Color(0xFF4C1D95)))),contentAlignment=Alignment.Center){Text(name.take(1),fontSize=28.sp,fontWeight=FontWeight.Bold,color=Color.White)}
   Text(name+"님이 LIVE를 요청했어요",fontSize=20.sp,fontWeight=FontWeight.Bold,color=ink,textAlign=TextAlign.Center)
   Text("영상만 · 소리 없음 · 녹화 안 함",fontSize=14.sp,color=muted)
   Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.SpaceAround){
    listOf(Triple("거절",Color(0xFF3F1D1D),"✕"),Triple("잠시만요",Color.White.copy(.1f),"✋"),Triple("수락",Color(0xFF15803D),"●")).forEach{(label,bg,icon)->
     Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.clickable(role=Role.Button){
      when(label){"수락"->accept();"잠시만요"->scope.launch{runCatching{g.respondLive(id,"wait")}.onSuccess{req=it}.onFailure{req=null}};else->scope.launch{runCatching{g.respondLive(id,"decline")};req=null}}}){
      Box(Modifier.size(64.dp).clip(CircleShape).background(bg),contentAlignment=Alignment.Center){Text(icon,fontSize=22.sp,color=Color.White)}
      Text(label,fontSize=13.sp,color=ink2)
     }
    }
   }
   val left=60_000-(now-runCatching{Instant.parse(r.getString("created_at")).toEpochMilli()}.getOrDefault(now))
   Text("${mmss(left)} 안에 응답이 없으면 자동으로 끝나요",fontSize=12.sp,color=muted)
  }
 }
}

internal fun liveUrl(vararg params:Pair<String,String>)="https://stdgrid.vercel.app/live?"+params.joinToString("&"){(k,v)->k+"="+URLEncoder.encode(v,"UTF-8")}
