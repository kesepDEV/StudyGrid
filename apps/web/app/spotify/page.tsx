'use client';
import {useEffect,useRef,useState} from 'react';
import {finishSpotify} from '../../lib/spotify';
export default function SpotifyCallback(){
 const [error,setError]=useState('');
 const attempt=useRef<Promise<void>|null>(null);
 useEffect(()=>{
  let live=true;
  if(!attempt.current){
   const query=new URLSearchParams(location.search);
   history.replaceState(null,'',location.pathname);
   attempt.current=finishSpotify(query);
  }
  attempt.current.then(()=>{if(live)location.replace('/#connections')},e=>{if(live)setError(e.message)});
  return()=>{live=false};
 },[]);
 return <main><h1>Spotify 연결</h1><p role="status">{error||'계정을 확인하고 있어요.'}</p>{error&&<a href="/#connections">설정으로 돌아가기</a>}</main>;
}
