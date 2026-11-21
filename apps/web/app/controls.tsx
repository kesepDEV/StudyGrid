'use client';
import {useRef} from 'react';
export function TimePicker({onPick}:{onPick:(hour:number)=>void}){
 return <label className="time-picker">기록 위치 <input aria-label="기록할 시각" type="time" step="300" onChange={event=>{if(event.target.value)onPick(Number(event.target.value.slice(0,2)))}}/></label>
}
export function CalendarEventCard({label,title}:{label:string;title:string}){
 return <article className="event-card"><small>{label}</small><h2>{title}</h2></article>
}
export function JumpToHour(){const ref=useRef<HTMLDivElement>(null);return <div ref={ref}><TimePicker onPick={hour=>{const row=ref.current?.closest('section')?.querySelectorAll('.hour-row')[hour];row?.scrollIntoView({block:'center'});row?.querySelector('button')?.focus({preventScroll:true})}}/></div>}

