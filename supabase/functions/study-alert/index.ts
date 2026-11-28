// Pushes "공부를 시작했어요" to a child's guardians, once per focus session.
// Called by the study_start_alert trigger (supabase/migrations/20261128000500_study_alerts.sql) with
// {user_id, change_id}; the row is re-read here, so a forged call can only repeat a real, recent start.
import {createClient} from 'npm:@supabase/supabase-js@2';
import {send} from '../_shared/fcm.ts';

const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});
const reply=(status:number,body:unknown)=>new Response(JSON.stringify(body),{status,headers:{'Content-Type':'application/json'}});
const FRESH=10*60_000;

Deno.serve(async req=>{
 if(req.method!=='POST')return reply(405,{error:'method'});
 const {user_id,change_id}=await req.json().catch(()=>({})) as {user_id?:string;change_id?:string};
 if(!user_id||!change_id)return reply(400,{error:'row'});
 const {data:row}=await admin.from('studygrid_changes').select('kind,entity_id,payload').eq('user_id',user_id).eq('change_id',change_id).maybeSingle();
 const p=row?.payload as {state?:string;key?:string;start?:number;subject?:string}|undefined;
 if(row?.kind!=='workbook'||row.entity_id!=='focus-presence'||p?.state!=='running'||!p.key)return reply(200,{skip:'not a start'});
 if(!p.start||Date.now()-p.start>FRESH)return reply(200,{skip:'stale'});
 const {data:links}=await admin.from('guardian_links').select('guardian_id,child_name').eq('child_id',user_id);
 if(!links?.length)return reply(200,{skip:'no guardians'});
 // A session can be announced again (reconnects, another device); only its first announcement alerts.
 const {data:fresh}=await admin.from('study_alerts').upsert({user_id,session_key:p.key},{onConflict:'user_id,session_key',ignoreDuplicates:true}).select();
 if(!fresh?.length)return reply(200,{skip:'already sent'});
 let subject='';
 if(p.subject){
  const {data:s}=await admin.from('studygrid_changes').select('payload').eq('user_id',user_id).eq('kind','subject').eq('entity_id',p.subject).order('modified_at',{ascending:false}).limit(1).maybeSingle();
  subject=String((s?.payload as {name?:string}|null)?.name||'');
 }
 let sent=0;
 for(const l of links){
  const name=l.child_name||'자녀';
  sent+=(await send(admin,l.guardian_id,{type:'study',title:`${name} 공부 시작`,body:subject?`${subject} 공부를 시작했어요`:'공부를 시작했어요'}).catch(()=>({sent:0}))).sent;
 }
 await admin.from('study_alerts').delete().lt('created_at',new Date(Date.now()-7*864e5).toISOString());
 return reply(200,{sent});
});
