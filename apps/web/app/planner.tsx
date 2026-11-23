'use client';
import {useState,useRef} from 'react';
import {dayKey,Subject,Store,totals} from '../lib/model';

export type Plan={id:string;title:string;subject:string;day:string;estimate:number;actualSeconds:number;done:boolean;progress:number;target:number;startTime?:string;carriedFrom?:string};
export type PlannerData={calendarLinks?:import("../../../shared/backup").Link[];plans:Plan[];goals:Record<string,number>};
export const emptyPlanner=():PlannerData=>({plans:[],goals:{}});
export const ambientItems={clock:'시계',spotify:'Spotify 현재 재생',calendarNow:'현재 일정',calendarNext:'다음 일정',task:'진행 중인 과제',focus:'집중 시간',goal:'목표 달성률'};
export type AmbientSettings={brightness:number;visible:Record<keyof typeof ambientItems,boolean>};
export const ambientDefaults:AmbientSettings={brightness:30,visible:{clock:true,spotify:false,calendarNow:false,calendarNext:false,task:true,focus:true,goal:true}};
export function GoalSummary({data,store,day}:{data:PlannerData;store:Store;day:string}){
 const minutes=totals(store,day);
 return <div>{store.subjects.filter(s=>data.goals[s.id]>0).map(s=>{
  const goal=data.goals[s.id],actual=minutes[s.id]||0;
  return <p key={s.id}><span style={{color:s.color}}>●</span> {s.name} · {actual}/{goal}분 · {Math.round(actual/goal*100)}%</p>;
 })}</div>;
}
export function Planner({sessions,data,save,subjects,day,today,focus,running}:{data:PlannerData;save:(value:PlannerData)=>void;subjects:Subject[];day:string;today:boolean;focus:(plan:Plan)=>void;running:boolean;sessions?:import("../../../shared/backup").Session[]}){
 const [week,setWeek]=useState(false),[title,setTitle]=useState(''),[subject,setSubject]=useState(''),[estimate,setEstimate]=useState('30'),[target,setTarget]=useState('0');
 const [startTime,setStartTime]=useState('');
 const sheet=useRef<HTMLDialogElement>(null),[editing,setEditing]=useState<Plan|null>(null);
 function openEditor(plan:Plan|null){setEditing(plan);setStartTime(plan?.startTime||'');setTitle(plan?.title||'');setSubject(plan?.subject||subjects[0]?.id||'');setEstimate(String(plan?.estimate||30));setTarget(String(plan?.target||0));sheet.current?.showModal();}
 const selected=subjects.find(s=>s.id===subject)?.id||subjects[0]?.id;
 const first=new Date(day+'T12:00:00');first.setDate(first.getDate()-(first.getDay()+6)%7);
 const last=new Date(first);last.setDate(last.getDate()+6);
 const start=week&&!today?dayKey(first):day,end=week&&!today?dayKey(last):day;
 const plans=data.plans.filter(p=>p.day>=start&&p.day<=end).sort((a,b)=>a.day.localeCompare(b.day));
 const update=(id:string,changes:Partial<Plan>)=>save({...data,plans:data.plans.map(p=>p.id===id?{...p,...changes}:p)});
 return <section className="glass plan-panel">
  <h2>{today?'오늘의 학습 계획':'학습 계획'}</h2>
  {!today&&<div className="plan-actions"><div className="segmented"><button aria-pressed={!week} onClick={()=>setWeek(false)}>일간</button><button aria-pressed={week} onClick={()=>setWeek(true)}>주간</button></div><span>{start} ~ {end}</span></div>}
  {<button className="primary" onClick={()=>openEditor(null)}>＋ 계획 추가</button>}<p>{plans.filter(p=>p.done).length}/{plans.length} 완료</p>
  {plans.length===0&&<p className="empty">선택한 기간에 등록된 학습 계획이 없어요.</p>}
  {plans.map(p=><article className="plan-item" key={p.id}>
   <strong style={{borderLeft:'4px solid '+(subjects.find(s=>s.id===p.subject)?.color||'#a78bfa')}}>{p.title}</strong>
   <p>{p.day} {p.startTime} · {subjects.find(s=>s.id===p.subject)?.name} · 예상 {p.estimate}분 · 실제 {Math.floor((p.actualSeconds+(sessions||[]).filter(s=>s.plan===p.id).flatMap(s=>s.spans).reduce((a,v)=>a+v[1],0)/1000)/60)}분 {Math.floor(p.actualSeconds+(sessions||[]).filter(s=>s.plan===p.id).flatMap(s=>s.spans).reduce((a,v)=>a+v[1],0)/1000)%60}초</p>
   {p.target>0&&<label>문제집 진도 <input aria-label="풀거나 읽은 수량" type="number" inputMode="numeric" min="0" max={p.target} value={p.progress} onChange={e=>update(p.id,{progress:Math.max(0,Math.min(p.target,Number(e.target.value)||0))})}/> / {p.target}</label>}
   <div className="plan-actions">{!today&&<button onClick={()=>openEditor(p)}>수정</button>}<button disabled={running||p.done} onClick={()=>focus(p)}>집중 시작</button><button onClick={()=>update(p.id,{done:!p.done})}>{p.done?'미완료로 변경':'완료'}</button>{!p.done&&<button onClick={()=>{const d=new Date(p.day+'T12:00:00');d.setDate(d.getDate()+1);update(p.id,{day:dayKey(d),carriedFrom:p.day});}}>다음 날로 이월</button>}</div>
  </article>)}
  <dialog ref={sheet} aria-label="과제 편집"><form className="plan-form" onSubmit={e=>{e.preventDefault();if(!title.trim()||!selected)return;if(editing){update(editing.id,{title:title.trim(),subject:selected,startTime,estimate:Number(estimate),target:Number(target),progress:Math.min(editing.progress,Number(target))})}else save({...data,plans:[...data.plans,{id:crypto.randomUUID(),title:title.trim(),subject:selected,day,startTime,estimate:Number(estimate),actualSeconds:0,done:false,progress:0,target:Number(target)}]});sheet.current?.close();setTitle('');}}>
    <h2>{editing?"계획 수정":"과제 추가"}</h2><small>{editing?.day||day}</small>
    <label>과제 또는 문제집<input required maxLength={100} value={title} onChange={e=>setTitle(e.target.value)}/></label>
    <label>과목<select value={selected} onChange={e=>setSubject(e.target.value)}>{subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></label>
    <label>시작 시간 (선택)<input type="time" value={startTime} onChange={e=>setStartTime(e.target.value)}/></label><label>예상 시간(분)<input required type="number" inputMode="numeric" min="1" max="1440" value={estimate} onChange={e=>setEstimate(e.target.value)}/></label>
    <label>문제 수 또는 페이지 수 (선택)<input type="number" inputMode="numeric" min="0" max="100000" value={target} onChange={e=>setTarget(e.target.value)}/></label>
    <button className="primary">저장</button><button type="button" onClick={()=>sheet.current?.close()}>취소</button>
   </form></dialog>
   {!today&&<><h3>과목별 일일 목표</h3>
   {subjects.map(s=><label className="goal-row" key={s.id}>{s.name} <input aria-label={s.name+' 목표 시간'} type="number" inputMode="numeric" min="0" max="1440" value={data.goals[s.id]||0} onChange={e=>save({...data,goals:{...data.goals,[s.id]:Math.min(1440,Math.max(0,Number(e.target.value)||0))}})}/> 분</label>)}
  </>}
 </section>;
}
