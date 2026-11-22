'use client';
import Script from 'next/script';
import {useEffect,useRef,useState} from 'react';
import {createGoogleNonce,googleAuth} from '../lib/google-auth';

type GoogleIdentity = {
 initialize(config:{client_id:string;nonce:string;ux_mode:'popup';callback:(result:{credential?:string})=>void}):void;
 renderButton(container:HTMLElement,options:{theme:'filled_black';size:'large';locale:string}):void;
};

export function GoogleIdentityButton({clientId}:{clientId:string}){
 const container=useRef<HTMLDivElement>(null);
 const [loaded,setLoaded]=useState(false);
 const [attempt,retry]=useState(0);
 const [busy,setBusy]=useState(false);
 const [error,setError]=useState('');
 useEffect(()=>{
  const auth=googleAuth, element=container.current;
  if(!loaded||!auth||!element)return;
  let active=true, consumed=false;
  const identity=(window as Window & {google?:{accounts:{id:GoogleIdentity}}}).google?.accounts.id;
  void createGoogleNonce().then(({raw,hashed})=>{
   if(!active)return;
   if(!identity)throw new Error('GIS unavailable');
   identity.initialize({client_id:clientId,nonce:hashed,ux_mode:'popup',callback:({credential})=>{
    if(!active||consumed)return;
    consumed=true;
    setBusy(true);setError('');
    void (async()=>{
     try{
      if(!credential)throw new Error('Missing credential');
      const {error}=await auth.signInWithIdToken({provider:'google',token:credential,nonce:raw});
      if(error)throw error;
     }catch{
      if(active){setError('Google 로그인에 실패했어요. 다시 시도해 주세요.');retry(n=>n+1);}
     }finally{if(active)setBusy(false);}
    })();
   }});
   identity.renderButton(element,{theme:'filled_black',size:'large',locale:'ko'});
  }).catch(()=>{if(active)setError('Google 로그인 버튼을 불러오지 못했어요.');});
  return ()=>{active=false;element.replaceChildren();};
 },[loaded,clientId,attempt]);
 return <>
  <Script src="https://accounts.google.com/gsi/client" onReady={()=>setLoaded(true)}
   onError={()=>setError('Google 로그인 버튼을 불러오지 못했어요.')}/>
  <div ref={container} hidden={busy}/>
  {busy&&<p role="status">Google 계정 확인 중…</p>}
  {error&&<p role="alert">{error}</p>}
 </>;
}
