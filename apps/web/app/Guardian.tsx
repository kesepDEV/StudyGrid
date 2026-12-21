'use client';
import {useEffect,useMemo,useRef,useState} from 'react';
import {accept,childData,codeFrom,invite,inviteUrl,links as loadLinks,preview,unlink,type Guardian,type Link} from '../lib/guardian';
import type {Data} from '../../../shared/backup';
import type {Presence} from '../lib/presence';
import {project} from '../lib/backup';
import {cellKey,dayKey,totals,withRunning} from '../lib/model';
import {DashStudy,TodayTimeline} from './dashboard';
import {RecordList} from './Workspace';
import {TodayRing,hm} from './views';
import {enablePush,pushSupported,testPush} from '../lib/push';
import {LiveGuardian} from './Live';

/** Guardian links for the signed-in account, refreshed on demand. The account is in parent mode while it has a child. */
export function useGuardian(user:string|null){
 const [list,setList]=useState<Link[]>([]),[ready,setReady]=useState(false);
 const reload=useMemo(()=>async()=>{if(!user){setList([]);setReady(true);return}try{setList(await loadLinks())}catch{}finally{setReady(true)}},[user]);
 useEffect(()=>{void reload()},[reload]);
 const children=list.filter(l=>l.guardian_id===user),guardians=list.filter(l=>l.child_id===user);
 return {ready,children,guardians,parent:children.length>0,reload};
}
type G=ReturnType<typeof useGuardian>;

function Qr({text}:{text:string}){
 // The QR encoder loads only when an invite QR is actually shown, not with the main page.
 const [svg,setSvg]=useState('');
 useEffect(()=>{let live=true;void import('qrcode-generator').then(({default:qrcode})=>{const q=qrcode(0,'M');q.addData(text);q.make();if(live)setSvg(q.createSvgTag({cellSize:6,margin:2,scalable:true}))});return()=>{live=false}},[text]);
 return <div className="qr" role="img" aria-label="자녀 연결 QR" dangerouslySetInnerHTML={{__html:svg}}/>;
}

/** Camera QR reader using the browser's BarcodeDetector; falls back to typing the code. */
function Scanner({found,close}:{found:(code:string)=>void;close:()=>void}){
 const video=useRef<HTMLVideoElement>(null),[error,setError]=useState('');
 useEffect(()=>{
  const Detector=(window as unknown as {BarcodeDetector?:new(o:{formats:string[]})=>{detect(v:HTMLVideoElement):Promise<{rawValue:string}[]>}}).BarcodeDetector;
  if(!Detector){setError('이 브라우저는 QR 읽기를 지원하지 않아요. 6자리 코드를 입력해 주세요.');return}
  let stream:MediaStream|null=null,live=true;const detector=new Detector({formats:['qr_code']});
  navigator.mediaDevices.getUserMedia({video:{facingMode:'environment'}}).then(async s=>{
   stream=s;if(!video.current)return;video.current.srcObject=s;await video.current.play();
   while(live){const codes=await detector.detect(video.current).catch(()=>[]);const code=codes.map(c=>codeFrom(c.rawValue)).find(Boolean);if(code){found(code);return}await new Promise(r=>setTimeout(r,300))}
  }).catch(()=>setError('카메라를 열 수 없어요. 6자리 코드를 입력해 주세요.'));
  return()=>{live=false;stream?.getTracks().forEach(t=>t.stop())};
 },[found]);
 return <div className="scanner">{error?<p className="muted">{error}</p>:<video ref={video} playsInline muted/>}<button className="glass-button" onClick={close}>닫기</button></div>;
}

