export type Subject = {id:string;name:string;color:string;archived?:boolean};
export type Cell = {day:string;slot:number;subject:string|null;updatedAt:number;portions?:Record<string,number>};
export type Store = {subjects:Subject[];sessions?:import("../../../shared/backup").Session[];cells:Record<string,Cell>};
export type Running = {start:number;subject:string;planId?:string};
export const defaults:Subject[] = [{id:'math',name:'수학',color:'#6366f1'},{id:'english',name:'영어',color:'#0d9488'},{id:'korean',name:'국어',color:'#db7c30'}];
export const emptyStore=():Store=>({subjects:defaults.map(s=>({...s})),cells:{}});
export const dayKey=(date=new Date())=>`${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`;
export const cellKey=(day:string,slot:number)=>`${day}:${slot}`;
export function paint(store:Store,day:string,slots:number[],subject:string|null,now=Date.now()):Store {
 const cells={...store.cells};
 for(const slot of slots) {if(!Number.isInteger(slot)||slot<0||slot>287) throw new Error('Invalid slot'); cells[cellKey(day,slot)]={day,slot,subject,updatedAt:now};}
 return {...store,cells};
}
export function merge(local:Store,remote:Store):Store {
 const cells={...local.cells};
 for(const [key,value] of Object.entries(remote.cells)) if(!cells[key]||value.updatedAt>=cells[key].updatedAt) cells[key]=value;
 return {subjects:[...new Map([...remote.subjects,...local.subjects].map(s=>[s.id,s])).values()],cells};
}
// Record completed five-minute intervals only. A partial interval is shown but never rounded up.
export function stopTimer(store:Store,running:Running,end=Date.now()):Store {
 let result=store; const start=Math.floor(running.start/300000)*300000;
 const blocks=Math.floor(Math.max(0,end-running.start)/300000);
 for(let i=0;i<blocks;i++){const d=new Date(start+i*300000);result=paint(result,dayKey(d),[d.getHours()*12+Math.floor(d.getMinutes()/5)],running.subject,end);}
 return result;
}
export function totals(store:Store,from:string,to=from) { const result:Record<string,number>={};for(const c of Object.values(store.cells)) if(c.subject&&c.day>=from&&c.day<=to){if(c.portions){for(const [id,ms] of Object.entries(c.portions))result[id]=(result[id]||0)+ms/60000}else result[c.subject]=(result[c.subject]||0)+5}return result; }
/** Adds the part of a running session that falls on `day` (local), so today's totals grow while focusing. */
export function withRunning(base:Record<string,number>,day:string,running:{start:number;subject?:string|null}|null,now:number){
 if(!running?.subject)return base;
 const from=new Date(day+'T00:00:00').getTime(),to=from+864e5;
 const ms=Math.min(now,to)-Math.max(running.start,from);
 return ms>0?{...base,[running.subject]:(base[running.subject]||0)+ms/60000}:base;
}
export const duration=(minutes:number)=>`${Math.floor(minutes/60)}시간 ${Math.floor(minutes)%60}분`;
