'use client';
import {useEffect,useState} from 'react';
import type {Track} from './spotify';

/** StudyGrid 미디어 도우미(StudyGridMedia.exe)가 이 PC에서 여는 주소. 127.0.0.1이라 다른 기기에서는 닿지 않는다. */
export const LOCAL_MEDIA='http://127.0.0.1:41721';
export const LOCAL_MEDIA_DOWNLOAD='https://github.com/kesepDEV/StudyGrid/raw/media-builds/StudyGridMedia.exe';
const KEY='studygrid.media.local',EVENT='studygrid-local-media';

export function localMediaEnabled(){try{return localStorage.getItem(KEY)==='1'}catch{return false}}
export function setLocalMediaEnabled(on:boolean){try{on?localStorage.setItem(KEY,'1'):localStorage.removeItem(KEY)}catch{}window.dispatchEvent(new Event(EVENT))}

export type LocalState={session:false}|{session:true;app:string;title:string;artist:string;album:string;playing:boolean;position:number;duration:number;observed:number;prev:boolean;next:boolean;art:number};
export type LocalCommand='previous'|'next'|'play'|'pause';

/** 도우미의 앱 ID(Spotify.exe, 308046B0AF4A39CB, Chrome 등)를 사람이 읽는 이름으로. */
export function appName(id:string){
 const s=id.toLowerCase();
 if(s.includes('spotify'))return 'Spotify';
 if(s.includes('melon'))return 'Melon';
 if(s.includes('genie'))return 'genie';
 if(s.includes('flo'))return 'FLO';
 if(s.includes('msedge')||s.includes('microsoftedge'))return 'Edge';
 if(s.includes('chrome'))return 'Chrome';
 if(s.includes('firefox')||s==='308046b0af4a39cb')return 'Firefox';
 if(s.includes('zunemusic')||s.includes('media player'))return '미디어 플레이어';
 const base=id.split(/[\\/!]/).pop()||id;return base.replace(/\.exe$/i,'')||'이 PC';
}

export function toTrack(d:LocalState):(Track&{app:string;prev:boolean;next:boolean})|null{
 if(!d.session||!(d.title||d.artist))return null;
 return {name:d.title||'제목 없음',artist:d.artist||d.album,art:d.art?LOCAL_MEDIA+'/art?v='+d.art:undefined,url:'',duration:Math.max(0,d.duration),position:Math.max(0,d.position),playing:d.playing,observed:d.observed||Date.now(),app:appName(d.app),prev:d.prev,next:d.next};
}

/**
 * 설정에서 켠 경우에만 도우미에 연결한다(켜지 않은 사람에게는 로컬 네트워크 권한 창이 뜨지 않게).
 * 도우미가 꺼져 있으면 30초에 한 번만 다시 시도하고, 연결되면 곡이 바뀔 때만 알림을 받는다.
 */
export function useLocalMedia(){
 const [on,setOn]=useState(false),[connected,setConnected]=useState(false),[state,setState]=useState<LocalState>({session:false});
 useEffect(()=>{const sync=()=>setOn(localMediaEnabled());sync();window.addEventListener(EVENT,sync);window.addEventListener('storage',sync);return()=>{window.removeEventListener(EVENT,sync);window.removeEventListener('storage',sync)}},[]);
 useEffect(()=>{
  if(!on){setConnected(false);setState({session:false});return}
  let live=true,source:EventSource|null=null,timer:ReturnType<typeof setTimeout>|undefined;
  const open=()=>{
   if(!live)return;source=new EventSource(LOCAL_MEDIA+'/events');
   source.onmessage=e=>{try{setState(JSON.parse(e.data));setConnected(true)}catch{}};
   source.onerror=()=>{source?.close();source=null;setConnected(false);setState({session:false});timer=setTimeout(open,30000)};
  };
  open();return()=>{live=false;source?.close();clearTimeout(timer)};
 },[on]);
 async function command(c:LocalCommand){
  const r=await fetch(LOCAL_MEDIA+'/'+c,{method:'POST'});
  if(!r.ok)throw new Error('이 앱은 지금 그 조작을 받지 않아요.');
 }
 return {on,connected,track:toTrack(state),command};
}
