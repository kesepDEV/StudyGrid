'use client';
import {useEffect,useRef,useState} from 'react';
import {useCalendar} from './Calendar';
import {SpotifyPlayer} from './SpotifyPlayer';
import type {AmbientSettings} from './planner';
import {duration} from '../lib/model';
import './ambient.css';

type Cal=ReturnType<typeof useCalendar>;
type Row=Cal['rows'][number];
interface Props { cal:Cal; settings:AmbientSettings;subjects?:{id:string;name:string;color:string}[];onStart?:(id:string)=>void;onStop?:()=>void;task:string;elapsed:number;goal:string;subject:string;studied:string;focusing?:boolean;exit:()=>void;lowPower?:boolean;
 /** Today's 288 five-minute cells as subject colours (null = empty), the running session included. */
 cells?:(string|null)[];
 /** Colour of the subject being studied now. */
 accent?:string;
 /** Plan estimate in minutes for the running plan, if any. */
 planMinutes?:number;
 /** Minutes studied Monday…Sunday this week, and the subjects studied today with their time. */
 week?:number[];legend?:{name:string;color:string;minutes:number}[] }

const at=(w:Row['start'])=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const clock=(ms:number)=>new Date(ms).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false});
const title=(e:Row)=>(e.summary?.startsWith('/sg')?e.summary.slice(3).trim():e.summary)||'제목 없음';
const sameDay=(a:number,b:number)=>new Date(a).toDateString()===new Date(b).toDateString();
import {stopwatch} from '../lib/clock';
export {stopwatch};
function until(start:number,now:number){const min=Math.ceil((start-now)/60000);if(min<60)return min+'분 후';const h=Math.floor(min/60),m=min%60;return h+'시간'+(m?' '+m+'분':'')+' 후'}
function when(e:Row,now:number){
 const s=at(e.start),end=at(e.end),day=sameDay(s,now)?'':sameDay(s,now+86400000)?'내일 ':new Date(s).toLocaleDateString('ko-KR',{month:'numeric',day:'numeric'})+' ';
 return e.start.dateTime?day+clock(s)+' – '+clock(end):(day||'오늘 ')+'종일';
}

/** Digits that change cross-fade in place, quietly; unchanged digits stay still.
 * quick (seconds): the old digit is gone in 0.18s and the new one settles in 0.32s, so a digit that changes
 * every second never sits on top of another. */
function Roll({text,quick}:{text:string;quick?:boolean}){
 const last=useRef(text),prev=useRef(text);
 if(last.current!==text){prev.current=last.current;last.current=text}
 const old=prev.current;
 return <>{[...text].map((c,i)=>{const was=old.length===text.length?old[i]:undefined;
  return /\d/.test(c)&&was!==undefined&&was!==c?<span className={quick?'amb-roll quick':'amb-roll'} key={i+':'+c}><span className="amb-roll-old" aria-hidden>{was}</span><span className="amb-roll-new">{c}</span></span>:<span key={i}>{c}</span>;})}</>;
}

/** 2시간 15분 → 숫자와 단위를 나눠 위계를 만든다. 0시간이면 분만 표시. */
function Amount({value,className='amb-amount'}:{value:string;className?:string}){
 const m=value.match(/(\d+)시간 (\d+)분/);
 const parts=m?(m[1]==='0'?[[m[2],'분']]:m[2]==='0'?[[m[1],'시간']]:[[m[1],'시간'],[m[2],'분']]):[[value,'']];
 return <p className={className}>{parts.map(([n,u],i)=><span key={i}><Roll text={n}/><small>{u}</small></span>)}</p>;
}

/** Next (or current) calendar item, in one quiet block. */
function Agenda({cal,now,showNow,showNext}:{cal:Cal;now:number;showNow:boolean;showNext:boolean}){
 const upcoming=cal.rows.filter(e=>at(e.end)>now);
 const current=showNow?upcoming.find(e=>at(e.start)<=now):undefined;
 const next=showNext?upcoming.find(e=>at(e.start)>now):undefined;
 const lead=next??current;
 const linked=cal.status==='연결됨';
 return <div className="amb-block">
  <p className="amb-label">{lead&&lead===current?'지금 일정':'다음'}</p>
  {lead?<>
   <p className="amb-title amb-clamp">{title(lead)}</p>
   <p className="amb-meta amb-num">{lead===current?clock(at(lead.end))+'까지':<>{when(lead,now)}{lead.start.dateTime&&' · '+until(at(lead.start),now)}</>}</p>
  </>:<p className="amb-meta">{linked?'예정된 일정이 없어요':cal.status==='미연결'?'Google Calendar 미연결':cal.status}</p>}
 </div>;
}

