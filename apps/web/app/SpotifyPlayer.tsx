'use client';
import {useEffect,useState} from 'react';
import {authorizeSpotify,currentTrack,disconnectSpotify,playback,spotifyConnected,type Track} from '../lib/spotify';

export function SpotifyPlayer({ambient=false,controls=true}:{ambient?:boolean;controls?:boolean}){
 const [linked,setLinked]=useState(false),[id,setId]=useState(''),[track,setTrack]=useState<Track|null>(null);
 const [message,setMessage]=useState(''),[busy,setBusy]=useState(false),[revision,refresh]=useState(0);
 useEffect(()=>{setLinked(spotifyConnected());setId(localStorage.getItem('studygrid.spotify.client')||process.env.NEXT_PUBLIC_SPOTIFY_CLIENT_ID||'')},[]);
 useEffect(()=>{
  if(!linked)return;
  let live=true,timer:ReturnType<typeof setTimeout>|undefined;const abort=new AbortController();
  async function poll(){
   try{const value=await currentTrack(abort.signal);if(live){setTrack(value);setMessage(value?'':'현재 재생 중인 곡이 없어요.')}}
   catch(e){if(live){setTrack(null);setMessage((e as Error).message);return}}
   if(live)timer=setTimeout(poll,12000);
  }
  void poll();return()=>{live=false;abort.abort();clearTimeout(timer)};
 },[linked,revision]);
 async function action(command:'previous'|'next'|'play'|'pause'){
  setBusy(true);try{await playback(command);refresh(n=>n+1)}catch(e){setMessage((e as Error).message)}finally{setBusy(false)}
 }
 if(ambient&&!linked)return <small>Spotify 미연결</small>;
 return <section className="spotify-panel" aria-label="Spotify">{!ambient&&<h3>Spotify</h3>}
 {linked?<>{track&&<><a className="spotify-track" href={track.url} target="_blank" rel="noreferrer">{track.art&&<img width={80} height={80} src={track.art} alt="앨범 표지"/>}<strong>{track.name}</strong><span>{track.artist} · {ambient?(track.playing?'재생 중':'일시정지'):'Spotify'}</span></a><progress aria-label="재생 진행률" max={track.duration||1} value={Math.min(track.duration,track.position+(track.playing?Math.max(0,Date.now()-track.observed):0))}/>{controls&&<div className="music-actions">{(['previous',track.playing?'pause':'play','next'] as const).map((cmd,i)=><button key={cmd} disabled={busy} onClick={()=>void action(cmd)}>{['이전 곡',track.playing?'일시정지':'재생','다음 곡'][i]}</button>)}</div>}</>}{controls&&message&&<button onClick={()=>refresh(n=>n+1)}>다시 확인</button>}{!ambient&&<button onClick={()=>{disconnectSpotify();setLinked(false);setTrack(null);setMessage('')}}>연결 해제</button>}</>:
 <details><summary>Spotify 연결 설정</summary><label>공개 Client ID<input value={id} autoComplete="off" onChange={e=>setId(e.target.value.trim())}/></label><button onClick={()=>{localStorage.setItem('studygrid.spotify.client',id);void authorizeSpotify(id).catch(e=>setMessage(e.message))}}>Spotify 연결</button></details>}
 {message&&<p role="status">{message}</p>}</section>;
}
