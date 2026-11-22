'use client';
import Script from 'next/script';
import {useEffect,useRef,useState} from 'react';
import {createGoogleNonce,googleAuth} from '../lib/google-auth';

type GoogleIdentity = {
 initialize(config:{client_id:string;nonce:string;ux_mode:'popup';use_fedcm_for_button:true;callback:(result:{credential?:string;state?:string})=>void}):void;
 renderButton(container:HTMLElement,options:{theme:'filled_black';size:'large';locale:string;state:string;click_listener:()=>void}):void;
};

let initialization:Promise<{identity:GoogleIdentity;raw:string}>|undefined;
let receiver:{state:string;accept:(credential?:string)=>void}|undefined;
let challengeUsed=false;

function initialize(clientId:string){
 initialization??=createGoogleNonce().then(({raw,hashed})=>{
  const identity=(window as Window & {google?:{accounts?:{id:GoogleIdentity}}}).google?.accounts?.id;
  if(!identity)throw new Error('GIS unavailable');
  identity.initialize({client_id:clientId,nonce:hashed,ux_mode:'popup',use_fedcm_for_button:true,callback:result=>{
   const current=receiver;
   if(!challengeUsed&&current&&result.state===current.state){
    challengeUsed=true;
    current.accept(result.credential);
   }
  }});
  return {identity,raw};
 });
 return initialization;
}

function restart(){
 const url=new URL(location.href);
 url.searchParams.set('account','1');
 location.replace(url);
}

export function GoogleIdentityButton({clientId}:{clientId:string}){
 const container=useRef<HTMLDivElement>(null);
 const [loaded,setLoaded]=useState(false);
 const [busy,setBusy]=useState(false);
 const [error,setError]=useState('');
 const [hint,setHint]=useState(false);
 useEffect(()=>{
  const auth=googleAuth, element=container.current;
  if(!loaded||!auth||!element)return;
  let active=true, consumed=false;
  let hintTimer:ReturnType<typeof setTimeout>|undefined;
  const state=crypto.randomUUID();
  void initialize(clientId).then(({identity,raw})=>{
   if(!active)return;
   if(challengeUsed){setError('Google 로그인을 새로 시작해 주세요.');return;}
   receiver={state,accept:credential=>{
    if(!active||consumed)return;
    consumed=true;
    clearTimeout(hintTimer);setHint(false);
    setBusy(true);setError('');
    void (async()=>{
     try{
      if(!credential)throw new Error('Missing credential');
      const {error}=await auth.signInWithIdToken({provider:'google',token:credential,nonce:raw});
      if(error)throw error;
     }catch{
      if(active)setError('Google 로그인에 실패했어요. 다시 시도해 주세요.');
     }finally{if(active)setBusy(false);}
    })();
   }};
   identity.renderButton(element,{theme:'filled_black',size:'large',locale:'ko',state,click_listener:()=>{
    clearTimeout(hintTimer);setHint(false);
    hintTimer=setTimeout(()=>{if(active&&!consumed)setHint(true);},4000);
   }});
  }).catch(()=>{if(active)setError('Google 로그인 버튼을 불러오지 못했어요.');});
  return ()=>{active=false;if(receiver?.state===state)receiver=undefined;clearTimeout(hintTimer);element.replaceChildren();};
 },[loaded,clientId]);
 return <>
  <Script src="https://accounts.google.com/gsi/client" onReady={()=>setLoaded(true)}
   onError={()=>setError('Google 로그인 버튼을 불러오지 못했어요.')}/>
  <div ref={container} data-no-lens hidden={busy||Boolean(error)}/>
  {busy&&<p role="status">Google 계정 확인 중…</p>}
  {hint&&<p role="status">계정 선택 창이 열리지 않았다면 이 사이트의 팝업을 허용하거나 아래의 다른 방법을 사용해 주세요.</p>}
  {error&&<p role="alert">{error}</p>}
  {(hint||error)&&<button onClick={restart}>새로 시도</button>}
 </>;
}
