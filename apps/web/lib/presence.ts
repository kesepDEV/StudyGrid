import {googleAuth} from './google-auth';

/**
 * Which device is focusing right now, shared through the existing studygrid_changes table.
 * Rows use kind "workbook" (allowed by the table, ignored by shared/sync.js), so they never
 * enter the synced study data. Each start or stop appends one row; the newest row wins.
 */
export type Presence={state:'running'|'idle';key:string;subject?:string;plan?:string|null;start?:number;device:string;at:number};
const entity='focus-presence';

export function deviceId(){
 let id=localStorage.getItem('studygrid-device-id');
 if(!id){id=crypto.randomUUID();localStorage.setItem('studygrid-device-id',id)}
 return id;
}
async function token(owner:string){
 const s=(await googleAuth?.getSession())?.data.session;
 return s?.user.id===owner?s.access_token:null;
}
const endpoint=()=>process.env.NEXT_PUBLIC_SUPABASE_URL+'/rest/v1/studygrid_changes';
const headers=(access:string)=>({apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+access,'Content-Type':'application/json'});

export async function announce(owner:string,p:Omit<Presence,'device'|'at'>){
 const access=await token(owner);if(!access)return false;
 const payload={...p,device:deviceId(),at:Date.now()};
 const r=await fetch(endpoint(),{method:'POST',cache:'no-store',headers:{...headers(access),Prefer:'return=minimal'},
  body:JSON.stringify([{change_id:crypto.randomUUID(),kind:'workbook',entity_id:entity,parent_ids:[],modified_at:new Date().toISOString(),deleted:false,payload}])});
 return r.ok;
}
export async function latest(owner:string):Promise<Presence|null|undefined>{
 const access=await token(owner);if(!access)return undefined;
 const r=await fetch(endpoint()+`?select=payload&user_id=eq.${owner}&kind=eq.workbook&entity_id=eq.${entity}&order=modified_at.desc&limit=1`,{headers:headers(access),cache:'no-store'});
 if(!r.ok)throw Error('Supabase '+r.status);
 const rows=await r.json() as {payload:Presence}[];
 return rows[0]?.payload??null;
}

/** What this device should do given the newest presence row. Pure so it can be tested. */
export function decide(p:Presence|null,run:{key:string;start:number}|null,me:string):{stopAt?:number;announce?:'running'|'idle';remote:Presence|null}{
 const otherRunning=p?.state==='running'&&p.device!==me;
 if(run){
  if(otherRunning)return (p!.start??0)>=run.start?{stopAt:p!.start,remote:p}:{announce:'running',remote:null};
  const mine=p?.state==='running'&&p.device===me&&p.key===run.key;
  return mine?{remote:null}:{announce:'running',remote:null};
 }
 if(otherRunning)return {remote:p};
 if(p?.state==='running'&&p.device===me)return {announce:'idle',remote:null};
 return {remote:null};
}
