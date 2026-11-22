'use client';
import {useState,useEffect} from 'react';
export const defaultOpt={blur:14,mag:118,tint:7,stretch:true,press:true};
export function useDockOptions(){
 const [options,set]=useState(defaultOpt);
 useEffect(()=>{try{const saved=JSON.parse(localStorage.getItem('studygrid-dock')||'{}');set({...defaultOpt,...saved})}catch{}},[]);
 function update(value:typeof options){set(value);try{localStorage.setItem('studygrid-dock',JSON.stringify(value))}catch{}}
 return {options,update};
}
export function DockSettings({options,update}:ReturnType<typeof useDockOptions>){
 return <details className="glass account"><summary>내비게이션 유리 효과</summary>{([['blur','배경 블러',0,32],['mag','렌즈 확대',100,160],['tint','유리 밝기',0,25]] as const).map(([key,title,min,max])=><label className="ambient-row" key={key}>{title} {options[key]}{key==='blur'?'px':'%'}<input type="range" min={min} max={max} value={options[key]} onChange={e=>update({...options,[key]:Number(e.target.value)})}/></label>)}
 {([['stretch','이동할 때 늘어남'],['press','누를 때 확대']] as const).map(([key,title])=><label className="ambient-row" key={key}><input type="checkbox" checked={options[key]} onChange={e=>update({...options,[key]:e.target.checked})}/>{title}</label>)}</details>
}
