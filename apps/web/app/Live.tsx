'use client';
import {useEffect,useRef,useState} from 'react';
import {RING,WAIT,call,childConnect,expired,guardianConnect,host,pending,read,startCamera,type Live} from '../lib/live';

const mmss=(ms:number)=>{const s=Math.max(0,Math.floor(ms/1000));return Math.floor(s/60)+':'+String(s%60).padStart(2,'0')};
function useTick(ms=1000){const [now,setNow]=useState(Date.now());useEffect(()=>{const t=setInterval(()=>setNow(Date.now()),ms);return()=>clearInterval(t)},[ms]);return now}
const Muted=()=><span className="chip live-chip-soft"><svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true"><path d="M11 5 6 9H3v6h3l5 4z"/><path d="M22 9l-6 6M16 9l6 6"/></svg>소리 없음</span>;

/** Guardian side: rings the child, waits for the answer, then shows the child's camera until "확인했어요". */
export function LiveGuardian({child,name,status,close}:{child:string;name:string;status?:string;close:()=>void}){
 const [live,setLive]=useState<Live|null>(null),[problem,setProblem]=useState(''),[stream,setStream]=useState<MediaStream|null>(null),[since,setSince]=useState(0),[stalled,setStalled]=useState(false);
 const video=useRef<HTMLVideoElement>(null),pc=useRef<RTCPeerConnection|null>(null),alive=useRef(true),now=useTick();
 useEffect(()=>{
  alive.current=true;
  (async()=>{
   let row:Live;
   try{row=await call({action:'request',child})}catch(e){const d=(e as {detail?:{error?:string;next_at?:string}}).detail;
    setProblem(d?.error==='cooldown'?`LIVE 요청은 10분에 한 번이에요 · ${mmss(Date.parse(d.next_at!)-Date.now())} 후에 다시 요청할 수 있어요`:'요청하지 못했어요 · '+(e as Error).message);return}
   setLive(row);
   while(alive.current){
    const l=await read(row.id).catch(()=>null);if(!alive.current)return;
    if(l){setLive(expired(l)?{...l,state:'missed'}:l);
     if(l.state==='accepted'||l.state==='live'){if(!pc.current){pc.current=await guardianConnect(row.id,s=>{setStream(s);setSince(Date.now())},()=>alive.current)}}
     if(['declined','missed','ended'].includes(l.state)||expired(l))break;}
    await new Promise(r=>setTimeout(r,1000));
   }
  })();
  return()=>{alive.current=false;pc.current?.close()};
 },[child]);
 useEffect(()=>{if(video.current&&stream){video.current.srcObject=stream;void video.current.play().catch(()=>{})}},[stream]);
 // No picture 15 s after the child accepted usually means the networks could not meet directly.
 useEffect(()=>{if(live?.state==='live'&&!stream){const t=setTimeout(()=>setStalled(true),15000);return()=>clearTimeout(t)}},[live?.state,stream]);
 async function finish(reason:'confirmed'|'ended'){alive.current=false;if(live)await call({action:'end',id:live.id,reason}).catch(()=>{});pc.current?.close();close()}
 const state=live?.state;
 const elapsed=since?now-since:0;
 if(stream&&state!=='ended')return <div className="live-screen" role="dialog" aria-label={name+' LIVE'}>
  <video ref={video} playsInline muted autoPlay className="live-video"/>
  <div className="live-top"><span className="chip live-chip"><i/>LIVE <b>{mmss(elapsed)}</b></span><Muted/></div>
  <div className="live-bottom">
   {status&&<section className="glass live-status"><b>{name}</b><span>{status}</span></section>}
   <button className="live-confirm" onClick={()=>void finish('confirmed')}><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>확인했어요</button>
   <small>누르면 LIVE가 끝나고 {name}에게 &quot;확인했어요&quot;가 전달돼요</small>
  </div>
 </div>;
 const ringLeft=live?RING-(now-Date.parse(live.created_at)):RING,waitLeft=live?.wait_until?Date.parse(live.wait_until)-now:0;
 const text=problem?problem:!live?'요청을 보내는 중':state==='ringing'?`응답을 기다리는 중 · ${mmss(ringLeft)}`:state==='wait'?`잠시만 기다려 달래요 · 최대 ${mmss(waitLeft)}`:state==='accepted'||state==='live'?(stalled?'영상이 연결되지 않아요 · 서로 다른 네트워크라면 중계 서버가 필요해요':'수락했어요 · 영상 연결 중'):state==='declined'||state==='missed'?'지금은 받을 수 없어요':live?.ended_by?.startsWith('child')?`${name}이(가) LIVE를 종료했어요`:'LIVE가 끝났어요';
 const over=!!problem||['declined','missed','ended'].includes(state||'');
 return <div className="live-sheet-wrap" role="dialog" aria-label="LIVE 요청"><div className="focus-scrim" onClick={()=>over&&close()}/>
  <section className="glass live-sheet"><span className="avatar big">{name[0]||'자'}</span><h2>{over?'LIVE':'LIVE 요청'}</h2><p className="muted">{text}</p>
   {over?<button className="glass-button" onClick={close}>닫기</button>:<button className="glass-button" onClick={()=>void finish('ended')}>요청 취소</button>}
  </section></div>;
}

