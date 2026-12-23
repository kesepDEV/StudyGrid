// LIVE requests between a guardian and a linked child.
// request {child}            guardian: ring the child (push); COOLDOWN sets a minimum gap (none now)
// respond {id,answer}        child: 'accept' | 'wait' (keeps the request up to 2 minutes) | 'decline'
// offer {id,sdp}             child: camera offer after accepting
// answer {id,sdp}            guardian: answer; the LIVE is on
// end {id,reason}            either side: 'confirmed' (guardian checked) or 'ended'
// ice {}                     either side: TURN servers (Cloudflare Realtime) when configured
import {createClient} from 'npm:@supabase/supabase-js@2';
import {send} from '../_shared/fcm.ts';

const allowed=new Set(['https://stdgrid.vercel.app','http://localhost:3000']);
const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});
function reply(req:Request,status:number,body:unknown){
 const origin=req.headers.get('origin')||'';
 return new Response(body===null?null:JSON.stringify(body),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store',Vary:'Origin',
  ...(allowed.has(origin)||origin.endsWith('-hsdylanyu.vercel.app')?{'Access-Control-Allow-Origin':origin}:{}),
  'Access-Control-Allow-Headers':'authorization, apikey, content-type','Access-Control-Allow-Methods':'POST, OPTIONS'}});
}
// No limit between requests: the student chose to allow a guardian to ask again at any time (COOLDOWN in ms).
const RING=60_000,WAIT=120_000,COOLDOWN=0;
type Row={id:string;guardian_id:string;child_id:string;guardian_name:string;state:string;created_at:string;wait_until:string|null};
/** Ringing or waiting requests that ran out of time are missed. */
function expired(r:Row,now=Date.now()){return r.state==='ringing'&&now-Date.parse(r.created_at)>RING||r.state==='wait'&&now>Date.parse(r.wait_until||'')}

Deno.serve(async req=>{
 if(req.method==='OPTIONS')return reply(req,204,null);
 const {data:{user}}=await admin.auth.getUser((req.headers.get('authorization')||'').replace(/^Bearer\s+/i,''));
 if(!user)return reply(req,401,{error:'signin'});
 const body=await req.json().catch(()=>({})) as {action?:string;child?:string;id?:string;answer?:string;sdp?:string;reason?:string};
 // A WebRTC description is a few KB; anything far larger is not one.
 if(typeof body.sdp==='string'&&body.sdp.length>20000)return reply(req,413,{error:'sdp'});
 const table=admin.from('live_requests'),stamp=()=>new Date().toISOString();
 // Short-lived Cloudflare TURN credentials so a LIVE also connects across different networks (phone data, school Wi-Fi).
 if(body.action==='ice'){
  // TURN relays are paid traffic: only accounts in a guardian link (either side) get credentials.
  const {count}=await admin.from('guardian_links').select('child_id',{count:'exact',head:true}).or(`guardian_id.eq.${user.id},child_id.eq.${user.id}`);
  if(!count)return reply(req,403,{error:'link'});
  const id=Deno.env.get('CF_TURN_KEY_ID'),token=Deno.env.get('CF_TURN_API_TOKEN');
  if(!id||!token)return reply(req,200,{iceServers:[]});
  const r=await fetch(`https://rtc.live.cloudflare.com/v1/turn/keys/${id}/credentials/generate-ice-servers`,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({ttl:3600})});
  if(!r.ok)return reply(req,200,{iceServers:[]});
  const j=await r.json() as {iceServers:{urls:string|string[];username?:string;credential?:string}[]};
  // Port 53 entries can stall browsers when ICE is not trickled.
  return reply(req,200,{iceServers:j.iceServers.map(s=>({...s,urls:([] as string[]).concat(s.urls).filter(u=>!/:53\b/.test(u))}))});
 }

 if(body.action==='request'){
  const {data:link}=await admin.from('guardian_links').select('guardian_name').eq('guardian_id',user.id).eq('child_id',body.child||'').maybeSingle();
  if(!link)return reply(req,403,{error:'link'});
  const {data:last}=await table.select('created_at').eq('guardian_id',user.id).eq('child_id',body.child!).order('created_at',{ascending:false}).limit(1).maybeSingle();
  if(COOLDOWN&&last&&Date.now()-Date.parse(last.created_at)<COOLDOWN)return reply(req,429,{error:'cooldown',next_at:new Date(Date.parse(last.created_at)+COOLDOWN).toISOString()});
  const {data:row,error}=await table.insert({guardian_id:user.id,child_id:body.child,guardian_name:link.guardian_name}).select().single();
  if(error)return reply(req,500,{error:'store'});
  const pushed=await send(admin,body.child!,{type:'live',live:row.id,title:'LIVE 요청',body:(link.guardian_name||'보호자')+'님이 LIVE를 요청했어요 · 영상만, 소리 없음'}).catch(()=>({sent:0}));
  return reply(req,200,{...row,pushed:pushed.sent});
 }

 const {data:row}=await table.select('*').eq('id',body.id||'').maybeSingle() as {data:Row|null};
 if(!row||![row.guardian_id,row.child_id].includes(user.id))return reply(req,404,{error:'live'});
 const child=user.id===row.child_id;
 if(expired(row)){await table.update({state:'missed',updated_at:stamp()}).eq('id',row.id);return reply(req,410,{error:'missed'})}

 if(body.action==='respond'&&child&&['ringing','wait'].includes(row.state)){
  const state=body.answer==='accept'?'accepted':body.answer==='wait'?'wait':'declined';
  const {data}=await table.update({state,updated_at:stamp(),...(state==='wait'?{wait_until:new Date(Date.now()+WAIT).toISOString()}:{})}).eq('id',row.id).select().single();
  return reply(req,200,data);
 }
 if(body.action==='offer'&&child&&row.state==='accepted'&&body.sdp){await table.update({offer:body.sdp,updated_at:stamp()}).eq('id',row.id);return reply(req,200,{ok:true})}
 if(body.action==='answer'&&!child&&row.state==='accepted'&&body.sdp){await table.update({answer:body.sdp,state:'live',updated_at:stamp()}).eq('id',row.id);return reply(req,200,{ok:true})}
 if(body.action==='end'){
  if(['declined','missed','ended'].includes(row.state))return reply(req,200,{ok:true});
  await table.update({state:'ended',ended_by:(child?'child':'guardian')+(body.reason==='confirmed'&&!child?':confirmed':''),updated_at:stamp(),offer:null,answer:null}).eq('id',row.id);
  return reply(req,200,{ok:true});
 }
 return reply(req,409,{error:'state',state:row.state});
});
