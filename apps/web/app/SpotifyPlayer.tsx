'use client';
import {useEffect,useRef,useState} from 'react';
import {Roll} from './Roll';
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
 // Ambient: 재생 중엔 매 프레임 막대를, 0.25초마다 시간을 다시 계산해 끊김 없이 흐르게 한다.
 const bar=useRef<HTMLElement>(null),[,tick]=useState(0);
 useEffect(()=>{
  if(!ambient||!track?.playing||!track.duration)return;
  let frame=0;const step=()=>{const pos=Math.min(track.duration,track.position+Date.now()-track.observed);if(bar.current)bar.current.style.width=pos/track.duration*100+'%';frame=requestAnimationFrame(step)};
  frame=requestAnimationFrame(step);const text=setInterval(()=>tick(n=>n+1),250);
  return()=>{cancelAnimationFrame(frame);clearInterval(text)};
 },[ambient,track]);
 async function action(command:'previous'|'next'|'play'|'pause'){
  setBusy(true);try{await playback(command);refresh(n=>n+1)}catch(e){setMessage((e as Error).message)}finally{setBusy(false)}
 }
 if(ambient){
  // Not linked: show nothing (Spotify on the web is an advanced, bring-your-own-app option).
  if(!linked)return null;
  if(!track)return <div className="amb-music"><p className="amb-label">Spotify</p><p className="amb-meta">{!linked?'연결되지 않음':message||'재생 중인 곡이 없어요'}</p>{controls&&linked&&<div className="amb-actions"><button onClick={e=>{e.stopPropagation();refresh(n=>n+1)}}>다시 확인</button></div>}</div>;
  const pos=Math.min(track.duration,track.position+(track.playing?Math.max(0,Date.now()-track.observed):0));
  const time=(ms:number)=>{const s=Math.max(0,Math.floor(ms/1000));return Math.floor(s/60)+':'+String(s%60).padStart(2,'0')};
  return <div className="amb-music" aria-label="Spotify">
   <div className="amb-art">{track.art?<img width={128} height={128} src={track.art} alt="앨범 표지"/>:<span aria-hidden/>}</div>
   <div className="amb-track">
    <p className="amb-title amb-line">{track.name}</p>
    <p className="amb-meta amb-line">{track.artist}{track.playing?'':' · 일시정지'}</p>
    <div className="amb-bar" role="progressbar" aria-label="재생 진행률" aria-valuemin={0} aria-valuemax={track.duration||1} aria-valuenow={pos}><i ref={bar} style={{width:(track.duration?pos/track.duration*100:0)+'%'}}/></div>
    <p className="amb-times amb-num"><span><Roll text={time(pos)} quick/></span><span>-<Roll text={time(track.duration-pos)} quick/></span></p>
   </div>
   {controls&&<div className="amb-actions">{(['previous',track.playing?'pause':'play','next'] as const).map((cmd,i)=><button key={cmd} disabled={busy} onClick={e=>{e.stopPropagation();void action(cmd)}}>{['이전 곡',track.playing?'일시정지':'재생','다음 곡'][i]}</button>)}<a href={track.url} target="_blank" rel="noreferrer" onClick={e=>e.stopPropagation()}>Spotify에서 열기</a></div>}
   {controls&&message&&<p className="amb-meta amb-faint" role="status">{message}</p>}
  </div>;
 }
 return <section className="spotify-panel" aria-label="Spotify">{!ambient&&<h3>Spotify</h3>}
 {linked?<>{track&&<><a className="spotify-track" href={track.url} target="_blank" rel="noreferrer">{track.art&&<img width={80} height={80} src={track.art} alt="앨범 표지"/>}<strong>{track.name}</strong><span>{track.artist} · {ambient?(track.playing?'재생 중':'일시정지'):'Spotify'}</span></a><progress aria-label="재생 진행률" max={track.duration||1} value={Math.min(track.duration,track.position+(track.playing?Math.max(0,Date.now()-track.observed):0))}/>{controls&&<div className="music-actions">{(['previous',track.playing?'pause':'play','next'] as const).map((cmd,i)=><button key={cmd} disabled={busy} onClick={()=>void action(cmd)}>{['이전 곡',track.playing?'일시정지':'재생','다음 곡'][i]}</button>)}</div>}</>}{controls&&message&&<button onClick={()=>refresh(n=>n+1)}>다시 확인</button>}{!ambient&&<button onClick={()=>{disconnectSpotify();setLinked(false);setTrack(null);setMessage('')}}>연결 해제</button>}</>:
 <details><summary>고급 · 내 Spotify 앱으로 연결</summary><p className="muted">Spotify는 개인 개발자 앱을 5명까지만 쓸 수 있게 막아서, 웹에서는 직접 만든 Spotify 개발자 앱의 Client ID가 필요해요. 안드로이드 앱은 어떤 음악 앱이든 키 없이 보여줘요.</p><label>공개 Client ID<input value={id} autoComplete="off" onChange={e=>setId(e.target.value.trim())}/></label><button onClick={()=>{localStorage.setItem('studygrid.spotify.client',id);void authorizeSpotify(id).catch(e=>setMessage(e.message))}}>Spotify 연결</button></details>}
 {message&&<p role="status">{message}</p>}</section>;
}
