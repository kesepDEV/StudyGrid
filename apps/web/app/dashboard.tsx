'use client';
import type {Subject} from '../lib/model';
import type {Plan,PlannerData} from './planner';
import {PlayGlyph} from './views';

type When={date?:string;dateTime?:string};
type Row={id:string;summary:string;start:When;end:When;source:string};
const stamp=(w:When)=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const clock=(ms:number)=>new Date(ms).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false});
const minutesOf=(t?:string)=>{if(!t)return null;const [h,m]=t.split(':').map(Number);return h*60+m};

type Item={key:string;at:number|null;kind:'plan'|'event';plan?:Plan;row?:Row;tomorrow?:boolean};

/** Today's plans and Calendar events on one time line, with a marker at the current time. */
export function TodayTimeline({planner,rows,now,today,subjects,next,activePlan,start,toggle,add,calendarStatus,readOnly}:{
 planner:PlannerData;rows:Row[];now:number;today:string;subjects:Subject[];next?:Plan;activePlan?:string;
 start:(p:Plan)=>void;toggle:(p:Plan)=>void;add:()=>void;calendarStatus:string;readOnly?:boolean}){
 const midnight=new Date(today+'T00:00:00').getTime(),tomorrowEnd=midnight+2*86400000;
 const linked=new Set((planner.calendarLinks||[]).filter(l=>l.state!=='deleted').map(l=>l.event));
 const plans=planner.plans.filter(p=>p.day===today);
 const events=rows.filter(e=>!linked.has(e.id)&&stamp(e.end)>midnight&&stamp(e.start)<tomorrowEnd&&!e.summary?.startsWith('/sg'));
 const todayEvents=events.filter(e=>stamp(e.start)<midnight+86400000);
 const later=events.find(e=>stamp(e.start)>=midnight+86400000);
 const items:Item[]=[
  ...plans.map(p=>({key:'p'+p.id,at:minutesOf(p.startTime),kind:'plan' as const,plan:p})),
  ...todayEvents.map(e=>({key:'e'+e.source+e.id,at:e.start.dateTime?Math.max(0,(stamp(e.start)-midnight)/60000):0,kind:'event' as const,row:e})),
 ].sort((a,b)=>(a.at??1e9)-(b.at??1e9));
 if(later)items.push({key:'t'+later.source+later.id,at:null,kind:'event',row:later,tomorrow:true});
 const nowMin=(now-midnight)/60000;
 const marker=items.findIndex(i=>!i.tomorrow&&i.at!==null&&i.at>nowMin);
 const at=marker<0?items.findIndex(i=>i.at===null||i.tomorrow):marker;
 const color=(id?:string)=>subjects.find(s=>s.id===id)?.color||'#71717A';
 const name=(id?:string)=>subjects.find(s=>s.id===id)?.name||'';
 const nowLine=<div className="tl-now" key="now" aria-label={'지금 '+clock(now)}><span>{clock(now)}</span><i/></div>;
 const rowsOut=items.map(i=>{
  if(i.kind==='event'){const e=i.row!,past=!i.tomorrow&&stamp(e.end)<=now,allDay=!e.start.dateTime;
   return <div className="tl-row" data-past={past||undefined} key={i.key}><span className="tl-time">{i.tomorrow?'내일':allDay?'종일':clock(stamp(e.start))}</span><span className="tl-lead" aria-hidden="true"><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><rect x="4" y="5" width="16" height="15" rx="3"/><path d="M8 3v4M16 3v4M4 10h16"/></svg></span><div className="tl-body"><strong>{e.summary||'제목 없음'}</strong><small>Google Calendar · {allDay?(i.tomorrow?'내일 종일':'종일'):(i.tomorrow?new Date(stamp(e.start)).toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'short'})+' '+clock(stamp(e.start)):clock(stamp(e.start))+' – '+clock(stamp(e.end)))}</small></div></div>}
  const p=i.plan!,isNext=p.id===next?.id&&!activePlan,isActive=p.id===activePlan;
  return <div className="tl-row" data-done={p.done||undefined} data-next={isNext||isActive||undefined} key={i.key}>
   <span className="tl-time">{p.startTime||'–'}</span>
   <button className="tl-check" aria-pressed={p.done} aria-label={p.done?p.title+' 미완료로 변경':p.title+' 완료'} style={{['--c' as string]:color(p.subject)}} onClick={()=>toggle(p)} disabled={readOnly}><svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg></button>
   <div className="tl-body"><strong>{p.title}</strong><small><i style={{background:color(p.subject)}}/>{name(p.subject)} · {p.estimate}분{p.target>0?` · ${p.progress}/${p.target}`:''}{isActive?' · 집중 중':isNext?' · 다음 계획':p.done?' · 완료':''}</small></div>
   {!readOnly&&!p.done&&!isActive&&<button className={isNext?'tinted round tl-play':'glass-button round tl-play'} aria-label={p.title+' 집중 시작'} onClick={()=>start(p)}><PlayGlyph size={15}/></button>}
  </div>});
 if(items.length)rowsOut.splice(at<0?rowsOut.length:at,0,nowLine);
 const left=plans.filter(p=>!p.done).length;
 return <section className="glass dash-card timeline" aria-label="오늘 할 일">
  <div className="dash-head"><h2>오늘 할 일</h2>{!readOnly&&<button className="text" onClick={add}>계획 추가</button>}</div>
  <p className="dash-sub">{plans.length?`계획 ${plans.length - left}/${plans.length} 완료`:'오늘 계획이 없어요'}{calendarStatus==='연결됨'?` · 일정 ${todayEvents.length}`:calendarStatus==='미연결'?'':' · '+calendarStatus}</p>
  {items.length?<div className="tl-list">{rowsOut}</div>:<p className="empty">계획을 추가하거나 Google Calendar를 연결하면 여기 시간순으로 모여요.</p>}
 </section>;
}

