'use client';
import {useEffect,useRef,useState} from 'react';
import {AgendaSummary,useCalendar} from './Calendar';
import {SpotifyPlayer} from './SpotifyPlayer';
import type {AmbientSettings} from './planner';

interface Props { cal:ReturnType<typeof useCalendar>; settings:AmbientSettings;task:string;elapsed:number;goal:string;subject:string;studied:string;exit:()=>void }
export function Ambient({cal,settings,task,elapsed,goal,subject,studied,exit}:Props){
 const [controls,show]=useState(false),[interaction,touch]=useState(0);
 const [compact,setCompact]=useState(()=>localStorage.getItem('studygrid-ambient-compact')==='true');
 const [drift,setDrift]=useState(()=>localStorage.getItem('studygrid-ambient-drift')==='true');
 const root=useRef<HTMLElement>(null);
 const leave=useRef(exit);leave.current=exit;
 useEffect(()=>{
  let live=true,lock:WakeLockSentinel|undefined;
  async function acquire(){if(document.visibilityState!=='visible'||!navigator.wakeLock)return;try{const next=await navigator.wakeLock.request('screen');if(live)lock=next;else await next.release()}catch{}}
  void acquire();document.addEventListener('visibilitychange',acquire);
  function key(e:KeyboardEvent){if(e.key==='Escape')leave.current()}
  window.addEventListener('keydown',key);return()=>{live=false;void lock?.release();document.removeEventListener('visibilitychange',acquire);window.removeEventListener('keydown',key)};
 },[]);
 useEffect(()=>{if(!controls)return;const id=setTimeout(()=>show(false),6000);return()=>clearTimeout(id)},[controls,interaction]);
 const v=settings.visible;
 const reveal=()=>{show(true);touch(i=>i+1)};
 return <section className="quiet" ref={root} tabIndex={0} aria-label="Ambient Mode" onClick={reveal} onKeyDown={e=>{if(e.key==='Enter'||e.key===' ')reveal()}} style={{color:'rgb('+Array(3).fill(Math.round(settings.brightness*2.55)).join(',')+')'}}>
 <div className="corners" data-drift={drift}>
 {v.clock&&<div className="corner-clock"><time>{new Date().toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}</time><p>{new Date().toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'})} · {Intl.DateTimeFormat().resolvedOptions().timeZone}</p></div>}
 {(v.calendarNow||v.calendarNext)&&<div className="corner-cal"><AgendaSummary cal={cal} now={Date.now()} current={v.calendarNow} next={v.calendarNext}/></div>}
 {v.spotify&&<div className="corner-music"><SpotifyPlayer ambient controls={controls}/></div>}
 <div className="corner-study">{v.focus&&<><strong>{subject}</strong><p>{Math.floor(elapsed/60)}분 {elapsed%60}초</p></>}{!compact&&v.task&&<p>{task}</p>}<h2>오늘 {studied}</h2>{v.goal&&<small>{goal}</small>}</div></div> {controls&&<div className="quiet-tools"><label><input type="checkbox" checked={drift} onChange={e=>{setDrift(e.target.checked);localStorage.setItem('studygrid-ambient-drift',String(e.target.checked))}}/> 위치 이동</label><label><input type="checkbox" checked={compact} onChange={e=>{setCompact(e.target.checked);localStorage.setItem('studygrid-ambient-compact',String(e.target.checked))}}/> 간결하게</label>{document.fullscreenEnabled&&<button onClick={()=>{if(document.fullscreenElement)void document.exitFullscreen();else void root.current?.requestFullscreen().catch(()=>{})}}>전체 화면</button>}<button onClick={exit}>종료</button></div>}</section>
}