/** Child side: watches for requests (push or polling) and handles 거절 / 잠시만요 / 수락 and the LIVE itself. */
export function LiveInbox({user,enabled}:{user:string|null;enabled:boolean}){
 const [req,setReq]=useState<Live|null>(null),[active,setActive]=useState<Live|null>(null),[toast,setToast]=useState('');
 const now=useTick();
 useEffect(()=>{
  if(!user||!enabled)return;let live=true;
  const look=async()=>{if(document.hidden||active)return;const p=await pending(user).catch(()=>null);if(live)setReq(r=>p??(r&&!expired(r)&&r.state!=='ringing'?r:null))};
  void look();const t=setInterval(look,3000);
  const onMessage=(e:MessageEvent)=>{if(e.data?.push?.type==='live')void look()};
  navigator.serviceWorker?.addEventListener('message',onMessage);document.addEventListener('visibilitychange',look);
  return()=>{live=false;clearInterval(t);navigator.serviceWorker?.removeEventListener('message',onMessage);document.removeEventListener('visibilitychange',look)};
 },[user,enabled,active]);
 useEffect(()=>{if(!toast)return;const t=setTimeout(()=>setToast(''),4000);return()=>clearTimeout(t)},[toast]);
 async function respond(answer:'accept'|'wait'|'decline'){
  if(!req)return;
  try{const r=await call({action:'respond',id:req.id,answer});if(answer==='accept'){setActive(r);setReq(null)}else if(answer==='wait')setReq(r);else setReq(null)}
  catch{setReq(null);setToast('요청 시간이 지났어요')}
 }
 const name=req?.guardian_name||'보호자';
 return <>
  {toast&&<div className="live-toast glass" role="status">{toast}</div>}
  {active&&<LiveChild live={active} close={(msg)=>{setActive(null);if(msg)setToast(msg)}}/>}
  {req&&!active&&req.state==='ringing'&&<div className="live-sheet-wrap" role="alertdialog" aria-label="LIVE 요청"><div className="focus-scrim"/>
   <section className="glass live-sheet incoming"><span className="avatar big ring">{name[0]}</span><h2>{name}님이 LIVE를 요청했어요</h2><p className="muted">영상만 · 소리 없음 · 녹화 안 함</p>
    <div className="live-answers">
     <button onClick={()=>void respond('decline')} className="decline" aria-label="거절"><span>✕</span>거절</button>
     <button onClick={()=>void respond('wait')} className="wait" aria-label="잠시만요"><span>✋</span>잠시만요</button>
     <button onClick={()=>void respond('accept')} className="accept" aria-label="수락"><span>●</span>수락</button>
    </div><small className="muted">{mmss(RING-(now-Date.parse(req.created_at)))} 안에 응답이 없으면 자동으로 끝나요</small></section></div>}
  {req&&!active&&req.state==='wait'&&<div className="live-banner glass" role="status"><span>✋</span><span className="grow"><b>&quot;잠시만요&quot; 보냄</b><small>준비되면 눌러요 · {mmss(Date.parse(req.wait_until||'')-now)} 남음</small></span><button className="tinted" onClick={()=>void respond('accept')}>LIVE 시작</button></div>}
 </>;
}

