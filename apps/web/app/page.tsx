'use client';
import {DockSettings,useDockOptions} from './DockSettings';
import {useCalendar,CalendarPanel,plannedSlots,planLabels,studySubject} from './Calendar';
import dynamic from 'next/dynamic';
import {readLocal,writeLocal,snapshot,project,commit} from '../lib/backup';
import {LocalMediaSettings,SpotifyPlayer} from './SpotifyPlayer';
import {FeedbackPanel} from './Feedback';
import {DayActivity, RecordList, Sidebar} from './Workspace';
import {LiquidDock} from './LiquidDock';
import {useEffect,useMemo,useRef,useState} from 'react';
import {cellKey,dayKey,duration,emptyStore,forgotten,paint,runElapsed,runSince,runSpans,Running,Store,Subject,totals,trimSpans,withRunning} from '../lib/model';
import {EndTimeSheet,SubjectSheet} from './Records';
import {VERSION} from '../lib/version';
import {Planner,GoalSummary,emptyPlanner,Plan,PlannerData,ambientDefaults,ambientItems,AmbientSettings} from './planner';
import {JumpToHour} from './controls';
import {stopwatch,onboarded} from '../lib/clock';
// Loaded on demand: rarely shown on a normal day, so they stay out of the first download.
const Ambient=dynamic(()=>import('./ambient').then(m=>m.Ambient),{ssr:false});
const Onboarding=dynamic(()=>import('./Onboarding').then(m=>m.Onboarding),{ssr:false});
const BackupPanel=dynamic(()=>import('./BackupPanel').then(m=>m.BackupPanel),{ssr:false});
import {FocusView,Icon,PlayGlyph,TodayRing,hm} from './views';
import {announce,decide,deviceId,latest,type Presence} from '../lib/presence';
import {DashStudy,DashWeek,MiniFocus,TodayTimeline} from './dashboard';
import {assistantLine} from '../lib/assistant';
import {GuardianSettings,ParentHome,useGuardian} from './Guardian';
import {LiveInbox} from './Live';
import {WeeklyReport} from './WeeklyReport';
import {googleAuth} from '../lib/google-auth';
import {exchangeChanges} from '../lib/sync';
import {GoogleAccount} from './GoogleAccount';

