import {googleAuth} from './google-auth';
import {reconcile,type Change} from '../../../shared/sync';
import type {Data} from '../../../shared/backup';
import type {Presence} from './presence';

/** A guardian (parent) ↔ child link. Either side can read or remove it; only the guardian Edge Function creates it. */
export type Link={guardian_id:string;child_id:string;guardian_name:string;child_name:string;created_at:string};
export type Guardian={name:string;email:string};

const base=()=>process.env.NEXT_PUBLIC_SUPABASE_URL!;
async function session(){return (await googleAuth?.getSession())?.data.session??null}
async function headers(){
 const s=await session();if(!s)throw Error('signin');
 return {apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+s.access_token,'Content-Type':'application/json'};
}
async function call<T>(body:object):Promise<T>{
 const r=await fetch(base()+'/functions/v1/guardian',{method:'POST',cache:'no-store',headers:await headers(),body:JSON.stringify(body)});
 const j=await r.json().catch(()=>({error:'response'}));
 if(!r.ok)throw Error(j.error||String(r.status));
 return j as T;
}
export const invite=()=>call<{code:string;expires_at:string}>({action:'invite'});
export const preview=(code:string)=>call<{guardian:Guardian}>({action:'preview',code});
export const accept=(code:string)=>call<{guardian:Guardian}>({action:'accept',code});
/** Link a QR encodes; scanning it with any camera opens the app with the code filled in. */
export const inviteUrl=(code:string)=>(typeof location==='undefined'?'https://stdgrid.vercel.app':location.origin)+'/?guardian='+code;
export const codeFrom=(text:string)=>{const m=/guardian=(\d{6})/.exec(text)||/^\s*(\d{3})\s?(\d{3})\s*$/.exec(text);return m?(m[2]?m[1]+m[2]:m[1]):null};

export async function links():Promise<Link[]>{
 const r=await fetch(base()+'/rest/v1/guardian_links?select=*&order=created_at',{headers:await headers(),cache:'no-store'});
 if(!r.ok)throw Error('Supabase '+r.status);
 return r.json();
}
export async function unlink(l:Pick<Link,'guardian_id'|'child_id'>){
 const r=await fetch(base()+`/rest/v1/guardian_links?guardian_id=eq.${l.guardian_id}&child_id=eq.${l.child_id}`,{method:'DELETE',headers:await headers()});
 if(!r.ok)throw Error('Supabase '+r.status);
}

const empty:Data={subjects:[],plans:[],goals:{},sessions:[],manualRecords:[],calendarLinks:[],settings:{} as Data['settings']};
/** Read-only copy of a linked child's data, rebuilt from their change log (RLS allows guardians to read). */
export async function childData(child:string):Promise<{data:Data;presence:Presence|null}>{
 const h=await headers(),url=base()+'/rest/v1/studygrid_changes';
 const events:Change[]=[];
 for(;;){
  const r=await fetch(url+'?select=*&order=change_id&limit=1000&user_id=eq.'+child+(events.length?'&change_id=gt.'+events[events.length-1].change_id:''),{headers:h,cache:'no-store'});
  if(!r.ok)throw Error('Supabase '+r.status);
  const page=await r.json() as Change[];events.push(...page);if(page.length<1000)break;
 }
 const presence=events.filter(e=>e.kind==='workbook'&&e.entity_id==='focus-presence').sort((a,b)=>Date.parse(b.modified_at)-Date.parse(a.modified_at))[0]?.payload as Presence|undefined;
 return {data:reconcile(empty,events).data as Data,presence:presence??null};
}
