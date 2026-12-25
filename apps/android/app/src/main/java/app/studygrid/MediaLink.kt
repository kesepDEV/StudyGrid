package app.studygrid

import android.app.Activity
import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat

internal data class Song(val name:String,val artist:String,val duration:Long)
internal data class Playback(val track:Song,val isPaused:Boolean,val playbackPosition:Long,val prev:Boolean,val next:Boolean)

/**
 * Android only lets an app read other apps' media sessions while it holds notification access, so this
 * listener exists for that permission alone. It reads nothing from notifications.
 */
class MediaListener:NotificationListenerService()

/**
 * What any music app (Melon, YouTube Music, Spotify, Genie…) is playing, read from the system media sessions.
 * No account, key or sign-in: the user turns on notification access for StudyGrid once.
 */
internal class MediaLink(private val activity:Activity){
 private val component=ComponentName(activity,MediaListener::class.java)
 private val sessions=activity.getSystemService(MediaSessionManager::class.java)
 private val main=android.os.Handler(android.os.Looper.getMainLooper())
 private var controller:MediaController?=null
 private var watching=false
 var enabled by mutableStateOf(granted());private set
 var label by mutableStateOf(if(enabled)"연결됨" else "미연결");private set
 var player by mutableStateOf<Playback?>(null);private set
 var cover by mutableStateOf<Bitmap?>(null);private set
 /** App the music comes from, e.g. "멜론". */
 var source by mutableStateOf("");private set
 /** SystemClock.elapsedRealtime() of [Playback.playbackPosition]. */
 var observed=0L;private set

 private fun granted()=NotificationManagerCompat.getEnabledListenerPackages(activity).contains(activity.packageName)

 private val callback=object:MediaController.Callback(){
  override fun onPlaybackStateChanged(state:PlaybackState?){pick()}
  override fun onMetadataChanged(metadata:MediaMetadata?){read()}
  override fun onSessionDestroyed(){pick()}
 }
 private val changed=MediaSessionManager.OnActiveSessionsChangedListener{pick(it)}

 /** Opens the system screen where notification access is turned on (or off). */
 fun start(interactive:Boolean){
  if(!interactive){visibility(true);return}
  val detail=if(android.os.Build.VERSION.SDK_INT>=30)android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
   .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,component.flattenToString()) else null
  runCatching{activity.startActivity(detail?:android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
   .recoverCatching{activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}
   .onFailure{label="설정 화면을 열 수 없어요"}
 }

 fun visibility(visible:Boolean){
  enabled=granted()
  if(!visible||!enabled){stop();if(!enabled){label="미연결";player=null;cover=null};return}
  if(!watching)runCatching{sessions.addOnActiveSessionsChangedListener(changed,component,main);watching=true}
  pick()
 }

 /** Follows the session that is playing; if none is, the most recent one. */
 private fun pick(list:List<MediaController>?=null){
  val all=list?:runCatching{sessions.getActiveSessions(component)}.getOrElse{enabled=granted();emptyList()}
  val next=all.firstOrNull{it.playbackState?.state==PlaybackState.STATE_PLAYING}?:all.firstOrNull()
  if(next?.sessionToken!=controller?.sessionToken){
   controller?.unregisterCallback(callback);controller=next;next?.registerCallback(callback,main)
   source=next?.packageName?.let{p->runCatching{activity.packageManager.run{getApplicationLabel(getApplicationInfo(p,0)).toString()}}.getOrDefault(p)}.orEmpty()
  }
  read()
 }

 private fun read(){
  val c=controller;val meta=c?.metadata;val state=c?.playbackState
  val name=meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
  if(c==null||meta==null||name.isBlank()){player=null;cover=null;label="재생 중인 곡 없음";return}
  val artist=meta.getString(MediaMetadata.METADATA_KEY_ARTIST)?:meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?:""
  val actions=state?.actions?:0L
  val playing=state?.state==PlaybackState.STATE_PLAYING
  player=Playback(Song(name,artist,meta.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0)),!playing,(state?.position?:0L).coerceAtLeast(0),
   actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS!=0L,actions and PlaybackState.ACTION_SKIP_TO_NEXT!=0L)
  // The session reports position as of lastPositionUpdateTime (elapsedRealtime), which is what the UI extrapolates from.
  observed=state?.lastPositionUpdateTime?.takeIf{it>0}?:SystemClock.elapsedRealtime()
  cover=meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?:meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
  label="연결됨"
 }

 fun stop(){
  if(watching)runCatching{sessions.removeOnActiveSessionsChangedListener(changed)};watching=false
  controller?.unregisterCallback(callback);controller=null
 }
 fun dispose()=stop()
 /** Access can only be removed by the user, on the same system screen. */
 fun unlink()=start(true)
 fun control(key:String){
  val t=controller?.transportControls?:return
  runCatching{when(key){"prev"->t.skipToPrevious();"next"->t.skipToNext();else->if(player?.isPaused==true)t.play() else t.pause()}}
   .onFailure{label="재생 제어 실패"}
 }
}

@Composable internal fun MusicRow(link:MediaLink,controls:Boolean,now:Long,ambient:Boolean=false){
 val state=link.player?:return;val track=state.track
 Column(horizontalAlignment=if(ambient)androidx.compose.ui.Alignment.CenterHorizontally else androidx.compose.ui.Alignment.Start){
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){link.cover?.let{Image(it.asImageBitmap(),"앨범 표지",Modifier.size(42.dp))}
 Column{Text(track.name,style=MaterialTheme.typography.titleMedium);Text(listOf(track.artist,if(ambient){if(state.isPaused)"일시정지" else "재생 중"}else link.source).filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall)}}
 if(controls || ambient){
  val pos=remember(state,now){state.playbackPosition+if(state.isPaused)0L else ((SystemClock.elapsedRealtime()-link.observed).coerceAtLeast(0)).toLong()}
  if(track.duration>0)LinearProgressIndicator(progress={(pos.toFloat()/track.duration).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
  if(controls)Row{TextButton(enabled=state.prev,onClick={link.control("prev")}){Text("이전 곡")};TextButton(onClick={link.control("play")}){Text(if(state.isPaused)"재생" else "음악 정지")};TextButton(enabled=state.next,onClick={link.control("next")}){Text("다음 곡")}}
 }}
}
