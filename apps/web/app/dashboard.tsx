'use client';
import type {Subject} from '../lib/model';
import type {Plan,PlannerData} from './planner';
import {studySubject} from './Calendar';
import {PlayGlyph} from './views';

type When={date?:string;dateTime?:string};
type Row={id:string;summary:string;start:When;end:When;source:string};
const stamp=(w:When)=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const clock=(ms:number)=>new Date(ms).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false});
const minutesOf=(t?:string)=>{if(!t)return null;const [h,m]=t.split(':').map(Number);return h*60+m};

type Item={key:string;at:number|null;kind:'plan'|'event';plan?:Plan;row?:Row;tomorrow?:boolean};

/** Today's plans and Calendar events on one time line, with a marker at the current time. */
export function TodayTimeline({planner,rows,now,today,subjects,next,activePlan,start,toggle,add,calendarStatus,readOnly,startSubject}:{startSubject?:(id:string)=>void;
 planner:PlannerData;rows:Row[];now:number;today:string;subjects:Subject[];next?:Plan;activePlan?:string;
 start:(p:Plan)=>void;toggle:(p:Plan)=>void;add:()=>void;calendarStatus:string;readOnly?:boolean}){
 const midnight=new Date(today+'T00:00:00').getTime(),tomorrowEnd=midnight+2*86400000;
 const linked=new Set((planner.calendarLinks||[]).filter(l=>l.state!=='deleted').map(l=>l.event));
 const plans=planner.plans.filter(p=>p.day===today);
 const events=rows.filter(e=>!linked.has(e.id)&&stamp(e.end)>midnight&&stamp(e.start)<tomorrowEnd);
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
  if(i.kind==='event'){const e=i.row!,past=!i.tomorrow&&stamp(e.end)<=now,allDay=!e.start.dateTime,study=studySubject(e.summary,subjects),raw=(e.summary||'').replace(/^\/sg\s*/,''),label=study&&raw.startsWith(study.name)?[study.name,raw.slice(study.name.length).trim()].filter(Boolean).join(' · '):raw;
   return <div className="tl-row" data-past={past||undefined} key={i.key}><span className="tl-time">{i.tomorrow?'내일':allDay?'종일':clock(stamp(e.start))}</span><span className="tl-lead" aria-hidden="true"><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><rect x="4" y="5" width="16" height="15" rx="3"/><path d="M8 3v4M16 3v4M4 10h16"/></svg></span><div className="tl-body"><strong>{label||'제목 없음'}</strong><small>Google Calendar · {allDay?(i.tomorrow?'내일 종일':'종일'):(i.tomorrow?new Date(stamp(e.start)).toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'short'})+' '+clock(stamp(e.start)):clock(stamp(e.start))+' – '+clock(stamp(e.end)))}</small></div></div>}
  const p=i.plan!,isNext=p.id===next?.id&&!activePlan,isActive=p.id===activePlan;
  return <div className="tl-row" data-done={p.done||undefined} data-next={isNext||isActive||undefined} key={i.key}>
   <span className="tl-time">{p.startTime||'–'}</span>
   <button className="tl-check" aria-pressed={p.done} aria-label={p.done?p.title+' 미완료로 변경':p.title+' 완료'} style={{['--c' as string]:color(p.subject)}} onClick={()=>toggle(p)} disabled={readOnly}><svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg></button>
   <div className="tl-body"><strong>{p.title}</strong><small><i style={{background:color(p.subject)}}/>{name(p.subject)} · {p.estimate}분{p.target>0?` · ${p.progress}/${p.target}`:''}{isActive?' · 집중 중':isNext?' · 다음 계획':p.done?' · 완료':''}</small></div>
   {!readOnly&&!p.done&&!isActive&&<button className={isNext?'tinted round tl-play':'glass-button round tl-play'} aria-label={p.title+' 집중 시작'} onClick={()=>start(p)}><PlayGlyph size={15}/></button>}
  </div>});
 if(items.length)rowsOut.splice(at<0?rowsOut.length:at,0,nowLine);
 const left=plans.filter(p=>!p.done).length;
 return <section className="glass dash-card timeline" aria-label={readOnly?'오늘 할 일':'이어서 할 일'}>
  <div className="dash-head"><h2>{readOnly?'오늘 할 일':'이어서 할 일'}</h2>{!readOnly&&<button className="text" onClick={add}>계획 추가</button>}</div>
  <p className="dash-sub">{plans.length?`계획 ${plans.length - left}/${plans.length} 완료`:'오늘 계획이 없어요'}{calendarStatus==='연결됨'?` · 일정 ${todayEvents.length}`:calendarStatus==='미연결'?'':' · '+calendarStatus}</p>
  {items.length?<div className="tl-list">{rowsOut}</div>:<p className="empty">계획을 추가하거나 Google Calendar를 연결하면 여기 시간순으로 모여요.</p>}
 </section>;
}

