'use client';
import {useEffect,useRef} from 'react';
import type {Subject} from '../lib/model';
import type {Plan} from './planner';
import {SpotifyPlayer} from './SpotifyPlayer';

/** 95 → "1시간 35분", 40 → "40분", 360 → "6시간". */
export function hm(minutes:number){const t=Math.floor(minutes),h=Math.floor(t/60),m=t%60;return h?(m?`${h}시간 ${m}분`:`${h}시간`):`${m}분`}

/** Stroke icons shared by the sidebar, dock and buttons (24px grid). */
const paths:Record<string,string>={
 today:'M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 7.5V12l3 2',
 plan:'M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM8 3v4M16 3v4M4 10h16',
 grid:'M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM4 10h16M4 15h16M10 4v16',
 stats:'M5 19V11M12 19V5M19 19v-6',
 ambient:'M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z',
 account:'M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8',
 down:'M6 9l6 6 6-6',
 chevron:'M9 5l7 7-7 7',
 plus:'M12 5v14M5 12h14',
 check:'M5 12.5l4.5 4.5L19 7.5',
 erase:'M8 20h12M5.5 14.5l8-8a2 2 0 0 1 2.8 0l1.2 1.2a2 2 0 0 1 0 2.8L11 17H8z',
 left:'M15 5l-7 7 7 7',
 right:'M9 5l7 7-7 7',
 cloud:'M7 18a4.2 4.2 0 0 1-1-8.3 6 6 0 0 1 11.4-1.2A4.6 4.6 0 0 1 17.5 18z',
};
export function Icon({name,size=20}:{name:string;size?:number}){
 return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={paths[name]}/></svg>;
}
export const PlayGlyph=({size=18}:{size?:number})=><svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5v15l13-7.5z"/></svg>;
export const StopGlyph=({size=16}:{size?:number})=><svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="3"/></svg>;

/** Today ring: one segment per subject, scaled to the day's goal (or to the total when no goal is set). */
export function TodayRing({subjects,minutes,goal,label,caption}:{subjects:Subject[];minutes:Record<string,number>;goal:number;label:string;caption:string}){
 const r=96,c=2*Math.PI*r,total=Object.values(minutes).reduce((a,b)=>a+b,0),scale=Math.max(goal,total,1);
 let offset=0;
 const parts=subjects.filter(s=>(minutes[s.id]||0)>0).map(s=>{
  const len=Math.max(0,(minutes[s.id]||0)/scale*c-(total>=scale?6:4)),seg={id:s.id,color:s.color,len,offset};offset+=(minutes[s.id]||0)/scale*c;return seg;
 });
 return <div className="today-ring">
  <svg viewBox="0 0 228 228" aria-hidden="true"><circle cx="114" cy="114" r={r} className="ring-track"/>
   {parts.map(p=><circle key={p.id} cx="114" cy="114" r={r} className="ring-part" stroke={p.color} strokeDasharray={`${p.len} ${c}`} strokeDashoffset={-p.offset}/>)}
  </svg>
  <div className="ring-center"><small>오늘 공부</small><RingLabel text={label}/><small>{caption}</small></div>
 </div>;
}

/**
 * "1시간 49분" with small units, sized to the ring: the width is estimated in em (digits ~.56, unit glyphs at
 * .45em each) and the font shrinks with the ring's own width (container query units), never past its CSS size.
 */
function RingLabel({text}:{text:string}){
 const parts=text.match(/\d+|[^\d\s]+/g)||[text];
 const em=parts.reduce((w,p)=>w+(/\d/.test(p)?p.length*.56:p.length*.46+.12),0);
 return <strong className="ring-label" style={{fontSize:`min(var(--ring-font),${(64/Math.max(em,1)).toFixed(1)}cqi)`}}>
  {parts.map((p,i)=>/\d/.test(p)?<span key={i}>{p}</span>:<span key={i} className="ring-unit">{p}</span>)}
 </strong>;
}

const clock=(s:number)=>{const h=Math.floor(s/3600),m=Math.floor(s%3600/60),x=s%60,p=(n:number)=>String(n).padStart(2,'0');return h?`${h}:${p(m)}:${p(x)}`:`${p(m)}:${p(x)}`};

