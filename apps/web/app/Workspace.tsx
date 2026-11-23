'use client';
import {useMemo, useState} from 'react';
import {duration, type Store} from '../lib/model';

const sections = [
 ['today','오늘','M3 10l9-7 9 7v10h-6v-6H9v6H3z'],
 ['plan','계획','M4 6h16v15H4z M8 3v6m8-6v6M4 11h16'],
 ['grid','기록','M3 3h18v18H3z M3 9h18M9 3v18'],
 ['stats','분석','M4 20h17M6 16v-4m6 4V7m6 9V3'],
 ['ambient','Ambient','M12 3a9 9 0 1 0 9 12A9 9 0 0 1 12 3z'],
 ['account','설정','M3 7h8m4 0h6M3 17h3m4 0h11 M11 4h4v6h-4z M6 14h4v6H6z']
];
export function Sidebar({tab, choose}:{tab:string;choose:(id:string)=>void}) {
 return <aside className="rail"><div className="rail-brand"><span className="brandmark" aria-hidden="true"><i/><i/><i/><i/></span>StudyGrid</div><nav aria-label="주 메뉴">{sections.map(([id,label,path])=><button key={id} aria-current={tab===id?'page':undefined} onClick={()=>choose(id)}><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinejoin="round" aria-hidden="true"><path d={path}/></svg>{label}</button>)}</nav></aside>;
}
export function DayActivity({store,day}:{store:Store;day:string}) {
 const hours=useMemo(()=>{const values=Array<number>(24).fill(0);for(const cell of Object.values(store.cells))if(cell.day===day&&cell.subject)values[Math.floor(cell.slot/12)]+=cell.portions?Object.values(cell.portions).reduce((a,b)=>a+b,0)/60000:5;return values},[day,store]);
 return <section className="activity-card"><h2>시간대별 학습</h2><div className="hour-bars" role="img" aria-label={hours.map((v,i)=>v?i+'시 '+v+'분':'').filter(Boolean).join(', ')||'아직 학습 기록이 없어요'}>{hours.map((n,i)=><i key={i} title={i+'시 · '+n+'분'}><b style={{height:Math.min(100,n/60*100)+'%'}}/></i>)}</div><div className="axis"><span>00시</span><span>06시</span><span>12시</span><span>18시</span><span>24시</span></div></section>;
}
const time=(slot:number)=>String(Math.floor(slot/12)).padStart(2,'0')+':'+String(slot%12*5).padStart(2,'0');
export function RecordList({store,day}:{store:Store;day:string}) {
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
  const entries=rows.map(r=>({order:r.start*5,key:'m'+r.start,id:r.id,label:time(r.start)+'–'+time(r.end),amount:duration((r.end-r.start)*5)}));
  for(const s of store.sessions||[])for(const [at,ms] of s.spans){
   const a=Math.max(+start,at),b=Math.min(+end,at+ms);if(b<=a)continue;
   const date=new Date(a);entries.push({order:date.getHours()*60+date.getMinutes(),key:s.id+'-'+at,id:s.subject,label:clock(a)+'–'+clock(b),amount:Math.floor((b-a)/60000)+'분 '+Math.floor((b-a)%60000/1000)+'초'});
  }
  return entries.filter(r=>!subject||r.id===subject).sort((a,b)=>a.order-b.order);
 },[store,day,subject]);
 return <section className="activity-card"><div className="panel-heading"><h2>시간순 학습 기록</h2><select aria-label="기록 과목" value={subject} onChange={e=>setSubject(e.target.value)}><option value="">전체 과목</option>{store.subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></div>{blocks.length?blocks.map(r=>{const course=store.subjects.find(s=>s.id===r.id);return <div className="record-line" key={r.key}><time>{r.label}</time><strong style={{borderColor:course?.color}}>{course?.name}</strong><span>{r.amount}</span></div>}):<p className="muted">선택한 날짜와 과목에 기록이 없어요.</p>}</section>;
}
