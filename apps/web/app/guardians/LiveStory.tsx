'use client';
import {useEffect,useRef,useState} from 'react';

/**
 * Scroll-driven LIVE story for /guardians. The section is tall; the phone stays pinned while scrolling walks
 * through: the child gets a request -> accepts -> the guardian sees a short, silent video -> "확인했어요".
 * The person in the video is an original illustration, animated with CSS.
 */
const steps=[
 {k:'요청',t:'보호자가 요청하면',d:'아이 휴대폰에 알림과 함께 요청 화면이 떠요.'},
 {k:'수락',t:'아이가 수락할 때만',d:'거절하거나 “잠시만요”를 눌러도 돼요. 수락 전엔 아무것도 보이지 않아요.'},
 {k:'LIVE',t:'영상만, 잠깐.',d:'소리도 녹화도 없어요. 확인했으면 “확인했어요”로 끝내요.'},
];

export function LiveStory(){
 const ref=useRef<HTMLElement>(null),[p,setP]=useState(0),[sec,setSec]=useState(0);
 useEffect(()=>{
  const el=ref.current;if(!el)return;
  if(matchMedia('(prefers-reduced-motion: reduce)').matches){setP(.75);return}
  let raf=0;
  const read=()=>{raf=0;const r=el.getBoundingClientRect(),span=r.height-innerHeight;setP(Math.min(1,Math.max(0,-r.top/Math.max(1,span))))};
  const on=()=>{if(!raf)raf=requestAnimationFrame(read)};
  read();addEventListener('scroll',on,{passive:true});addEventListener('resize',on);
  return()=>{removeEventListener('scroll',on);removeEventListener('resize',on);cancelAnimationFrame(raf)};
 },[]);
 const stage=p<.3?0:p<.52?1:p<.86?2:3;
 // The LIVE timer only runs while the video is showing.
 useEffect(()=>{if(stage<2){setSec(0);return}const t=setInterval(()=>setSec(s=>s+1),1000);return()=>clearInterval(t)},[stage]);
 const active=Math.min(stage,2);
 return <section ref={ref} className="gd-story" aria-label="LIVE 진행 과정">
  <div className="gd-story-pin">
   <div className="gd-story-text">
    <p className="gd-eyebrow">LIVE</p>
    <h2>No mic. No record.<br/><em>Only yes.</em></h2>
    <ol className="gd-story-steps">
     {steps.map((s,i)=><li key={s.k} className={i===active?'on':i<active?'done':''}><span>{i+1}</span><div><b>{s.t}</b><p>{s.d}</p></div></li>)}
    </ol>
   </div>
   <figure className="gd-phone gd-story-phone" data-stage={stage} aria-label="LIVE 화면 예시">
    <div className="gd-phone-screen">
     <div className="gd-story-home">
      <p className="gd-app-cap">오늘</p><p className="gd-app-title">수학 집중 중</p>
      <div className="gd-story-ring"><b>42:18</b><small>수학</small></div>
     </div>
     <div className="gd-story-req">
      <div className="gd-sheet">
       <span className="gd-avatar">엄</span>
       <p className="gd-sheet-t">엄마님이 LIVE를 요청했어요</p>
       <p className="gd-sheet-s">영상만 · 소리 없음 · 녹화 안 함</p>
       <div className="gd-answers"><span><i className="no">✕</i>거절</span><span><i className="wait">✋</i>잠시만요</span><span><i className="yes">●</i>수락</span></div>
      </div>
     </div>
     <div className="gd-story-video">
      <Studying/>
      <div className="gd-live-top"><span className="gd-live-chip"><i/>LIVE <b>{String(Math.floor(sec/60)).padStart(1,'0')}:{String(sec%60).padStart(2,'0')}</b></span><span className="gd-live-soft">🔇 소리 없음</span></div>
      <div className="gd-live-bottom">
       <p><b>지민</b> · 수학 집중 42분째</p>
       <span className="gd-live-ok">{stage===3?'✓ 확인했어요 · 지민에게 전달됐어요':'확인했어요'}</span>
      </div>
     </div>
    </div>
   </figure>
  </div>
 </section>;
}

