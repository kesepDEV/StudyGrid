package app.studygrid
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject
import org.json.JSONTokener

@Composable internal fun BackupMenu(vm:GridViewModel){
 val context=LocalContext.current
 val engine=remember{WebView(context).apply{settings.javaScriptEnabled=true;settings.blockNetworkLoads=true;settings.allowFileAccess=false;settings.allowContentAccess=false}}
 val codec=remember{context.assets.open("backup.js").bufferedReader().use{it.readText()}}
 DisposableEffect(engine){onDispose{engine.destroy()}}
 var file by remember{mutableStateOf<JSONObject?>(null)}
 var replace by remember{mutableStateOf(false)}
 var confirm by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf("")}
 var live by remember{mutableStateOf(true)}
 DisposableEffect(Unit){onDispose{live=false}}
 fun process(input:JSONObject,apply:Boolean){
  val snapshot=vm.backup()
  val owner=vm.user
  val script="JSON.stringify((function(){"+codec+";try{return {data:restoreBackup(JSON.parse("+JSONObject.quote(snapshot.toString())+"),JSON.parse("+JSONObject.quote(input.toString())+"),"+replace+")}}catch(e){return {error:String(e.message)}}})())"
  engine.evaluateJavascript(script){result->if(live)runCatching{
   val envelope=JSONObject(JSONTokener(result).nextValue() as String);check(!envelope.has("error")){envelope.optString("error")}
   if(apply){check(vm.user==owner&&snapshot.getJSONObject("data").toString()==vm.backup().getJSONObject("data").toString());vm.restoreBackup(envelope.getJSONObject("data"));file=null;status="복원이 완료됐어요."}
   else{file=input;fun count(d:JSONObject)=listOf("subjects","plans","sessions","manualRecords").sumOf{d.getJSONArray(it).length()}
    val d=input.getJSONObject("data");val duplicates=count(snapshot.getJSONObject("data"))+count(d)-count(envelope.getJSONObject("data"));status="기존 또는 중복 "+duplicates+"개 · "+input.getString("exportedAt")+" · "+input.getString("sourcePlatform")+" · 과목 "+d.getJSONArray("subjects").length()+" · 계획 "+d.getJSONArray("plans").length()+" · 세션 "+d.getJSONArray("sessions").length()+" · 수동 기록 "+d.getJSONArray("manualRecords").length()}
  }.onFailure{status=it.message?:"백업을 읽지 못했어요."}}
 }
 val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)runCatching{requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(vm.backup().toString())};status="백업을 저장했어요."}.onFailure{status="저장 실패"}}
 val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)runCatching{file=null;replace=false;val buffer=java.io.ByteArrayOutputStream();requireNotNull(context.contentResolver.openInputStream(uri)).use{stream->val block=ByteArray(8192);while(true){val n=stream.read(block);if(n<0)break;require(buffer.size()+n<=8000000);buffer.write(block,0,n)}};process(JSONObject(buffer.toString("UTF-8")),false)}.onFailure{status="파일 형식 또는 크기를 확인하세요."}}
 Text("진행 중인 타이머를 종료한 뒤 복원하세요.")
 TextButton(onClick={save.launch("StudyGrid-Backup-"+java.time.LocalDate.now()+".json")}){Text("JSON 백업 내보내기")}
 TextButton(onClick={load.launch(arrayOf("application/json","text/*","application/octet-stream"))}){Text("JSON 백업 불러오기")}
 Text(status)
 if(file!=null){TextButton(onClick={replace=!replace}){Text(if(replace)"전체 교체 · 기존 학습 데이터 교체" else "병합 · 기존 기록 유지")};Button(enabled=vm.running==null,onClick={confirm=true}){Text("복원 확인")}}
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(if(replace)"현재 기록을 모두 교체할까요?" else "기존 데이터에 병합할까요?")},text={Text(if(replace)"기존 기록은 사라집니다. 취소 후 먼저 내보낼 수 있어요." else "동일한 기록은 한 번만 보관합니다.")},confirmButton={TextButton(onClick={confirm=false;file?.let{process(it,true)}}){Text("복원 실행")}},dismissButton={TextButton(onClick={confirm=false}){Text("취소")}})
}
