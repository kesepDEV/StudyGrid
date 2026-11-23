import {googleAuth} from './google-auth';
import {collect,reconcile,type Journal,type Change} from '../../../shared/sync';
import type {Data} from '../../../shared/backup';
export async function exchangeChanges(owner:string,read:()=>Data,apply:(d:Data)=>void,active:()=>boolean){
 const session=(await googleAuth?.getSession())?.data.session;
 if(!active()||session?.user.id!==owner)return;
 const key='studygrid-journal-'+owner;
 const data=read();
 const journal=collect(data,JSON.parse(localStorage.getItem(key)||'{}') as Journal,()=>crypto.randomUUID());
 localStorage.setItem(key,JSON.stringify(journal));
 const url=process.env.NEXT_PUBLIC_SUPABASE_URL+'/rest/v1/studygrid_changes';
 const headers={apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+session.access_token,'Content-Type':'application/json',Prefer:'resolution=ignore-duplicates,return=minimal'};
 async function request(query:string,body?:Change[]){
  const r=await fetch(url+query,{headers,method:body?'POST':'GET',body:body?JSON.stringify(body):undefined,cache:'no-store'});
  if(!r.ok)throw Error('Supabase '+r.status);
  return body?[]:await r.json() as Change[];
 }
 const pending=journal.pending||[];
 for(let n=0;n<pending.length;n+=100)await request('?on_conflict=user_id,change_id',pending.slice(n,n+100));
 const events:Change[]=[];
 for(;;){const page=await request('?select=*&order=change_id&limit=500&user_id=eq.'+owner+(events.length?'&change_id=gt.'+events[events.length-1].change_id:''));events.push(...page);if(page.length<500)break}
 if(!active()||JSON.stringify(data)!==JSON.stringify(read()))return;
 const merged=reconcile(data,events);
 if(JSON.stringify(journal.base)!==JSON.stringify(merged.journal.base))apply(merged.data);
 localStorage.setItem(key,JSON.stringify(merged.journal));
}
