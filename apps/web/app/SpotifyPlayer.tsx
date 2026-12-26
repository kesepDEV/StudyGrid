'use client';
import {useEffect,useRef,useState} from 'react';
import {Roll} from './Roll';
import {LOCAL_MEDIA_DOWNLOAD,setLocalMediaEnabled,useLocalMedia} from '../lib/localMedia';
import {authorizeSpotify,currentTrack,disconnectSpotify,playback,spotifyConnected,type Track} from '../lib/spotify';

export function SpotifyPlayer({ambient=false,controls=true}:{ambient?:boolean;controls?:boolean}){
 const [linked,setLinked]=useState(false),[id,setId]=useState(''),[track,setTrack]=useState<Track|null>(null);
 const [message,setMessage]=useState(''),[busy,setBusy]=useState(false),[revision,refresh]=useState(0);
 useEffect(()=>{setLinked(spotifyConnected());setId(localStorage.getItem('studygrid.spotify.client')||process.env.NEXT_PUBLIC_SPOTIFY_CLIENT_ID||'')},[]);
 useEffect(()=>{
  if(!linked)return;
  let live=true,timer:ReturnType<typeof setTimeout>|undefined;const abort=new AbortController();
  async function poll(){
   let wait=12000;
   try{const value=await currentTrack(abort.signal);if(live){setTrack(value);setMessage(value?'':'현재 재생 중인 곡이 없어요.')}}
   catch(e){if(!live)return;if(!spotifyConnected()){setLinked(false);return}setTrack(null);setMessage((e as Error).message);wait=30000}
   // Keep checking after errors (no active device, network, rate limit) so the player recovers by itself.
   if(live)timer=setTimeout(poll,wait);
  }
  void poll();return()=>{live=false;abort.abort();clearTimeout(timer)};
 },[linked,revision]);
 // PC 도우미가 곡을 보내고 있으면 그걸 먼저, 아니면 Spotify.
 const local=useLocalMedia(),fromPc=local.connected&&!!local.track,shown=fromPc?local.track:track;
 // Ambient: 재생 중엔 매 프레임 막대를, 0.25초마다 시간을 다시 계산해 끊김 없이 흐르게 한다.
 const bar=useRef<HTMLElement>(null),[,tick]=useState(0);
 useEffect(()=>{
  if(!ambient||!shown?.playing||!shown.duration)return;
  const t=shown;let frame=0;const step=()=>{const pos=Math.min(t.duration,t.position+Date.now()-t.observed);if(bar.current)bar.current.style.width=pos/t.duration*100+'%';frame=requestAnimationFrame(step)};
  frame=requestAnimationFrame(step);const text=setInterval(()=>tick(n=>n+1),250);
  return()=>{cancelAnimationFrame(frame);clearInterval(text)};
 },[ambient,shown]);
 async function action(command:'previous'|'next'|'play'|'pause'){
  setBusy(true);try{if(fromPc)await local.command(command);else{await playback(command);refresh(n=>n+1)}}catch(e){setMessage((e as Error).message)}finally{setBusy(false)}
 }
 if(ambient){
  // Not linked: show nothing (Spotify on the web is an advanced, bring-your-own-app option).
  if(!linked&&!local.connected)return null;
  const track=shown;
  if(!track)return <div className="amb-music"><p className="amb-label">{linked?'Spotify':'이 PC'}</p><p className="amb-meta">{linked&&message||'재생 중인 곡이 없어요'}</p>{controls&&linked&&<div className="amb-actions"><button onClick={e=>{e.stopPropagation();refresh(n=>n+1)}}>다시 확인</button></div>}</div>;
  const pos=Math.min(track.duration,track.position+(track.playing?Math.max(0,Date.now()-track.observed):0));
  const time=(ms:number)=>{const s=Math.max(0,Math.floor(ms/1000));return Math.floor(s/60)+':'+String(s%60).padStart(2,'0')};
  return <div className="amb-music" aria-label={fromPc&&local.track?local.track.app:'Spotify'}>
   <div className="amb-art">{track.art?<img width={128} height={128} src={track.art} alt="앨범 표지"/>:<span aria-hidden/>}</div>
   <div className="amb-track">
    <p className="amb-title amb-line">{track.name}</p>
    <p className="amb-meta amb-line">{[track.artist,fromPc&&local.track?local.track.app:'',track.playing?'':'일시정지'].filter(Boolean).join(' · ')}</p>
    <div className="amb-bar" role="progressbar" aria-label="재생 진행률" aria-valuemin={0} aria-valuemax={track.duration||1} aria-valuenow={pos}><i ref={bar} style={{width:(track.duration?pos/track.duration*100:0)+'%'}}/></div>
    <p className="amb-times amb-num"><span><Roll text={time(pos)} quick/></span><span>-<Roll text={time(track.duration-pos)} quick/></span></p>
   </div>
   {controls&&<div className="amb-actions">{(['previous',track.playing?'pause':'play','next'] as const).map((cmd,i)=><button key={cmd} disabled={busy||(fromPc&&local.track&&((cmd==='previous'&&!local.track.prev)||(cmd==='next'&&!local.track.next)))||undefined} onClick={e=>{e.stopPropagation();void action(cmd)}}>{['이전 곡',track.playing?'일시정지':'재생','다음 곡'][i]}</button>)}{track.url&&<a href={track.url} target="_blank" rel="noreferrer" onClick={e=>e.stopPropagation()}>Spotify에서 열기</a>}</div>}
   {controls&&message&&!fromPc&&<p className="amb-meta amb-faint" role="status">{message}</p>}
  </div>;
 }
 return <section className="spotify-panel" aria-label="Spotify">{!ambient&&<h3>Spotify</h3>}
 {linked?<>{track&&<><a className="spotify-track" href={track.url} target="_blank" rel="noreferrer">{track.art&&<img width={80} height={80} src={track.art} alt="앨범 표지"/>}<strong>{track.name}</strong><span>{track.artist} · {ambient?(track.playing?'재생 중':'일시정지'):'Spotify'}</span></a><progress aria-label="재생 진행률" max={track.duration||1} value={Math.min(track.duration,track.position+(track.playing?Math.max(0,Date.now()-track.observed):0))}/>{controls&&<div className="music-actions">{(['previous',track.playing?'pause':'play','next'] as const).map((cmd,i)=><button key={cmd} disabled={busy} onClick={()=>void action(cmd)}>{['이전 곡',track.playing?'일시정지':'재생','다음 곡'][i]}</button>)}</div>}</>}{controls&&message&&<button onClick={()=>refresh(n=>n+1)}>다시 확인</button>}{!ambient&&<button onClick={()=>{disconnectSpotify();setLinked(false);setTrack(null);setMessage('')}}>연결 해제</button>}</>:
 <details><summary>고급 · 내 Spotify 앱으로 연결</summary><p className="muted">Spotify는 개인 개발자 앱을 5명까지만 쓸 수 있게 막아서, 웹에서는 직접 만든 Spotify 개발자 앱의 Client ID가 필요해요. 안드로이드 앱은 어떤 음악 앱이든 키 없이 보여줘요.</p><label>공개 Client ID<input value={id} autoComplete="off" onChange={e=>setId(e.target.value.trim())}/></label><button onClick={()=>{localStorage.setItem('studygrid.spotify.client',id);void authorizeSpotify(id).catch(e=>setMessage(e.message))}}>Spotify 연결</button></details>}
 {message&&<p role="status">{message}</p>}</section>;
}

