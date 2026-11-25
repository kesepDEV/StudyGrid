// Keeps StudyGrid's Google Calendar connection alive without popups.
// POST {code}  -> exchanges a one-time GIS authorization code, stores the refresh token, returns an access token
// POST {}      -> returns a fresh access token from the stored refresh token
// DELETE       -> revokes and forgets the stored refresh token
// The caller must send the user's Supabase session in Authorization: Bearer <jwt>.
import {createClient} from 'npm:@supabase/supabase-js@2';

const allowed=new Set(['https://stdgrid.vercel.app','http://localhost:3000']);
// 'postmessage' is the GIS popup; the others are full-page redirects back to the app.
const redirects=new Set(['postmessage','https://stdgrid.vercel.app/','http://localhost:3000/']);
const url=Deno.env.get('SUPABASE_URL')!;
const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(url,secret,{auth:{persistSession:false,autoRefreshToken:false}});

function reply(req:Request,status:number,body:unknown){
 const origin=req.headers.get('origin')||'';
 return new Response(body===null?null:JSON.stringify(body),{status,headers:{
  'Content-Type':'application/json','Cache-Control':'no-store',Vary:'Origin',
  ...(allowed.has(origin)||origin.endsWith('-hsdylanyu.vercel.app')?{'Access-Control-Allow-Origin':origin}:{}),
  'Access-Control-Allow-Headers':'authorization, apikey, content-type','Access-Control-Allow-Methods':'POST, DELETE, OPTIONS'}});
}
async function google(params:Record<string,string>){
 const r=await fetch('https://oauth2.googleapis.com/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},
  body:new URLSearchParams({client_id:Deno.env.get('GOOGLE_CLIENT_ID')!,client_secret:Deno.env.get('GOOGLE_CLIENT_SECRET')!,...params})});
 return {ok:r.ok,data:await r.json() as {access_token?:string;expires_in?:number;scope?:string;refresh_token?:string;error?:string}};
}

Deno.serve(async req=>{
 if(req.method==='OPTIONS')return reply(req,204,null);
 if(!Deno.env.get('GOOGLE_CLIENT_ID')||!Deno.env.get('GOOGLE_CLIENT_SECRET'))return reply(req,503,{error:'unconfigured'});
 const jwt=(req.headers.get('authorization')||'').replace(/^Bearer\s+/i,'');
 const {data:{user}}=await admin.auth.getUser(jwt);
 if(!user)return reply(req,401,{error:'signin'});
 const table=admin.from('google_calendar_tokens');

 if(req.method==='DELETE'){
  const {data}=await table.select('refresh_token').eq('user_id',user.id).maybeSingle();
  if(data)await fetch('https://oauth2.googleapis.com/revoke?token='+encodeURIComponent(data.refresh_token),{method:'POST'}).catch(()=>{});
  await table.delete().eq('user_id',user.id);
  return reply(req,200,{ok:true});
 }
 if(req.method!=='POST')return reply(req,405,{error:'method'});
 const body=await req.json().catch(()=>({})) as {code?:string;redirect_uri?:string};
 const redirect=body.redirect_uri||'postmessage';
 if(!redirects.has(redirect))return reply(req,400,{error:'redirect_uri'});

 if(body.code){
  const {ok,data}=await google({code:body.code,grant_type:'authorization_code',redirect_uri:redirect});
  if(!ok||!data.access_token)return reply(req,400,{error:data.error||'exchange'});
  if(data.refresh_token){
   const {error}=await table.upsert({user_id:user.id,refresh_token:data.refresh_token,scope:data.scope||'',updated_at:new Date().toISOString()});
   if(error)return reply(req,500,{error:'store'});
  }
  return reply(req,200,{access_token:data.access_token,expires_in:data.expires_in,scope:data.scope,stored:!!data.refresh_token});
 }

 const {data:row}=await table.select('refresh_token').eq('user_id',user.id).maybeSingle();
 if(!row)return reply(req,404,{error:'reconnect'});
 const {ok,data}=await google({refresh_token:row.refresh_token,grant_type:'refresh_token'});
 if(!ok||!data.access_token){
  if(data.error==='invalid_grant'){await table.delete().eq('user_id',user.id);return reply(req,404,{error:'reconnect'})}
  return reply(req,502,{error:data.error||'refresh'});
 }
 return reply(req,200,{access_token:data.access_token,expires_in:data.expires_in,scope:data.scope});
});
