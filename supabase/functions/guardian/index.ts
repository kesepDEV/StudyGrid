// Guardian (parent) linking for StudyGrid.
// POST {action:'invite'}         guardian: new one-time 6-digit code, valid 10 minutes
// POST {action:'preview',code}   child: who is asking, before accepting
// POST {action:'accept',code}    child: creates the guardian link
// Links are listed and removed through the REST API (RLS lets either side read or delete).
import {createClient} from 'npm:@supabase/supabase-js@2';

const allowed=new Set(['https://stdgrid.vercel.app','http://localhost:3000']);
const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});

function reply(req:Request,status:number,body:unknown){
 const origin=req.headers.get('origin')||'';
 return new Response(body===null?null:JSON.stringify(body),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store',Vary:'Origin',
  ...(allowed.has(origin)||origin.endsWith('-hsdylanyu.vercel.app')?{'Access-Control-Allow-Origin':origin}:{}),
  'Access-Control-Allow-Headers':'authorization, apikey, content-type','Access-Control-Allow-Methods':'POST, OPTIONS'}});
}
const nameOf=(u:{email?:string;user_metadata?:Record<string,unknown>})=>String(u.user_metadata?.full_name||u.user_metadata?.name||u.email||'');
const code6=()=>String(crypto.getRandomValues(new Uint32Array(1))[0]%1_000_000).padStart(6,'0');

Deno.serve(async req=>{
 if(req.method==='OPTIONS')return reply(req,204,null);
 if(req.method!=='POST')return reply(req,405,{error:'method'});
 const {data:{user}}=await admin.auth.getUser((req.headers.get('authorization')||'').replace(/^Bearer\s+/i,''));
 if(!user)return reply(req,401,{error:'signin'});
 const body=await req.json().catch(()=>({})) as {action?:string;code?:string};
 const invites=admin.from('guardian_invites');
 await invites.delete().lt('expires_at',new Date().toISOString());

 if(body.action==='invite'){
  await invites.delete().eq('guardian_id',user.id);
  for(let tries=0;tries<5;tries++){
   const code=code6(),expires_at=new Date(Date.now()+10*60_000).toISOString();
   const {error}=await invites.insert({code,guardian_id:user.id,guardian_name:nameOf(user),expires_at});
   if(!error)return reply(req,200,{code,expires_at});
  }
  return reply(req,500,{error:'invite'});
 }

 // A 6-digit code must not be guessable by trying many: at most 10 tries per account per 10 minutes.
 const since=new Date(Date.now()-10*60_000).toISOString();
 const {count}=await admin.from('guardian_attempts').select('user_id',{count:'exact',head:true}).eq('user_id',user.id).gt('at',since);
 if((count||0)>=10)return reply(req,429,{error:'too-many'});
 await admin.from('guardian_attempts').insert({user_id:user.id});
 await admin.from('guardian_attempts').delete().lt('at',new Date(Date.now()-864e5).toISOString());
 const code=String(body.code||'').replace(/\D/g,'');
 const {data:invite}=await invites.select('*').eq('code',code).maybeSingle();
 if(!invite)return reply(req,404,{error:'expired'});
 if(invite.guardian_id===user.id)return reply(req,400,{error:'self'});
 const {data:g}=await admin.auth.admin.getUserById(invite.guardian_id);
 // Masked so a guessed code reveals little: mo***@gmail.com
 const email=(g?.user?.email||'').replace(/^(.{2})[^@]*/,'$1***');
 const guardian={name:invite.guardian_name,email};
 if(body.action==='preview')return reply(req,200,{guardian});
 if(body.action==='accept'){
  const {error}=await admin.from('guardian_links').upsert({guardian_id:invite.guardian_id,child_id:user.id,guardian_name:invite.guardian_name,child_name:nameOf(user)});
  if(error)return reply(req,500,{error:'link'});
  await invites.delete().eq('code',code);
  return reply(req,200,{guardian});
 }
 return reply(req,400,{error:'action'});
});
