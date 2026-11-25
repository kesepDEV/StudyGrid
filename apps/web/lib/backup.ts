import {type Backup,type Data, type Session} from '../../../shared/backup';
import {dayKey,cellKey,type Store} from './model';
import type {PlannerData,AmbientSettings} from '../app/planner';

// After the first restore one localStorage write commits the entire replacement.
export function readLocal(key:string,owner:string|null){
 const raw=localStorage.getItem('studygrid-restored-'+(owner||'guest'));
 if(raw){const docs=JSON.parse(raw);if(key in docs)return JSON.stringify(docs[key])}
 return localStorage.getItem(key);
}
export function writeLocal(key:string,value:unknown,owner:string|null){
 const bucket='studygrid-restored-'+(owner||'guest'),raw=localStorage.getItem(bucket);
 if(raw){const docs=JSON.parse(raw);docs[key]=value;localStorage.setItem(bucket,JSON.stringify(docs))}
 else localStorage.setItem(key,JSON.stringify(value));
}
export function snapshot(store:Store,planner:PlannerData,settings:AmbientSettings):Backup{
 return {format:'studygrid-backup',schemaVersion:1,exportedAt:new Date().toISOString(),sourcePlatform:'web',data:{subjects:store.subjects,manualRecords:Object.values(store.cells),sessions:store.sessions||[],plans:planner.plans,goals:planner.goals,settings,calendarLinks:planner.calendarLinks||[]}}
}
export function commit(owner:string|null,data:Data){
 const id=owner||'guest',plan='studygrid-plan-v1-'+id;
 const store:Store={subjects:data.subjects,cells:Object.fromEntries(data.manualRecords.map(c=>[cellKey(c.day,c.slot),c])),sessions:data.sessions};
 localStorage.setItem('studygrid-restored-'+id,JSON.stringify({['studygrid-v1-'+id]:store,[plan]:{plans:data.plans,goals:data.goals,calendarLinks:data.calendarLinks},[plan+'-ambient']:data.settings}));
}
type Piece={s:Session;start:number;ms:number;until:number};
/** Splits overlapping sessions so each millisecond belongs to one session: where sessions overlap,
 * the one that started later wins (a newer session usually means an older timer was left running).
 * `until` keeps the original span end, which manual edits and erasures are compared against. */
export function exclusive(sessions:Session[]):Piece[]{
 const spans=sessions.flatMap(s=>s.spans.map(([start,ms])=>({s,start,end:start+ms}))).filter(x=>x.end>x.start).sort((a,b)=>a.start-b.start||(a.s.id<b.s.id?-1:a.s.id>b.s.id?1:0));
 const cuts=[...new Set(spans.flatMap(x=>[x.start,x.end]))].sort((a,b)=>a-b),out:Piece[]=[];
 let active:typeof spans=[],next=0;
 for(let i=0;i<cuts.length-1;i++){
  const a=cuts[i],b=cuts[i+1];
  while(next<spans.length&&spans[next].start<=a)active.push(spans[next++]);
  active=active.filter(x=>x.end>a);
  const win=active.at(-1);if(!win)continue;
  const last=out.at(-1);
  if(last&&last.s===win.s&&last.until===win.end&&last.start+last.ms===a)last.ms+=b-a;else out.push({s:win.s,start:a,ms:b-a,until:win.end});
 }
 return out;
}
export function project(store:Store):Store{
 if(!store.sessions?.length)return store;
 const cells={...store.cells},contributions=new Map<string,Record<string,number>>();
 const covered=new Map<string,number>();
 const spans=exclusive(store.sessions);
 for(const {s,start,ms,until} of spans){
  for(let t=start;t<start+ms;){const date=new Date(t),day=dayKey(date),slot=date.getHours()*12+Math.floor(date.getMinutes()/5),key=cellKey(day,slot),end=Math.min(start+ms,t+300000-(date.getMinutes()%5*60000+date.getSeconds()*1000+date.getMilliseconds()));
   const manual=store.cells[key];
   if(!manual||manual.updatedAt<until){
    const remaining=end-Math.max(t,covered.get(key)??t);if(remaining<=0){t=end;continue}covered.set(key,end);
    const shares=contributions.get(key)||{};shares[s.subject]=(shares[s.subject]||0)+remaining;contributions.set(key,shares);
    const portions={...shares};
    if(manual?.subject)portions[manual.subject]=(portions[manual.subject]||0)+Math.max(0,300000-Object.values(shares).reduce((a,b)=>a+b,0));
    const dominant=Object.keys(portions).reduce((a,b)=>portions[a]>=portions[b]?a:b);
    cells[key]={day,slot,subject:dominant,updatedAt:until,portions};
   }
   t=end;
  }
 }
 return {...store,cells};
}
