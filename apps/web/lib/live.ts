import {googleAuth} from './google-auth';

/** A LIVE request row as both sides read it (RLS). SDP travels through it; video goes peer to peer. */
export type Live={id:string;guardian_id:string;child_id:string;guardian_name:string;state:'ringing'|'wait'|'accepted'|'live'|'declined'|'missed'|'ended';created_at:string;wait_until:string|null;offer:string|null;answer:string|null;ended_by:string|null};
export const RING=30_000,WAIT=120_000;

/** The Android app hosts the LIVE screen in a WebView and lends it the signed-in session. */
type Host={token():string;close():void};
export const host=()=>(typeof window==='undefined'?undefined:(window as unknown as {StudyGridHost?:Host}).StudyGridHost);
async function token(){const t=host()?.token();if(t)return t;const s=(await googleAuth?.getSession())?.data.session;if(!s)throw Error('signin');return s.access_token}
const headers=async()=>({apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+await token(),'Content-Type':'application/json'});

export async function call<T=Live>(body:object):Promise<T>{
 const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/functions/v1/live',{method:'POST',cache:'no-store',headers:await headers(),body:JSON.stringify(body)});
 const j=await r.json().catch(()=>({error:'response'}));
 if(!r.ok)throw Object.assign(Error(j.error||String(r.status)),{detail:j});
 return j as T;
}
export async function read(id:string):Promise<Live|null>{
 const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/rest/v1/live_requests?select=*&id=eq.'+id,{headers:await headers(),cache:'no-store'});
 if(!r.ok)throw Error('Supabase '+r.status);
 return (await r.json() as Live[])[0]??null;
}
/** The newest request still ringing or waiting for this child, if any. */
export async function pending(child:string):Promise<Live|null>{
 const since=new Date(Date.now()-WAIT-RING).toISOString();
 const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+`/rest/v1/live_requests?select=*&child_id=eq.${child}&state=in.(ringing,wait)&created_at=gt.${since}&order=created_at.desc&limit=1`,{headers:await headers(),cache:'no-store'});
 if(!r.ok)return null;
 const row=(await r.json() as Live[])[0];
 return row&&!expired(row)?row:null;
}
export const expired=(l:Live,now=Date.now())=>l.state==='ringing'&&now-Date.parse(l.created_at)>RING||l.state==='wait'&&now>Date.parse(l.wait_until||'');

const stun:RTCIceServer[]=[{urls:['stun:stun.cloudflare.com:3478','stun:stun.l.google.com:19302']}];
/** STUN plus short-lived TURN from the live function, so the video also crosses different networks. */
async function iceServers():Promise<RTCIceServer[]>{try{const r=await call<{iceServers:RTCIceServer[]}>({action:'ice'});return [...stun,...r.iceServers]}catch{return stun}}
/** Non-trickle ICE: wait (up to 3 s) for candidates so one SDP carries everything. */
function gathered(pc:RTCPeerConnection){return new Promise<void>(done=>{if(pc.iceGatheringState==='complete')return done();const t=setTimeout(done,3000);pc.addEventListener('icegatheringstatechange',()=>{if(pc.iceGatheringState==='complete'){clearTimeout(t);done()}})})}
const sleep=(ms:number)=>new Promise(r=>setTimeout(r,ms));

/** Child: front camera, video only (no microphone is ever opened). Resolves once the guardian answered. */
export async function startCamera(){return navigator.mediaDevices.getUserMedia({video:{facingMode:'user',width:{ideal:640},height:{ideal:480}},audio:false})}
export async function childConnect(id:string,stream:MediaStream,alive:()=>boolean){
 const pc=new RTCPeerConnection({iceServers:await iceServers()});
 for(const track of stream.getVideoTracks())pc.addTrack(track,stream);
 await pc.setLocalDescription(await pc.createOffer());await gathered(pc);
 await call({action:'offer',id,sdp:pc.localDescription!.sdp});
 while(alive()){const l=await read(id);if(!l||l.state==='ended')break;if(l.answer){await pc.setRemoteDescription({type:'answer',sdp:l.answer});return pc}await sleep(1000)}
 pc.close();return null;
}
/** Guardian: receive-only video. */
export async function guardianConnect(id:string,show:(s:MediaStream)=>void,alive:()=>boolean){
 while(alive()){
  const l=await read(id);if(!l||['ended','declined','missed'].includes(l.state))return null;
  if(l.offer){
   const pc=new RTCPeerConnection({iceServers:await iceServers()});
   pc.ontrack=e=>show(e.streams[0]??new MediaStream([e.track]));
   await pc.setRemoteDescription({type:'offer',sdp:l.offer});
   await pc.setLocalDescription(await pc.createAnswer());await gathered(pc);
   await call({action:'answer',id,sdp:pc.localDescription!.sdp});
   return pc;
  }
  await sleep(1000);
 }
 return null;
}
