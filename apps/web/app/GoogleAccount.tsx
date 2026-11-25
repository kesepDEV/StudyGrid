'use client';
import {useEffect,useState} from 'react';
import type {User} from '@supabase/supabase-js';
import {googleAuth} from '../lib/google-auth';
import {GoogleIdentityButton} from './GoogleIdentityButton';

const googleClientId=process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID;

export function GoogleAccount(){
 const [user,setUser]=useState<User|null>(null);
 const [busy,setBusy]=useState(Boolean(googleAuth));
 const [error,setError]=useState('');
 useEffect(()=>{
  setError(sessionStorage.getItem('studygrid-google-error')||'');
  sessionStorage.removeItem('studygrid-google-error');
  const subscription=googleAuth?.onAuthStateChange((_,session)=>{setUser(session?.user??null);setBusy(false);});
  return ()=>subscription?.data.subscription.unsubscribe();
 },[]);
 async function action(){
  if(!googleAuth)return;
  setBusy(true);setError('');
  try{
   if(user)localStorage.removeItem('studygrid-calendar-token');
   const result=user?await googleAuth.signOut({scope:'local'}):await googleAuth.signInWithOAuth({
    provider:'google',options:{redirectTo:location.origin+'/auth/callback',queryParams:{prompt:'select_account'}},
   });
   if(result.error)throw result.error;
  }catch{setError('계정 요청에 실패했어요. 다시 시도해 주세요.');}
  finally{setBusy(false);}
 }
 const picture=user?.user_metadata.avatar_url;
 return <><h2>계정</h2><p className="muted">학습 기록은 이 기기에 저장돼요.</p>
 {user&&<div>{typeof picture==='string'&&picture.startsWith('https://')&&
 <img src={picture} width={40} height={40} alt="" referrerPolicy="no-referrer" style={{borderRadius:'50%'}}/>}
 <p>{user.user_metadata.full_name||user.email}</p><p>{user.email}</p></div>}
 {googleClientId&&googleAuth&&!user&&!busy
  ? <><GoogleIdentityButton clientId={googleClientId}/><button onClick={()=>void action()}>다른 방법으로 Google 로그인</button></>
  : <button className="primary" disabled={busy||!googleAuth} onClick={()=>void action()}>{busy?'계정 확인 중…':user?'로그아웃':'Google로 로그인'}</button>}
 {error&&<p role="alert">{error}</p>}{!googleAuth&&<p>Google 로그인 설정이 필요해요.</p>}</>;
}