/** Collapsed focus sheet: shown above the dock while a session runs and the sheet is closed. */
export function MiniFocus({subject,color,title,elapsed,open,stop}:{subject:string;color:string;title:string;elapsed:string;open:()=>void;stop:()=>void}){
 return <div className="mini-focus glass" role="region" aria-label="진행 중인 집중">
  <button className="mini-open" onClick={open} aria-label="집중 시트 열기"><i style={{background:color}}/><span><strong>{title}</strong><small>{subject} · 눌러서 열기</small></span><b>{elapsed}</b></button>
  <button className="glass-button round" aria-label="종료하고 기록" onClick={stop}><svg width="14" height="14" viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="3" fill="currentColor"/></svg></button>
 </div>;
}

const hmText=(m:number)=>{m=Math.round(m);const h=Math.floor(m/60),r=m%60;return h?(r?`${h}시간 ${r}분`:`${h}시간`):`${r}분`};

/** Subject goals as "1시간 20분 / 2시간" bars; the header counts goals reached. */
export function DashGoals({subjects,goals,minutes,edit}:{subjects:Subject[];goals:Record<string,number>;minutes:Record<string,number>;edit:()=>void}){
 const rows=subjects.filter(s=>goals[s.id]>0);
 const reached=rows.filter(s=>(minutes[s.id]||0)>=goals[s.id]).length;
 return <section className="glass dash-card" aria-label="과목별 목표">
  <div className="dash-head"><h2>과목별 목표</h2>{rows.length?<small>{reached} / {rows.length} 달성</small>:<button className="text" onClick={edit}>목표 설정</button>}</div>
  {!rows.length&&<p className="muted">과목별 시간을 정하면 진행률이 표시돼요.</p>}
  {rows.map(s=>{const done=minutes[s.id]||0,goal=goals[s.id],ok=done>=goal;return <div className="dash-goal" key={s.id}>
   <div><span><i style={{background:s.color}}/>{s.name}</span><small data-ok={ok||undefined}>{ok&&'✓ '}{hmText(done)} / {hmText(goal)}</small></div>
   <div className="bar"><b style={{width:Math.min(100,done/goal*100)+'%',background:s.color}}/></div>
  </div>})}
 </section>;
}

/** Hour columns stacked by subject colour, from 06 (or earlier if studied earlier) to 24. */
export function DashHours({cells,day,subjects,now}:{cells:Record<string,{day:string;slot:number;subject:string|null;portions?:Record<string,number>}>;day:string;subjects:Subject[];now:number}){
 const hours:Record<string,number>[]=Array.from({length:24},()=>({}));
 for(const c of Object.values(cells)){if(c.day!==day||!c.subject)continue;const h=hours[Math.floor(c.slot/12)];
  if(c.portions)for(const [id,ms] of Object.entries(c.portions))h[id]=(h[id]||0)+ms/60000;else h[c.subject]=(h[c.subject]||0)+5}
 const first=Math.min(6,...hours.map((h,i)=>Object.keys(h).length?i:24));
 const sum=(h:Record<string,number>)=>Object.values(h).reduce((a,b)=>a+b,0);
 const peak=hours.reduce((best,h,i)=>sum(h)>sum(hours[best])?i:best,0);
 const current=new Date(now).getHours();
 const color=(id:string)=>subjects.find(s=>s.id===id)?.color||'#71717A';
 const marks=[first,...[9,12,15,18,21].filter(x=>x>first+1),24];
 return <section className="glass dash-card" aria-label="시간대별 학습">
  <div className="dash-head"><h2>시간대별 학습</h2>{sum(hours[peak])>0&&<small>집중 피크 {peak}시</small>}</div>
  <div className="dash-hours" role="img" aria-label={hours.map((h,i)=>sum(h)?`${i}시 ${Math.round(sum(h))}분`:'').filter(Boolean).join(', ')||'아직 학습 기록이 없어요'}>
   {hours.slice(first).map((h,i)=><i key={i} data-now={first+i===current||undefined}>{Object.entries(h).map(([id,m])=><b key={id} style={{height:Math.min(100,m/60*100)+'%',background:color(id)}}/>)}</i>)}
  </div>
  <div className="dash-axis">{marks.map(m=><span key={m}>{String(m).padStart(2,'0')}</span>)}</div>
 </section>;
}
