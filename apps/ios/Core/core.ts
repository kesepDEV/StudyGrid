// The iPad app runs the same data logic as the web app inside JavaScriptCore, so syncing,
// projecting sessions onto the grid and totals never drift between platforms.
// Built by scripts/build-core.sh into StudyGrid/core.js (an IIFE exposing globalThis.SG).
import {collect,reconcile} from '../../../shared/sync.js';
import {project} from '../../web/lib/backup';
import {totals,withRunning,dayKey,cellKey} from '../../web/lib/model';

const uuid=()=>(globalThis as unknown as {nativeUUID:()=>string}).nativeUUID();

/** Same derived store the web builds with project(); cells keyed "day:slot". */
function view(data:any){
 const cells=Object.fromEntries((data.manualRecords||[]).map((c:any)=>[cellKey(c.day,c.slot),c]));
 return project({subjects:data.subjects||[],cells,sessions:data.sessions||[]});
}

(globalThis as any).SG={
 collect:(data:string,journal:string)=>JSON.stringify(collect(JSON.parse(data),JSON.parse(journal),uuid)),
 reconcile:(data:string,events:string)=>JSON.stringify(reconcile(JSON.parse(data),JSON.parse(events))),
 same:(a:string,b:string)=>{const c=(v:any):any=>Array.isArray(v)?v.map(c):v&&typeof v==='object'?Object.fromEntries(Object.keys(v).sort().map(k=>[k,c(v[k])])):v;return JSON.stringify(c(JSON.parse(a)))===JSON.stringify(c(JSON.parse(b)))},
 /** Cells of one day as [slot, subject|null, portions|null] for drawing. */
 dayCells:(data:string,day:string)=>{const s=view(JSON.parse(data));const out:any[]=[];for(const c of Object.values(s.cells) as any[])if(c.day===day)out.push([c.slot,c.subject,c.portions||null]);return JSON.stringify(out)},
 /** Minutes per subject between two days (inclusive), plus the running session when given. */
 totals:(data:string,from:string,to:string,running:string)=>{const s=view(JSON.parse(data));let t=totals(s,from,to);const r=JSON.parse(running);if(r&&from<=dayKey()&&dayKey()<=to)t=withRunning(t,dayKey(),r,Date.now());return JSON.stringify(t)},
 /** Minutes per day for a list of days (for week bars). */
 perDay:(data:string,days:string)=>{const s=view(JSON.parse(data));return JSON.stringify(JSON.parse(days).map((d:string)=>Object.values(totals(s,d)).reduce((a:number,b:number)=>a+b,0)))},
};