/** 설정 › 연결: PC 미디어 도우미 켜기/끄기와 내려받기. */
export function LocalMediaSettings(){
 const local=useLocalMedia();
 return <section className="spotify-panel" aria-label="PC 미디어">
  <h3>PC 미디어</h3>
  <p className="muted">브라우저는 다른 앱이 재생 중인 곡을 읽을 수 없어요. 이 PC에 작은 도우미를 깔면 Melon·Spotify·YouTube 등 Windows에서 재생 중인 곡을 Ambient와 집중 화면에 보여주고 조작할 수 있어요. 도우미는 곡이 바뀔 때만 깨어나서 CPU·배터리를 거의 쓰지 않아요.</p>
  <label className="toggle-row"><input type="checkbox" checked={local.on} onChange={e=>setLocalMediaEnabled(e.target.checked)}/> 이 PC에서 재생 중인 곡 보기</label>
  {local.on&&<p role="status">{local.connected?(local.track?`연결됨 · ${local.track.app}에서 ${local.track.name}`:'연결됨 · 재생 중인 곡 없음'):'도우미가 실행 중이 아니에요. 내려받아 한 번 실행하면 다음부터 Windows를 켤 때 자동으로 실행돼요.'}</p>}
  <p><a href={LOCAL_MEDIA_DOWNLOAD} rel="noreferrer">StudyGridMedia.exe 내려받기 (Windows)</a></p>
  <details><summary>끄거나 지우려면</summary><p className="muted">명령 프롬프트에서 <code>StudyGridMedia.exe --remove</code>를 실행하면 도우미가 꺼지고 자동 실행도 해제돼요. 그다음 파일을 지우면 끝이에요. 처음 실행할 때 Windows 보안 경고가 뜨면 '추가 정보 → 실행'을 누르고, 크롬이 로컬 네트워크 접근을 물으면 허용해 주세요.</p></details>
 </section>;
}
