'use client';
import {useEffect,useRef,useState} from 'react';
import {dayKey,type Subject} from '../lib/model';

const local=(ms:number)=>{const d=new Date(ms),p=(n:number)=>String(n).padStart(2,'0');return `${dayKey(d)}T${p(d.getHours())}:${p(d.getMinutes())}`};
const long=(ms:number)=>{const m=Math.round(ms/60000),h=Math.floor(m/60);return h?`${h}시간${m%60?` ${m%60}분`:''}`:`${m}분`};
function useSheet(close:()=>void){
 const ref=useRef<HTMLDialogElement>(null);
 useEffect(()=>{const d=ref.current;if(d&&!d.open)d.showModal()},[]);
 return {ref,onCancel:(e:{preventDefault:()=>void})=>{e.preventDefault();close()}};
}

/** Cuts a session that ran on after the studying stopped: a forgotten timer before it is saved, or a saved record. */
export function EndTimeSheet({title,subject,start,end,save,all,close}:{title:string;subject:string;start:number;end:number;save:(end:number)=>void;all?:()=>void;close:()=>void}){
 const sheet=useSheet(close),[value,setValue]=useState(()=>local(end));
 const picked=new Date(value).getTime(),chosen=value===local(end)?end:picked,ok=Number.isFinite(chosen)&&chosen>start&&chosen<=end;
 const quick=[1,2,3].filter(h=>start+h*3600000<end);
 return <dialog {...sheet} aria-label={title}><form className="plan-form" onSubmit={e=>{e.preventDefault();if(ok)save(chosen)}}>
  <h2>{title}</h2>
  <small>{subject} · {new Date(start).toLocaleString('ko-KR',{month:'long',day:'numeric',hour:'2-digit',minute:'2-digit',hour12:false})}에 시작 · {long(end-start)} 지남</small>
  <label>실제로 끝난 시각<input type="datetime-local" required min={local(start)} max={local(end)} value={value} onChange={e=>setValue(e.target.value)}/></label>
  {quick.length>0&&<div className="quick-ends">{quick.map(h=><button type="button" key={h} className="chip" onClick={()=>setValue(local(start+h*3600000+59999))}>{h}시간만</button>)}</div>}
  <small role="status">{ok?`${new Date(chosen).toLocaleTimeString('ko-KR',{hour:'2-digit',minute:'2-digit',hour12:false})}까지 ${long(chosen-start)}으로 남겨요`:'시작한 뒤, 지금보다 앞선 시각을 골라 주세요'}</small>
  <div className="sheet-actions"><button type="button" className="glass-button" onClick={all||close}>{all?'전부 기록':'취소'}</button><button className="tinted" disabled={!ok}>이 시각까지만</button></div>
 </form></dialog>;
}

export const palette=['#A78BFA','#8B5CF6','#6366F1','#3B82F6','#38BDF8','#22D3EE','#2DD4BF','#34D399','#4ADE80','#A3E635','#FACC15','#FBBF24','#FB923C','#FB7185','#F87171','#F472B6','#E879F9','#C084FC','#94A3B8','#D4D4D8'];
/** Rename and recolour a subject; removing one only hides it, so its plans and records keep their name and colour. */
export function SubjectSheet({subject,save,remove,close}:{subject:Subject;save:(s:Subject)=>void;remove?:()=>void;close:()=>void}){
 const sheet=useSheet(close),[name,setName]=useState(subject.name),[color,setColor]=useState(subject.color);
 return <dialog {...sheet} aria-label="과목 편집"><form className="plan-form" onSubmit={e=>{e.preventDefault();if(name.trim())save({...subject,name:name.trim(),color})}}>
  <h2>과목 편집</h2>
  <label>과목 이름<input required maxLength={40} value={name} onChange={e=>setName(e.target.value)}/></label>
  <div className="swatches" role="group" aria-label="과목 색상">{palette.map(c=><button type="button" key={c} aria-label={'색상 '+c} aria-pressed={c.toLowerCase()===color.toLowerCase()} style={{background:c}} onClick={()=>setColor(c)}/>)}</div>
  <label className="swatch-custom">직접 고르기<input type="color" value={/^#[0-9a-f]{6}$/i.test(color)?color:'#a78bfa'} onChange={e=>setColor(e.target.value)}/></label>
  {remove&&<button type="button" className="text danger" onClick={()=>{if(window.confirm(subject.name+' 과목을 목록에서 뺄까요? 계획과 기록은 그대로 남고, 설정에서 되돌릴 수 있어요.'))remove()}}>목록에서 빼기</button>}
  <div className="sheet-actions"><button type="button" className="glass-button" onClick={close}>취소</button><button className="tinted" disabled={!name.trim()}>저장</button></div>
 </form></dialog>;
}
