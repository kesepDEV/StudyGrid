// Publishes a new StudyGrid APK for silent in-app updates (apps/android/.../Updater.kt).
// Called only by the GitHub Actions build of the StudyGrid repository's main, proven with its OIDC token (no stored secret).
// The repository is matched by its numeric id, which stays the same if the GitHub account or repository is renamed.
// upload  {versionCode,versionName}        -> signed upload URL for app/StudyGrid-<code>.apk, or {skip} if not newer
// publish {versionCode,versionName,sha256} -> writes app/latest.json and pushes {type:update} to Android devices
import {createClient} from 'npm:@supabase/supabase-js@2';
import {createRemoteJWKSet,jwtVerify} from 'npm:jose@5';
import {send} from '../_shared/fcm.ts';

const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});
const github=createRemoteJWKSet(new URL('https://token.actions.githubusercontent.com/.well-known/jwks'));
const bucket=admin.storage.from('app');
const REPOSITORY_ID='1467743885'; // github.com/kesepDEV/StudyGrid at the time of writing
const reply=(status:number,body:unknown)=>new Response(JSON.stringify(body),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store'}});

async function published():Promise<number>{
 const {data}=await bucket.download('latest.json');
 if(!data)return 0;
 try{return Number(JSON.parse(await data.text()).versionCode)||0}catch{return 0}
}

Deno.serve(async req=>{
 if(req.method!=='POST')return reply(405,{error:'method'});
 try{
  const {payload}=await jwtVerify((req.headers.get('authorization')||'').replace(/^Bearer\s+/i,''),github,{issuer:'https://token.actions.githubusercontent.com',audience:'studygrid-release'});
  if(String(payload.repository_id)!==REPOSITORY_ID||payload.ref!=='refs/heads/main'||payload.event_name!=='push')return reply(403,{error:'source'});
 }catch{return reply(401,{error:'token'})}
 const body=await req.json().catch(()=>({})) as {action?:string;versionCode?:number;versionName?:string;sha256?:string};
 const code=Number(body.versionCode),name=String(body.versionName||'');
 if(!Number.isInteger(code)||code<1||!/^[0-9][0-9A-Za-z.\-]{0,30}$/.test(name))return reply(400,{error:'version'});
 const path=`StudyGrid-${code}.apk`;
 if(body.action==='upload'){
  if(code<=await published())return reply(200,{skip:true});
  const {data,error}=await bucket.createSignedUploadUrl(path,{upsert:true});
  if(error)return reply(500,{error:'sign'});
  return reply(200,{url:data.signedUrl});
 }
 if(body.action==='publish'){
  if(!/^[0-9a-f]{64}$/.test(body.sha256||''))return reply(400,{error:'sha256'});
  const {data:file}=await bucket.download(path);
  if(!file)return reply(409,{error:'missing'});
  const hash=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await file.arrayBuffer())),b=>b.toString(16).padStart(2,'0')).join('');
  if(hash!==body.sha256)return reply(409,{error:'checksum'});
  const url=bucket.getPublicUrl(path).data.publicUrl;
  const latest={versionCode:code,versionName:name,url,sha256:hash,size:file.size,published_at:new Date().toISOString()};
  const {error}=await bucket.upload('latest.json',new Blob([JSON.stringify(latest)],{type:'application/json'}),{upsert:true,cacheControl:'60'});
  if(error)return reply(500,{error:'latest'});
  // Older APKs are no longer needed once latest.json points past them.
  const {data:old}=await bucket.list();
  const stale=(old||[]).map(f=>f.name).filter(n=>/^StudyGrid-\d+\.apk$/.test(n)&&n!==path);
  if(stale.length)await bucket.remove(stale);
  const {data:devices}=await admin.from('push_tokens').select('user_id').eq('platform','android');
  let sent=0;
  for(const user of new Set((devices||[]).map(d=>d.user_id)))sent+=(await send(admin,user,{type:'update',version:name},'android').catch(()=>({sent:0}))).sent;
  return reply(200,{published:latest,pushed:sent});
 }
 return reply(400,{error:'action'});
});
