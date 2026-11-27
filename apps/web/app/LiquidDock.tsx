'use client';
import {useLayoutEffect,useRef} from 'react';
import {attachDock} from './dock-engine';
import type {defaultOpt} from './DockSettings';
import {Icon} from './views';
const studyTabs=[['today','오늘'],['plan','계획'],['grid','기록'],['stats','분석'],['account','설정']];
export function LiquidDock({tab,choose,options,tabs=studyTabs}:{options:typeof defaultOpt;tab:string;choose:(key:string)=>void;tabs?:string[][]}){
 const nav=useRef<HTMLElement>(null),controller=useRef<ReturnType<typeof attachDock>|null>(null);
 const current=useRef({tab,choose});
 useLayoutEffect(()=>{current.current={tab,choose}},[tab,choose]);
 useLayoutEffect(()=>{
  const dock=attachDock(nav.current!,tabs.findIndex(t=>t[0]===current.current.tab),i=>current.current.choose(tabs[i][0]));
  controller.current=dock;return ()=>{dock.destroy();controller.current=null}
 },[]);
 useLayoutEffect(()=>controller.current?.setTab(tabs.findIndex(t=>t[0]===tab)),[tab]);
 useLayoutEffect(()=>controller.current?.configure(options),[options]);
 return <nav className="dock" ref={nav} aria-label="메인 메뉴">
 <svg width="0" height="0" aria-hidden="true"><defs id="svgdefs"/></svg>
 <div className="dock-shadow"/><div className="dock-glass"/><div className="edge"/><div className="gloss"/>
 <div className="tabs"><div className="lens" inert aria-hidden="true"><div className="lens-clone"/><div className="lens-tint"/><div className="lens-rim"/><div className="edge"/></div>
 {tabs.map(([key,label],i)=><button type="button" key={key} className="tab" data-i={i} aria-current={tab===key?'page':undefined}><span aria-hidden="true"><Icon name={key} size={22}/></span>{label}</button>)}</div></nav>
}
