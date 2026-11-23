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
import com.spotify.android.appremote.api.*
import com.spotify.protocol.client.Subscription
import com.spotify.protocol.types.PlayerState

internal class SpotifyLink(private val activity:Activity){
 private val prefs=activity.getSharedPreferences("integration",0)
 var clientId by mutableStateOf(prefs.getString("spotifyClientId",BuildConfig.SPOTIFY_CLIENT_ID).orEmpty());private set
 fun configure(value:String){
  if(value!=clientId){unlink();clientId=value;prefs.edit().putString("spotifyClientId",value).apply()}
 }
 private var remote:SpotifyAppRemote?=null
 private var subscription:Subscription<PlayerState>?=null
 private var generation=0
 private var linking=false
 private var intended=false
 private var inForeground=true
 private val artwork=object:android.util.LruCache<String,Bitmap>(1024*1024){
  override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount.coerceAtLeast(1)
 }
 var enabled by mutableStateOf(prefs.getBoolean("spotify",false));private set
 var label by mutableStateOf("미연결");private set
 var player by mutableStateOf<PlayerState?>(null);private set
 var cover by mutableStateOf<Bitmap?>(null);private set
 private var coverKey=""
 var observed=0L;private set
 fun start(interactive:Boolean){
  if(linking || remote?.isConnected==true)return
  if(!SpotifyAppRemote.isSpotifyInstalled(activity)){label="Spotify 앱을 설치한 뒤 연결해 주세요";return}
  if(!clientId.matches(Regex("[0-9a-fA-F]{32}"))){label="등록한 Spotify 앱의 Client ID를 입력해 주세요";return}
  val key=++generation;linking=true;intended=interactive;label="Spotify 연결 중"
  val params=ConnectionParams.Builder(clientId).setRedirectUri("app.studygrid://spotify-callback").showAuthView(interactive).build()
  SpotifyAppRemote.connect(activity,params,object:Connector.ConnectionListener{
   override fun onConnected(app:SpotifyAppRemote){if(key!=generation){SpotifyAppRemote.disconnect(app);return}
    remote=app;linking=false;intended=false;enabled=true;prefs.edit().putBoolean("spotify",true).apply();label="연결됨"
    if(!inForeground){stop();return}
    subscription=app.playerApi.subscribeToPlayerState().also{sub->sub.setEventCallback{state->
     if(key!=generation)return@setEventCallback
     player=state;observed=SystemClock.elapsedRealtime()
     val uri=state.track?.imageUri
     if(uri?.raw.orEmpty()!=coverKey){
      coverKey=uri?.raw.orEmpty();cover=artwork.get(coverKey)
      if(uri!=null && cover==null)app.imagesApi.getImage(uri,com.spotify.protocol.types.Image.Dimension.SMALL)
       .setResultCallback{bitmap->if(key==generation){artwork.put(uri.raw,bitmap);if(coverKey==uri.raw)cover=bitmap}}
     }
    };sub.setErrorCallback{if(key==generation){stop();label="재생 연결이 끊겼어요 · 다시 연결"}}}
   }
   override fun onFailure(t:Throwable){if(key==generation){linking=false;intended=false;label="연결 실패 · Spotify 로그인과 앱 등록 설정을 확인해 주세요"}}
  })
 }
 fun visibility(visible:Boolean){
  inForeground=visible
  if(visible && enabled)start(false) else if(!visible && !intended)stop()
 }
 fun stop(){generation++;linking=false;intended=false;subscription?.cancel();subscription=null;remote?.let{SpotifyAppRemote.disconnect(it)};remote=null;cover=null;coverKey="";player=null;label="미연결"}
 fun unlink(){stop();artwork.evictAll();enabled=false;prefs.edit().remove("spotify").apply()}
 fun control(key:String){val api=remote?.playerApi?:return;val result=when(key){"next"->api.skipNext();"prev"->api.skipPrevious();else->if(player?.isPaused==true)api.resume() else api.pause()};result.setErrorCallback{label="제어할 수 없어요 · Spotify의 계정 및 재생 기기를 확인해 주세요"}}
}
@Composable internal fun MusicRow(link:SpotifyLink,controls:Boolean,now:Long,ambient:Boolean=false){
 val state=link.player?:return;val track=state.track?:return
 Column(horizontalAlignment=if(ambient)androidx.compose.ui.Alignment.CenterHorizontally else androidx.compose.ui.Alignment.Start){if(ambient)link.cover?.let{Image(it.asImageBitmap(),"앨범 표지",Modifier.size(132.dp))}
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){if(!ambient)link.cover?.let{Image(it.asImageBitmap(),"앨범 표지",Modifier.size(42.dp))}
 Column{Text(track.name,style=MaterialTheme.typography.titleMedium);Text(track.artist.name+" · Spotify",style=MaterialTheme.typography.bodySmall)}}
 if(controls || ambient){
  val pos=remember(state,now){state.playbackPosition+if(state.isPaused)0L else ((SystemClock.elapsedRealtime()-link.observed).coerceAtLeast(0)*state.playbackSpeed).toLong()}
  LinearProgressIndicator(progress={if(track.duration>0)(pos.toFloat()/track.duration).coerceIn(0f,1f) else 0f},modifier=Modifier.fillMaxWidth())
  if(controls)Row{TextButton(enabled=state.playbackRestrictions.canSkipPrev,onClick={link.control("prev")}){Text("이전 곡")};TextButton(onClick={link.control("play")}){Text(if(state.isPaused)"재생" else "음악 정지")};TextButton(enabled=state.playbackRestrictions.canSkipNext,onClick={link.control("next")}){Text("다음 곡")}}
  if(controls && (!state.playbackRestrictions.canSkipNext || !state.playbackRestrictions.canSkipPrev))Text("곡 이동은 Spotify 재생 권한에 따라 제한돼요.",style=MaterialTheme.typography.bodySmall)
 }}
}