const parentTabs:[string,string][]=[['today','자녀'],['account','설정']];
export default function Home(){
 const dockOptions=useDockOptions();
 const [guardianCode,setGuardianCode]=useState<string|null>(null);
 useEffect(()=>{if(location.hash==="#connections"){setTab("account");history.replaceState(null,"",location.pathname)}},[]);
 const [rawStore,setStore]=useState<Store>(emptyStore),[ready,setReady]=useState(false),[day,setDay]=useState(dayKey()),[selected,setSelected]=useState<string|null>('math');
 const store=useMemo(()=>project(rawStore),[rawStore]);
 const [running,setRunning]=useState<Running|null>(null),[now,setNow]=useState(Date.now()),[tab,setTab]=useState('today'),[period,setPeriod]=useState(1);
 const [user,setUser]=useState<string|null>(null),[status,setStatus]=useState('기기에 저장'),[subjectName,setSubjectName]=useState(''),[error,setError]=useState('');
 const [planner,setPlanner]=useState<PlannerData>(emptyPlanner),[ambient,setAmbient]=useState<AmbientSettings>(ambientDefaults);
 const plannerKey='studygrid-plan-v1-'+(user||'guest');
 useEffect(()=>{try{setPlanner(JSON.parse(readLocal(plannerKey,user)||'null')||emptyPlanner());setAmbient(JSON.parse(readLocal(plannerKey+'-ambient',user)||'null')||ambientDefaults);}catch{setError('계획 설정을 읽지 못했습니다.');}},[plannerKey]);
 function savePlan(value:PlannerData){try{writeLocal(plannerKey,value,user);setPlanner(value);}catch{setError('계획을 저장하지 못했습니다.');}}
 function startPlan(plan:Plan){if(plan.done||runningRef.current?.planId===plan.id)return;setSelected(plan.subject);beginRunning(plan.subject,plan.id);if(location.hash!=='#focus')history.pushState({focus:true},'','#focus');setFocusOpen(true);}
 const [lowPower,setLowPower]=useState(false),[ambientOpen,setAmbientOpen]=useState(false),[focusOpen,setFocusOpen]=useState(false),[remote,setRemote]=useState<Presence|null>(null),[notice,setNotice]=useState('');
 const [ending,setEnding]=useState<{at:number;session?:string}|null>(null),[editSubject,setEditSubject]=useState<Subject|null>(null);
 // The page clock ticks every second only while something shows seconds (a running session, Ambient); otherwise on the minute.
 const slow=useRef(false);slow.current=ambientOpen?lowPower:!running;
 const g=useGuardian(user),parentMode=g.parent;
 // First-run tutorial (학생/보호자); reopened from settings.
 const [tutorial,setTutorial]=useState(false);
 useEffect(()=>{if(!onboarded())setTutorial(true)},[]);
 // A guardian QR opens the app with ?guardian=CODE: jump to settings with the code filled in.
 useEffect(()=>{const c=new URLSearchParams(location.search).get('guardian');if(c){setGuardianCode(c);setTab('account');history.replaceState(null,'',location.pathname+location.hash)}},[]);
 useEffect(()=>{if(parentMode&&tab!=='today'&&tab!=='account')setTab('today')},[parentMode,tab]);
 // Keep this browser's push registration tied to whoever is signed in (no prompt here).
 useEffect(()=>{if(user)void import('../lib/push').then(m=>m.enablePush(false)).catch(()=>{})},[user]);
 const runningRef=useRef(running);runningRef.current=running;const storeRef=useRef(rawStore);storeRef.current=rawStore;
 const ambientWas=useRef(false);ambientWas.current=ambientOpen;
 useEffect(()=>{if(new URLSearchParams(location.search).has('account')){setTab('account');history.replaceState(null,'',location.pathname)}},[]);
 useEffect(()=>{window.scrollTo(0,0)},[tab]);
 const drag=useRef(false), account=useRef<string|null>(null);
 const storageKey=(id:string|null)=>`studygrid-v1-${id||'guest'}`;
 useEffect(()=>{
  const initialTime=new Date();
  setNow(initialTime.getTime());
  setDay(dayKey(initialTime));
  try{const saved=readLocal(storageKey(null),null);if(saved)setStore(JSON.parse(saved));const timer=localStorage.getItem('studygrid-timer-guest');if(timer)setRunning(JSON.parse(timer));}catch{setError('저장된 데이터를 읽지 못했습니다.');}setReady(true);
  if('serviceWorker'in navigator&&process.env.NODE_ENV==='production')navigator.serviceWorker.register('/sw.js').catch(()=>setError('오프라인 캐시를 설치하지 못했습니다.'));
  // Ambient low-power mode redraws once a minute instead of every second.
  setLowPower(localStorage.getItem('studygrid-ambient-low')==='true');
  const id=setInterval(()=>{if(!slow.current||new Date().getSeconds()===0)setNow(Date.now())},1000);const up=()=>{drag.current=false};window.addEventListener('pointerup',up);
  const sub=googleAuth?.onAuthStateChange((_event,session)=>{const next=session?.user.id||null;if(next===account.current)return;if(next&&!localStorage.getItem('studygrid-guest-owner')){
   for(const k of [storageKey(null),'studygrid-plan-v1-guest','studygrid-plan-v1-guest-ambient']){
    const v=readLocal(k,null),target=k.replace('guest',next);
    if(v&&!readLocal(target,next))writeLocal(target,JSON.parse(v),next);
   }
   localStorage.setItem('studygrid-guest-owner',next);
  }account.current=next;setUser(next);try{setRunning(JSON.parse(localStorage.getItem(`studygrid-timer-${next||'guest'}`)||'null'));setStore(JSON.parse(readLocal(storageKey(next),next)||'null')||emptyStore());}catch{setRunning(null);setStore(emptyStore());}setStatus('기기에 저장');});
  return()=>{clearInterval(id);window.removeEventListener('pointerup',up);sub?.data.subscription.unsubscribe();};
 },[]);
 // Two tabs (or the installed app and a tab) share one storage: adopt what the other one wrote, so an old copy
 // here is never saved or synced over it. `adopted` marks values that came from storage and need no saving back.
 const adopted=useRef<{store?:Store;failed?:boolean}>({});
 const reload=useRef(()=>{});
 reload.current=()=>{
  try{
   const saved=readLocal(storageKey(user),user),plans=readLocal(plannerKey,user),timer=localStorage.getItem(`studygrid-timer-${user||'guest'}`);
   if(saved&&saved!==JSON.stringify(storeRef.current)){const next=JSON.parse(saved) as Store;adopted.current.store=next;storeRef.current=next;setStore(next)}
   if(plans&&plans!==JSON.stringify(planner))setPlanner(JSON.parse(plans));
   if((timer||null)!==(runningRef.current?JSON.stringify(runningRef.current):null)){const next=timer?JSON.parse(timer) as Running:null;runningRef.current=next;setRunning(next)}
  }catch{}
 };
 useEffect(()=>{
  if(!ready)return;const id=user||'guest',keys=[storageKey(user),plannerKey,'studygrid-restored-'+id,'studygrid-timer-'+id];
  const changed=(e:StorageEvent)=>{if(e.key&&keys.includes(e.key)&&account.current===user)reload.current()};
  window.addEventListener('storage',changed);return()=>window.removeEventListener('storage',changed);
 },[ready,user,plannerKey]);
 useEffect(()=>{if(!ready||adopted.current.store===rawStore)return;try{writeLocal(storageKey(user),rawStore,user);adopted.current.failed=false}catch{adopted.current.failed=true;setError('저장 공간이 부족합니다. 기록을 내보내 주세요.');}},[rawStore,ready,user]);
 // The timer is saved where it changes (changeRunning, finishRunning), never from an effect.
 const syncView=useRef(()=>snapshot(rawStore,planner,ambient).data);
 syncView.current=()=>snapshot(rawStore,planner,ambient).data;
 const retry=useRef(()=>{});
 useEffect(()=>{
  if(!user||!ready)return;
  let live=true,busy=false;
  const active=()=>live&&account.current===user;
  async function run(){
   if(!active()||busy||document.hidden)return;
   if(!navigator.onLine){setStatus('오프라인');return}
   busy=true;
   // One tab syncs at a time, and only from what is really saved (see `adopted`).
   const lock=(job:()=>Promise<void>)=>navigator.locks?navigator.locks.request('studygrid-sync',job):job();
   const saved=readLocal(storageKey(user),user);if(saved&&!adopted.current.failed&&saved!==JSON.stringify(storeRef.current)){reload.current();busy=false;setTimeout(run,500);return}
   try{await lock(()=>exchangeChanges(user!,()=>syncView.current(),d=>{
    const next={subjects:d.subjects,cells:Object.fromEntries(d.manualRecords.map(c=>[cellKey(c.day,c.slot),c])),sessions:d.sessions};
    const plan={plans:d.plans,goals:d.goals,calendarLinks:d.calendarLinks};
    commit(user,d);
    setStore(next);setPlanner(plan); // Ambient 설정은 기기(플랫폼)마다 따로: 동기화로 덮어쓰지 않음
   },active));if(active())setStatus('동기화됨')}
   catch(e){if(active())setStatus('동기화 오류 · '+String(e))}finally{busy=false}
  }
  retry.current=run;const initial=setTimeout(run,300),timer=setInterval(run,10000);
  window.addEventListener('online',run);document.addEventListener('visibilitychange',run);
  return()=>{live=false;clearTimeout(initial);clearInterval(timer);window.removeEventListener('online',run);document.removeEventListener('visibilitychange',run);retry.current=()=>{}};
 },[ready,user,plannerKey]); const date=new Date(`${day}T12:00:00`),from=new Date(date);from.setDate(from.getDate()-period+1);
 const summary=totals(store,dayKey(from),day),total=Object.values(summary).reduce((a,b)=>a+b,0),daily=Object.values(totals(store,day)).reduce((a,b)=>a+b,0);
 const elapsed=running?Math.max(0,Math.floor(runElapsed(running,now)/1000)):0,paused=!!running&&runSince(running)===null;
 function mark(slot:number){setStore(s=>paint(s,day,[slot],selected));}
 /** Ends the running session at `end`. `quiet` skips the idle announcement when another device took over. */
 function finishRunning(end=Date.now(),quiet=false){const r=runningRef.current,k=`studygrid-timer-${user||'guest'}`;if(!r)return;
  // Already ended (or replaced) from another tab: follow that instead of recording it twice.
  const saved=JSON.parse(localStorage.getItem(k)||'null') as Running|null;if(saved?.start!==r.start){runningRef.current=saved;setRunning(saved);setEnding(null);return}
  localStorage.removeItem(k);const id=r.id||crypto.randomUUID(),spans=runSpans(r,Math.min(end,Date.now()));if(spans.length)setStore(s=>({...s,sessions:[...(s.sessions||[]).filter(x=>x.id!==id),{id,subject:r.subject,plan:r.planId||null,spans}]}));setEnding(null);runningRef.current=null;setRunning(null);if(user&&!quiet)void announce(user,{state:'idle',key:deviceId()+':'+r.start}).catch(()=>{})}
 /** Starting another subject or plan ends the current session first (one session at a time, on every device). */
 function beginRunning(subject:string,planId?:string){if(runningRef.current)finishRunning();const at=Date.now(),r:Running={id:crypto.randomUUID(),start:at,since:at,parts:[],subject,...(planId?{planId}:{})};changeRunning(r);setNow(r.start);if(user)void announce(user,{state:'running',key:deviceId()+':'+r.start,subject,plan:planId||null,start:r.start}).catch(()=>{})}
 /** A timer saved at once, so the same session can't be ended twice from two tabs. */
 function changeRunning(r:Running){localStorage.setItem(`studygrid-timer-${user||'guest'}`,JSON.stringify(r));runningRef.current=r;setRunning(r)}
 function togglePause(){const r=runningRef.current;if(!r)return;const at=Date.now(),open=runSince(r);changeRunning({...r,parts:open===null?r.parts||[]:runSpans(r,at),since:open===null?at:null});setNow(at)}
 /** "아직 공부 중": closes the long stretch and opens a new one, so the question comes back only after another long run. */
 function stillHere(){const r=runningRef.current;if(!r)return;const at=Date.now();changeRunning({...r,parts:runSpans(r,at),since:at});setNow(at)}
 /** Ending by hand: a timer that ran for hours without a pause asks when the studying really stopped. */
 function stopRunning(){const r=runningRef.current;if(!r)return;if(forgotten(r,Date.now()))setEnding({at:Date.now()});else finishRunning()}
 function toggleTimer(){if(running)stopRunning();else if(selected)beginRunning(selected);else setError('타이머를 시작할 과목을 선택해 주세요.');}
 useEffect(()=>{
  if(!user||!ready)return;
  let live=true;const me=deviceId();
  const name=(id?:string)=>storeRef.current.subjects.find(x=>x.id===id)?.name||'공부';
  async function check(){
   if(!live||document.hidden||!navigator.onLine)return;
   try{
    const p=await latest(user!);if(!live||p===undefined)return;
    const r=runningRef.current,d=decide(p,r&&{key:me+':'+r.start,start:r.start},me);
    if(d.stopAt!==undefined&&r){finishRunning(d.stopAt,true);setNotice(`다른 기기에서 ${name(p!.subject)} 집중을 시작해 이 기기의 ${name(r.subject)} 집중을 ${new Date(d.stopAt).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}에 종료했어요.`)}
    else if(d.announce==='running'&&r)await announce(user!,{state:'running',key:me+':'+r.start,subject:r.subject,plan:r.planId||null,start:r.start});
    else if(d.announce==='idle'&&p)await announce(user!,{state:'idle',key:p.key});
    setRemote(d.remote);
   }catch{}
  }
  const first=setTimeout(check,800),timer=setInterval(check,10000);
  document.addEventListener('visibilitychange',check);window.addEventListener('online',check);
  return()=>{live=false;clearTimeout(first);clearInterval(timer);document.removeEventListener('visibilitychange',check);window.removeEventListener('online',check)};
 },[user,ready]);

 const today=dayKey(), todayPlans=planner.plans.filter(p=>p.day===today).sort((a,b)=>(a.startTime||'99').localeCompare(b.startTime||'99')), next=todayPlans.find(p=>!p.done);
 const active=planner.plans.find(p=>p.id===running?.planId);
 // Today's totals include the running session, refreshed once a minute.
 const todayMinutes=withRunning(totals(store,today),today,running,Math.floor(now/60000)*60000);
 const studied=Object.values(todayMinutes).reduce((a,b)=>a+b,0), goal=Object.values(planner.goals).reduce((a,b)=>a+b,0);
 const rate=goal?Math.round(studied/goal*100):0;
 const hour=new Date(now).getHours();
 const greeting=paused?'잠깐 쉬는 중이에요':running?'집중하고 있어요':goal>0&&studied>=goal?'오늘 목표를 달성했어요':todayPlans.length&&!next?'계획을 모두 마쳤어요':studied>0?'잠시 숨을 고를 시간이에요':hour<5||hour>=23?'늦은 밤이에요':hour<12?'좋은 아침이에요':hour<18?'좋은 오후예요':'좋은 저녁이에요';
 const ranged=planner.plans.filter(p=>p.day>=dayKey(from)&&p.day<=day);
 const trend=Array.from({length:period},(_,i)=>{const d=new Date(from);d.setDate(d.getDate()+i);return Object.values(totals(store,dayKey(d))).reduce((a,b)=>a+b,0)});
 const [calRange,setCalRange]=useState("day");
 const cal=useCalendar(ambientOpen||tab==="today"?dayKey():day,ambientOpen||tab==="today"?"ambient":calRange);
 const calendarPlans=useMemo(()=>cal.rows.flatMap(e=>{const s=studySubject(e.summary,store.subjects);if(!s)return [];const a=new Date(e.start.dateTime||e.start.date+'T00:00:00'),b=new Date(e.end.dateTime||e.end.date+'T00:00:00'),rest=e.summary.slice(3).trim();
  return [{key:e.source+e.id,title:rest.startsWith(s.name)?rest.slice(s.name.length).trim()||s.name:rest,subject:s.id,day:dayKey(a),startTime:e.start.dateTime?a.toTimeString().slice(0,5):'',minutes:Math.max(0,Math.round((+b-+a)/60000)),start:+a,end:+b}]}),[cal.rows,store.subjects]);
 const planned=useMemo(()=>plannedSlots(cal.rows,store.subjects,day),[cal.rows,store.subjects,day]);
 const labels=useMemo(()=>planLabels(cal.rows,store.subjects,day),[cal.rows,store.subjects,day]);
 useEffect(()=>{
  const follow=()=>{const h=location.hash,open=h==='#ambient';if(ambientWas.current&&!open&&h!=='#focus')setTab('today');setAmbientOpen(open);setFocusOpen(h==='#focus')};
  if(location.hash==='#ambient')setAmbientOpen(true);if(location.hash==='#focus')setFocusOpen(true);
  window.addEventListener('popstate',follow);return()=>window.removeEventListener('popstate',follow);
 },[]);
 const courses=store.subjects.filter(s=>!s.archived);
 useEffect(()=>{if(selected&&rawStore.subjects.find(s=>s.id===selected)?.archived)setSelected(null)},[rawStore.subjects,selected]);
 useEffect(()=>{const id=setTimeout(()=>retry.current(),450);return()=>clearTimeout(id)},[rawStore.subjects]);
 // Living Grid (Ambient) and the Today cards: today's 288 cells in subject colours (running session included), this week by day.
 const colorOf=(id?:string|null)=>store.subjects.find(x=>x.id===id)?.color||null;
 const ribbon=Array.from({length:288},(_,slot)=>colorOf(store.cells[cellKey(today,slot)]?.subject));
 if(running){const from=new Date(today+'T00:00:00').getTime();for(const [at,ms] of runSpans(running,now))for(let t=Math.max(at,from);t<at+ms;t+=300000){const d=new Date(t);if(dayKey(d)===today)ribbon[d.getHours()*12+Math.floor(d.getMinutes()/5)]=colorOf(running.subject)}}
 const monday=new Date(new Date(today+'T00:00:00').getTime());monday.setDate(monday.getDate()-(monday.getDay()+6)%7);
 const dayTotal=(offset:number)=>{const d=new Date(monday);d.setDate(d.getDate()+offset);const key=dayKey(d);return Object.values(key===today?todayMinutes:totals(store,key)).reduce((a,b)=>a+b,0)};
 const week=Array.from({length:7},(_,i)=>dayTotal(i));
 const lastWeek=Array.from({length:7},(_,i)=>dayTotal(i-7)).reduce((a,b)=>a+b,0);
 // A /sg calendar plan stands in when no plan of the app's own is left today.
 const nextCal=next?undefined:calendarPlans.find(c=>c.day===today&&c.startTime&&c.end>now);
 const nextStart=nextCal?nextCal.start:next?.startTime?new Date(today+'T'+next.startTime+':00').getTime():undefined;
 const line=assistantLine({now:Math.floor(now/60000)*60000,minutes:studied,goal,running:running?{subject:store.subjects.find(s=>s.id===running.subject)?.name||'공부',elapsedMinutes:Math.floor(elapsed/60)}:null,next:next?{time:nextStart,title:next.title}:nextCal?{time:nextStart,title:nextCal.title}:null});
 const startSubject=(id:string)=>{setSelected(id);beginRunning(id);openFocus()};
 const endSession=ending?.session?(rawStore.sessions||[]).find(x=>x.id===ending.session):undefined;
 const nameOf=(id:string)=>store.subjects.find(s=>s.id===id)?.name||'공부';
 const sheets=<>
  {ending&&!ending.session&&running&&<EndTimeSheet title="언제까지 공부했어요?" subject={nameOf(running.subject)} start={running.start} end={ending.at} save={end=>finishRunning(end)} all={()=>finishRunning()} close={()=>setEnding(null)}/>}
  {endSession&&<EndTimeSheet title="기록 수정" subject={nameOf(endSession.subject)} start={Math.min(...endSession.spans.map(s=>s[0]))} end={Math.max(...endSession.spans.map(([a,ms])=>a+ms))} save={end=>{setStore(s=>({...s,sessions:(s.sessions||[]).map(x=>x.id===endSession.id?{...x,spans:trimSpans(x.spans,end)}:x)}));setEnding(null)}} close={()=>setEnding(null)}/>}
  {editSubject&&<SubjectSheet subject={editSubject} save={v=>{setStore(s=>({...s,subjects:s.subjects.map(x=>x.id===v.id?v:x)}));setEditSubject(null)}} remove={courses.length>1&&running?.subject!==editSubject.id?()=>{setStore(s=>({...s,subjects:s.subjects.map(x=>x.id===editSubject.id?{...x,archived:true}:x)}));setEditSubject(null)}:undefined} close={()=>setEditSubject(null)}/>}
 </>;
 // LIVE requests show over Ambient Mode too.
 if(ambientOpen){
  const legend=store.subjects.filter(x=>todayMinutes[x.id]>=1).map(x=>({name:x.name,color:x.color,minutes:todayMinutes[x.id]}));
  return <><Ambient subjects={courses} onStart={id=>{setSelected(id);beginRunning(id)}} onStop={stopRunning} paused={paused} onPause={togglePause} cells={ribbon} week={week} legend={legend} accent={colorOf(running?.subject)||'#A78BFA'} planMinutes={active?.estimate} cal={cal} settings={ambient} task={active?.title||(running?'자유 집중':'진행 중인 과제 없음')} elapsed={elapsed} subject={store.subjects.find(s=>s.id===running?.subject)?.name||'집중 대기'} studied={duration(studied)} focusing={!!running} goal={goal?rate+'%':'목표 미설정'} lowPower={lowPower} exit={()=>{if(history.state?.ambient)history.back();else{history.replaceState(null,'',location.pathname);setAmbientOpen(false);setTab('today')}}}/><LiveInbox user={user} enabled={!!user&&!parentMode}/>{sheets}</>;}
 const removeSession=(id:string)=>{const target=(rawStore.sessions||[]).find(x=>x.id===id);if(!target)return;const min=Math.round(target.spans.reduce((a,v)=>a+v[1],0)/60000);if(!window.confirm(`${store.subjects.find(s=>s.id===target.subject)?.name||'이'} 집중 기록(${min}분)을 삭제할까요? 이 기록 때문에 지웠던 칸도 함께 되돌려 다른 기록이 다시 보이게 됩니다.`))return;setStore(prev=>{const cells={...prev.cells};for(const [at,ms] of target.spans)for(let t=at-at%300000;t<at+ms;t+=300000){const d=new Date(t),key=cellKey(dayKey(d),d.getHours()*12+Math.floor(d.getMinutes()/5)),cell=cells[key];if(cell&&!cell.subject&&cell.updatedAt>=at)delete cells[key]}return {...prev,cells,sessions:(prev.sessions||[]).filter(x=>x.id!==id)}})};
 const chooseTab=(key:string)=>{if(key==='ambient'){history.pushState({ambient:true},'','#ambient');setAmbientOpen(true);return}if(key==='today')setDay(dayKey());setTab(key);window.scrollTo(0,0)};
 const openFocus=()=>{if(location.hash!=='#focus')history.pushState({focus:true},'','#focus');setFocusOpen(true)};
 const closeFocus=()=>{if(history.state?.focus)history.back();else{history.replaceState(null,'',location.pathname);setFocusOpen(false)}};
 const openAmbient=()=>{history.pushState({ambient:true},'','#ambient');setAmbientOpen(true)};
 const syncing=!user?'기기에 저장':status;
 const titles:Record<string,string>={plan:'계획',grid:'기록',stats:'분석',account:'설정'};
 const shiftDay=(n:number)=>{const d=new Date(date);d.setDate(d.getDate()+n);setDay(dayKey(d))};
 const addSubject=<form className="add-subject" onSubmit={e=>{e.preventDefault();if(!subjectName.trim())return;const id=crypto.randomUUID();setStore(s=>({...s,subjects:[...s.subjects,{id,name:subjectName.trim().slice(0,40),color:['#A78BFA','#60A5FA','#F5B44A','#5EEAD4','#F472B6','#A3E635'][s.subjects.length%6]}]}));setSelected(id);setSubjectName('');}}><input aria-label="새 과목 이름" placeholder="새 과목 이름" value={subjectName} maxLength={40} onChange={e=>setSubjectName(e.target.value)}/><button className="glass-button round" aria-label="과목 추가"><Icon name="plus"/></button></form>;
 return <main className="studio-shell"><Sidebar tab={tab} choose={chooseTab} subjects={parentMode?[]:courses} tabs={parentMode?parentTabs:undefined}/><LiquidDock key={parentMode?'parent':'study'} options={dockOptions.options} tab={tab} choose={chooseTab} tabs={parentMode?parentTabs:undefined}/>
 {!running&&!parentMode&&<button className='focus-orb tinted' aria-label={running?'집중 화면 열기':'집중 시작'} onClick={openFocus}>{running?<span className="orb-time">{String(Math.floor(elapsed/60)).padStart(2,'0')}</span>:<PlayGlyph size={22}/>}</button>}
 <section className="workspace" data-tab={tab}>
 <header className="mast">
  <div className="title">{tab==='today'&&parentMode?<><p className="caption">부모 모드</p><h1>자녀</h1></>:tab==='today'?<><p className="caption">{ready?new Date(now).toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'}):' '}</p><h1>{!ready?'오늘':!running&&goal>0&&studied<goal?`목표까지 ${hm(goal-studied)}`:greeting}</h1>{ready&&<p className="assist">{line}</p>}</>:<h1>{titles[tab]}</h1>}</div>
  <div className="mast-actions">{tab==='today'&&remote&&!running&&<p className="remote-chip chip"><i aria-hidden="true"/>다른 기기에서 {store.subjects.find(s=>s.id===remote.subject)?.name||'공부'} 집중 중 · {new Date(remote.start||remote.at).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}부터</p>}<button className="status glass-button round" title={syncing} aria-label={'저장 상태: '+syncing} onClick={()=>setTab('account')}><Icon name="cloud" size={19}/><i data-state={/오류|오프라인/.test(syncing)?'warn':user?'ok':'local'}/></button>{tab==='today'&&!parentMode&&<button className="glass-button round ambient-entry" aria-label="Ambient Mode" onClick={openAmbient}><Icon name="ambient"/></button>}{tab==='today'&&!parentMode&&<button className="glass-button ambient-pill" onClick={openAmbient}>Ambient</button>}</div>
 </header>
 <LiveInbox user={user} enabled={!!user&&!parentMode}/>
 {tutorial&&<Onboarding user={user} g={g} close={()=>setTutorial(false)}/>}
 {notice&&<div role="status" className="notice">{notice}<button className="text" aria-label="알림 닫기" onClick={()=>setNotice('')}>확인</button></div>}
 {running&&!parentMode&&forgotten(running,now)&&<div role="status" className="notice"><span>{nameOf(running.subject)} 타이머가 {hm((now-runSince(running)!)/60000)}째 쉬지 않고 돌고 있어요. 아직 공부 중인가요?</span><span className="notice-actions"><button className="text" onClick={stillHere}>공부 중</button><button className="text" onClick={()=>setEnding({at:Date.now()})}>끝난 시각 정하기</button></span></div>}
 {error&&<div role="alert" className="alert">{error}<button className="text" aria-label="알림 닫기" onClick={()=>setError('')}>닫기</button></div>}
 {tab!=='today'&&tab!=='account'&&<div className="datebar"><div className="glass-group"><button className="round" aria-label="이전 날" onClick={()=>shiftDay(-1)}><Icon name="left" size={18}/></button><input aria-label="기록 날짜" type="date" value={day} onChange={e=>e.target.value&&setDay(e.target.value)}/><button className="round" aria-label="다음 날" onClick={()=>shiftDay(1)}><Icon name="right" size={18}/></button></div>{day!==dayKey()&&<button className="glass-button" onClick={()=>setDay(dayKey())}>오늘</button>}</div>}

 {tab==='today'&&parentMode&&<ParentHome g={g} now={now}/>}
 {tab==='today'&&!parentMode&&<>
  <section className="glass today-hero dash-hero" aria-label="지금">
   <TodayRing subjects={store.subjects} minutes={todayMinutes} goal={goal} label={hm(studied)} caption={goal?`목표 ${hm(goal)} · ${rate}%`:'목표 미설정'}/>
   <div className="hero-side">
    <p className="hero-kicker">{running?`${paused?'일시정지':'집중 중'} · ${store.subjects.find(s=>s.id===running.subject)?.name||''}`:next?`다음 계획${next.startTime?' · '+next.startTime:''}`:nextCal?`캘린더 계획 · ${nextCal.startTime}`:todayPlans.length?'오늘 계획을 모두 마쳤어요':'자유 집중'}</p>
    <p className="hero-title">{active?.title||(running?'자유 집중':next?.title||nextCal?.title||'무엇을 공부할까요?')}</p>
    <p className="hero-meta">{running?<>{stopwatch(elapsed)} 경과{active?` · 계획 ${active.estimate}분`:''}</>:next?<><i style={{background:store.subjects.find(s=>s.id===next.subject)?.color}}/>{store.subjects.find(s=>s.id===next.subject)?.name} · 예상 {next.estimate}분</>:nextCal?<><i style={{background:colorOf(nextCal.subject)||undefined}}/>{nameOf(nextCal.subject)} · {nextCal.minutes}분</>:<>과목을 고르면 바로 시작돼요</>}</p>
    <div className="hero-actions">
     {running?<button className="tinted big" onClick={openFocus}><PlayGlyph/>집중 화면 열기</button>:next&&<button className="tinted big" onClick={()=>startPlan(next)}><PlayGlyph/>이 계획 시작</button>}
     {!running&&nextCal&&<button className="tinted big" onClick={()=>startSubject(nextCal.subject)}><PlayGlyph/>이 계획 시작</button>}
     {!running&&<>{(next||nextCal)&&<span className="hero-or">또는 바로</span>}{courses.map(s=><button key={s.id} className="chip quick" onClick={()=>startSubject(s.id)}><i style={{background:s.color}}/>{s.name}</button>)}</>}
    </div>
   </div>
  </section>
  <div className="today-grid dash-grid">
   <div className="stack">
    <DashStudy subjects={courses} goals={planner.goals} minutes={todayMinutes} ribbon={ribbon} now={now} edit={()=>setTab('plan')}/>
    <DashWeek week={week} last={lastWeek} today={(new Date(now).getDay()+6)%7}/>
   </div>
   <TodayTimeline planner={planner} rows={cal.rows} now={now} today={dayKey()} subjects={store.subjects} next={next} activePlan={running?.planId} start={startPlan} toggle={p=>savePlan({...planner,plans:planner.plans.map(x=>x.id===p.id?{...x,done:!x.done}:x)})} add={()=>setTab('plan')} calendarStatus={cal.status}/>
  </div>
 </>}

 {tab==='plan'&&<div className="plan-layout"><Planner sessions={rawStore.sessions} key={'plan'+plannerKey} calendar={calendarPlans} startCalendar={c=>startSubject(c.subject)} onMode={setCalRange} data={planner} save={savePlan} subjects={courses} day={day} choose={setDay} minutesOf={d=>Object.values(totals(store,d)).reduce((a,b)=>a+b,0)} today={false} focus={startPlan} running={false}/><div className="stack"><CalendarPanel cal={cal} day={day} range={calRange} setRange={setCalRange} planner={planner} save={savePlan} subjects={store.subjects}/></div></div>}

 {tab==='grid'&&<div className="record-layout"><section className="glass grid-panel"><div className="panel-heading"><div><h2>하루의 기록</h2><p className="muted">한 칸 5분 · 누르거나 드래그해서 칠하기</p></div><JumpToHour/></div><p className="record-sum"><strong>{hm(daily)}</strong> 기록 · 계획 {planner.plans.filter(p=>p.day===day).reduce((a,p)=>a+p.estimate,0)}분</p><div className="grid-scroll"><div className="calendar-layer" aria-hidden="true"/><div className="minute-labels"><span/>{Array.from({length:12},(_,i)=><span key={i}>{String(i*5).padStart(2,'0')}</span>)}</div><div className="timegrid" onPointerLeave={()=>{drag.current=false}}>{Array.from({length:24},(_,hour)=><div className="hour-row" key={hour}><span className="hour">{String(hour).padStart(2,'0')}</span>{labels.filter(l=>l.hour===hour).map(l=><span key={l.key} className="plan-label" aria-hidden="true" style={{['--a' as string]:l.from,['--k' as string]:l.len,['--c' as string]:l.color}}>{l.text}</span>)}{Array.from({length:12},(_,minute)=>{const slot=hour*12+minute,id=store.cells[cellKey(day,slot)]?.subject,subject=store.subjects.find(s=>s.id===id);return <button key={slot} className="cell" data-plan={!subject&&planned.has(slot)||undefined} style={{background:subject?.color||(planned.has(slot)?planned.get(slot)!.color+"4d":undefined)}} aria-label={`${hour}시 ${minute*5}분 ${subject?.name||'미기록'}`} aria-pressed={!!subject} onPointerDown={e=>{if(e.pointerType==='mouse'){e.preventDefault();drag.current=true;mark(slot);}}} onPointerEnter={()=>{if(drag.current)mark(slot)}} onClick={e=>{if(e.detail===0||!('PointerEvent'in window)||e.nativeEvent instanceof PointerEvent&&e.nativeEvent.pointerType!=='mouse')mark(slot)}}/>})}</div>)}</div></div></section>
  <aside className="brush glass"><h2>칠할 과목</h2><div className="subject-list">{courses.map(s=><button key={s.id} className={selected===s.id?'subject chosen':'subject'} aria-pressed={selected===s.id} onClick={()=>setSelected(s.id)}><i style={{background:s.color}}/>{s.name}<span>{hm(totals(store,day)[s.id]||0)}</span></button>)}<button className={selected===null?'subject chosen':'subject'} aria-pressed={selected===null} onClick={()=>setSelected(null)}><Icon name="erase" size={16}/>지우개</button></div>{addSubject}</aside></div>}
 {tab==='grid'&&<RecordList store={rawStore} day={day} remove={removeSession} edit={id=>setEnding({at:Date.now(),session:id})}/>}

 {tab==='stats'&&<div className="stats-layout"><WeeklyReport store={store} today={new Date(Math.floor(now/60000)*60000)}/><section className="glass stats"><div className="panel-heading"><h2>학습 리포트</h2><div className="segmented" role="group" aria-label="통계 기간">{([[1,'하루'],[7,'7일'],[30,'30일']] as const).map(([v,l])=><button key={v} aria-pressed={period===v} onClick={()=>setPeriod(v)}>{l}</button>)}</div></div><p className="muted">{dayKey(from)} ~ {day}</p><div className="big-number">{hm(total)}</div><p className="muted">총 학습 시간 · {Object.keys(summary).length}개 과목 · 계획 완료 {ranged.filter(p=>p.done).length}/{ranged.length} · 문제집 진도 {ranged.reduce((a,p)=>a+p.progress,0)}/{ranged.reduce((a,p)=>a+p.target,0)}</p>{!total&&<p className="empty">이 기간에는 학습 기록이 없어요.</p>}{total>0&&period>1&&<div className="trend" aria-label="날짜별 학습 시간">{trend.map((v,i)=><i key={i} title={v+"분"} style={{height:Math.max(3,96*v/Math.max(1,...trend))}}/>)}</div>}{store.subjects.filter(s=>summary[s.id]).map(s=><div className="stat-row" key={s.id}><div><span><i style={{background:s.color}}/>{s.name}</span><strong>{hm(summary[s.id]||0)}</strong></div><div className="bar"><b style={{width:`${total?(summary[s.id]||0)/total*100:0}%`,background:s.color}}/></div></div>)}</section>
  <section className="glass group-card"><h2>선택한 날의 목표 달성률</h2>{!goal&&<p className="muted">과목별 목표를 정하면 달성률을 확인할 수 있어요.</p>}<GoalSummary data={planner} store={store} day={day}/></section></div>}

 <div className="settings" style={{display:tab==='account'?undefined:'none'}}>
  <section className="settings-group"><h2>계정</h2><div className="glass account">{<GoogleAccount/>}{user&&<div className="row"><span>동기화</span><span className="muted">{status}</span><button className="text" onClick={()=>retry.current()}>다시 시도</button></div>}</div></section>
  <GuardianSettings user={user} g={g} initialCode={guardianCode}/>
  <section className="settings-group"><h2>연결</h2>{tab==='account'&&<CalendarPanel cal={cal} day={day} range={calRange} setRange={setCalRange} planner={planner} save={savePlan} subjects={store.subjects}/>}<div className="glass account">{tab==="account"&&<><LocalMediaSettings/><SpotifyPlayer/></>}</div></section>
  {!parentMode&&  <section className="settings-group"><h2>과목</h2><div className="glass list">{courses.map(s=><div className="row" key={s.id}><i className="dot" style={{background:s.color}}/><span className="grow">{s.name}</span>{planner.goals[s.id]?<span className="muted">하루 {hm(planner.goals[s.id])}</span>:null}<button className="text" aria-label={s.name+' 편집'} onClick={()=>setEditSubject(s)}>편집</button></div>)}{store.subjects.filter(s=>s.archived).map(s=><div className="row" key={s.id}><i className="dot" style={{background:s.color,opacity:.45}}/><span className="grow muted">{s.name} · 숨김</span><button className="text" aria-label={s.name+' 되돌리기'} onClick={()=>setStore(prev=>({...prev,subjects:prev.subjects.map(x=>x.id===s.id?{...x,archived:false}:x)}))}>되돌리기</button></div>)}<div className="row">{addSubject}</div></div></section>}
  {!parentMode&&<section className="settings-group"><h2>Ambient Mode</h2><p className="muted settings-note">이 기기(브라우저)에만 적용돼요. 안드로이드·아이패드 설정과 따로예요.</p><div className="glass list"><label className="row">텍스트 밝기 <span className="muted">{ambient.brightness}%</span><input type="range" min="5" max="100" value={ambient.brightness} onChange={e=>{const v={...ambient,brightness:Number(e.target.value)};writeLocal(plannerKey+'-ambient',v,user);setAmbient(v)}}/></label>{Object.entries(ambientItems).map(([id,label])=>{const key=id as keyof typeof ambientItems;return <label className="row ambient-row" key={id}><span className="grow">{label}</span><input type="checkbox" checked={ambient.visible[key]} onChange={e=>{const v={...ambient,visible:{...ambient.visible,[key]:e.target.checked}};writeLocal(plannerKey+'-ambient',v,user);setAmbient(v)}}/></label>})}<label className="row ambient-row"><span className="grow">저전력 모드<small className="muted block">1분마다 갱신 · 위치 이동과 애니메이션 끔 · 이 기기에만 적용</small></span><input type="checkbox" checked={lowPower} onChange={e=>{setLowPower(e.target.checked);localStorage.setItem('studygrid-ambient-low',String(e.target.checked))}}/></label><button className="row link" onClick={openAmbient}><span className="grow">Ambient 열기</span><Icon name="chevron" size={16}/></button></div></section>}
  <section className="settings-group"><h2>데이터</h2><div className="glass account"><BackupPanel key={user||"guest"} current={()=>snapshot(rawStore,planner,ambient)} owner={user} running={!!running}/></div></section>
  {tab==='account'&&<section className="settings-group"><h2>고급</h2><DockSettings {...dockOptions}/></section>}
  <section className="settings-group"><h2>의견 보내기</h2><FeedbackPanel version={VERSION}/></section>
  <button className="glass-button" onClick={()=>setTutorial(true)}>튜토리얼 다시 보기</button>
  <p className="version">StudyGrid {VERSION}</p>
 </div>
 <footer className="page-footer">© 2026 Hyunseung Yu. All rights reserved.</footer></section>
 {running&&!focusOpen&&!ambientOpen&&<MiniFocus paused={paused} pause={togglePause} subject={store.subjects.find(s=>s.id===running.subject)?.name||'공부'} color={store.subjects.find(s=>s.id===running.subject)?.color||'#A78BFA'} title={active?.title||'자유 집중'} elapsed={stopwatch(elapsed)} open={openFocus} stop={toggleTimer}/>}
 {focusOpen&&<FocusView paused={paused} pause={togglePause} running={!!running} elapsed={elapsed} subjects={courses} selected={running?running.subject:selected} choose={id=>{setSelected(id);if(running?.subject!==id)beginRunning(id)}} toggle={toggleTimer} remote={remote&&!running?`다른 기기에서 ${store.subjects.find(s=>s.id===remote.subject)?.name||'공부'} 집중 중이에요. 여기서 시작하면 그쪽은 자동으로 종료돼요.`:''} plan={active} next={running?undefined:next} startNext={()=>next&&startPlan(next)} today={duration(studied)} close={closeFocus} ambient={openAmbient}/>}
 {sheets}
 </main>
}