/** Full-screen focus session (opened with #focus). Starts, shows and ends the same timer the app already keeps. */
export function FocusView({paused,pause,running,elapsed,subjects,selected,choose,toggle,plan,next,startNext,today,close,ambient,remote}:{
 paused:boolean;pause:()=>void; running:boolean;elapsed:number;subjects:Subject[];selected:string|null;choose:(id:string)=>void;toggle:()=>void;
 plan?:Plan;next?:Plan;startNext:()=>void;today:string;close:()=>void;ambient:()=>void;remote?:string}){
 const subject=subjects.find(s=>s.id===selected);
 const tint=subject?.color||'#A78BFA';
 const target=plan?plan.estimate*60:3600;
 const progress=running?Math.min(1,(plan?elapsed:elapsed%3600)/target):0;
 const r=132,c=2*Math.PI*r;
 const leave=useRef(close);leave.current=close;
 useEffect(()=>{const key=(e:KeyboardEvent)=>{if(e.key==='Escape')leave.current()};window.addEventListener('keydown',key);return()=>window.removeEventListener('keydown',key)},[]);
 // Drag the handle or header down to collapse the sheet into the mini bar.
 const drag=useRef<number|null>(null),sheet=useRef<HTMLElement>(null);
 const down=(e:React.PointerEvent)=>{drag.current=e.clientY;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)};
 const move=(e:React.PointerEvent)=>{if(drag.current===null||!sheet.current)return;const dy=Math.max(0,e.clientY-drag.current);sheet.current.style.transform=dy?`translateY(${dy}px)`:''};
 const up=(e:React.PointerEvent)=>{if(drag.current===null)return;const dy=e.clientY-drag.current;drag.current=null;if(sheet.current)sheet.current.style.transform='';if(dy>90)close()};
 return <><div className="focus-scrim" aria-hidden="true" onClick={close}/><section ref={sheet} className="focus" role="dialog" aria-modal="true" aria-label="집중" style={{['--tint' as string]:tint}}>
  <div className="focus-light" aria-hidden="true"/>
  <div className="focus-grab" onPointerDown={down} onPointerMove={move} onPointerUp={up} onPointerCancel={up}><span aria-hidden="true"/></div>
  <header className="focus-top">
   <button className="glass-button round" aria-label="닫기" onClick={close}><Icon name="down"/></button>
   <button className="glass-button" onClick={ambient}><Icon name="ambient" size={18}/>Ambient</button>
  </header>
  <div className="focus-head">
   <span className="chip"><i style={{background:tint}}/>{subject?subject.name:'과목 선택'} · {paused?'일시정지':running?'집중 중':'준비'}</span>
   <p>{plan?.title||(running?'자유 집중':'무엇을 공부할까요?')}</p>
   {!running&&<small className="focus-hint">고르는 순간 시작돼요</small>}
  </div>
  <div className="focus-dial">
   <svg viewBox="0 0 290 290" aria-hidden="true"><circle cx="145" cy="145" r={r} className="dial-track"/><circle cx="145" cy="145" r={r} className="dial-fill" data-empty={progress<=0||undefined} strokeDasharray={`${progress*c} ${c}`}/></svg>
   <div className="dial-center"><strong>{clock(elapsed)}</strong><small>{running?(plan?`계획 ${plan.estimate}분 중 ${Math.round(progress*100)}%`:'자유 집중'):'시작하면 시간이 쌓여요'}</small></div>
  </div>
  {remote&&<p className="focus-remote">{remote}</p>}
  {<div className="focus-subjects" role="group" aria-label={running?'다른 과목으로 전환':'과목'}>{subjects.map(s=><button key={s.id} aria-pressed={selected===s.id} onClick={()=>choose(s.id)}><i style={{background:s.color}}/>{s.name}</button>)}</div>}
  <div className="focus-actions">
   {running
    ? <><button className="glass-button big" onClick={pause}>{paused?'재개':'일시정지'}</button><button className="glass-button big danger" onClick={toggle}><StopGlyph/>종료하고 기록</button></>
    : next&&<button className="tinted big" onClick={startNext}><PlayGlyph/>다음 계획 · {next.title}</button>}
  </div>
  <p className="focus-note">{running?'다른 과목을 누르면 지금 기록을 마치고 바로 전환돼요 · ':''}오늘 총 {today}</p>
  <div className="focus-music"><SpotifyPlayer ambient controls/></div>
 </section></>;
}
