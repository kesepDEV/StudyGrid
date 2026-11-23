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
export function project(store:Store):Store{
 if(!store.sessions?.length)return store;
 const cells={...store.cells},contributions=new Map<string,Record<string,number>>();
 const covered=new Map<string,number>();
 const spans=store.sessions.flatMap(s=>s.spans.map(([start,ms])=>({s,start,ms}))).sort((a,b)=>a.start-b.start||(a.s.id<b.s.id?-1:a.s.id>b.s.id?1:0));
 for(const {s,start,ms} of spans){
  for(let t=start;t<start+ms;){const date=new Date(t),day=dayKey(date),slot=date.getHours()*12+Math.floor(date.getMinutes()/5),key=cellKey(day,slot),end=Math.min(start+ms,t+300000-(date.getMinutes()%5*60000+date.getSeconds()*1000+date.getMilliseconds()));
   const manual=store.cells[key];
   if(!manual||manual.updatedAt<start+ms){
    const remaining=end-Math.max(t,covered.get(key)??t);if(remaining<=0){t=end;continue}covered.set(key,end);
    const shares=contributions.get(key)||{};shares[s.subject]=(shares[s.subject]||0)+remaining;contributions.set(key,shares);
    const portions={...shares};
    if(manual?.subject)portions[manual.subject]=(portions[manual.subject]||0)+Math.max(0,300000-Object.values(shares).reduce((a,b)=>a+b,0));
    const dominant=Object.keys(portions).reduce((a,b)=>portions[a]>=portions[b]?a:b);
    cells[key]={day,slot,subject:dominant,updatedAt:start+ms,portions};
   }
   t=end;
  }
 }
 return {...store,cells};
}