/** Original illustration: a student at a desk at night, seen from a phone propped on the desk. */
function Studying(){
 return <svg className="gd-scene" viewBox="0 0 300 600" preserveAspectRatio="xMidYMid slice" aria-hidden>
  <defs>
   <linearGradient id="wall" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#221a3a"/><stop offset="1" stopColor="#120e20"/></linearGradient>
   <radialGradient id="lamp" cx=".85" cy=".28" r=".75"><stop offset="0" stopColor="#FFD59A" stopOpacity=".55"/><stop offset=".45" stopColor="#FFB86B" stopOpacity=".12"/><stop offset="1" stopColor="#FFB86B" stopOpacity="0"/></radialGradient>
   <linearGradient id="hood" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#7C5CE6"/><stop offset="1" stopColor="#4B32A8"/></linearGradient>
   <linearGradient id="desk" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#5a4636"/><stop offset="1" stopColor="#3a2c22"/></linearGradient>
  </defs>
  <rect width="300" height="600" fill="url(#wall)"/>
  {/* shelf and window */}
  <rect x="18" y="96" width="92" height="6" rx="3" fill="#3a3058"/>
  <rect x="24" y="58" width="12" height="38" rx="2" fill="#F472B6" opacity=".7"/><rect x="38" y="64" width="10" height="32" rx="2" fill="#60A5FA" opacity=".7"/><rect x="50" y="54" width="14" height="42" rx="2" fill="#FBBF24" opacity=".6"/><rect x="66" y="70" width="22" height="26" rx="3" fill="#4ADE80" opacity=".45"/>
  <rect x="196" y="40" width="80" height="96" rx="8" fill="#0c0a18" stroke="#3a3058" strokeWidth="3"/><circle cx="252" cy="66" r="9" fill="#F5F5F7" opacity=".85"/><circle className="gd-star" cx="214" cy="104" r="1.6" fill="#fff"/><circle className="gd-star b" cx="232" cy="58" r="1.2" fill="#fff"/>
  {/* body */}
  <path d="M40 600 C 44 470, 90 410, 150 404 C 210 410, 256 470, 260 600 Z" fill="url(#hood)"/>
  <path d="M122 410 Q150 444 178 410" fill="none" stroke="#3b2690" strokeWidth="5" strokeLinecap="round"/>
  <line x1="138" y1="428" x2="134" y2="470" stroke="#E9E3FF" strokeWidth="3" strokeLinecap="round"/><line x1="162" y1="428" x2="166" y2="470" stroke="#E9E3FF" strokeWidth="3" strokeLinecap="round"/>
  <rect x="136" y="370" width="28" height="44" rx="12" fill="#E8B996"/>
  {/* head: tilts slowly, eyes look down at the book and blink */}
  <g className="gd-head">
   <ellipse cx="96" cy="318" rx="11" ry="15" fill="#F0C29E"/><ellipse cx="204" cy="318" rx="11" ry="15" fill="#F0C29E"/>
   <ellipse cx="150" cy="310" rx="58" ry="68" fill="#F6CDA9"/>
   <path d="M90 300 C 84 228, 130 214, 156 222 C 196 218, 220 252, 210 304 C 200 278, 176 262, 150 268 C 124 262, 104 276, 90 300 Z" fill="#2A2140"/>
   <path d="M112 270 C 126 286, 148 284, 160 266 C 168 284, 190 288, 204 276" fill="none" stroke="#2A2140" strokeWidth="14" strokeLinecap="round"/>
   <path d="M118 300 q12 -6 24 0" fill="none" stroke="#2A2140" strokeWidth="4" strokeLinecap="round"/><path d="M158 300 q12 -6 24 0" fill="none" stroke="#2A2140" strokeWidth="4" strokeLinecap="round"/>
   <g className="gd-eyes"><path d="M120 322 q10 7 20 0" fill="none" stroke="#2A2140" strokeWidth="4" strokeLinecap="round"/><path d="M160 322 q10 7 20 0" fill="none" stroke="#2A2140" strokeWidth="4" strokeLinecap="round"/></g>
   <ellipse cx="118" cy="342" rx="10" ry="6" fill="#F59E9E" opacity=".45"/><ellipse cx="182" cy="342" rx="10" ry="6" fill="#F59E9E" opacity=".45"/>
   <path d="M142 356 q8 4 16 0" fill="none" stroke="#B5674F" strokeWidth="3.5" strokeLinecap="round"/>
  </g>
  {/* desk, book, mug */}
  <rect x="0" y="500" width="300" height="100" fill="url(#desk)"/><rect x="0" y="500" width="300" height="4" fill="#7a6250"/>
  <path d="M66 512 L150 520 L150 590 L58 584 Z" fill="#EDE7F6"/><path d="M150 520 L236 512 L244 584 L150 590 Z" fill="#F7F3FF"/>
  <g stroke="#B9AEDB" strokeWidth="2" opacity=".8"><line x1="78" y1="532" x2="138" y2="537"/><line x1="76" y1="546" x2="138" y2="551"/><line x1="74" y1="560" x2="120" y2="564"/><line x1="162" y1="537" x2="224" y2="532"/><line x1="162" y1="551" x2="226" y2="546"/></g>
  <g className="gd-pen"><circle cx="196" cy="562" r="15" fill="#F0C29E"/><line x1="190" y1="566" x2="214" y2="536" stroke="#FBBF24" strokeWidth="5" strokeLinecap="round"/></g>
  <circle cx="98" cy="568" r="15" fill="#F0C29E"/>
  <rect x="250" y="520" width="34" height="40" rx="6" fill="#E9E3FF"/><path d="M284 530 q14 0 14 12 t-14 12" fill="none" stroke="#E9E3FF" strokeWidth="5"/>
  <path className="gd-steam" d="M262 512 q-6 -12 0 -22 t0 -22" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" opacity=".5"/>
  <path className="gd-steam b" d="M274 512 q6 -12 0 -22 t0 -22" fill="none" stroke="#fff" strokeWidth="3" strokeLinecap="round" opacity=".4"/>
  <rect width="300" height="600" fill="url(#lamp)"/>
 </svg>;
}
