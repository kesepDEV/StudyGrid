'use client';
import {useEffect} from 'react';
import {finishGoogleLogin} from '../../../lib/google-auth';

let callback:Promise<void>|undefined;
export default function Callback(){
 useEffect(()=>{
  callback??=finishGoogleLogin(new URL(window.location.href));
  void callback.then(()=>location.replace('/?account=1'),error=>{
   sessionStorage.setItem('studygrid-google-error',error.message);
   location.replace('/?account=1');
  });
 },[]);
 return <main aria-live="polite">Google 로그인 확인 중…</main>;
}