/** Settings section: add a child (parent side) and connect a guardian (child side). */
export function GuardianSettings({user,g,initialCode,inviteOnly=false}:{user:string|null;g:G;initialCode:string|null;inviteOnly?:boolean}){
 const [code,setCode]=useState(initialCode||''),[asking,setAsking]=useState<Guardian|null>(null),[message,setMessage]=useState('');
 const [own,setOwn]=useState<{code:string;expires:number}|null>(null),[now,setNow]=useState(Date.now()),[scan,setScan]=useState(false);
 useEffect(()=>{if(!own)return;const t=setInterval(()=>setNow(Date.now()),1000);return()=>clearInterval(t)},[own]);
 useEffect(()=>{if(own&&now>own.expires)setOwn(null)},[own,now]);
 // While a code is on screen, watch for the child accepting it.
 useEffect(()=>{if(!own)return;const t=setInterval(()=>void g.reload(),4000);return()=>clearInterval(t)},[own,g]);
 const known=useRef(g.children.length);
 useEffect(()=>{if(g.children.length>known.current&&own){setOwn(null);setMessage(g.children[g.children.length-1].child_name+' 님이 자녀로 연결됐어요.')}known.current=g.children.length},[g.children,own]);
 async function check(value=code){
  const c=codeFrom(value);if(!c){setMessage('6자리 코드를 확인해 주세요.');return}
  setMessage('');try{setAsking((await preview(c)).guardian);setCode(c)}catch(e){setMessage(String((e as Error).message)==='self'?'내가 만든 코드예요. 자녀 기기에서 입력해 주세요.':'코드가 만료됐거나 올바르지 않아요.')}
 }
 useEffect(()=>{if(initialCode&&user)void check(initialCode)},[initialCode,user]);// eslint-disable-line react-hooks/exhaustive-deps
 if(!user)return <section className="settings-group"><h2>보호자</h2><div className="glass account"><p className="muted">Google로 로그인하면 보호자·자녀를 연결할 수 있어요.</p></div></section>;
 const left=own?Math.max(0,own.expires-now):0;
 return <section className="settings-group" aria-label="보호자"><h2>보호자</h2>
  {message&&<p role="status" className="notice">{message}<button className="text" onClick={()=>setMessage('')}>확인</button></p>}
  <div className="glass account guardian-card">
   <div className="dash-head"><h3>자녀 추가</h3>{g.parent&&<small>부모 모드 · 자녀 {g.children.length}명</small>}</div>
   <p className="muted">자녀를 추가하면 이 계정은 부모 모드로 바뀌어, 홈에서 자녀의 공부 상태와 통계를 보여줘요. 자녀 기록은 보기만 할 수 있어요.</p>
   {own?<div className="guardian-invite"><Qr text={inviteUrl(own.code)}/><p className="invite-code">{own.code.slice(0,3)} {own.code.slice(3)}</p><span className="chip">{Math.floor(left/60000)}:{String(Math.floor(left/1000)%60).padStart(2,'0')} 후 만료 · 한 번만 쓸 수 있어요</span><p className="muted">자녀 기기 StudyGrid 설정 → 보호자 연결에서 QR을 찍거나 코드를 입력해요.</p><button className="glass-button" onClick={()=>setOwn(null)}>닫기</button></div>
    :<button className="tinted" onClick={async()=>{try{const r=await invite();setOwn({code:r.code,expires:Date.parse(r.expires_at)});setNow(Date.now())}catch{setMessage('코드를 만들지 못했어요. 잠시 후 다시 시도해 주세요.')}}}>＋ 자녀 추가</button>}
   {g.children.map(l=><div className="guardian-row" key={l.child_id}><span><b>{l.child_name||'자녀'}</b><small>자녀</small></span><button className="text" onClick={async()=>{if(confirm(`${l.child_name} 님과의 연결을 해제할까요?`)){await unlink(l);await g.reload()}}}>해제</button></div>)}
  </div>
  {!inviteOnly&&<><PushRow/>
  <div className="glass account guardian-card">
   <div className="dash-head"><h3>보호자 연결</h3></div>
   {asking?<div className="guardian-ask">
     <p><b>{asking.name||'보호자'}</b> <span className="muted">{asking.email}</span></p>
     <p className="muted">이 계정이 내 공부 상태, 오늘·주간 공부 시간과 목표, 계획 완료 여부와 기록을 볼 수 있게 돼요. 카메라·소리·음악·캘린더 일정·설정은 보이지 않아요.</p>
     <div className="row-actions"><button className="glass-button" onClick={()=>{setAsking(null);setCode('')}}>거절</button><button className="tinted" onClick={async()=>{try{await accept(code);setAsking(null);setCode('');setMessage('보호자와 연결됐어요.');await g.reload()}catch{setMessage('연결하지 못했어요. 코드가 만료됐을 수 있어요.')}}}>연결하기</button></div>
    </div>
   :<><div className="code-entry"><input inputMode="numeric" autoComplete="one-time-code" placeholder="6자리 코드" value={code} maxLength={7} onChange={e=>setCode(e.target.value)} aria-label="보호자 연결 코드"/><button className="glass-button" onClick={()=>void check()}>확인</button><button className="glass-button" onClick={()=>setScan(true)}>QR 찍기</button></div>
    {scan&&<Scanner found={c=>{setScan(false);void check(c)}} close={()=>setScan(false)}/>}</>}
   {g.guardians.map(l=><div className="guardian-row" key={l.guardian_id}><span><b>{l.guardian_name||'보호자'}</b><small>보호자 · 내 기록을 볼 수 있어요</small></span><button className="text" onClick={async()=>{if(confirm(`${l.guardian_name} 님과의 연결을 해제할까요? 보호자에게서 내 기록이 더 이상 보이지 않아요.`)){await unlink(l);await g.reload()}}}>해제</button></div>)}
  </div></>}
 </section>;
}