/** The child's screen while the guardian is watching: own preview, LIVE timer and an end button. */
export function LiveChild({live,close}:{live:Live;close:(message?:string)=>void}){
 const video=useRef<HTMLVideoElement>(null),[since,setSince]=useState(0),[problem,setProblem]=useState(''),now=useTick();
 useEffect(()=>{
  let alive=true,stream:MediaStream|null=null,pc:RTCPeerConnection|null=null;
  (async()=>{
   try{stream=await startCamera()}catch{setProblem('카메라를 열 수 없어요');await call({action:'end',id:live.id}).catch(()=>{});return}
   if(video.current){video.current.srcObject=stream;void video.current.play().catch(()=>{})}
   pc=await childConnect(live.id,stream,()=>alive).catch(()=>null);if(pc)setSince(Date.now());
   while(alive){const l=await read(live.id).catch(()=>null);
    if(!l||l.state==='ended'){if(alive)close(l?.ended_by==='guardian:confirmed'?`${live.guardian_name||'보호자'}님이 확인했어요`:l?.ended_by?.startsWith('guardian')?'LIVE가 끝났어요':undefined);break}
    await new Promise(r=>setTimeout(r,1500))}
  })();
  return()=>{alive=false;pc?.close();stream?.getTracks().forEach(t=>t.stop())};
 },[live.id]);// eslint-disable-line react-hooks/exhaustive-deps
 return <div className="live-screen self" role="dialog" aria-label="LIVE 중">
  <video ref={video} playsInline muted autoPlay className="live-video mirror"/>
  <div className="live-top"><span className="chip live-chip"><i/>LIVE <b>{since?mmss(now-since):'연결 중'}</b></span><span className="chip live-chip-soft">소리 꺼짐</span></div>
  <div className="live-bottom"><p><b>{live.guardian_name||'보호자'}님이 보고 있어요</b></p><small>{problem||'내 화면은 이 미리보기 그대로 보여요'}</small>
   <button className="live-end" aria-label="LIVE 종료" onClick={async()=>{await call({action:'end',id:live.id}).catch(()=>{});close()}}><svg width="30" height="30" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3.5 14.2c4.6-4.3 12.4-4.3 17 0l-1.9 2.5c-.4.5-1.1.6-1.6.3l-2.2-1.4c-.4-.3-.6-.8-.5-1.3l.3-1.5a10 10 0 0 0-5.2 0l.3 1.5c.1.5-.1 1-.5 1.3L7 17c-.5.3-1.2.2-1.6-.3z"/></svg></button><small>종료</small></div>
 </div>;
}

/** Full-screen host page for the Android WebView: /live?role=guardian&child=…&name=… or /live?role=child&id=… */
export function LiveHostPage(){
 const [params,setParams]=useState<URLSearchParams|null>(null),[row,setRow]=useState<Live|null>(null);
 useEffect(()=>{setParams(new URLSearchParams(location.search))},[]);
 useEffect(()=>{const id=params?.get('id');if(params?.get('role')==='child'&&id)void read(id).then(setRow)},[params]);
 if(!params)return null;
 const done=()=>host()?.close();
 if(params.get('role')==='guardian')return <LiveGuardian child={params.get('child')||''} name={params.get('name')||'자녀'} status={params.get('status')||undefined} close={done}/>;
 return row?<LiveChild live={row} close={done}/>:<p className="muted center">LIVE를 불러오는 중</p>;
}
export {WAIT};