/** Collapsed focus sheet: shown above the dock while a session runs and the sheet is closed. */
export function MiniFocus({paused,pause,subject,color,title,elapsed,open,stop}:{paused:boolean;pause:()=>void;subject:string;color:string;title:string;elapsed:string;open:()=>void;stop:()=>void}){
 return <div className="mini-focus glass" role="region" aria-label="진행 중인 집중">
  <button className="mini-open" onClick={open} aria-label="집중 시트 열기"><i style={{background:color}}/><span><strong>{title}</strong><small>{subject} · {paused?'일시정지':'눌러서 열기'}</small></span><b>{elapsed}</b></button>
  <button className="glass-button round" aria-label={paused?"재개":"일시정지"} onClick={pause}>{paused?<PlayGlyph size={14}/>:<svg width="14" height="14" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 5h3.5v14H7zM13.5 5H17v14h-3.5z" fill="currentColor"/></svg>}</button>
  <button className="glass-button round" aria-label="종료하고 기록" onClick={stop}><svg width="14" height="14" viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="3" fill="currentColor"/></svg></button>
 </div>;
}

const hmText=(m:number)=>{m=Math.round(m);const h=Math.floor(m/60),r=m%60;return h?(r?`${h}시간 ${r}분`:`${h}시간`):`${r}분`};

/** Today by subject against each goal, and the day's 288 cells as one strip with a "now" mark (iPad Today Stack). */
export function DashStudy({subjects,goals,minutes,ribbon,now,edit}:{subjects:Subject[];goals:Record<string,number>;minutes:Record<string,number>;ribbon:(string|null)[];now:number;edit:()=>void}){
 const rows=subjects.filter(s=>(minutes[s.id]||0)>=1||goals[s.id]>0).sort((a,b)=>(minutes[b.id]||0)-(minutes[a.id]||0));
 const set=rows.filter(s=>goals[s.id]>0),reached=set.filter(s=>(minutes[s.id]||0)>=goals[s.id]).length;
 const total=Object.values(minutes).reduce((a,b)=>a+b,0);
 const d=new Date(now),slot=d.getHours()*12+d.getMinutes()/5;
 const clockOf=(m:number)=>`${Math.floor(m/60)}:${String(Math.round(m)%60).padStart(2,'0')}`;
 return <section className="glass dash-card dash-study" aria-label="오늘 공부">
  <div className="dash-head"><h2>오늘 공부</h2>{set.length?<small>과목별 목표 {reached} / {set.length}</small>:<button className="text" onClick={edit}>목표 설정</button>}</div>
  {!rows.length&&<p className="muted">아직 기록이 없어요. 과목별 시간을 정하면 진행률이 표시돼요.</p>}
  <div className="study-rows">{rows.map(s=>{const m=minutes[s.id]||0,g=goals[s.id]||0,ok=g>0&&m>=g;return <div className="study-row" key={s.id}>
   <span><i style={{background:s.color}}/>{s.name}</span>
   <div className="bar"><b style={{width:Math.min(100,g?m/g*100:total?m/total*100:0)+'%',background:s.color}}/></div>
   <small data-ok={ok||undefined}>{clockOf(m)}{g?' / '+clockOf(g):''}</small>
  </div>})}</div>
  <div className="ribbon" role="img" aria-label={'오늘의 288칸 · '+hmText(total)}>
   {ribbon.map((c,i)=>c&&<b key={i} style={{left:i/288*100+'%',background:c}}/>)}
   <i style={{left:slot/288*100+'%'}}/>
  </div>
  <div className="dash-axis"><span>00</span><span>06</span><span>12</span><span>18</span><span>24</span></div>
 </section>;
}

/** This week by day (Mon–Sun), today highlighted, with the change from last week. */
export function DashWeek({week,last,today}:{week:number[];last:number;today:number}){
 const peak=Math.max(1,...week),sum=week.reduce((a,b)=>a+b,0),diff=sum-last;
 return <section className="glass dash-card dash-week" aria-label="이번 주">
  <div className="dash-head"><h2>이번 주</h2><small data-ok={diff>0||undefined}>{diff===0?hmText(sum):(diff>0?'지난주보다 +':'지난주보다 −')+hmText(Math.abs(diff))}</small></div>
  <div className="week-bars">{week.map((m,i)=><div key={i} data-today={i===today||undefined}><b style={{height:Math.max(4,m/peak*100)+'%'}} title={hmText(m)}/><span>{'월화수목금토일'[i]}</span></div>)}</div>
 </section>;
}
