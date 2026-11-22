'use client';
import {useEffect,useState} from 'react';
import {CalendarEventCard} from './controls';
import {AmbientSettings} from './planner';
export function Ambient({settings,task,elapsed,goal,exit}:{settings:AmbientSettings;task:string;elapsed:number;goal:string;exit:()=>void}){
 const [controls,setControls]=useState(false);
 useEffect(()=>{let live=true,lock:WakeLockSentinel|undefined;async function acquire(){if(document.visibilityState!=='visible'||!navigator.wakeLock)return;try{const acquired=await navigator.wakeLock.request('screen');if(live)lock=acquired;else await acquired.release()}catch{}}void acquire();document.addEventListener('visibilitychange',acquire);function key(e:KeyboardEvent){if(e.key==='Escape')exit()}window.addEventListener('keydown',key);return()=>{live=false;void lock?.release();document.removeEventListener('visibilitychange',acquire);window.removeEventListener('keydown',key)}},[]);
 const [drift,setDrift]=useState(()=>localStorage.getItem('studygrid-ambient-drift')==='true');
 const v=settings.visible;
 return <section className="ambient-view" data-drift={drift} tabIndex={0} aria-label="Ambient Mode. 터치하면 컨트롤 표시" onKeyDown={e=>{if(e.key==='Enter')setControls(true)}} style={{color:'rgb('+Array(3).fill(Math.round(settings.brightness*2.55)).join(',')+')'}} onClick={()=>setControls(!controls)}>
 {v.clock&&<time>{new Date().toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit'})}</time>}
 <div className="ambient-layout">{Object.entries({task:['현재 과제',task],focus:['집중 시간',Math.floor(elapsed/60)+'분 '+elapsed%60+'초'],goal:['오늘의 목표',goal],spotify:['Spotify · 데모','재생 정보 예시'],calendarNow:['현재 일정 · 데모','개인 학습'],calendarNext:['다음 일정 · 데모','복습']}).filter(([key])=>v[key as keyof typeof v]).map(([key,[label,value]])=><CalendarEventCard key={key} label={label} title={value}/>)}</div>{controls&&<div className="ambient-controls" onClick={e=>e.stopPropagation()}><label><input type="checkbox" checked={drift} onChange={e=>{setDrift(e.target.checked);localStorage.setItem('studygrid-ambient-drift',String(e.target.checked))}}/> 위치 미세 이동</label><button autoFocus onClick={exit}>Ambient 종료</button></div>}</section>
}
