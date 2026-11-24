package app.studygrid

import android.app.Activity
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import com.spotify.protocol.client.Subscription
import com.spotify.protocol.types.PlayerState

internal data class Song(val name:String,val artist:String,val duration:Long)
internal data class Playback(val track:Song,val isPaused:Boolean,val playbackPosition:Long,val prev:Boolean,val next:Boolean)
internal class SpotifyReturn:Activity(){
 override fun onCreate(state:android.os.Bundle?){super.onCreate(state)
  val uri=intent.data;val p=getSharedPreferences("spotify-pkce",0)
  if(uri?.scheme=="app.studygrid"&&uri.host=="spotify-callback"&&p.contains("state")&&uri.getQueryParameter("state")==p.getString("state",null)&&p.contains("verifier")&&System.currentTimeMillis()-p.getLong("issued",0) in 0..600000){
   p.edit().remove("state").putString("code",uri.getQueryParameter("code").orEmpty()).commit()
   startActivity(android.content.Intent(this,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))
  };finish()
 }
}
internal class SpotifyLink(private val activity:Activity){
 private val prefs=activity.getSharedPreferences("spotify-pkce",0)
 private val scope=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.Main.immediate)
 private val http=okhttp3.OkHttpClient()
 private val mutex=kotlinx.coroutines.sync.Mutex()
 private var polling:kotlinx.coroutines.Job?=null
 var enabled by mutableStateOf(prefs.contains("refresh"));private set
 var label by mutableStateOf(if(enabled)"연결됨" else "미연결");private set
 var player by mutableStateOf<Playback?>(null);private set
 var cover by mutableStateOf<Bitmap?>(null);private set
 var observed=0L;private set
 private var artwork=""
 private val redirect="https://stdgrid.vercel.app/spotify"
 private fun random()=ByteArray(32).also(java.security.SecureRandom()::nextBytes)
 private fun base(bytes:ByteArray)=android.util.Base64.encodeToString(bytes,11)
 fun start(interactive:Boolean){
  if(!interactive){visibility(true);return}
  val verifier=base(random());val state="sgandroid-"+random().joinToString(""){"%02x".format(it)}
  prefs.edit().putString("state",state).putString("verifier",verifier).putLong("issued",System.currentTimeMillis()).remove("code").commit()
  val id=BuildConfig.SPOTIFY_CLIENT_ID
  prefs.edit().putString("pendingClient",id).commit()
  val url=android.net.Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
   .appendQueryParameter("client_id",id).appendQueryParameter("response_type","code")
   .appendQueryParameter("redirect_uri",redirect).appendQueryParameter("state",state)
   .appendQueryParameter("code_challenge_method","S256")
   .appendQueryParameter("code_challenge",base(java.security.MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())))
   .appendQueryParameter("scope","user-read-playback-state user-modify-playback-state")
  runCatching{activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,url.build()))}.onFailure{label="로그인 브라우저를 열 수 없어요"}
 }
 private suspend fun request(req:okhttp3.Request)=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){http.newCall(req).execute().use{if(!it.isSuccessful)throw IllegalStateException("Spotify HTTP "+it.code);it.body?.string().orEmpty()}}
 private suspend fun token():String=mutex.withLock{
  val code=prefs.getString("code",null)
  if(code==null&&prefs.getLong("expiry",0)>System.currentTimeMillis()+30000)return@withLock prefs.getString("access","")!!
  val client=prefs.getString(if(code!=null)"pendingClient" else "client","").orEmpty()
  require(client.matches(Regex("[a-fA-F0-9]{32}"))){"Spotify 공개 설정을 확인하세요"}
  val form=okhttp3.FormBody.Builder().add("client_id",client)
  if(code!=null){prefs.edit().remove("code").apply();require(code.isNotBlank()){"로그인 취소"};form.add("grant_type","authorization_code").add("code",code).add("code_verifier",prefs.getString("verifier","")!!).add("redirect_uri",redirect)}
  else form.add("grant_type","refresh_token").add("refresh_token",requireNotNull(prefs.getString("refresh",null)))
  val json=org.json.JSONObject(request(okhttp3.Request.Builder().url("https://accounts.spotify.com/api/token").post(form.build()).build()))
  val access=json.getString("access_token");val edit=prefs.edit().putString("client",client).remove("pendingClient").putString("access",access).putLong("expiry",System.currentTimeMillis()+json.getLong("expires_in")*1000).remove("verifier")
  if(json.has("refresh_token"))edit.putString("refresh",json.getString("refresh_token"));edit.apply();enabled=true;access
 }
 private suspend fun poll(){
  val res=request(okhttp3.Request.Builder().url("https://api.spotify.com/v1/me/player").header("Authorization","Bearer "+token()).build())
  val json=if(res.isBlank())null else org.json.JSONObject(res);val item=json?.optJSONObject("item")
  if(item==null){player=null;cover=null;artwork="";label="재생 중인 곡 없음";return}
  val artists=item.optJSONArray("artists");val artist=(0 until (artists?.length()?:0)).joinToString(", "){artists!!.getJSONObject(it).optString("name")}
  val off=json.optJSONObject("actions")?.optJSONObject("disallows")
  player=Playback(Song(item.optString("name"),artist,item.optLong("duration_ms")),!json.optBoolean("is_playing"),json.optLong("progress_ms"),off?.optBoolean("skipping_prev")!=true,off?.optBoolean("skipping_next")!=true);observed=SystemClock.elapsedRealtime();label="연결됨"
  val art=item.optJSONObject("album")?.optJSONArray("images")?.optJSONObject(1)?.optString("url").orEmpty()
  if(art!=artwork){artwork=art;cover=null;if(art.startsWith("https://"))cover=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){http.newCall(okhttp3.Request.Builder().url(art).build()).execute().use{android.graphics.BitmapFactory.decodeStream(it.body?.byteStream())}}}
 }
 fun visibility(visible:Boolean){polling?.cancel();if(!visible||(!enabled&&!prefs.contains("code")))return
  // Keep polling after errors (network, no active device, rate limit) instead of stopping until the next resume.
  polling=scope.launch{var wait=6000L;while(isActive){try{poll();wait=6000L}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){label=e.message?:"다시 연결하세요";player=null;if(e.message?.contains("401")==true)prefs.edit().putLong("expiry",0).apply();wait=minOf(wait*2,60000L)};kotlinx.coroutines.delay(wait)}}
 }
 fun dispose(){scope.cancel()}
 fun stop(){polling?.cancel()}
 fun unlink(){scope.coroutineContext.cancelChildren();prefs.edit().clear().apply();enabled=false;player=null;cover=null;label="미연결"}
 fun control(key:String){scope.launch{try{val cmd=when(key){"prev"->"previous";"next"->"next";else->if(player?.isPaused==true)"play" else "pause"}
  val req=okhttp3.Request.Builder().url("https://api.spotify.com/v1/me/player/"+cmd).header("Authorization","Bearer "+token())
  request(req.method(if(cmd=="next"||cmd=="previous")"POST" else "PUT",okhttp3.FormBody.Builder().build()).build());poll()
 }catch(e:Exception){label="재생 제어 실패 · "+e.message}}}
}
@Composable internal fun MusicRow(link:SpotifyLink,controls:Boolean,now:Long,ambient:Boolean=false){
 val state=link.player?:return;val track=state.track?:return
 Column(horizontalAlignment=if(ambient)androidx.compose.ui.Alignment.CenterHorizontally else androidx.compose.ui.Alignment.Start){
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){link.cover?.let{Image(it.asImageBitmap(),"앨범 표지",Modifier.size(42.dp))}
 Column{Text(track.name,style=MaterialTheme.typography.titleMedium);Text(track.artist+if(ambient){if(state.isPaused)" · 일시정지" else " · 재생 중"}else " · Spotify",style=MaterialTheme.typography.bodySmall)}}
 if(controls || ambient){
  val pos=remember(state,now){state.playbackPosition+if(state.isPaused)0L else ((SystemClock.elapsedRealtime()-link.observed).coerceAtLeast(0)).toLong()}
  LinearProgressIndicator(progress={if(track.duration>0)(pos.toFloat()/track.duration).coerceIn(0f,1f) else 0f},modifier=Modifier.fillMaxWidth())
  if(controls)Row{TextButton(enabled=state.prev,onClick={link.control("prev")}){Text("이전 곡")};TextButton(onClick={link.control("play")}){Text(if(state.isPaused)"재생" else "음악 정지")};TextButton(enabled=state.next,onClick={link.control("next")}){Text("다음 곡")}}
  if(controls && (!state.next || !state.prev))Text("곡 이동은 Spotify 재생 권한에 따라 제한돼요.",style=MaterialTheme.typography.bodySmall)
 }}
}
