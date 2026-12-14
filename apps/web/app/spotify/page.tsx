'use client';
import {useEffect,useRef,useState} from 'react';
import {finishSpotify} from '../../lib/spotify';
export default function SpotifyCallback(){
 const [back,setBack]=useState('');
 const [error,setError]=useState('');
 const attempt=useRef<Promise<void>|null>(null);
 const native=useRef(false);
 useEffect(()=>{
  if(native.current)return;
  let live=true;
  if(!attempt.current){
   const query=new URLSearchParams(location.search);
   history.replaceState(null,'',location.pathname);
   const state=query.get('state')||'';
   // The Android and iPad apps start Spotify sign-in with their own state prefix; hand the code back to them.
   const app=/^sg(android|ios)-[a-f0-9]{64}$/.exec(state);
   if(app){
    native.current=true;
    const uri=(app[1]==='ios'?'studygrid':'app.studygrid')+'://spotify-callback?'+new URLSearchParams({state,code:query.get('code')||''});
    setBack(uri);location.assign(uri);return
   }
   attempt.current=finishSpotify(query);
  }
  attempt.current.then(()=>{if(live)location.replace('/#connections')},e=>{if(live)setError(e.message)});
  return()=>{live=false};
 },[]);
 return <main><h1>Spotify 연결</h1><p role="status">{error||'계정을 확인하고 있어요.'}</p>{back&&<a href={back}>StudyGrid 앱으로 돌아가기</a>}{error&&<a href="/#connections">설정으로 돌아가기</a>}</main>;
}