type Child={link:Link;data:Data|null;presence:Presence|null;error?:string};
/** Parent-mode home: each linked child's live status and today, with a read-only detail view. */
export function ParentHome({g,now}:{g:G;now:number}){
 const [kids,setKids]=useState<Record<string,Child>>({}),[open,setOpen]=useState<string|null>(null),[calling,setCalling]=useState<{child:string;name:string;status:string}|null>(null);
 useEffect(()=>{
  let live=true;
  async function load(){for(const link of g.children){try{const r=await childData(link.child_id);if(live)setKids(k=>({...k,[link.child_id]:{link,...r}}))}catch(e){if(live)setKids(k=>({...k,[link.child_id]:{link,data:k[link.child_id]?.data??null,presence:null,error:String(e)}}))}}}
  void load();const t=setInterval(()=>{if(!document.hidden)void load()},15000);
  return()=>{live=false;clearInterval(t)};
 },[g.children]);
 const today=dayKey();
 const view=(c:Child)=>{
  const d=c.data!;const store=project({subjects:d.subjects,sessions:d.sessions,cells:Object.fromEntries(d.manualRecords.map(x=>[cellKey(x.day,x.slot),x]))});
  const running=c.presence?.state==='running'&&now-(c.presence.at||0)<12*3600000?c.presence:null;
  const goal=Object.values(d.goals||{}).reduce((a,b)=>a+b,0),plans=d.plans.filter(p=>p.day===today);
  // Like the child's own screen, today's total includes the session that is running now.
  const minutes=withRunning(totals(store,today),today,running&&running.start?{start:running.start,subject:running.subject}:null,Math.floor(now/60000)*60000),studied=Object.values(minutes).reduce((a,b)=>a+b,0);
  const subject=(id?:string)=>d.subjects.find(s=>s.id===id)?.name||'공부';
  const last=Math.max(0,...d.sessions.flatMap(s=>s.spans.map(([a,ms])=>a+ms)));
  const status=running?`${subject(running.subject)} 집중 중 · ${hm(Math.max(0,Math.floor((now-(running.start||now))/60000)))} 째 · 오늘 ${hm(Math.floor(studied))}`:`오늘 ${hm(Math.floor(studied))}`;
  return {store,minutes,studied,goal,plans,running,subject,last,status};
 };
 if(!g.children.length)return null;
 const sel=open?kids[open]:null;
 if(sel?.data){
  const v=view(sel);
  return <div className="parent-home">
   {calling&&<LiveGuardian {...calling} close={()=>setCalling(null)}/>}
   <div className="row-actions" style={{justifyContent:'space-between'}}><button className="text back" onClick={()=>setOpen(null)}>‹ 자녀 목록</button><button className="tinted live-ask" onClick={()=>setCalling({child:sel.link.child_id,name:sel.link.child_name||'자녀',status:v.status})}>LIVE로 확인</button></div>
   <section className="glass today-hero dash-hero" aria-label="지금">
    <TodayRing subjects={v.store.subjects} minutes={v.minutes} goal={v.goal} label={hm(v.studied)} caption={v.goal?`목표 ${hm(v.goal)} · ${Math.round(v.studied/v.goal*100)}%`:'목표 미설정'}/>
    <div className="hero-side">
     <p className="hero-kicker">{sel.link.child_name||'자녀'}</p>
     <p className="hero-title">{v.running?`${v.subject(v.running.subject)} 집중 중`:'지금은 쉬는 중'}</p>
     <p className="hero-meta">{v.running?<><i className="live-dot"/>{new Date(v.running.start||v.running.at).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}부터 · {hm(Math.floor((now-(v.running.start||now))/60000))} 째</>:v.last?<>마지막 공부 {new Date(v.last).toLocaleString('ko-KR',{month:'numeric',day:'numeric',hour:'2-digit',minute:'2-digit',hour12:false})}</>:'아직 기록이 없어요'}</p>
    </div>
   </section>
   <div className="today-grid dash-grid">
    <TodayTimeline planner={{plans:sel.data.plans,goals:sel.data.goals,calendarLinks:[]}} rows={[]} now={now} today={today} subjects={v.store.subjects} next={v.plans.find(p=>!p.done)} activePlan={v.running?.plan||undefined} start={()=>{}} toggle={()=>{}} add={()=>{}} calendarStatus="미연결" readOnly/>
    <div className="stack"><DashStudy subjects={v.store.subjects.filter(s=>!s.archived)} goals={sel.data.goals} minutes={v.minutes} ribbon={Array.from({length:288},(_,i)=>v.store.subjects.find(x=>x.id===v.store.cells[today+':'+i]?.subject)?.color||null)} now={now} edit={()=>{}}/></div>
   </div>
   <Upcoming plans={sel.data.plans} subjects={v.store.subjects} today={today}/>
   <section className="glass dash-card"><div className="dash-head"><h2>시간순 학습 기록</h2></div><RecordList store={v.store} day={today}/></section>
  </div>;
 }
 return <div className="parent-home">
  {calling&&<LiveGuardian {...calling} close={()=>setCalling(null)}/>}
  {g.children.map(link=>{const c=kids[link.child_id];
   if(!c?.data)return <section key={link.child_id} className="glass dash-card"><b>{link.child_name}</b><p className="muted">{c?.error?'불러오지 못했어요 · 다시 시도 중':'불러오는 중'}</p></section>;
   const v=view(c);
   return <div key={link.child_id} className="glass dash-card child-card" role="button" tabIndex={0} onClick={()=>setOpen(link.child_id)} onKeyDown={e=>{if(e.key==='Enter')setOpen(link.child_id)}}>
    <div className="child-top"><span className="avatar">{(link.child_name||'자')[0]}</span><span className="grow"><b>{link.child_name||'자녀'}</b><small data-live={!!v.running||undefined}>{v.running?<><i className="live-dot"/>{v.subject(v.running.subject)} 집중 중 · {new Date(v.running.start||v.running.at).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}부터</>:v.last?'마지막 공부 '+hm(Math.max(0,Math.floor((now-v.last)/60000)))+' 전':'아직 기록이 없어요'}</small></span><span className="chev" aria-hidden="true">›</span></div>
    <div className="child-stats">{([['오늘',hm(Math.floor(v.studied))],['목표',v.goal?Math.round(v.studied/v.goal*100)+'%':'–'],['계획',`${v.plans.filter(p=>p.done).length} / ${v.plans.length}`]] as const).map(([k,val])=><span key={k}><small>{k}</small><b>{val}</b></span>)}</div>
    <button className="tinted live-ask" onClick={e=>{e.stopPropagation();setCalling({child:link.child_id,name:link.child_name||'자녀',status:v.status})}}>LIVE로 확인</button>
   </div>})}
  <p className="muted center">자녀 기록은 보기만 할 수 있어요 · 자녀 추가와 해제는 설정에서</p>
 </div>;
}

