'use client';
import {useEffect,useState} from 'react';
import {createPortal} from 'react-dom';
import {GoogleAccount} from './GoogleAccount';
import {SpotifyPlayer} from './SpotifyPlayer';
import {GuardianSettings,PushRow} from './Guardian';
import type {useGuardian} from './Guardian';

/**
 * First-run tutorial: pick 학생 or 보호자, then the setup steps for that role (same flow as Android Onboarding.kt).
 * Progress is kept in localStorage because Google and Spotify sign-in leave the page and come back.
 */
const KEY='studygrid-onboarding';
type Saved={done?:boolean;role?:'student'|'parent';index?:number};
const read=():Saved=>{try{return JSON.parse(localStorage.getItem(KEY)||'{}')}catch{return {}}};
const write=(v:Saved)=>{try{localStorage.setItem(KEY,JSON.stringify(v))}catch{}};
export const onboarded=()=>!!read().done;

type Step='welcome'|'sync'|'spotify'|'student-done'|'parent-sync'|'invite'|'alerts'|'parent-done';
const flows:Record<'student'|'parent',Step[]>={student:['welcome','sync','spotify','student-done'],parent:['parent-sync','invite','alerts','parent-done']};

export function Onboarding({user,g,close}:{user:string|null;g:ReturnType<typeof useGuardian>;close:()=>void}){
 const [role,setRole]=useState<Saved['role']>(),[index,setIndex]=useState(0);
 useEffect(()=>{const s=read();if(s.role){setRole(s.role);setIndex(s.index||0)}},[]);
 useEffect(()=>{write({role,index})},[role,index]);
 const finish=()=>{write({done:true,role});close()};
 const steps=role?flows[role]:[];
 const step=steps[index];
 const last=index===steps.length-1;
 // Portaled to <body> so it sits above the dock and sidebar, which live in their own stacking contexts.
 return createPortal(<div className="onb" role="dialog" aria-modal="true" aria-label="StudyGrid 시작하기">
  <div className="onb-top">
   {role&&<div className="onb-dots" aria-hidden>{steps.map((_,i)=><i key={i} className={i===index?'on':i<index?'done':''}/>)}</div>}
   <button className="text onb-skip" onClick={finish}>건너뛰기</button>
  </div>
  <div className="onb-body" key={(role||'')+index}>
   {!role&&<>
    <p className="onb-kicker">StudyGrid</p>
    <h1>누가 사용하나요?</h1>
    <p className="onb-lede">고른 쪽에 맞춰 꼭 필요한 설정만 안내해 드릴게요.</p>
    <button className="onb-role" onClick={()=>{setRole('student');setIndex(0)}}><span className="onb-icon">🎒</span><span><b>학생</b><small>공부 시간을 기록하고 집중해요</small></span><span aria-hidden>›</span></button>
    <button className="onb-role" onClick={()=>{setRole('parent');setIndex(0)}}><span className="onb-icon">👨‍👩‍👧</span><span><b>보호자</b><small>자녀의 공부를 함께 확인해요</small></span><span aria-hidden>›</span></button>
   </>}
   {step==='welcome'&&<Page icon="👋" title="StudyGrid에 온 걸 환영해요" body={'공부한 시간을 5분 칸으로 칠하고, 집중 타이머로 오늘을 쌓아가요.\n시작하기 전에 두 가지만 연결해 둘게요.'}>
    <Tip icon="▦" title="하루의 기록" body="5분 한 칸씩, 공부한 과목 색으로 칠해져요."/>
    <Tip icon="◉" title="집중 타이머" body="화면 아래 버튼으로 시작해요."/>
    <Tip icon="☾" title="Ambient Mode" body="책상 위에 세워두는 시계 화면이에요."/>
   </Page>}
   {(step==='sync'||step==='parent-sync')&&<Page icon="🔐" title="Google 계정으로 로그인" body={step==='parent-sync'?'자녀와 연결하려면 로그인이 필요해요. 자녀가 쓰는 계정과 다른, 보호자 본인 계정으로 로그인해 주세요.':'로그인하면 휴대폰·태블릿·PC 어디서든 같은 기록을 이어서 볼 수 있어요. 기기를 바꿔도 그대로예요.'}>
    <div className="glass account onb-card"><GoogleAccount/></div>
    {user&&<Done text="로그인했어요"/>}
   </Page>}
   {step==='spotify'&&<Page icon="🎧" title="Spotify 연결" body="공부하면서 듣는 음악을 StudyGrid 안에서 바로 넘기고 멈출 수 있어요. 지금 안 해도 설정 › 연결에서 언제든 연결할 수 있어요.">
    <div className="glass account onb-card"><SpotifyPlayer/></div>
   </Page>}
   {step==='student-done'&&<Page icon="🚀" title="준비 끝!" body={'집중 버튼을 눌러 오늘 첫 집중을 시작해 보세요.\n보호자와 연결하려면 설정 › 보호자에서 코드를 입력하거나 QR을 찍으면 돼요.'}/>}
   {step==='invite'&&<Page icon="👨‍👩‍👧" title="자녀 추가하기" body={'① 아래에서 ‘자녀 추가’를 누르면 QR과 6자리 코드가 나와요.\n② 자녀 휴대폰 StudyGrid에서 설정 › 보호자 › QR 찍기.\n③ 자녀가 공유 내용을 확인하고 ‘연결하기’를 누르면 끝.\n코드는 10분 동안 한 번만 쓸 수 있어요.'}>
    <div className="onb-embed"><GuardianSettings user={user} g={g} initialCode={null} inviteOnly/></div>
    {g.children.length>0&&<Done text="자녀와 연결됐어요 · 이 계정은 부모 모드로 바뀌어요"/>}
   </Page>}
   {step==='alerts'&&<Page icon="🔔" title="알림 켜기" body="자녀가 LIVE에 응답하면 바로 알 수 있어요. 웹앱은 따로 업데이트할 필요 없이 열 때마다 최신 버전이에요.">
    <div className="onb-embed"><PushRow/></div>
   </Page>}
   {step==='parent-done'&&<Page icon="✅" title="준비 끝!" body="자녀가 공부를 시작하면 홈에서 바로 보여요. ‘LIVE로 확인’은 자녀가 수락할 때만 영상으로 열려요."/>}
  </div>
  {role&&<div className="onb-nav">
   <button className="glass-button" onClick={()=>index>0?setIndex(index-1):setRole(undefined)}>이전</button>
   <button className="tinted" onClick={()=>last?finish():setIndex(index+1)}>{last?'시작하기':'다음'}</button>
  </div>}
 </div>,document.body);
}

function Page({icon,title,body,children}:{icon:string;title:string;body:string;children?:React.ReactNode}){
 return <><span className="onb-icon big" aria-hidden>{icon}</span><h1>{title}</h1><p className="onb-lede">{body}</p>{children&&<div className="onb-content">{children}</div>}</>;
}
function Tip({icon,title,body}:{icon:string;title:string;body:string}){
 return <div className="onb-tip"><span aria-hidden>{icon}</span><div><b>{title}</b><small>{body}</small></div></div>;
}
function Done({text}:{text:string}){return <p className="onb-done"><i aria-hidden>✓</i>{text}</p>}
