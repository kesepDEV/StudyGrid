'use client';
import {useEffect,useRef,useState} from 'react';
import Script from 'next/script';
import {dayKey,type Subject} from '../lib/model';
import type {Plan,PlannerData} from './planner';
import {googleAuth} from '../lib/google-auth';
const approvedKey='studygrid-calendar-approved',declinedKey='studygrid-calendar-declined',tokenKey='studygrid-calendar-token';
// The read-only Calendar token (about an hour) survives reloads and app restarts, so reopening the
// PWA does not open Google's token popup again until the token is close to expiring.
function savedGrant():Grant|null{try{const g=JSON.parse(localStorage.getItem(tokenKey)||'null') as (Grant&{expires_at:number})|null;const left=g?(g.expires_at-Date.now())/1000:0;return g&&left>300?{...g,expires_in:left}:null}catch{return null}}
const waiting='연결 대기 · 화면을 한 번 누르면 다시 연결돼요';
type Cal={id:string;summary:string;primary?:boolean;accessRole:string;backgroundColor:string};
type When={date?:string;dateTime?:string;timeZone?:string};
type Event={id:string;summary:string;start:When;end:When;recurringEventId?:string;etag:string;location?:string;description?:string;source:string};
type Grant={access_token:string;expires_in:number;scope:string;error?:string};
type OAuth={initTokenClient(c:Record<string,unknown>):{requestAccessToken(options?:{prompt:string}):void};initCodeClient(c:Record<string,unknown>):{requestCode():void};revoke(t:string,cb:()=>void):void};
const scopes='https://www.googleapis.com/auth/calendar.calendarlist.readonly https://www.googleapis.com/auth/calendar.events.readonly';
const reconnect='다시 연결이 필요해요 · 설정에서 Google Calendar 연결을 눌러 주세요';
/** Calls the google-calendar Edge Function with the signed-in Supabase session. null: unavailable (signed out, not configured, offline). */
async function server(method:'POST'|'DELETE',body?:object):Promise<{access_token?:string;expires_in?:number;scope?:string;error?:string}|null>{
 const session=(await googleAuth?.getSession())?.data.session;if(!session)return {error:'signin'};
 try{
  const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/functions/v1/google-calendar',{method,cache:'no-store',headers:{Authorization:'Bearer '+session.access_token,apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,'Content-Type':'application/json'},body:body?JSON.stringify(body):undefined});
  if(r.status===503||r.status===401)return null;
  const j=await r.json().catch(()=>({error:'response'}));
  // A 404 without our own error means the function is not deployed yet: behave as before.
  return r.status===404&&j.error!=='reconnect'?null:j;
 }catch{return null}
}
const stateKey='studygrid-calendar-state';
const redirectUri=()=>location.origin+'/';
/** Full-page Google consent (like YouTube's sign-in): used when the browser will not open Google's popup. */
function consentByRedirect(hint?:string){
 const state=crypto.randomUUID();sessionStorage.setItem(stateKey,state);
 location.assign('https://accounts.google.com/o/oauth2/v2/auth?'+new URLSearchParams({client_id:process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID!,redirect_uri:redirectUri(),response_type:'code',scope:scopes,access_type:'offline',include_granted_scopes:'true',prompt:'consent',state,...(hint?{login_hint:hint}:{})}));
}
/** The code Google sent back after consentByRedirect, removed from the address bar. */
function takeRedirectCode():string|null{
 const q=new URLSearchParams(location.search),code=q.get('code'),state=q.get('state');
 if(!state||state!==sessionStorage.getItem(stateKey))return null;
 sessionStorage.removeItem(stateKey);history.replaceState(null,'',location.pathname+location.hash);
 return code;
}
const oauth=()=> (window as Window & {google?:{accounts:{oauth2:OAuth}}}).google?.accounts.oauth2;
const stamp=(w:When)=>new Date(w.dateTime||w.date+'T00:00:00').getTime();
const path=(calendar:string,event='')=>'calendars/'+encodeURIComponent(calendar)+'/events'+(event?'/'+encodeURIComponent(event):'');
const writable=(c?:Cal)=>['owner','writer'].includes(c?.accessRole||'');
export function useCalendar(day:string,range:string){
 const [grant,setGrant]=useState<Grant|null>(null),[list,setList]=useState<Cal[]>([]),[selected,select]=useState<string[]>([]),[dest,setDest]=useState('');
 const [rows,setRows]=useState<Event[]>([]),[status,report]=useState('미연결'),[revision,bump]=useState(0);
 const serial=useRef(0),pending=useRef(false),stale=useRef(false),grantRef=useRef<Grant|null>(null),signedIn=useRef(false);
 grantRef.current=grant;
 const writing=!!grant?.scope.split(' ').includes('https://www.googleapis.com/auth/calendar.events');
 function reset(){localStorage.removeItem(tokenKey);serial.current++;pending.current=false;stale.current=false;setGrant(null);setList([]);setRows([]);select([]);setDest('')}
 const mode=useRef<'server'|'legacy'|'reconnect'>('server');
 function accept(g:Grant){
  stale.current=false;const fresh=!grantRef.current;if(fresh){setRows([]);setList([]);select([])}
  setGrant(g);localStorage.setItem(tokenKey,JSON.stringify({...g,expires_at:Date.now()+g.expires_in*1000}));localStorage.setItem(approvedKey,'1');localStorage.removeItem(declinedKey);if(fresh)report('조회 중');
 }
 /** Old popup token flow, kept for guests and for when the server side is not configured. */
 function legacy(silent:boolean){
  const sdk=oauth();if(!sdk){report('Google 인증을 불러오는 중입니다. 다시 시도하세요.');return}
  if(pending.current)return;
  const key=++serial.current;pending.current=true;
  sdk.initTokenClient({client_id:process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID,scope:scopes,include_granted_scopes:false,
   callback:(g:Grant)=>{if(key!==serial.current)return;pending.current=false;
    if(g.error){if(silent)report(waiting);else{localStorage.setItem(declinedKey,'1');report('캘린더 승인이 취소됐어요.')}return}
    accept(g)},
   error_callback:(e:{type?:string})=>{if(key!==serial.current)return;pending.current=false;report(silent?waiting:e?.type==='popup_failed_to_open'?'팝업이 차단됐어요 · 주소창 오른쪽의 팝업 차단 아이콘에서 stdgrid.vercel.app을 허용하고 다시 눌러 주세요.':'인증 창을 열지 못했거나 취소됐어요.')}}).requestAccessToken(silent?{prompt:"none"}:undefined)
 }
 /** Silent renewal through the google-calendar Edge Function: no popup, no gesture needed. */
 async function renew(){
  if(pending.current||mode.current==='legacy')return;
  const key=++serial.current;pending.current=true;
  const r=await server('POST',{});
  if(key!==serial.current)return;pending.current=false;
  if(r?.access_token){mode.current='server';accept(r as Grant)}
  else if(r?.error==='reconnect'){mode.current='reconnect';if(!grantRef.current&&localStorage.getItem(approvedKey))report(reconnect)}
  else if(r?.error==='signin'){if(!grantRef.current&&localStorage.getItem(approvedKey))report(waiting)}
  else if(r===null){mode.current='legacy';stale.current=true;if(!grantRef.current&&localStorage.getItem(approvedKey))report(waiting)}
  else if(!grantRef.current)report('Calendar 연결 확인 중 오류 · 잠시 후 다시 시도해요');
 }
 /** Connect button: one consent popup that lets the server keep the connection from then on. */
 function authorize(){
  const sdk=oauth();if(!sdk){report('Google 인증을 불러오는 중입니다. 다시 시도하세요.');return}
  if(mode.current==='legacy'||!signedIn.current){legacy(false);return}
  pending.current=false;
  const key=++serial.current;pending.current=true;
  sdk.initCodeClient({client_id:process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID,scope:scopes,ux_mode:'popup',
   callback:async({code,error}:{code?:string;error?:string})=>{
    if(key!==serial.current)return;
    if(error||!code){pending.current=false;localStorage.setItem(declinedKey,'1');report('캘린더 승인이 취소됐어요.');return}
    const r=await server('POST',{code});
    if(key!==serial.current)return;pending.current=false;
    if(r?.access_token){mode.current='server';accept(r as Grant)}
    else if(r===null){mode.current='legacy';legacy(false)}
    else report('Calendar 연결에 실패했어요 · '+(r.error||'다시 시도해 주세요'))},
   error_callback:(e:{type?:string})=>{if(key!==serial.current)return;pending.current=false;if(e?.type==='popup_failed_to_open'&&signedIn.current){report('Google 동의 화면으로 이동해요');void googleAuth?.getSession().then(({data})=>consentByRedirect(data.session?.user.email));return}report(e?.type==='popup_failed_to_open'?'팝업이 차단됐어요 · 주소창 오른쪽의 팝업 차단 아이콘에서 stdgrid.vercel.app을 허용하고 다시 눌러 주세요.':'인증 창을 열지 못했거나 취소됐어요.')}}).requestCode()
 }
 useEffect(()=>{if(!grant)return;const t=setTimeout(()=>{if(mode.current==='server')void renew();else stale.current=true},Math.max(0,grant.expires_in-300)*1000);return()=>clearTimeout(t)},[grant]);
 const renewRef=useRef(renew);renewRef.current=renew;
 // Legacy mode only: Google opens the token popup only inside a user gesture, so renewals
 // run on the next click anywhere in the app (a key press cannot open a popup).
 const authorizeRef=useRef(legacy);authorizeRef.current=legacy;
 useEffect(()=>{
  const sub=googleAuth?.onAuthStateChange((_e,session)=>{signedIn.current=!!session;if(session&&!localStorage.getItem(declinedKey)&&!grantRef.current)void renewRef.current()});
  void googleAuth?.getSession().then(({data})=>{signedIn.current=!!data.session});
  function gesture(e:MouseEvent){
   if((e.target as Element|null)?.closest?.('[data-cal-connect]'))return;
   if(mode.current!=='legacy'||pending.current||!oauth()||(grantRef.current&&!stale.current))return;
   const approved=!!localStorage.getItem(approvedKey);
   if(!approved&&(!signedIn.current||localStorage.getItem(declinedKey)))return;
   authorizeRef.current(approved);
  }
  document.addEventListener('click',gesture,true);
  return()=>{sub?.data.subscription.unsubscribe();document.removeEventListener('click',gesture,true)};
 },[]);
 async function api<T>(route:string,init?:RequestInit):Promise<T>{
  if(!grant)throw Error('다시 연결하세요.');
  const res=await fetch('https://www.googleapis.com/calendar/v3/'+route,{...init,headers:{Authorization:'Bearer '+grant.access_token,'Content-Type':'application/json',...init?.headers}});
  if(res.status===401){localStorage.removeItem(tokenKey);stale.current=true;if(mode.current==='server')void renew();else report(waiting);throw Error('Calendar 재인증이 필요해요.')}
  if(!res.ok)throw Error(res.status===412?'일정이 변경됐어요. 새로고침하세요.':'Calendar 요청 실패 ('+res.status+') · 권한과 연결을 확인하세요.');
  return res.status===204?null as T:res.json();
 }
 async function pages<T>(route:string,params:URLSearchParams){const all:T[]=[];let token='';do{if(token)params.set('pageToken',token);const page:{items?:T[];nextPageToken?:string}=await api(route+'?'+params);all.push(...page.items||[]);token=page.nextPageToken||''}while(token);return all}
 useEffect(()=>{if(!grant)return;const refresh=()=>{if(!document.hidden)bump(n=>n+1)};const timer=setInterval(refresh,60000);document.addEventListener("visibilitychange",refresh);return()=>{clearInterval(timer);document.removeEventListener("visibilitychange",refresh)}},[grant]);
 useEffect(()=>{
  const code=takeRedirectCode();
  if(code){report('연결 중');pending.current=true;void server('POST',{code,redirect_uri:redirectUri()}).then(r=>{pending.current=false;
   if(r?.access_token){mode.current='server';accept(r as Grant)}else report('Calendar 연결에 실패했어요 · '+(r?.error||'다시 시도해 주세요'))});return}
  // Signed in on a new device: the server may already hold this account's connection, so no button press is needed.
  const g=localStorage.getItem(approvedKey)?savedGrant():null;
  if(g){setGrant(g);report('조회 중')}else if(!localStorage.getItem(declinedKey)){if(localStorage.getItem(approvedKey))report('연결 중');void renew()}
 },[]);
 const identity=list.find(c=>c.primary)?.id;
 useEffect(()=>{if(!grant)return;let live=true;pages<Cal>('users/me/calendarList',new URLSearchParams()).then(items=>{if(!live)return;const primary=items.find(c=>c.primary)?.id||'';const saved=JSON.parse(localStorage.getItem('studygrid-cal-'+primary)||'{}');select(items.filter(c=>saved.ids?saved.ids.includes(c.id):c.primary).map(c=>c.id));setDest(items.find(c=>c.id===saved.dest&&writable(c))?.id||items.find(c=>c.primary&&writable(c))?.id||'');setList(items);report('연결됨')}).catch(e=>{if(live)report(e.message)});return()=>{live=false}},[grant]);
 useEffect(()=>{if(identity)localStorage.setItem('studygrid-cal-'+identity,JSON.stringify({ids:selected,dest}))},[identity,selected,dest]);
 // Periodic refreshes and silent re-auth keep the current rows on screen; only a new day, range or calendar set clears them.
 const shown=useRef('');
 useEffect(()=>{let live=true;const query=JSON.stringify([day,range,selected,!!grant&&list.length>0]);if(shown.current!==query){shown.current=query;setRows([])}if(!grant||!list.length)return;
  const start=new Date(day+'T00:00:00');if(range==='week')start.setDate(start.getDate()-(start.getDay()+6)%7);if(range==='month')start.setDate(1);
  const end=new Date(start);if(range==='month')end.setMonth(end.getMonth()+1);else end.setDate(end.getDate()+(range==='week'?7:range==='ambient'?2:1));
  Promise.all(selected.map(async source=>(await pages<Event>(path(source),new URLSearchParams({timeMin:start.toISOString(),timeMax:end.toISOString(),singleEvents:'true',orderBy:'startTime',timeZone:Intl.DateTimeFormat().resolvedOptions().timeZone}))).map(e=>({...e,source})))).then(result=>{if(live){const next=result.flat().sort((a,b)=>stamp(a.start)-stamp(b.start));setRows(prev=>JSON.stringify(prev)===JSON.stringify(next)?prev:next);report('연결됨')}}).catch(e=>{if(live)report(e.message)});return()=>{live=false}
 },[day,range,list,selected,grant,revision]);
 return {list,selected,select,dest,setDest,rows,status,writing,api,refresh:()=>bump(n=>n+1),authorize:()=>{localStorage.removeItem(declinedKey);authorize()},disconnect:()=>{void server('DELETE');mode.current='server';localStorage.removeItem(approvedKey);localStorage.setItem(declinedKey,'1');if(grant)oauth()?.revoke(grant.access_token,()=>{});reset();report('미연결')}};
}
type Calendar=ReturnType<typeof useCalendar>;
/** "12분 후", "오늘 14:30 · 3시간 후", "내일 09:00", "11월 28일 (토) 09:00"; all-day events show only the date. */
export function eventLabel(e:{start:When},now:number){
 const s=stamp(e.start),d=new Date(s),same=(a:number,b:number)=>new Date(a).toDateString()===new Date(b).toDateString();
 const date=same(s,now)?'오늘':same(s,now+86400000)?'내일':d.toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'short'});
 if(!e.start.dateTime)return (s<=now?'오늘':date)+' 종일';
 if(s<=now)return '진행 중';
 const min=Math.ceil((s-now)/60000),time=d.toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false});
 if(min<60)return min+'분 후';
 return date+' '+time+(date==='오늘'?' · '+Math.floor(min/60)+'시간 후':'');
}
export function AgendaSummary({cal,now,current=true,next=true,plans=[]}:{cal:Calendar;now:number;current?:boolean;next?:boolean;plans?:Plan[]}){
 const rows=cal.rows.filter(e=>stamp(e.end)>now&&(stamp(e.start)<=now?current:next));
 return <div><small>Google Calendar · {cal.status}</small>{rows.slice(0,3).map(e=><p key={e.source+e.id}>{eventLabel(e,now)} · {e.summary}</p>)}{rows.slice(0,3).flatMap(e=>plans.filter(p=>p.startTime).map(p=>{const a=new Date(p.day+'T'+p.startTime).getTime(),minutes=Math.ceil((Math.min(a+p.estimate*60000,stamp(e.end))-Math.max(a,stamp(e.start)))/60000);return minutes>0?<small key={e.id+p.id}>{p.title} · {minutes}분 겹침 </small>:null}))}{cal.status==='연결됨'&&!rows.length&&<p>표시할 일정이 없어요.</p>}</div>
}
export function studySubject(title:string,subjects:Subject[]){
 if(!title?.startsWith('/sg'))return;
 const rest=title.slice(3);
 return subjects.filter(s=>!(s as Subject & {archived?:boolean}).archived&&s.name&&(rest===s.name||rest.startsWith(s.name)&&/^\s/u.test(rest.slice(s.name.length)))).sort((a,b)=>b.name.length-a.name.length)[0];
}
export function StudyAgenda({cal,subjects}:{cal:Calendar;subjects:Subject[]}){
 const rows=cal.rows.flatMap(e=>{const s=studySubject(e.summary,subjects);return s?[{e,s}]:[]});
 return <section className="glass activity-card"><h2>캘린더 공부 계획</h2>{!rows.length&&<p>{cal.status==='연결됨'?'해당 기간에 공부 일정이 없어요.':cal.status}</p>}{rows.map(({e,s})=><article key={e.source+e.id}><strong style={{borderLeft:'3px solid '+s.color,paddingLeft:8}}>{e.summary.slice(3)}</strong><p>{new Date(stamp(e.start)).toLocaleString('ko-KR')} – {new Date(stamp(e.end)).toLocaleString('ko-KR')}</p></article>)}</section>
}
export function plannedSlots(rows:Event[],subjects:Subject[],day:string){
 const slots=new Map<number,Subject>(),start=new Date(day+'T00:00:00'),end=new Date(start);end.setDate(end.getDate()+1);
 for(const e of rows){const s=studySubject(e.summary,subjects);if(!s)continue;
  for(let t=Math.max(+start,Math.floor(stamp(e.start)/300000)*300000);t<Math.min(+end,stamp(e.end));t+=300000){const d=new Date(t);const i=d.getHours()*12+Math.floor(d.getMinutes()/5);if(!slots.has(i))slots.set(i,s)}
 }return slots
}
/** Grid labels for /sg events: one per event, on the hour row where it covers the most cells (earliest on a tie). */
export type PlanLabel={key:string;hour:number;from:number;len:number;text:string;color:string};
export function planLabels(rows:Event[],subjects:Subject[],day:string):PlanLabel[]{
 const start=new Date(day+'T00:00:00'),end=new Date(start);end.setDate(end.getDate()+1);
 const owner:(Event|undefined)[]=Array(288).fill(undefined);
 for(const e of rows){if(!studySubject(e.summary,subjects))continue;
  for(let t=Math.max(+start,Math.floor(stamp(e.start)/300000)*300000);t<Math.min(+end,stamp(e.end));t+=300000){const d=new Date(t),i=d.getHours()*12+Math.floor(d.getMinutes()/5);if(!owner[i])owner[i]=e}}
 const best=new Map<Event,PlanLabel>();
 for(let hour=0;hour<24;hour++)for(let m=0;m<12;){const e=owner[hour*12+m];if(!e){m++;continue}let n=m;while(n<12&&owner[hour*12+n]===e)n++;
  const cur=best.get(e);if(!cur||n-m>cur.len){const s=studySubject(e.summary,subjects)!,rest=e.summary.slice(3).trim(),tail=(rest.startsWith(s.name)?rest.slice(s.name.length):rest).trim();best.set(e,{key:e.source+e.id,hour,from:m,len:n-m,text:tail?s.name+' · '+tail:s.name,color:s.color})}m=n}
 return [...best.values()];
}
export function CalendarPanel({cal,range,setRange}:{cal:Calendar;day:string;planner:PlannerData;save:(d:PlannerData)=>void;subjects:Subject[];range:string;setRange:(s:string)=>void}){
 return <section className="glass cal-panel"><Script src="https://accounts.google.com/gsi/client"/><h2>Google Calendar</h2><p>{cal.status}</p><button data-cal-connect onClick={()=>cal.authorize()}>읽기 연결</button>{cal.list.length>0&&<><button onClick={cal.disconnect}>연결 해제</button><button onClick={cal.refresh}>새로고침</button>{cal.list.map(c=><label key={c.id}><input type="checkbox" checked={cal.selected.includes(c.id)} onChange={e=>cal.select(e.target.checked?[...cal.selected,c.id]:cal.selected.filter(id=>id!==c.id))}/>{c.summary}</label>)}<select aria-label="계획 범위" value={range} onChange={e=>setRange(e.target.value)}><option value="day">선택일</option><option value="week">주간</option><option value="month">월간</option></select></>}</section>
}
