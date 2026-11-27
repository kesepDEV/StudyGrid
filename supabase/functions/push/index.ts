// Push notifications for StudyGrid through Firebase Cloud Messaging (HTTP v1).
// POST {action:'register',token,platform}  this device receives pushes for the signed-in account
// POST {action:'unregister',token}
// POST {action:'test'}                     sends a test notification to the caller's own devices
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

Deno.serve(async req=>{
 if(req.method==='OPTIONS')return reply(req,204,null);
 const {data:{user}}=await admin.auth.getUser((req.headers.get('authorization')||'').replace(/^Bearer\s+/i,''));
 if(!user)return reply(req,401,{error:'signin'});
 const body=await req.json().catch(()=>({})) as {action?:string;token?:string;platform?:string};
 if(body.action==='register'&&body.token&&(body.platform==='android'||body.platform==='web')){
  const {error}=await admin.from('push_tokens').upsert({token:body.token,user_id:user.id,platform:body.platform,updated_at:new Date().toISOString()});
  return error?reply(req,500,{error:'store'}):reply(req,200,{ok:true});
 }
 if(body.action==='unregister'&&body.token){await admin.from('push_tokens').delete().eq('token',body.token).eq('user_id',user.id);return reply(req,200,{ok:true})}
 if(body.action==='test')return reply(req,200,await send(admin,user.id,{type:'test',title:'StudyGrid',body:'알림이 잘 와요'}).catch(e=>({sent:0,error:String(e)})));
 return reply(req,400,{error:'action'});
});
