'use client';
import {readPlans,type ParsedPlan} from '../lib/quick-add';
import {useState,useRef,type FormEvent} from 'react';
import {dayKey,Subject,Store,totals} from '../lib/model';

export type Plan={id:string;title:string;subject:string;day:string;estimate:number;actualSeconds:number;done:boolean;progress:number;target:number;startTime?:string;carriedFrom?:string};
export type PlannerData={calendarLinks?:import("../../../shared/backup").Link[];plans:Plan[];goals:Record<string,number>};
/** A Google Calendar event whose title starts with /sg and a subject: shown with the plans, read-only. */
export type CalendarPlan={key:string;title:string;subject:string;day:string;startTime:string;minutes:number;start:number;end:number};
export const emptyPlanner=():PlannerData=>({plans:[],goals:{}});
export const ambientItems={clock:'시계',spotify:'Spotify 현재 재생',calendarNow:'현재 일정',calendarNext:'다음 일정',task:'진행 중인 과제',focus:'집중 시간',goal:'목표 달성률'};
export type AmbientSettings={brightness:number;visible:Record<keyof typeof ambientItems,boolean>};
export const ambientDefaults:AmbientSettings={brightness:30,visible:{clock:true,spotify:true,calendarNow:true,calendarNext:true,task:true,focus:true,goal:true}};
export function GoalSummary({data,store,day}:{data:PlannerData;store:Store;day:string}){
 const minutes=totals(store,day);
 return <div>{store.subjects.filter(s=>data.goals[s.id]>0).map(s=>{
  const goal=data.goals[s.id],actual=minutes[s.id]||0;
  return <div className="goal-bar" key={s.id}><div><span><i style={{background:s.color}}/>{s.name}</span><small>{actual} / {goal}분 · {Math.round(actual/goal*100)}%</small></div><div className="bar"><b style={{width:Math.min(100,actual/goal*100)+'%',background:s.color}}/></div></div>;
 })}</div>;
}
export function Planner({sessions,data,save,subjects,day,choose,minutesOf,today,focus,running,calendar=[],onMode,startCalendar}:{startCalendar?:(c:CalendarPlan)=>void;calendar?:CalendarPlan[];onMode?:(mode:'day'|'week'|'month')=>void;data:PlannerData;save:(value:PlannerData)=>void;subjects:Subject[];day:string;choose?:(day:string)=>void;minutesOf?:(day:string)=>number;today:boolean;focus:(plan:Plan)=>void;running:boolean;sessions?:import("../../../shared/backup").Session[]}){
 // 'day' · 'week' · 'month' (the month grid picks the day whose plans are listed under it)
 const [mode,pickMode]=useState<'day'|'week'|'month'>('day'),setMode=(v:'day'|'week'|'month')=>{pickMode(v);onMode?.(v)},week=mode==='week',[title,setTitle]=useState(''),[subject,setSubject]=useState(''),[estimate,setEstimate]=useState('30'),[target,setTarget]=useState('0');
 const [startTime,setStartTime]=useState(''),[planDay,setPlanDay]=useState(day);
 const sheet=useRef<HTMLDialogElement>(null),[editing,setEditing]=useState<Plan|null>(null);
 function openEditor(plan:Plan|null){setEditing(plan);setPlanDay(plan?.day||day);setStartTime(plan?.startTime||'');setTitle(plan?.title||'');setSubject(plan?.subject||subjects[0]?.id||'');setEstimate(String(plan?.estimate||30));setTarget(String(plan?.target||0));sheet.current?.showModal();}
 const selected=subjects.find(s=>s.id===subject)?.id||subjects[0]?.id;
 const first=new Date(day+'T12:00:00');first.setDate(first.getDate()-(first.getDay()+6)%7);
 const last=new Date(first);last.setDate(last.getDate()+6);
 const start=week&&!today?dayKey(first):day,end=week&&!today?dayKey(last):day;
 const plans=data.plans.filter(p=>p.day>=start&&p.day<=end).sort((a,b)=>(a.day+(a.startTime||'99')).localeCompare(b.day+(b.startTime||'99')));
 const events=calendar.filter(c=>c.day>=start&&c.day<=end).sort((a,b)=>(a.day+a.startTime).localeCompare(b.day+b.startTime));
 const update=(id:string,changes:Partial<Plan>)=>save({...data,plans:data.plans.map(p=>p.id===id?{...p,...changes}:p)});
 return <section className="glass plan-panel">
  <h2>{today?'오늘의 학습 계획':'학습 계획'}</h2>
  {!today&&<div className="plan-actions"><div className="segmented" role="group" aria-label="보기">{([['day','일간'],['week','주간'],['month','월간']] as const).map(([v,l])=><button key={v} aria-pressed={mode===v} onClick={()=>setMode(v)}>{l}</button>)}</div>{mode==='week'&&<span>{start} ~ {end}</span>}</div>}
  {!today&&mode==='month'&&<MonthGrid plans={data.plans} calendar={calendar} subjects={subjects} day={day} choose={d=>choose?.(d)} minutesOf={minutesOf}/>}
  {!today&&mode==='month'&&<h3 className="month-day">{new Date(day+'T12:00:00').toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'})}{minutesOf&&<small> · 공부 {Math.floor(minutesOf(day)/60)}시간 {Math.round(minutesOf(day))%60}분</small>}</h3>}
  <QuickAdd subjects={subjects} day={day} add={items=>save({...data,plans:[...data.plans,...items.map(i=>({id:crypto.randomUUID(),title:i.title,subject:i.subject!,day:i.day,startTime:i.startTime,estimate:i.estimate,actualSeconds:0,done:false,progress:0,target:i.target}))]})}/>
  <div className="plan-summary"><p>{plans.filter(p=>p.done).length} / {plans.length} 완료{events.length?` · 캘린더 ${events.length}`:''}</p><button className="glass-button" onClick={()=>openEditor(null)}><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg>계획 추가</button></div>
  {plans.length===0&&events.length===0&&<p className="empty">선택한 기간에 등록된 학습 계획이 없어요.</p>}
  {events.map(c=>{const sub=subjects.find(s=>s.id===c.subject),color=sub?.color||'#a78bfa';return <article className="plan-item cal-plan" key={c.key}>
   <span className="cal-mark" style={{['--c' as string]:color}} aria-hidden="true"><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round"><rect x="4" y="5" width="16" height="15" rx="3"/><path d="M4 10h16M9 3v4M15 3v4"/></svg></span>
   <div className="plan-body"><strong><i style={{background:color}}/>{c.title}</strong><p>{[week?new Date(c.day+'T12:00:00').toLocaleDateString('ko-KR',{month:'numeric',day:'numeric',weekday:'short'}):'',c.startTime,sub?.name,c.minutes+'분','캘린더'].filter(Boolean).join(' · ')}</p></div>{startCalendar&&c.day===dayKey()?<button className="tinted round plan-play" aria-label={c.title+' 집중 시작'} onClick={()=>startCalendar(c)}><svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5v15l13-7.5z"/></svg></button>:<span/>}
  </article>})}
  {plans.map(p=>{const color=subjects.find(s=>s.id===p.subject)?.color||'#a78bfa',spent=p.actualSeconds+(sessions||[]).filter(s=>s.plan===p.id).flatMap(s=>s.spans).reduce((a,v)=>a+v[1],0)/1000;return <article className="plan-item" data-done={p.done||undefined} key={p.id}>
   <button className="plan-check" aria-pressed={p.done} aria-label={p.done?'미완료로 변경':'완료'} onClick={()=>update(p.id,{done:!p.done})} style={{['--c' as string]:color}}><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg></button>
   <div className="plan-body">
    <strong><i style={{background:color}}/>{p.title}</strong>
    <p>{[week?new Date(p.day+'T12:00:00').toLocaleDateString('ko-KR',{month:'numeric',day:'numeric',weekday:'short'}):'',p.startTime,subjects.find(s=>s.id===p.subject)?.name,p.estimate+'분',spent>=60?Math.floor(spent/60)+'분 함':''].filter(Boolean).join(' · ')}</p>
    {p.target>0&&<div className="plan-progress"><div className="bar"><b style={{width:Math.min(100,p.progress/p.target*100)+'%',background:color}}/></div><div className="stepper"><button className="glass-button round" aria-label="진도 하나 빼기" onClick={()=>update(p.id,{progress:Math.max(0,p.progress-1)})}>−</button><output aria-label="진도">{p.progress}/{p.target}</output><button className="glass-button round" aria-label="진도 하나 더하기" onClick={()=>update(p.id,{progress:Math.min(p.target,p.progress+1)})}>+</button></div></div>}
    <div className="plan-actions">{!today&&<button className="text" onClick={()=>openEditor(p)}>수정</button>}{!p.done&&<button className="text" onClick={()=>{const d=new Date(p.day+'T12:00:00');d.setDate(d.getDate()+1);update(p.id,{day:dayKey(d),carriedFrom:p.day});}}>다음 날로 이월</button>}</div>
   </div>
   <button className="tinted round plan-play" aria-label={p.title+' 집중 시작'} disabled={running||p.done} onClick={()=>focus(p)}><svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5v15l13-7.5z"/></svg></button>
  </article>})}
  <dialog ref={sheet} aria-label="과제 편집"><form className="plan-form" onSubmit={e=>{e.preventDefault();if(!title.trim()||!selected)return;if(editing){update(editing.id,{title:title.trim(),subject:selected,day:planDay,startTime,estimate:Number(estimate),target:Number(target),progress:Math.min(editing.progress,Number(target))})}else save({...data,plans:[...data.plans,{id:crypto.randomUUID(),title:title.trim(),subject:selected,day:planDay,startTime,estimate:Number(estimate),actualSeconds:0,done:false,progress:0,target:Number(target)}]});sheet.current?.close();setTitle('');}}>
    <h2>{editing?"계획 수정":"계획 추가"}</h2>
    <label>과제 또는 문제집<input required maxLength={100} value={title} onChange={e=>setTitle(e.target.value)}/></label>
    <label>과목<select value={selected} onChange={e=>setSubject(e.target.value)}>{subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></label>
    <label>날짜<input required type="date" value={planDay} onChange={e=>setPlanDay(e.target.value)}/></label>
    <label>시작 시간 (선택)<input type="time" value={startTime} onChange={e=>setStartTime(e.target.value)}/></label><label>예상 시간(분)<input required type="number" inputMode="numeric" min="1" max="1440" value={estimate} onChange={e=>setEstimate(e.target.value)}/></label>
    <label>문제 수 또는 페이지 수 (선택)<input type="number" inputMode="numeric" min="0" max="100000" value={target} onChange={e=>setTarget(e.target.value)}/></label>
    {editing&&<button type="button" className="text danger" onClick={()=>{if(!window.confirm(`'${editing.title}' 계획을 삭제할까요? 이 계획으로 공부한 기록은 남아요.`))return;save({...data,plans:data.plans.filter(p=>p.id!==editing.id)});sheet.current?.close()}}>계획 삭제</button>}
    <div className="sheet-actions"><button type="button" className="glass-button" onClick={()=>sheet.current?.close()}>취소</button><button className="tinted">저장</button></div>
   </form></dialog>
   {!today&&<><h3>과목별 일일 목표</h3>
   {subjects.map(s=><label className="goal-row" key={s.id}>{s.name} <input aria-label={s.name+' 목표 시간'} type="number" inputMode="numeric" min="0" max="1440" value={data.goals[s.id]||0} onChange={e=>save({...data,goals:{...data.goals,[s.id]:Math.min(1440,Math.max(0,Number(e.target.value)||0))}})}/> 분</label>)}
  </>}
 </section>;
}

/** The month at a glance: up to three plans a day (title on wide screens, bar on narrow), a check when every plan of a past day is done. */
export function MonthGrid({plans,calendar=[],subjects,day,choose,minutesOf}:{calendar?:CalendarPlan[];plans:Plan[];subjects:Subject[];day:string;choose:(day:string)=>void;minutesOf?:(day:string)=>number}){
 const [month,setMonth]=useState(day.slice(0,7));
 const [y,m]=month.split('-').map(Number),first=new Date(y,m-1,1),days=new Date(y,m,0).getDate(),lead=first.getDay(),today=dayKey();
 const inMonth=plans.filter(p=>p.day.startsWith(month)),byDay:Record<string,Plan[]>={};
 for(const p of inMonth)(byDay[p.day]||=[]).push(p);
 const calByDay:Record<string,CalendarPlan[]>={};for(const c of calendar)if(c.day.startsWith(month))(calByDay[c.day]||=[]).push(c);
 const studied=minutesOf?Array.from({length:days},(_,i)=>minutesOf(`${month}-${String(i+1).padStart(2,'0')}`)).reduce((a,b)=>a+b,0):0;
 const shift=(n:number)=>{const d=new Date(y,m-1+n,1),next=`${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}`;setMonth(next);choose(next+'-01')};
 const color=(id:string)=>subjects.find(s=>s.id===id)?.color||'#a78bfa';
 return <div className="month">
  <div className="month-head"><button className="glass-button round" aria-label="이전 달" onClick={()=>shift(-1)}>‹</button><div><strong>{y}년 {m}월</strong><small>계획 {inMonth.length}개 · 완료 {inMonth.filter(p=>p.done).length}{minutesOf?` · 공부 ${Math.floor(studied/60)}시간`:''}</small></div><button className="glass-button round" aria-label="다음 달" onClick={()=>shift(1)}>›</button><button className="glass-button" onClick={()=>{setMonth(today.slice(0,7));choose(today)}}>오늘</button></div>
  <div className="month-week">{'일월화수목금토'.split('').map(d=><span key={d}>{d}</span>)}</div>
  <div className="month-days">{Array.from({length:lead},(_,i)=><span key={'x'+i}/>)}{Array.from({length:days},(_,i)=>{const key=`${month}-${String(i+1).padStart(2,'0')}`,list=(byDay[key]||[]).sort((a,b)=>(a.startTime||'99').localeCompare(b.startTime||'99')),cals=(calByDay[key]||[]).sort((a,b)=>a.startTime.localeCompare(b.startTime)),all=list.length>0&&list.every(p=>p.done)&&key<=today,shown=Math.max(0,3-cals.length);
   return <button key={key} className="month-day-cell" aria-pressed={key===day} data-today={key===today||undefined} data-weekday={(lead+i)%7} aria-label={`${m}월 ${i+1}일 계획 ${list.length+cals.length}개${all?' 모두 완료':''}`} onClick={()=>choose(key)}>
    <span className="num">{i+1}{all&&<svg width="10" height="10" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3.5" strokeLinecap="round" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>}</span>
    {cals.slice(0,3).map(c=><span key={c.key} className="month-plan" data-cal style={{['--c' as string]:color(c.subject)}}><i/>{c.title}</span>)}
    {list.slice(0,shown).map(p=><span key={p.id} className="month-plan" data-done={p.done||undefined} style={{['--c' as string]:color(p.subject)}}><i/>{p.title}</span>)}
    {list.length+cals.length>3&&<small>+{list.length+cals.length-3}</small>}
   </button>})}</div>
 </div>;
}

/** One line → plans ("내일 7시 수학 2시간, 영어 단어 50개"). Shows what it understood before adding. */
export function QuickAdd({subjects,day,add}:{subjects:Subject[];day:string;add:(items:ParsedPlan[])=>void}){
 const [text,setText]=useState(''),[items,setItems]=useState<ParsedPlan[]|null>(null),[busy,setBusy]=useState(false),[via,setVia]=useState<'rule'|'ai'>('rule');
 const live=subjects.filter(s=>!s.archived);
 async function read(e:FormEvent){e.preventDefault();if(!text.trim()||busy)return;setBusy(true);
  try{const r=await readPlans(text,live,day);setItems(r.items);setVia(r.via)}finally{setBusy(false)}}
 const fix=(i:number,c:Partial<ParsedPlan>)=>setItems(list=>list&&list.map((p,j)=>j===i?{...p,...c}:p));
 const ready=!!items?.length&&items.every(i=>i.subject&&i.title.trim());
 const label=(d:string)=>new Date(d+'T12:00:00').toLocaleDateString('ko-KR',{month:'numeric',day:'numeric',weekday:'short'});
 return <div className="quick-add">
  <form onSubmit={read} className="quick-line"><input aria-label="한 줄로 계획 추가" placeholder="예: 내일 7시 수학 2시간, 영어 단어 50개" maxLength={300} value={text} onChange={e=>{setText(e.target.value);setItems(null)}}/><button className="tinted" disabled={busy||!text.trim()}>{busy?'읽는 중…':'읽기'}</button></form>
  {items&&(items.length===0?<p className="muted">계획으로 읽을 내용이 없어요. 과목이나 할 일을 넣어 주세요.</p>:<div className="quick-preview">
   {items.map((p,i)=><div className="quick-item" key={i}>
    <input aria-label="할 일" value={p.title} maxLength={100} onChange={e=>fix(i,{title:e.target.value})}/>
    <select aria-label="과목" value={p.subject||''} data-missing={!p.subject||undefined} onChange={e=>fix(i,{subject:e.target.value||null})}><option value="">과목 선택</option>{live.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select>
    <small>{[label(p.day),p.startTime,p.estimate+'분',p.target?p.target+'개':''].filter(Boolean).join(' · ')}</small>
    <button type="button" className="text danger" aria-label="빼기" onClick={()=>setItems(list=>list&&list.filter((_,j)=>j!==i))}>빼기</button>
   </div>)}
   <div className="sheet-actions"><small className="muted">{via==='ai'?'AI가 읽었어요 · 틀리면 고쳐서 추가해요':'날짜·시간·과목을 확인해요'}</small><button className="glass-button" onClick={()=>setItems(null)}>취소</button><button className="tinted" disabled={!ready} onClick={()=>{if(!items)return;add(items);setItems(null);setText('')}}>{items.length}개 추가</button></div>
  </div>)}
 </div>;
}