/**
 * The day as StudyGrid draws it: 288 five-minute cells, painted in subject colours, with a cursor at now and
 * today's calendar events as brackets above. In low power it collapses to 96 quiet dots.
 */
function Ribbon({cells,events,now,night}:{cells:(string|null)[];events:{label:string;from:number;to:number}[];now:number;night:boolean}){
 const d=new Date(now),slot=d.getHours()*12+d.getMinutes()/5;
 if(night){
  const dots=[...Array(96)].map((_,i)=>cells.slice(i*3,i*3+3).some(Boolean));
  return <div className="amb-dots" aria-hidden>{dots.map((on,i)=><i key={i} data-on={on}/>)}</div>;
 }
 return <div className="amb-ribbon" aria-label="오늘의 5분 기록">
  <div className="amb-events" aria-hidden>{events.map((e,i)=><span key={i} style={{left:e.from/288*100+'%',width:(e.to-e.from)/288*100+'%'}}><b>{e.label}</b></span>)}</div>
  <div className="amb-cells">{cells.map((c,i)=><i key={i} style={c?{background:c,opacity:.92}:i<slot?undefined:{opacity:.035}}/>)}<em style={{left:slot/288*100+'%'}}/></div>
  <div className="amb-hours amb-num" aria-hidden><span>00</span><span>06</span><span>12</span><span>18</span><span>24</span></div>
 </div>;
}

