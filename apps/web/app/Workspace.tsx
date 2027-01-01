'use client';
import {useMemo, useState} from 'react';
import {duration, type Store} from '../lib/model';
import {Icon} from './views';

const sections = [['today','오늘'],['plan','계획'],['grid','기록'],['stats','분석'],['ambient','Ambient'],['account','설정']];
export function Sidebar({tab, choose, subjects, tabs=sections}:{tab:string;choose:(id:string)=>void;subjects:{id:string;name:string;color:string}[];tabs?:string[][]}) {
 return <aside className="rail"><div className="rail-brand"><span className="brandmark" aria-hidden="true"><i/><i/><i/><i/></span>StudyGrid</div><nav aria-label="주 메뉴">{tabs.map(([id,label])=><button key={id} aria-current={tab===id?'page':undefined} onClick={()=>choose(id)}><Icon name={id}/>{label}</button>)}</nav>{subjects.length>0&&<div className="rail-subjects"><p>과목</p>{subjects.map(s=><span key={s.id}><i style={{background:s.color}}/>{s.name}</span>)}</div>}</aside>;
}
export function DayActivity({store,day}:{store:Store;day:string}) {
 const hours=useMemo(()=>{const values=Array<number>(24).fill(0);for(const cell of Object.values(store.cells))if(cell.day===day&&cell.subject)values[Math.floor(cell.slot/12)]+=cell.portions?Object.values(cell.portions).reduce((a,b)=>a+b,0)/60000:5;return values},[day,store]);
 return <section className="activity-card"><h2>시간대별 학습</h2><div className="hour-bars" role="img" aria-label={hours.map((v,i)=>v?i+'시 '+v+'분':'').filter(Boolean).join(', ')||'아직 학습 기록이 없어요'}>{hours.map((n,i)=><i key={i} title={i+'시 · '+n+'분'}><b style={{height:Math.min(100,n/60*100)+'%'}}/></i>)}</div><div className="axis"><span>00시</span><span>06시</span><span>12시</span><span>18시</span><span>24시</span></div></section>;
}
const time=(slot:number)=>String(Math.floor(slot/12)).padStart(2,'0')+':'+String(slot%12*5).padStart(2,'0');
export function RecordList({store,day,remove,edit}:{store:Store;day:string;remove?:(id:string)=>void;edit?:(id:string)=>void}) {
 const [subject,setSubject]=useState('');
 const blocks=useMemo(()=>{
  const rows:{start:number;end:number;id:string}[]=[];
  for(const cell of Object.values(store.cells).filter(c=>c.day===day&&c.subject).sort((a,b)=>a.slot-b.slot)){
   const prev=rows.at(-1);
   if(prev&&prev.id===cell.subject&&prev.end===cell.slot)prev.end++;
   else rows.push({start:cell.slot,end:cell.slot+1,id:cell.subject!});
  }
  const start=new Date(day+'T00:00:00'),end=new Date(start);end.setDate(end.getDate()+1);
  const clock=(ms:number)=>new Date(ms).toLocaleTimeString('ko-KR',{hour12:false,hour:'2-digit',minute:'2-digit',second:'2-digit'});
  const entries:{order:number;key:string;id:string;label:string;amount:string;sid?:string}[]=rows.map(r=>({order:r.start*5,key:'m'+r.start,id:r.id,label:time(r.start)+'–'+time(r.end),amount:duration((r.end-r.start)*5)}));
  for(const s of store.sessions||[])for(const [at,ms] of s.spans){
   const a=Math.max(+start,at),b=Math.min(+end,at+ms);if(b<=a)continue;
   const date=new Date(a);entries.push({order:date.getHours()*60+date.getMinutes(),key:s.id+'-'+at,sid:s.id,id:s.subject,label:clock(a)+'–'+clock(b),amount:Math.floor((b-a)/60000)+'분 '+Math.floor((b-a)%60000/1000)+'초'});
  }
  return entries.filter(r=>!subject||r.id===subject).sort((a,b)=>a.order-b.order);
 },[store,day,subject]);
 return <section className="activity-card"><div className="panel-heading"><h2>시간순 학습 기록</h2><select aria-label="기록 과목" value={subject} onChange={e=>setSubject(e.target.value)}><option value="">전체 과목</option>{store.subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></div>{blocks.length?blocks.map(r=>{const course=store.subjects.find(s=>s.id===r.id);return <div className="record-line" key={r.key}><time>{r.label}</time><strong style={{borderColor:course?.color}}>{course?.name}</strong><span>{r.amount}</span>{remove&&r.sid?<span className="record-tools">{edit&&<button className="text record-remove" aria-label={`${course?.name||'과목'} ${r.label} 끝난 시각 수정`} onClick={()=>edit(r.sid!)}>수정</button>}<button className="text danger record-remove" aria-label={`${course?.name||'과목'} ${r.label} 기록 삭제`} onClick={()=>remove(r.sid!)}>삭제</button></span>:<i/>}</div>}):<p className="muted">선택한 날짜와 과목에 기록이 없어요.</p>}</section>;
}