/** Turns on browser notifications for guardian requests (LIVE) and sends a test. */
export function PushRow(){
 const [state,setState]=useState<string>(''),[note,setNote]=useState('');
 useEffect(()=>{setState(!pushSupported()?'unsupported':Notification.permission==='granted'?'on':Notification.permission==='denied'?'denied':'off')},[]);
 const label:Record<string,string>={on:'켜짐',off:'꺼짐',denied:'브라우저에서 차단됨',unsupported:'이 브라우저는 지원하지 않아요 (iPhone은 홈 화면에 추가한 앱에서만)'};
 return <div className="glass account guardian-card">
  <div className="dash-head"><h3>알림</h3><small>{label[state]||''}</small></div>
  <p className="muted">보호자의 LIVE 요청 같은 알림을 이 기기로 받아요.</p>
  <div className="row-actions" style={{justifyContent:'flex-start'}}>
   {state!=='unsupported'&&<button className={state==='on'?'glass-button':'tinted'} onClick={async()=>{try{const r=await enablePush(true);setState(r);setNote(r==='on'?'이 기기에서 알림을 받아요.':r==='denied'?'주소창 왼쪽 사이트 설정에서 알림을 허용해 주세요.':'')}catch(e){setNote('알림을 켜지 못했어요 · '+String((e as Error).message))}}}>{state==='on'?'다시 등록':'알림 켜기'}</button>}
   {state==='on'&&<button className="glass-button" onClick={async()=>{const r=await testPush().catch(e=>({sent:0,error:String(e)}));setNote(r.sent?'테스트 알림을 보냈어요.':'보내지 못했어요 · '+(r.error||'알 수 없음'))}}>테스트</button>}
  </div>
  {note&&<p className="muted">{note}</p>}
 </div>;
}

