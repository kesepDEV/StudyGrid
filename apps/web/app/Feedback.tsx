'use client';
import {useState} from 'react';
import {googleAuth} from '../lib/google-auth';

/** Testers' notes go to the feedback table (insert-only; nobody can read them back through the app). */
export function FeedbackPanel({version}:{version:string}){
 const [text,setText]=useState(''),[state,setState]=useState<'idle'|'sending'|'sent'|'error'>('idle');
 async function send(){
  if(!text.trim())return;setState('sending');
  try{
   const s=(await googleAuth?.getSession())?.data.session,key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!;
   const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/rest/v1/feedback',{method:'POST',headers:{apikey:key,...(s?{Authorization:'Bearer '+s.access_token}:{}),'Content-Type':'application/json',Prefer:'return=minimal'},
    body:JSON.stringify({message:text.trim().slice(0,2000),platform:'web',version})});
   if(!r.ok)throw Error(String(r.status));setText('');setState('sent');
  }catch{setState('error')}
 }
 return <div className="glass account feedback">
  <p className="muted">불편한 점, 버그, 있었으면 하는 기능을 적어 주세요. 개발자에게 바로 전달돼요.</p>
  <textarea aria-label="의견" rows={4} maxLength={2000} value={text} onChange={e=>{setText(e.target.value);if(state!=='sending')setState('idle')}} placeholder="예: 계획 추가할 때 과목이 자꾸 틀려요"/>
  <button className="tinted" disabled={!text.trim()||state==='sending'} onClick={()=>void send()}>{state==='sending'?'보내는 중…':'의견 보내기'}</button>
  {state==='sent'&&<p role="status">고마워요! 잘 받았어요.</p>}
  {state==='error'&&<p role="status">보내지 못했어요. 인터넷 연결을 확인해 주세요.</p>}
 </div>;
}
