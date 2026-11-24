const authUrl = 'https://accounts.spotify.com';
const sessionKey = 'studygrid.spotify.session';
const pendingKey = 'studygrid.spotify.pending';
const callback = () => location.origin + '/spotify';
type Tokens = {access_token:string;refresh_token:string;expires_in:number};
type Session = {id:string;access:string;refresh:string;expires:number};
function read():Session|null {
 // Kept in localStorage so the connection survives closing the browser or the installed PWA.
 // Sessions saved by earlier versions in sessionStorage are moved over once.
 const old=sessionStorage.getItem(sessionKey);
 if(old){localStorage.setItem(sessionKey,old);sessionStorage.removeItem(sessionKey)}
 const raw=localStorage.getItem(sessionKey);
 return raw ? JSON.parse(raw) : null;
}
export function spotifyConnected(){return !!read()}
export function disconnectSpotify(){localStorage.removeItem(sessionKey);sessionStorage.removeItem(sessionKey);sessionStorage.removeItem(pendingKey)}
function base64url(bytes:Uint8Array){return btoa(String.fromCharCode(...bytes)).replaceAll('+','-').replaceAll('/','_').replace(/=+$/,'')}
export async function authorizeSpotify(id:string){
 if(!/^[a-f\d]{32}$/i.test(id))throw new Error('Spotify 공개 Client ID를 확인하세요.');
 const verifier=base64url(crypto.getRandomValues(new Uint8Array(48))),state=crypto.randomUUID();
 const challenge=base64url(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(verifier))));
 sessionStorage.setItem(pendingKey,JSON.stringify({id,verifier,state,at:Date.now()}));
 const query=new URLSearchParams({client_id:id,response_type:'code',redirect_uri:callback(),state,code_challenge_method:'S256',code_challenge:challenge,scope:'user-read-playback-state user-modify-playback-state'});
 location.assign(authUrl+'/authorize?'+query);
}
async function exchange(form:Record<string,string>):Promise<Tokens>{
 const res=await fetch(authUrl+'/api/token',{method:'POST',body:new URLSearchParams(form),cache:'no-store'});
 if(!res.ok)throw new Error('Spotify 인증을 갱신하지 못했어요. 계정을 다시 연결해 주세요.');
 return res.json();
}
function save(id:string,t:Tokens,refresh:string){
 const session={id,access:t.access_token,expires:Date.now()+t.expires_in*1000,refresh:t.refresh_token||refresh};
 localStorage.setItem(sessionKey,JSON.stringify(session));return session;
}
export async function finishSpotify(query:URLSearchParams){
 const raw=sessionStorage.getItem(pendingKey);sessionStorage.removeItem(pendingKey);
 const pending=raw&&JSON.parse(raw);
 if(!pending||query.get('state')!==pending.state||Date.now()-pending.at>600000)throw new Error('요청이 만료됐어요. 설정에서 다시 연결해 주세요.');
 const code=query.get('code');
 if(!code||query.has('error'))throw new Error('Spotify 연결을 취소했어요.');
 const tokens=await exchange({client_id:pending.id,grant_type:'authorization_code',code,redirect_uri:callback(),code_verifier:pending.verifier});
 save(pending.id,tokens,'');
}
let renewal:Promise<Session>|undefined;
async function session(){
 const saved=read();if(!saved)throw new Error('Spotify 미연결');
 if(saved.expires>Date.now()+30000)return saved;
 if(!renewal)renewal=exchange({client_id:saved.id,grant_type:'refresh_token',refresh_token:saved.refresh}).then(t=>{
  const current=read();
  if(current&&current.refresh!==saved.refresh)return current;
  return save(saved.id,t,saved.refresh);
 },e=>{
  // Another tab may have renewed (and rotated) the refresh token first.
  const current=read();
  if(current&&current.refresh!==saved.refresh&&current.expires>Date.now()+30000)return current;
  throw e;
 }).finally(()=>{renewal=undefined});
 return renewal;
}
export type Track={name:string;artist:string;art?:string;url:string;duration:number;position:number;playing:boolean;observed:number};
async function player(endpoint:string,method:string,signal?:AbortSignal){
 const s=await session();
 const r=await fetch('https://api.spotify.com/v1/me/player'+endpoint,{method,headers:{Authorization:'Bearer '+s.access},cache:'no-store',signal});
 if(!r.ok)throw new Error(r.status===429?'Spotify 요청이 많아요. 잠시 후 다시 확인하세요.':r.status===403?'이 계정에서 재생 제어가 제한돼요. Premium과 앱 접근 권한을 확인하세요.':r.status===404?'Spotify에서 재생 기기를 먼저 선택해 주세요.':'Spotify 연결 상태를 확인해 주세요.');
 return r;
}
export async function currentTrack(signal:AbortSignal):Promise<Track|null>{
 const r=await player('','GET',signal);if(r.status===204)return null;
 const data=await r.json(),item=data.item;if(!item||item.type!=='track')return null;
 return {name:item.name,artist:item.artists.map((a:{name:string})=>a.name).join(', '),art:item.album?.images?.[0]?.url,url:item.external_urls.spotify,duration:item.duration_ms,position:data.progress_ms||0,playing:data.is_playing,observed:Date.now()};
}
export async function playback(action:'previous'|'next'|'play'|'pause'){
 await player('/'+action,action==='next'||action==='previous'?'POST':'PUT');
}
