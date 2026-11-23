'use client';
import {DockSettings,useDockOptions} from './DockSettings';
import {useCalendar,CalendarPanel,AgendaSummary,StudyAgenda,plannedSlots} from './Calendar';
import {BackupPanel} from './BackupPanel';
import {readLocal,writeLocal,snapshot,project,commit} from '../lib/backup';
import {SpotifyPlayer} from './SpotifyPlayer';
import {DayActivity, RecordList, Sidebar} from './Workspace';
import {LiquidDock} from './LiquidDock';
import {useEffect,useMemo,useRef,useState} from 'react';
import {cellKey,dayKey,defaults,duration,emptyStore,paint,Running,stopTimer,Store,totals} from '../lib/model';
import {Planner,GoalSummary,emptyPlanner,Plan,PlannerData,ambientDefaults,ambientItems,AmbientSettings} from './planner';
import {JumpToHour} from './controls';
import {Ambient} from './ambient';
import {googleAuth} from '../lib/google-auth';
import {exchangeChanges} from '../lib/sync';
import {GoogleAccount} from './GoogleAccount';

export default function Home(){
 const dockOptions=useDockOptions();
 useEffect(()=>{if(location.hash==="#connections"){setTab("account");history.replaceState(null,"",location.pathname)}},[]);
 const [rawStore,setStore]=useState<Store>(emptyStore),[ready,setReady]=useState(false),[day,setDay]=useState(dayKey()),[selected,setSelected]=useState<string|null>('math');
 const store=useMemo(()=>project(rawStore),[rawStore]);
 const [running,setRunning]=useState<Running|null>(null),[now,setNow]=useState(Date.now()),[tab,setTab]=useState('today'),[period,setPeriod]=useState(1);
 const [user,setUser]=useState<string|null>(null),[status,setStatus]=useState('기기에 저장'),[subjectName,setSubjectName]=useState(''),[error,setError]=useState('');
 const [planner,setPlanner]=useState<PlannerData>(emptyPlanner),[ambient,setAmbient]=useState<AmbientSettings>(ambientDefaults);
 const plannerKey='studygrid-plan-v1-'+(user||'guest');
 useEffect(()=>{try{setPlanner(JSON.parse(readLocal(plannerKey,user)||'null')||emptyPlanner());setAmbient(JSON.parse(readLocal(plannerKey+'-ambient',user)||'null')||ambientDefaults);}catch{setError('계획 설정을 읽지 못했습니다.');}},[plannerKey]);
 function savePlan(value:PlannerData){try{writeLocal(plannerKey,value,user);setPlanner(value);}catch{setError('계획을 저장하지 못했습니다.');}}
 function startPlan(plan:Plan){if(running)return;setSelected(plan.subject);setRunning({start:Date.now(),subject:plan.subject,planId:plan.id});setTab('grid');}
 const [ambientOpen,setAmbientOpen]=useState(false);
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
  const id=setInterval(()=>setNow(Date.now()),1000);const up=()=>{drag.current=false};window.addEventListener('pointerup',up);
  const sub=googleAuth?.onAuthStateChange((_event,session)=>{const next=session?.user.id||null;if(next===account.current)return;if(next&&!localStorage.getItem('studygrid-guest-owner')){
   for(const k of [storageKey(null),'studygrid-plan-v1-guest','studygrid-plan-v1-guest-ambient']){
    const v=readLocal(k,null),target=k.replace('guest',next);
    if(v&&!readLocal(target,next))writeLocal(target,JSON.parse(v),next);
   }
   localStorage.setItem('studygrid-guest-owner',next);
  }account.current=next;setUser(next);try{setRunning(JSON.parse(localStorage.getItem(`studygrid-timer-${next||'guest'}`)||'null'));setStore(JSON.parse(readLocal(storageKey(next),next)||'null')||emptyStore());}catch{setRunning(null);setStore(emptyStore());}setStatus('기기에 저장');});
  return()=>{clearInterval(id);window.removeEventListener('pointerup',up);sub?.data.subscription.unsubscribe();};
 },[]);
 useEffect(()=>{if(!ready)return;try{writeLocal(storageKey(user),rawStore,user);}catch{setError('저장 공간이 부족합니다. 기록을 내보내 주세요.');}},[rawStore,ready,user]);
 useEffect(()=>{if(!ready)return;const k=`studygrid-timer-${user||'guest'}`;if(running)localStorage.setItem(k,JSON.stringify(running));else localStorage.removeItem(k);},[running,ready,user]);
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
   busy=true;setStatus('동기화 중');
   try{await exchangeChanges(user!,()=>syncView.current(),d=>{
    const next={subjects:d.subjects,cells:Object.fromEntries(d.manualRecords.map(c=>[cellKey(c.day,c.slot),c])),sessions:d.sessions};
    const plan={plans:d.plans,goals:d.goals,calendarLinks:d.calendarLinks};
    commit(user,d);
    setStore(next);setPlanner(plan);setAmbient(d.settings);
   },active);if(active())setStatus('마지막 동기화 '+new Date().toLocaleTimeString())}
   catch(e){if(active())setStatus('동기화 오류 · '+String(e))}finally{busy=false}
  }
  retry.current=run;const initial=setTimeout(run,300),timer=setInterval(run,10000);
  window.addEventListener('online',run);document.addEventListener('visibilitychange',run);
  return()=>{live=false;clearTimeout(initial);clearInterval(timer);window.removeEventListener('online',run);document.removeEventListener('visibilitychange',run);retry.current=()=>{}};
 },[ready,user,plannerKey]); const date=new Date(`${day}T12:00:00`),from=new Date(date);from.setDate(from.getDate()-period+1);
 const summary=totals(store,dayKey(from),day),total=Object.values(summary).reduce((a,b)=>a+b,0),daily=Object.values(totals(store,day)).reduce((a,b)=>a+b,0);
 const elapsed=running?Math.max(0,Math.floor((now-running.start)/1000)):0;
 function mark(slot:number){setStore(s=>paint(s,day,[slot],selected));}
 function toggleTimer(){if(running){const end=Date.now();setStore(s=>({...s,sessions:[...(s.sessions||[]),{id:crypto.randomUUID(),subject:running.subject,plan:running.planId||null,spans:[[running.start,Math.max(0,end-running.start)]]}]}));setRunning(null);}else if(selected){setRunning({start:Date.now(),subject:selected});setNow(Date.now());}else setError('타이머를 시작할 과목을 선택해 주세요.');}

 const today=dayKey(), todayPlans=planner.plans.filter(p=>p.day===today), next=todayPlans.find(p=>!p.done);
 const active=planner.plans.find(p=>p.id===running?.planId);
 const studied=Object.values(totals(store,today)).reduce((a,b)=>a+b,0), goal=Object.values(planner.goals).reduce((a,b)=>a+b,0);
 const rate=goal?Math.round(studied/goal*100):0;
 const hour=new Date(now).getHours();
 const greeting=running?'집중하고 있어요':goal>0&&studied>=goal?'오늘 목표를 달성했어요':todayPlans.length&&!next?'계획을 모두 마쳤어요':studied>0?'잠시 숨을 고를 시간이에요':hour<5||hour>=23?'늦은 밤이에요':hour<12?'좋은 아침이에요':hour<18?'좋은 오후예요':'좋은 저녁이에요';
 const ranged=planner.plans.filter(p=>p.day>=dayKey(from)&&p.day<=day);
 const trend=Array.from({length:period},(_,i)=>{const d=new Date(from);d.setDate(d.getDate()+i);return Object.values(totals(store,dayKey(d))).reduce((a,b)=>a+b,0)});
 const [calRange,setCalRange]=useState("day");
 const cal=useCalendar(ambientOpen||tab==="today"?dayKey():day,ambientOpen||tab==="today"?"ambient":calRange);
 const planned=useMemo(()=>plannedSlots(cal.rows,store.subjects,day),[cal.rows,store.subjects,day]);
 useEffect(()=>{
  const follow=()=>{const open=location.hash==='#ambient';setAmbientOpen(open);if(!open)setTab('today')};
  if(location.hash==='#ambient')setAmbientOpen(true);
  window.addEventListener('popstate',follow);return()=>window.removeEventListener('popstate',follow);
 },[]);
 const courses=store.subjects.filter(s=>!s.archived);
 useEffect(()=>{if(selected&&rawStore.subjects.find(s=>s.id===selected)?.archived)setSelected(null)},[rawStore.subjects,selected]);
 useEffect(()=>{const id=setTimeout(()=>retry.current(),450);return()=>clearTimeout(id)},[rawStore.subjects]);
 if(ambientOpen)return <Ambient cal={cal} settings={ambient} task={active?.title||(running?'자유 집중':'진행 중인 과제 없음')} elapsed={elapsed} subject={store.subjects.find(s=>s.id===running?.subject)?.name||'집중 대기'} studied={duration(studied)} focusing={!!running} goal={goal?rate+'%':'목표 미설정'} exit={()=>{if(history.state?.ambient)history.back();else{history.replaceState(null,'',location.pathname);setAmbientOpen(false);setTab('today')}}}/>;
 const chooseTab=(key:string)=>{if(key==='ambient'){history.pushState({ambient:true},'','#ambient');setAmbientOpen(true);return}if(key==='today')setDay(dayKey());setTab(key);window.scrollTo(0,0)};
 return <main className="studio-shell"><Sidebar tab={tab} choose={chooseTab}/><LiquidDock options={dockOptions.options} tab={tab} choose={chooseTab}/>
 <section className="workspace" data-tab={tab}><header className="mast"><p className="brandline"><span className="brandmark" aria-hidden="true"><i/><i/><i/><i/></span>StudyGrid</p><button className="status" onClick={()=>setTab('account')}>{status}</button></header>
 <div className="intro"><h1 className={tab==='today'?'greeting':''}>{tab==='today'?(ready?greeting:'오늘'):({plan:'계획',grid:'시간 기록',stats:'학습 분석',account:'설정'} as Record<string,string>)[tab]}</h1>{tab==='today'&&ready&&<p>{new Date(now).toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'})} · {running?'집중 타이머 진행 중':!todayPlans.length?'첫 계획을 추가해 보세요':next?'남은 계획 '+todayPlans.filter(p=>!p.done).length+'개':'모든 계획 완료'}</p>}</div>
 {error&&<div role="alert" className="alert">{error}<button aria-label="알림 닫기" onClick={()=>setError('')}>×</button></div>}
 {tab!=='today'&&tab!=='account'&&<div className="datebar"><div><button aria-label="이전 날" onClick={()=>{date.setDate(date.getDate()-1);setDay(dayKey(date))}}>‹</button><input aria-label="기록 날짜" type="date" value={day} onChange={e=>e.target.value&&setDay(e.target.value)}/><button aria-label="다음 날" onClick={()=>{date.setDate(date.getDate()+1);setDay(dayKey(date))}}>›</button></div><button onClick={()=>setDay(dayKey())}>오늘</button></div>}
 {tab==='today'&&<div className="overview"><section className="hero"><div><small>오늘 공부한 시간</small><div className="metric">{duration(studied)}</div><small>{goal?'목표 '+goal+'분':'일일 목표 미설정'}</small><p>{active?'집중 중 · '+active.title:next?'다음 계획 · '+next.title:'다음 계획이 없어요'}</p><button className="primary" onClick={()=>{if(!running){if(next)startPlan(next);else {setSelected(store.subjects[0].id);setRunning({start:Date.now(),subject:store.subjects[0].id})}}setTab('grid')}}>{running?'타이머 열기':'집중 시작'}</button></div><div className="ring" style={{background:'conic-gradient(var(--accent) '+Math.min(rate,100)+'%,#38343e 0)'}}><b>{goal?rate+"%":"—"}</b></div></section><DayActivity store={store} day={today}/></div>}
 {(tab==='today'||tab==='plan')&&<div className={tab==='today'?'pair':''}><Planner sessions={rawStore.sessions} key={tab+plannerKey} data={planner} save={savePlan} subjects={courses} day={tab==='today'?dayKey():day} today={tab==='today'} focus={startPlan} running={!!running}/>{tab==='today'&&<section className="glass plan-panel"><h2>과목별 목표</h2>{!goal&&<p className="empty">과목별 시간을 정하면 여기에 진행률이 표시돼요.</p>}<GoalSummary data={planner} store={store} day={dayKey()}/><button onClick={()=>setTab('plan')}>계획 관리</button></section>}</div>}
 {tab==='today'&&<section className="glass activity-card"><h2>오늘과 다음 일정</h2><AgendaSummary cal={cal} now={now} plans={planner.plans.filter(p=>!planner.calendarLinks?.some(l=>l.plan===p.id))}/></section>}
 {(tab==='plan'||tab==='today')&&<StudyAgenda cal={cal} subjects={store.subjects}/>} {(tab==='plan'||tab==='account')&&<CalendarPanel cal={cal} day={day} range={calRange} setRange={setCalRange} planner={planner} save={savePlan} subjects={store.subjects}/>}
 {tab==='stats'&&<section className="glass plan-panel"><h2>선택한 날의 목표 달성률</h2>{!goal&&<p className="muted">과목별 목표를 정하면 달성률을 확인할 수 있어요.</p>}<GoalSummary data={planner} store={store} day={day}/></section>}
 {tab==='account'&&<section className="glass plan-panel"><h2>Ambient Mode 설정</h2><p className="muted">표시할 정보와 밝기를 선택하세요.</p><label>텍스트 밝기 {ambient.brightness}% <input type="range" min="5" max="100" value={ambient.brightness} onChange={e=>{const v={...ambient,brightness:Number(e.target.value)};writeLocal(plannerKey+'-ambient',v,user);setAmbient(v)}}/></label>{Object.entries(ambientItems).map(([id,label])=>{const key=id as keyof typeof ambientItems;return <label className="ambient-row" key={id}><input type="checkbox" checked={ambient.visible[key]} onChange={e=>{const v={...ambient,visible:{...ambient.visible,[key]:e.target.checked}};writeLocal(plannerKey+'-ambient',v,user);setAmbient(v)}}/>{label}</label>})}</section>}
 {tab==='grid'&&<div className="dashboard"><section className="glass grid-panel"><div className="panel-heading"><div><h2>하루의 기록</h2><p className="muted">한 칸 5분 · 클릭하거나 마우스로 드래그</p></div><span className="pill">24 HOURS</span></div><p>계획 {planner.plans.filter(p=>p.day===day).reduce((a,p)=>a+p.estimate,0)}분 · 기록 {daily}분</p><JumpToHour/><div className="grid-scroll"><div className="calendar-layer" aria-hidden="true"/><div className="minute-labels"><span>시</span>{Array.from({length:12},(_,i)=><span key={i}>{String(i*5).padStart(2,'0')}</span>)}</div><div className="timegrid" onPointerLeave={()=>{drag.current=false}}>{Array.from({length:24},(_,hour)=><div className="hour-row" key={hour}><span className="hour">{String(hour).padStart(2,'0')}</span>{Array.from({length:12},(_,minute)=>{const slot=hour*12+minute,id=store.cells[cellKey(day,slot)]?.subject,subject=store.subjects.find(s=>s.id===id);return <button key={slot} className="cell" style={{background:subject?.color||(planned.has(slot)?planned.get(slot)!.color+"4d":undefined)}} aria-label={`${hour}시 ${minute*5}분 ${subject?.name||'미기록'}`} aria-pressed={!!subject} onPointerDown={e=>{if(e.pointerType==='mouse'){e.preventDefault();drag.current=true;mark(slot);}}} onPointerEnter={()=>{if(drag.current)mark(slot)}} onClick={e=>{if(e.detail===0||!('PointerEvent'in window)||e.nativeEvent instanceof PointerEvent&&e.nativeEvent.pointerType!=='mouse')mark(slot)}}/>})}</div>)}</div></div><footer className="grid-footer"><span>나의 시간에 색을 입혀보세요</span><strong>{duration(daily)}</strong></footer></section>
 <div className="right-column"><section className="glass timer-panel"><p className="eyebrow">FOCUS TIMER</p><h2>{running?`${store.subjects.find(s=>s.id===running.subject)?.name} 집중 중`:'지금, 하나에 집중해요'}</h2><div className={`timer-ring ${running?'running':''}`}><span>{String(Math.floor(elapsed/3600)).padStart(2,'0')}:{String(Math.floor(elapsed/60)%60).padStart(2,'0')}:{String(elapsed%60).padStart(2,'0')}</span><small>{running?'집중하고 있어요':'준비되었나요?'}</small></div><button className="primary wide" onClick={toggleTimer}>{running?'■ 종료하고 기록':'▶ 집중 시작'}</button><p className="tiny">종료한 집중 시간은 밀리초 단위로 보관합니다</p></section>
 <section className="glass subjects-panel"><h2>어떤 공부를 할까요?</h2><div className="subject-list">{courses.map(s=><button key={s.id} className={selected===s.id?'subject chosen':'subject'} onClick={()=>setSelected(s.id)}><i style={{background:s.color}}/>{s.name}<span>{duration(totals(store,day)[s.id]||0)}</span></button>)}<button className={selected===null?'subject chosen':'subject'} onClick={()=>setSelected(null)}>⌫ 지우개</button></div><form className="add-subject" onSubmit={e=>{e.preventDefault();if(!subjectName.trim())return;const id=crypto.randomUUID();setStore(s=>({...s,subjects:[...s.subjects,{id,name:subjectName.trim().slice(0,40),color:['#b45387','#0284c7','#7c3aed','#b45309'][s.subjects.length%4]}]}));setSelected(id);setSubjectName('');}}><input aria-label="새 과목 이름" placeholder="새 과목 이름" value={subjectName} maxLength={40} onChange={e=>setSubjectName(e.target.value)}/><button aria-label="과목 추가">＋</button></form></section></div></div>}
 {tab==='grid'&&<RecordList store={rawStore} day={day}/>} {tab==='stats'&&<section className="glass stats"><div className="panel-heading"><h2>학습 리포트</h2><select aria-label="통계 기간" value={period} onChange={e=>setPeriod(Number(e.target.value))}><option value={1}>하루</option><option value={7}>최근 7일</option><option value={30}>최근 30일</option></select></div><p className="muted">{dayKey(from)} ~ {day}</p>{!total&&<p className="empty">이 기간에는 학습 기록이 없어요.</p>}{total>0&&<div className="trend" aria-label="날짜별 학습 시간">{trend.map((v,i)=><i key={i} title={v+"분"} style={{height:Math.max(2,70*v/Math.max(1,...trend))}}/>)}</div>}<p>계획 완료 {ranged.filter(p=>p.done).length}/{ranged.length} · 문제집 진도 {ranged.reduce((a,p)=>a+p.progress,0)}/{ranged.reduce((a,p)=>a+p.target,0)}</p><div className="big-number">{duration(total)}</div><p>총 학습 시간 · {Object.keys(summary).length}개 과목</p>{store.subjects.map(s=><div className="stat-row" key={s.id}><div><span>{s.name}</span><strong>{duration(summary[s.id]||0)}</strong></div><div className="track"><div style={{width:`${total?(summary[s.id]||0)/total*100:0}%`,background:s.color}}/></div></div>)}</section>}
 <section style={{display:tab==='account'?undefined:'none'}} className="glass account"><GoogleAccount/>{user&&<p role="status">{status} <button onClick={()=>retry.current()}>다시 시도</button></p>}<hr/><h3>과목 관리</h3><ul>{courses.map(s=><li key={s.id}>{s.name} <button onClick={()=>{if(window.confirm(s.name+" 과목을 목록에서 삭제할까요? 기존 계획과 기록은 보존됩니다."))setStore(prev=>({...prev,subjects:prev.subjects.map(x=>x.id===s.id?{...x,archived:true}:x)}))}}>삭제</button></li>)}</ul><button onClick={()=>setTab("grid")}>과목 선택 및 추가</button><hr/>{tab==="account"&&<SpotifyPlayer/>}<small>StudyGrid 2.6</small><hr/><BackupPanel key={user||"guest"} current={()=>snapshot(rawStore,planner,ambient)} owner={user} running={!!running}/></section>
 {tab==='account'&&<DockSettings {...dockOptions}/>}<footer className="page-footer">© 2026 Hyunseung Yu. All rights reserved.</footer></section></main>
}
