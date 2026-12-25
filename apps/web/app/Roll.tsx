'use client';
import {useRef} from 'react';

/** 바뀐 숫자만 이전 숫자와 겹쳐 천천히 바꾼다 (ambient.css의 .amb-roll). */
export function Roll({text,quick}:{text:string;quick?:boolean}){
 const last=useRef(text),prev=useRef(text);
 if(last.current!==text){prev.current=last.current;last.current=text}
 const old=prev.current;
 return <>{[...text].map((c,i)=>{const was=old.length===text.length?old[i]:undefined;
  return /\d/.test(c)&&was!==undefined&&was!==c?<span className={quick?'amb-roll quick':'amb-roll'} key={i+':'+c}><span className="amb-roll-old" aria-hidden>{was}</span><span className="amb-roll-new">{c}</span></span>:<span key={i}>{c}</span>;})}</>;
}
