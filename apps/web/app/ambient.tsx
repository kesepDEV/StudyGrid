'use client';
import {useEffect,useRef,useState} from 'react';
import {useCalendar} from './Calendar';
import {SpotifyPlayer} from './SpotifyPlayer';
import type {AmbientSettings} from './planner';
import './ambient.css';

type Cal=ReturnType<typeof useCalendar>;
type Row=Cal['rows'][number];
interface Props { cal:Cal; settings:AmbientSettings;task:string;elapsed:number;goal:string;subject:string;studied:string;focusing?:boolean;exit:()=>void;lowPower?:boolean }

const at=(w:Row['start'])=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const clock=(ms:number)=>new Date(ms).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false});
const title=(e:Row)=>(e.summary?.startsWith('/sg')?e.summary.slice(3).trim():e.summary)||'제목 없음';
const sameDay=(a:number,b:number)=>new Date(a).toDateString()===new Date(b).toDateString();
const pad=(n:number)=>String(n).padStart(2,'0');
export function stopwatch(seconds:number){const h=Math.floor(seconds/3600),m=Math.floor(seconds%3600/60),s=seconds%60;return h?`${h}:${pad(m)}:${pad(s)}`:`${m}:${pad(s)}`}
function until(start:number,now:number){const min=Math.ceil((start-now)/60000);if(min<60)return min+'분 후';const h=Math.floor(min/60),m=min%60;return h+'시간'+(m?' '+m+'분':'')+' 후'}
function when(e:Row,now:number){
 const s=at(e.start),end=at(e.end),day=sameDay(s,now)?'':sameDay(s,now+86400000)?'내일 ':new Date(s).toLocaleDateString('ko-KR',{month:'numeric',day:'numeric'})+' ';
 return e.start.dateTime?day+clock(s)+' – '+clock(end):(day||'오늘 ')+'종일';
}

/** 2시간 15분 → 숫자와 단위를 나눠 위계를 만든다. 0시간이면 분만 표시. */
function Amount({value}:{value:string}){
 const m=value.match(/(\d+)시간 (\d+)분/);
 const parts=m?(m[1]==='0'?[[m[2],'분']]:[[m[1],'시간'],[m[2],'분']]):[[value,'']];
 return <p className="amb-amount">{parts.map(([n,u],i)=><span key={i}>{n}<small>{u}</small></span>)}</p>;
}

function Agenda({cal,now,showNow,showNext,compact}:{cal:Cal;now:number;showNow:boolean;showNext:boolean;compact:boolean}){
 const upcoming=cal.rows.filter(e=>at(e.end)>now);
 const current=showNow?upcoming.find(e=>at(e.start)<=now):undefined;
 const next=showNext?upcoming.find(e=>at(e.start)>now):undefined;
 const lead=next??current;
 const linked=cal.status==='연결됨';
 return <>
  <p className="amb-label">{lead&&lead===current?'진행 중인 일정':'다음 일정'}</p>
  {lead?<>
   <p className="amb-title amb-clamp">{title(lead)}</p>
   <p className="amb-meta">{lead===current?clock(at(lead.end))+'까지':<><span className="amb-seg">{when(lead,now)}{lead.start.dateTime&&' · '}</span>{lead.start.dateTime&&<span className="amb-seg">{until(at(lead.start),now)}</span>}</>}</p>
   {!compact&&next&&current&&<p className="amb-meta amb-faint amb-clamp">지금 · {title(current)}</p>}
  </>:<p className="amb-meta">{linked?'예정된 일정이 없어요':cal.status==='미연결'?'Google Calendar 미연결':cal.status}</p>}
 </>;
}

export function Ambient({cal,settings,task,elapsed,goal,subject,studied,focusing=elapsed>0,exit,lowPower=false}:Props){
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
 const v=settings.visible,now=Date.now();
 const reveal=()=>{show(true);touch(i=>i+1)};
 const level=Math.round(settings.brightness*2.55);
 return <section className="amb" data-low={lowPower} ref={root} tabIndex={0} aria-label="Ambient Mode" onClick={reveal} onKeyDown={e=>{if(e.key==='Enter'||e.key===' ')reveal()}} style={{color:`rgb(${level},${level},${level})`,['--amb-level' as string]:settings.brightness/100}}>
 <div className="amb-corners" data-drift={drift&&!lowPower}>
  {v.clock&&<div className="amb-corner amb-tl">
   <time className="amb-clock" dateTime={new Date(now).toISOString()}>{clock(now)}</time>
   <p className="amb-meta">{new Date(now).toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'})}</p>
  </div>}
  {(v.calendarNow||v.calendarNext)&&<div className="amb-corner amb-tr"><Agenda cal={cal} now={now} showNow={v.calendarNow} showNext={v.calendarNext} compact={compact}/></div>}
  {v.spotify&&<div className="amb-corner amb-bl"><SpotifyPlayer ambient controls={controls}/></div>}
  <div className="amb-corner amb-br">
   {/* While focusing the running timer is the headline (seconds; minutes in low power) and today's total sits below it. */}
   {focusing&&v.focus?<>
    <p className="amb-label amb-status" data-on><i aria-hidden/><span>지금 집중 · {subject}</span></p>
    <p className="amb-amount amb-num">{lowPower?stopwatch(elapsed).replace(/:\d\d$/,'')+(elapsed>=3600?'':'분'):stopwatch(elapsed)}</p>
    <p className="amb-status amb-today">오늘 공부 <span className="amb-num">{studied.replace(/^0시간 /,'').replace(/ 0분$/,'')}</span></p>
   </>:<>
    <p className="amb-label">오늘 공부</p>
    <Amount value={studied}/>
    {v.focus&&<p className="amb-status" data-on={false}><i aria-hidden/><span>집중 대기</span></p>}
   </>}
   {!compact&&v.task&&focusing&&<p className="amb-meta amb-faint amb-clamp">{task}</p>}
   {v.goal&&<p className="amb-meta amb-faint">{goal.endsWith('%')?'목표 '+goal:goal}</p>}
  </div>
 </div>
 {controls&&<div className="amb-tools" onClick={e=>{e.stopPropagation();touch(i=>i+1)}}>
  <label><input type="checkbox" checked={drift} onChange={e=>{setDrift(e.target.checked);localStorage.setItem('studygrid-ambient-drift',String(e.target.checked))}}disabled={lowPower}/> 위치 이동{lowPower?' (저전력 모드에서는 꺼짐)':''}</label>
  <label><input type="checkbox" checked={compact} onChange={e=>{setCompact(e.target.checked);localStorage.setItem('studygrid-ambient-compact',String(e.target.checked))}}/> 간결하게</label>
  {document.fullscreenEnabled&&<button onClick={()=>{if(document.fullscreenElement)void document.exitFullscreen();else void root.current?.requestFullscreen().catch(()=>{})}}>전체 화면</button>}
  <button onClick={exit}>종료</button>
 </div>}
 </section>
}