export function Ambient({cal,settings,task,elapsed,goal,subject,studied,focusing=elapsed>0,exit,lowPower=false,subjects=[],onStart,onStop,cells=[],accent='#A78BFA',planMinutes,week=[],legend=[]}:Props){
 const [controls,show]=useState(false),[interaction,touch]=useState(0);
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
 const v=settings.visible,now=Date.now(),date=new Date(now);
 const reveal=()=>{show(true);touch(i=>i+1)};
 const level=Math.round(settings.brightness*2.55);
 const on=focusing&&v.focus;
 const sw=stopwatch(elapsed),[hm,ss]=[sw.replace(/:\d\d$/,''),sw.slice(-2)];
 const plan=planMinutes&&on?Math.min(1,elapsed/60/planMinutes):null;
 const today=studied.replace(/^0시간 /,'').replace(/ 0분$/,'');
 const events=cal.rows.filter(e=>e.start.dateTime&&sameDay(at(e.start),now)).map(e=>{const s=new Date(at(e.start)),t=new Date(at(e.end));return {label:title(e)+' · '+clock(+s)+'–'+clock(+t),from:s.getHours()*12+s.getMinutes()/5,to:sameDay(+t,now)?t.getHours()*12+t.getMinutes()/5:288}});
 const max=Math.max(1,...week),weekday=(date.getDay()+6)%7,weekTotal=week.reduce((a,b)=>a+b,0);
 const dateText=date.toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'});
 return <section className="amb" data-low={lowPower} data-focus={on} ref={root} tabIndex={0} aria-label="Ambient Mode" onClick={reveal} onKeyDown={e=>{if(e.key==='Enter'||e.key===' ')reveal()}}
  style={{color:`rgb(${level},${level},${level})`,['--amb-level' as string]:settings.brightness/100,['--amb-accent' as string]:accent}}>
  {!lowPower&&<div className="amb-aura" aria-hidden/>}
  <div className="amb-stage" data-drift={drift&&!lowPower}>
  {lowPower?<>
   {/* Night: one red, the running time (or the clock) in the middle, the day as dots. */}
   <div className="amb-top"><time className="amb-small-clock amb-num">{clock(now)}</time>{on&&<p className="amb-meta">{subject} 집중 중</p>}</div>
   <div className="amb-center">
    <p className="amb-hero amb-num"><Roll text={on?hm:clock(now)}/></p>
    <p className="amb-meta">오늘 {today}</p>
   </div>
   <Ribbon cells={cells} events={[]} now={now} night/>
  </>:on?<>
   <header className="amb-top">
    <div className="amb-block">
     <p className="amb-status"><i aria-hidden/>{subject} 집중 중</p>
     {v.task&&<p className="amb-meta amb-clamp">{task}</p>}
    </div>
    {v.clock&&<div className="amb-block amb-right"><time className="amb-small-clock amb-num" dateTime={date.toISOString()}>{clock(now)}</time><p className="amb-meta">{dateText}</p></div>}
   </header>
   <div className="amb-main">
    <div className="amb-hero-wrap" aria-label={'지금 집중 '+sw}>
     <p className="amb-hero amb-num"><Roll text={hm}/><sup><Roll text={ss} quick/></sup></p>
     {plan!=null&&<div className="amb-plan"><div className="amb-bar"><i style={{width:plan*100+'%'}}/></div><p className="amb-meta">계획 {Math.floor(planMinutes!/60)?Math.floor(planMinutes!/60)+'시간 ':''}{planMinutes!%60?planMinutes!%60+'분':''} 중 <b>{Math.round(plan*100)}%</b></p></div>}
    </div>
    <aside className="amb-side">
     <div className="amb-block"><p className="amb-label">오늘 공부</p><Amount value={studied} className="amb-amount"/>{v.goal&&<p className="amb-meta">{goal.endsWith('%')?'목표의 '+goal:goal}</p>}</div>
     {(v.calendarNow||v.calendarNext)&&<Agenda cal={cal} now={now} showNow={v.calendarNow} showNext={v.calendarNext}/>}
     {v.spotify&&<SpotifyPlayer ambient controls={controls}/>}
    </aside>
   </div>
   <Ribbon cells={cells} events={events} now={now} night={false}/>
  </>:<>
   <div className="amb-main">
    <div className="amb-hero-wrap">
     <p className="amb-meta">{dateText}</p>
     <p className="amb-hero amb-num"><Roll text={clock(now)}/></p>
     <div className="amb-idle-today">
      <div className="amb-block"><p className="amb-label">오늘 공부</p><Amount value={studied} className="amb-amount"/></div>
      {v.goal&&<p className="amb-meta">{goal.endsWith('%')?'목표의 '+goal:goal}</p>}
     </div>
    </div>
    <aside className="amb-side">
     {week.length===7&&<div className="amb-block"><p className="amb-label">이번 주 · {duration(weekTotal).replace(/^0시간 /,'')}</p>
      <div className="amb-week">{week.map((m,i)=><div key={i} data-today={i===weekday}><i style={{height:Math.max(3,m/max*100)+'%'}}/><span>{'월화수목금토일'[i]}</span></div>)}</div></div>}
     {(v.calendarNow||v.calendarNext)&&<Agenda cal={cal} now={now} showNow={v.calendarNow} showNext={v.calendarNext}/>}
     {v.spotify&&<SpotifyPlayer ambient controls={controls}/>}
    </aside>
   </div>
   <Ribbon cells={cells} events={events} now={now} night={false}/>
   {legend.length>0&&<p className="amb-legend">{legend.map(l=><span key={l.name}><i style={{background:l.color}}/>{l.name} {duration(l.minutes).replace(/^0시간 /,'').replace(/ 0분$/,'')}</span>)}</p>}
  </>}
  </div>
  <div className="amb-tools" data-open={controls} aria-hidden={!controls} onClick={e=>{e.stopPropagation();touch(i=>i+1)}}>
   {(onStart||onStop)&&<div className="amb-focus">{focusing?<button className="amb-stop" onClick={()=>{onStop?.();show(false)}}><i aria-hidden/>{subject} 집중 종료</button>:<><p className="amb-label">집중 시작</p><div className="amb-chips">{subjects.map(x=><button key={x.id} onClick={()=>{onStart?.(x.id);show(false)}}><i style={{background:x.color}} aria-hidden/>{x.name}</button>)}</div></>}</div>}
   <label><input type="checkbox" checked={drift} onChange={e=>{setDrift(e.target.checked);localStorage.setItem('studygrid-ambient-drift',String(e.target.checked))}} disabled={lowPower}/> 위치 이동{lowPower?' (저전력 모드에서는 꺼짐)':''}</label>
   {document.fullscreenEnabled&&<button onClick={()=>{if(document.fullscreenElement)void document.exitFullscreen();else void root.current?.requestFullscreen().catch(()=>{})}}>전체 화면</button>}
   <button onClick={exit}>종료</button>
  </div>
 </section>
}
