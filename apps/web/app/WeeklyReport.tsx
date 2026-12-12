'use client';
import {dayKey,totals,type Store} from '../lib/model';
import {hm} from './views';

/** Monday of the week that holds `d` (local). */
export function weekStart(d:Date){const x=new Date(d.getFullYear(),d.getMonth(),d.getDate());x.setDate(x.getDate()-(x.getDay()+6)%7);return x}
const plus=(d:Date,n:number)=>{const x=new Date(d);x.setDate(x.getDate()+n);return x};
const sum=(m:Record<string,number>)=>Object.values(m).reduce((a,b)=>a+b,0);

/** Weekly report: this week so far against the same days last week, per-day bars and top subjects.
 *  The Sunday-night push (supabase/functions/weekly-report) sends the full-week version of the same numbers. */
export function WeeklyReport({store,today}:{store:Store;today:Date}){
 const mon=weekStart(today),lastMon=plus(mon,-7),days=[...Array(7)].map((_,i)=>plus(mon,i));
 const upto=(today.getDay()+6)%7;
 const per=days.map(d=>sum(totals(store,dayKey(d))));
 const last=days.map(d=>sum(totals(store,dayKey(plus(d,-7)))));
 const week=per.reduce((a,b)=>a+b,0),lastSame=last.slice(0,upto+1).reduce((a,b)=>a+b,0),lastWeek=last.reduce((a,b)=>a+b,0);
 const diff=week-lastSame;
 const bySubject=totals(store,dayKey(mon),dayKey(days[6]));
 const top=store.subjects.filter(s=>bySubject[s.id]).sort((a,b)=>bySubject[b.id]-bySubject[a.id]).slice(0,3);
 const best=per.indexOf(Math.max(...per)),studied=per.filter(m=>m>=1).length,max=Math.max(1,...per,...last);
 const names=['월','화','수','목','금','토','일'];
 return <section className="glass weekly">
  <div className="panel-heading"><h2>이번 주 리포트</h2><span className="muted">{mon.getMonth()+1}월 {mon.getDate()}일 – {days[6].getMonth()+1}월 {days[6].getDate()}일</span></div>
  <div className="weekly-head">
   <div><p className="muted">이번 주 공부</p><strong className="weekly-total">{hm(week)}</strong></div>
   <p className={`weekly-diff ${diff>=0?'up':'down'}`}>{lastSame||week?<>지난주 같은 기간보다 <b>{diff>=0?'+':'−'}{hm(Math.abs(diff))}</b></>:'첫 주예요'}</p>
  </div>
  <div className="weekly-bars" aria-label="요일별 공부 시간">
   {days.map((d,i)=><div key={i} className={i===upto?'today':i>upto?'future':''}>
    <span className="weekly-bar"><i style={{height:`${per[i]/max*100}%`}}/>{last[i]>0&&<i className="last" title={`지난주 ${hm(last[i])}`} style={{bottom:`calc(${last[i]/max*100}% - 1.5px)`}}/>}</span>
    <small>{names[i]}</small>
   </div>)}
  </div>
  <p className="weekly-legend"><span><i/>이번 주</span><span><i className="last"/>지난주</span></p>
  <div className="weekly-facts">
   <p><span className="muted">공부한 날</span><b>{studied}일</b></p>
   <p><span className="muted">가장 많이 한 날</span><b>{per[best]>0?`${names[best]}요일 · ${hm(per[best])}`:'–'}</b></p>
   <p><span className="muted">지난주 전체</span><b>{hm(lastWeek)}</b></p>
  </div>
  {top.length>0&&<div className="weekly-top">{top.map(s=><span key={s.id}><i style={{background:s.color}}/>{s.name} <b>{hm(bySubject[s.id])}</b></span>)}</div>}
 </section>;
}
