// Firebase Cloud Messaging (HTTP v1) for StudyGrid Edge Functions. Needs the FCM_SERVICE_ACCOUNT secret.
import type {SupabaseClient} from 'npm:@supabase/supabase-js@2';
type Account={project_id:string;client_email:string;private_key:string};
let cached:{token:string;until:number}|null=null;
const b64=(data:ArrayBuffer|string)=>btoa(typeof data==='string'?data:String.fromCharCode(...new Uint8Array(data))).replace(/=+$/,'').replace(/\+/g,'-').replace(/\//g,'_');
/** OAuth token for FCM from the service account (JWT bearer grant), cached for its lifetime. */
async function access(account:Account){
 if(cached&&cached.until>Date.now()+60_000)return cached.token;
 const now=Math.floor(Date.now()/1000);
 const claims=b64(JSON.stringify({alg:'RS256',typ:'JWT'}))+'.'+b64(JSON.stringify({iss:account.client_email,scope:'https://www.googleapis.com/auth/firebase.messaging',aud:'https://oauth2.googleapis.com/token',iat:now,exp:now+3600}));
 const pem=account.private_key.replace(/-----[^-]+-----/g,'').replace(/\s+/g,'');
 const key=await crypto.subtle.importKey('pkcs8',Uint8Array.from(atob(pem),c=>c.charCodeAt(0)),{name:'RSASSA-PKCS1-v1_5',hash:'SHA-256'},false,['sign']);
 const jwt=claims+'.'+b64(await crypto.subtle.sign('RSASSA-PKCS1-v1_5',key,new TextEncoder().encode(claims)));
 const r=await fetch('https://oauth2.googleapis.com/token',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({grant_type:'urn:ietf:params:oauth:grant-type:jwt-bearer',assertion:jwt})});
 const j=await r.json();if(!j.access_token)throw Error('fcm-auth');
 cached={token:j.access_token,until:Date.now()+j.expires_in*1000};return cached.token;
}
/** Data-only message to every device of a user; tokens FCM reports as gone are removed. */
export async function send(admin:SupabaseClient,user:string,data:Record<string,string>,platform?:'android'|'web',ttl=60){
 const raw=Deno.env.get('FCM_SERVICE_ACCOUNT');if(!raw)return {sent:0,error:'unconfigured'};
 const account=JSON.parse(raw) as Account,token=await access(account);
 let query=admin.from('push_tokens').select('token').eq('user_id',user);if(platform)query=query.eq('platform',platform);
 const {data:rows}=await query;
 let sent=0;
 for(const {token:device} of rows||[]){
  const r=await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},
   body:JSON.stringify({message:{token:device,data,android:{priority:'high',ttl:ttl+'s'},webpush:{headers:{Urgency:'high',TTL:String(ttl)}}}})});
  if(r.ok)sent++;else if(r.status===404||r.status===400)await admin.from('push_tokens').delete().eq('token',device);
 }
 return {sent};
}