/** The child's plans after today, grouped by day (read-only). */
function Upcoming({plans,subjects,today}:{plans:{id:string;day:string;title:string;subject:string;estimate:number;startTime?:string;done?:boolean}[];subjects:{id:string;name:string;color:string}[];today:string}){
 const ahead=plans.filter(p=>p.day>today).sort((a,b)=>a.day.localeCompare(b.day)||(a.startTime||'99').localeCompare(b.startTime||'99'));
 const days=[...new Set(ahead.map(p=>p.day))];
 const label=(day:string)=>{const d=new Date(day+'T00:00:00'),t=new Date(today+'T00:00:00'),n=Math.round((d.getTime()-t.getTime())/86400000);return `${d.getMonth()+1}월 ${d.getDate()}일 ${'일월화수목금토'[d.getDay()]}요일`+(n===1?' · 내일':n<=7?` · ${n}일 뒤`:'');};
 return <section className="glass dash-card upcoming"><div className="dash-head"><h2>앞으로의 계획</h2><span className="muted">{ahead.length?`${ahead.length}개`:''}</span></div>
  {!ahead.length&&<p className="muted">예정된 계획이 없어요</p>}
  {days.map(day=><div className="upcoming-day" key={day}><p className="upcoming-date">{label(day)}</p>{ahead.filter(p=>p.day===day).map(p=>{const s=subjects.find(x=>x.id===p.subject);return <div className="upcoming-row" key={p.id}><span className="upcoming-time">{p.startTime||'–'}</span><i style={{background:s?.color||'#888'}}/><span className="grow">{p.title}<small>{s?.name||'공부'} · {hm(p.estimate)}</small></span></div>;})}</div>)}
 </section>;
}
