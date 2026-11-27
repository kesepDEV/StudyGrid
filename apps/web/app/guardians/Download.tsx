'use client';
import {useEffect,useRef,useState} from 'react';

/** The latest APK, as published by CI for silent updates (supabase/functions/app-release). */
const LATEST='https://qexmwbgaeoheojtwdqwc.supabase.co/storage/v1/object/public/app/latest.json';
type Latest={versionName:string;url:string;size:number;published_at:string};

export function Download({label='Android 앱 다운로드'}:{label?:string}){
 const [latest,setLatest]=useState<Latest|null>(null),[failed,setFailed]=useState(false);
 useEffect(()=>{
  fetch(LATEST+'?t='+Date.now(),{cache:'no-store'}).then(r=>r.ok?r.json():Promise.reject()).then(setLatest).catch(()=>setFailed(true));
 },[]);
 const mb=latest?(latest.size/1048576).toFixed(1)+'MB':'';
 const day=latest?new Date(latest.published_at).toLocaleDateString('ko-KR',{month:'long',day:'numeric'}):'';
 return <a className="gd-download" href={latest?.url||'#'} aria-disabled={!latest} download={latest?`StudyGrid-${latest.versionName}.apk`:undefined}
  onClick={e=>{if(!latest)e.preventDefault()}}>
  <span className="gd-download-main">{label}</span>
  <span className="gd-download-sub">{latest?`최신 버전 ${latest.versionName} · ${mb} · ${day} 업데이트`:failed?'잠시 후 다시 시도해 주세요':'최신 버전 확인 중…'}</span>
 </a>;
}

/** Fades each section in as it scrolls into view; content stays visible without JavaScript. */
export function Reveal({children,className=''}:{children:React.ReactNode;className?:string}){
 const ref=useRef<HTMLDivElement>(null),[shown,setShown]=useState(false);
 useEffect(()=>{
  const el=ref.current;if(!el||!('IntersectionObserver' in window)){setShown(true);return}
  const io=new IntersectionObserver(([e])=>{if(e.isIntersecting){setShown(true);io.disconnect()}},{threshold:.18});
  io.observe(el);return()=>io.disconnect();
 },[]);
 return <div ref={ref} className={`gd-reveal ${shown?'in':''} ${className}`}>{children}</div>;
}
