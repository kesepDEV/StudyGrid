'use client';
import {useEffect,useRef,useState} from 'react';
import Script from 'next/script';
import {dayKey,type Subject} from '../lib/model';
import type {Plan,PlannerData} from './planner';
type Cal={id:string;summary:string;primary?:boolean;accessRole:string;backgroundColor:string};
type When={date?:string;dateTime?:string;timeZone?:string};
type Event={id:string;summary:string;start:When;end:When;recurringEventId?:string;etag:string;location?:string;description?:string;source:string};
type Grant={access_token:string;expires_in:number;scope:string;error?:string};
type OAuth={initTokenClient(c:Record<string,unknown>):{requestAccessToken():void};revoke(t:string,cb:()=>void):void};
const oauth=()=> (window as Window & {google?:{accounts:{oauth2:OAuth}}}).google?.accounts.oauth2;
const stamp=(w:When)=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const path=(calendar:string,event='')=>'calendars/'+encodeURIComponent(calendar)+'/events'+(event?'/'+encodeURIComponent(event):'');
const writable=(c?:Cal)=>['owner','writer'].includes(c?.accessRole||'');
export function useCalendar(day:string,range:string){
 const [grant,setGrant]=useState<Grant|null>(null),[list,setList]=useState<Cal[]>([]),[selected,select]=useState<string[]>([]),[dest,setDest]=useState('');
 const [rows,setRows]=useState<Event[]>([]),[status,report]=useState('미연결'),[revision,bump]=useState(0);
 const serial=useRef(0);
 const writing=!!grant?.scope.split(' ').includes('https://www.googleapis.com/auth/calendar.events');
 function reset(){serial.current++;setGrant(null);setList([]);setRows([]);select([]);setDest('')}
 function authorize(edit=false){
  const sdk=oauth();if(!sdk){report('Google 인증을 불러오는 중입니다. 다시 시도하세요.');return}
  const key=++serial.current;
  sdk.initTokenClient({client_id:process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID,scope:'https://www.googleapis.com/auth/calendar.calendarlist.readonly https://www.googleapis.com/auth/calendar.events'+(edit?'':'.readonly'),include_granted_scopes:false,
   callback:(g:Grant)=>{if(key!==serial.current)return;if(g.error){report('캘린더 승인이 취소됐어요.');return}setRows([]);setList([]);select([]);setGrant(g);report('조회 중')},error_callback:()=>report('인증 창을 열지 못했거나 취소됐어요.')}).requestAccessToken()
 }
 useEffect(()=>{if(!grant)return;const t=setTimeout(()=>{reset();report('권한 만료 · 다시 연결하세요.')},grant.expires_in*1000);return()=>clearTimeout(t)},[grant]);
 async function api<T>(route:string,init?:RequestInit):Promise<T>{
  if(!grant)throw Error('다시 연결하세요.');
  const res=await fetch('https://www.googleapis.com/calendar/v3/'+route,{...init,headers:{Authorization:'Bearer '+grant.access_token,'Content-Type':'application/json',...init?.headers}});
  if(res.status===401){reset();report('인증이 만료되었거나 철회됐어요. 다시 연결하세요.');throw Error('Calendar 재인증이 필요해요.')}
  if(!res.ok)throw Error(res.status===412?'일정이 변경됐어요. 새로고침하세요.':'Calendar 요청 실패 ('+res.status+') · 권한과 연결을 확인하세요.');
  return res.status===204?null as T:res.json();
 }
 async function pages<T>(route:string,params:URLSearchParams){const all:T[]=[];let token='';do{if(token)params.set('pageToken',token);const page:{items?:T[];nextPageToken?:string}=await api(route+'?'+params);all.push(...page.items||[]);token=page.nextPageToken||''}while(token);return all}
 const identity=list.find(c=>c.primary)?.id;
 useEffect(()=>{if(!grant)return;let live=true;pages<Cal>('users/me/calendarList',new URLSearchParams()).then(items=>{if(!live)return;const primary=items.find(c=>c.primary)?.id||'';const saved=JSON.parse(localStorage.getItem('studygrid-cal-'+primary)||'{}');select(items.filter(c=>saved.ids?saved.ids.includes(c.id):c.primary).map(c=>c.id));setDest(items.find(c=>c.id===saved.dest&&writable(c))?.id||items.find(c=>c.primary&&writable(c))?.id||'');setList(items);report('연결됨')}).catch(e=>{if(live)report(e.message)});return()=>{live=false}},[grant]);
 useEffect(()=>{if(identity)localStorage.setItem('studygrid-cal-'+identity,JSON.stringify({ids:selected,dest}))},[identity,selected,dest]);
 useEffect(()=>{let live=true;setRows([]);if(!grant||!list.length)return;
  const start=new Date(day+'T00:00:00');if(range==='week')start.setDate(start.getDate()-(start.getDay()+6)%7);if(range==='month')start.setDate(1);
  const end=new Date(start);if(range==='month')end.setMonth(end.getMonth()+1);else end.setDate(end.getDate()+(range==='week'?7:range==='ambient'?2:1));
  Promise.all(selected.map(async source=>(await pages<Event>(path(source),new URLSearchParams({timeMin:start.toISOString(),timeMax:end.toISOString(),singleEvents:'true',orderBy:'startTime',timeZone:Intl.DateTimeFormat().resolvedOptions().timeZone}))).map(e=>({...e,source})))).then(result=>{if(live){setRows(result.flat().sort((a,b)=>stamp(a.start)-stamp(b.start)));report('연결됨')}}).catch(e=>{if(live)report(e.message)});return()=>{live=false}
 },[day,range,list,selected,grant,revision]);
 return {list,selected,select,dest,setDest,rows,status,writing,authorize,api,refresh:()=>bump(n=>n+1),disconnect:()=>{if(grant)oauth()?.revoke(grant.access_token,()=>{});reset();report('미연결')}};
}
type Calendar=ReturnType<typeof useCalendar>;
export function AgendaSummary({cal,now,current=true,next=true,plans=[]}:{cal:Calendar;now:number;current?:boolean;next?:boolean;plans?:Plan[]}){
 const rows=cal.rows.filter(e=>stamp(e.end)>now&&(stamp(e.start)<=now?current:next));
 return <div><small>Google Calendar · {cal.status}</small>{rows.slice(0,3).map(e=><p key={e.source+e.id}>{stamp(e.start)<=now?'진행 중':Math.ceil((stamp(e.start)-now)/60000)+'분 후'} · {e.summary}</p>)}{rows.slice(0,3).flatMap(e=>plans.filter(p=>p.startTime).map(p=>{const a=new Date(p.day+'T'+p.startTime).getTime(),minutes=Math.ceil((Math.min(a+p.estimate*60000,stamp(e.end))-Math.max(a,stamp(e.start)))/60000);return minutes>0?<small key={e.id+p.id}>{p.title} · {minutes}분 겹침 </small>:null}))}{cal.status==='연결됨'&&!rows.length&&<p>표시할 일정이 없어요.</p>}</div>
}
function local(ms:number){const d=new Date(ms);return dayKey(d)+'T'+d.toTimeString().slice(0,5)}
export function CalendarPanel({cal,day,planner,save,subjects,range,setRange}:{cal:Calendar;day:string;planner:PlannerData;save:(d:PlannerData)=>void;subjects:Subject[];range:string;setRange:(s:string)=>void}){
 const [subject,setSubject]=useState(subjects[0]?.id||''),[planId,setPlan]=useState(''),[error,report]=useState(''),[busy,work]=useState(false);
 const [editing,edit]=useState<Event|null>(null),[title,name]=useState(''),[start,from]=useState(day+'T09:00'),[end,to]=useState(day+'T10:00'),[place,where]=useState(''),[desc,describe]=useState(''),[form,show]=useState(false);
 const links=planner.calendarLinks||[];
 useEffect(()=>{show(false);edit(null);setPlan('')},[cal.list]);
 function open(e:Event|null){edit(e);name(e?.summary||'');from(e?local(stamp(e.start)):day+'T09:00');to(e?local(stamp(e.end)):day+'T10:00');where(e?.location||'');describe(e?.description||'');show(true)}
 const lock=useRef(false);
 async function run(fn:()=>Promise<void>){if(lock.current)return;lock.current=true;work(true);report('');try{await fn();cal.refresh()}catch(e){report((e as Error).message)}finally{lock.current=false;work(false)}}
 function link(e:Event,p:Plan){save({...planner,plans:planner.plans.some(x=>x.id===p.id)?planner.plans:[...planner.plans,p],calendarLinks:[...links,{plan:p.id,calendar:e.source,event:e.id,etag:e.etag,state:"linked",start:stamp(e.start),end:stamp(e.end),updatedAt:Date.now()}]})}
 const scheduled=planner.plans.flatMap(p=>{const l=links.find(l=>l.plan===p.id);if(!p.startTime&&!l)return [];const start=p.startTime?new Date(p.day+"T"+p.startTime).getTime():l!.start;return [{plan:p.id,start,end:p.startTime?start+p.estimate*60000:l!.end}]});
 const chosen=planner.plans.find(p=>p.id===planId);
 return <section className="glass cal-panel"><Script src="https://accounts.google.com/gsi/client"/><h2>Google Calendar</h2><p>{cal.status}</p><div className="plan-actions"><button onClick={()=>cal.authorize()}>읽기 연결</button>{cal.list.length>0&&<><button onClick={()=>cal.authorize(true)}>편집 권한 요청</button><button onClick={cal.disconnect}>연결 해제</button></>}</div>
 {cal.list.length>0&&<><div>{cal.list.map(c=><label key={c.id}><input type="checkbox" checked={cal.selected.includes(c.id)} onChange={e=>cal.select(e.target.checked?[...cal.selected,c.id]:cal.selected.filter(x=>x!==c.id))}/><i style={{color:c.backgroundColor}}>●</i> {c.summary} {c.primary?'· 기본':''} {writable(c)?'':'· 읽기 전용'}</label>)}</div>
 <label>일정 범위<select value={range} onChange={e=>setRange(e.target.value)}>{[['day','선택일'],['week','선택한 주'],['month','월간']].map(([v,t])=><option value={v} key={v}>{t}</option>)}</select></label>
 <label>등록할 캘린더<select value={cal.dest} onChange={e=>cal.setDest(e.target.value)}><option value="">선택</option>{cal.list.filter(writable).map(c=><option value={c.id} key={c.id}>{c.summary}</option>)}</select></label>
 <label>과목<select value={subject} onChange={e=>setSubject(e.target.value)}>{subjects.map(s=><option key={s.id} value={s.id}>{s.name}</option>)}</select></label>
 <label>공부 계획<select value={planId} onChange={e=>setPlan(e.target.value)}><option value="">새 계획으로 가져오기</option>{planner.plans.filter(p=>!links.some(l=>l.plan===p.id)).map(p=><option value={p.id} key={p.id}>{p.day} · {p.title}</option>)}</select></label>
 <button disabled={!cal.writing||!cal.dest} onClick={()=>{open(null);if(chosen){name(chosen.title);from(chosen.day+'T'+(chosen.startTime||'09:00'));to(local(new Date(chosen.day+'T'+(chosen.startTime||'09:00')).getTime()+chosen.estimate*60000))}}}>{chosen?'계획을 일정으로 등록':'일정 만들기'}</button>
 {cal.rows.map(e=>{const connected=links.find(l=>l.calendar===e.source&&l.event===e.id),can=cal.writing&&writable(cal.list.find(c=>c.id===e.source));return <article key={e.source+e.id}><strong>{e.summary}</strong><p>{e.start.date?e.start.date+' · 종일':local(stamp(e.start))+' – '+local(stamp(e.end))} {e.recurringEventId&&' · 반복'}</p><p>{e.location} {e.description}</p>{scheduled.filter(l=>l.plan!==connected?.plan&&l.start<stamp(e.end)&&l.end>stamp(e.start)).map(l=><p key={l.plan}>{Math.ceil((Math.min(l.end,stamp(e.end))-Math.max(l.start,stamp(e.start)))/60000)}분 일정 충돌 · 계획 시간을 조정하세요.</p>)}
 {connected?<small>계획 연결됨{(connected.etag&&connected.etag!==e.etag)||connected.start!==stamp(e.start)||connected.end!==stamp(e.end)?' · 원본 변경 확인':''}</small>:<button onClick={()=>link(e,chosen||{id:crypto.randomUUID(),title:e.summary||'일정',subject,day:dayKey(new Date(stamp(e.start))),startTime:local(stamp(e.start)).slice(11),estimate:Math.min(1440,Math.max(1,Math.round((stamp(e.end)-stamp(e.start))/60000))),actualSeconds:0,done:false,progress:0,target:0})}>계획 연결</button>}
 {can&&<><button onClick={()=>open(e)}>{e.recurringEventId?'이번 일정 수정':'수정'}</button>{e.recurringEventId&&<button onClick={()=>run(async()=>open({...await cal.api<Event>(path(e.source,e.recurringEventId)),source:e.source}))}>시리즈 수정</button>}<button onClick={()=>run(async()=>{if(confirm('선택한 일정을 삭제할까요?')){await cal.api(path(e.source,e.id),{method:'DELETE',headers:{'If-Match':e.etag}});if(connected)save({...planner,calendarLinks:links.filter(l=>l!==connected)})}})}>일정 삭제</button>{e.recurringEventId&&<button onClick={()=>run(async()=>{if(confirm("반복 시리즈 전체를 삭제할까요?")){const url=path(e.source,e.recurringEventId);const master=await cal.api<Event>(url);await cal.api(url,{method:"DELETE",headers:{"If-Match":master.etag}})}})}>시리즈 전체 삭제</button>}</>}</article>})}</>}
 {form&&<form onSubmit={e=>{e.preventDefault();void run(async()=>{
  if(!cal.writing)throw Error('편집 승인이 필요합니다.');
  const source=editing?.source||cal.dest;
  const when=(v:string,old?:When)=>old?.date?{date:v.slice(0,10)}:{dateTime:new Date(v).toISOString(),timeZone:old?.timeZone||Intl.DateTimeFormat().resolvedOptions().timeZone};
  const a=when(start,editing?.start),b=when(end,editing?.end);if(stamp(a)>=stamp(b))throw Error('종료 시각을 확인하세요.');
  const stableId=!editing&&chosen?Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(chosen.id))),n=>n.toString(16).padStart(2,'0')).join(''):undefined;
  const body={id:stableId,summary:title,start:a,end:b,location:place,description:desc};
  const event=await cal.api<Event>(path(source,editing?.id),{method:editing?'PATCH':'POST',headers:editing?{'If-Match':editing.etag}:{},body:JSON.stringify(body)});
  if(!editing&&chosen)link({...event,source},chosen);show(false);
 })}}><label>제목<input required value={title} onChange={e=>name(e.target.value)}/></label><label>시작<input type="datetime-local" required value={start} onChange={e=>from(e.target.value)}/></label><label>종료<input type="datetime-local" required value={end} onChange={e=>to(e.target.value)}/></label><label>장소<input value={place} onChange={e=>where(e.target.value)}/></label><label>설명<input value={desc} onChange={e=>describe(e.target.value)}/></label><button disabled={busy}>Google에 저장</button><button type="button" onClick={()=>show(false)}>취소</button></form>}<p role="status">{error}</p></section>
}
