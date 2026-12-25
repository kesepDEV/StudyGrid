import {googleAuth} from './google-auth';
import {parsePlans,type ParsedPlan} from '../../../shared/plan-rules.js';
import {dayKey} from './model';

export type {ParsedPlan};

/**
 * Reads one line into plans. The rules run here first (offline, no account); only when they can't tell the
 * subject and the user is signed in, the plan-parse function asks the free AI model. Any failure keeps the rules' result.
 */
export async function readPlans(text:string,subjects:{id:string;name:string}[],day?:string,now=new Date()):Promise<{items:ParsedPlan[];via:'rule'|'ai'}>{
 const today=dayKey(now),minutes=now.getHours()*60+now.getMinutes();
 const rules=parsePlans(text,{today,day,now:minutes,subjects});
 if(rules.complete)return {items:rules.items,via:'rule'};
 try{
  const s=(await googleAuth?.getSession())?.data.session;
  if(!s)return {items:rules.items,via:'rule'};
  const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/functions/v1/plan-parse',{method:'POST',cache:'no-store',signal:AbortSignal.timeout(20000),
   headers:{apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+s.access_token,'Content-Type':'application/json'},
   body:JSON.stringify({text,today,day,now:minutes,subjects:subjects.map(({id,name})=>({id,name}))})});
  const j=await r.json() as {items?:ParsedPlan[];via?:'rule'|'ai'};
  if(r.ok&&Array.isArray(j.items)&&j.items.length)return {items:j.items,via:j.via==='ai'?'ai':'rule'};
 }catch{}
 return {items:rules.items,via:'rule'};
}
