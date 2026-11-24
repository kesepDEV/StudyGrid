import {test} from 'node:test';
import assert from 'node:assert/strict';
import {authorizeSpotify,finishSpotify,currentTrack,disconnectSpotify,spotifyConnected} from '../lib/spotify';

test('Spotify PKCE binds the redirect to the requesting tab and refreshes before playback',async()=>{
 const values=new Map<string,string>();
 let url=new URL('https://example.test');
 const storage={getItem:(key:string)=>values.get(key)??null,setItem:(k:string,v:string)=>values.set(k,v),removeItem:(k:string)=>values.delete(k)};
 Object.defineProperty(globalThis,'sessionStorage',{configurable:true,value:storage});
 const kept=new Map<string,string>();
 Object.defineProperty(globalThis,'localStorage',{configurable:true,value:{getItem:(key:string)=>kept.get(key)??null,setItem:(k:string,v:string)=>kept.set(k,v),removeItem:(k:string)=>kept.delete(k)}});
 Object.defineProperty(globalThis,'location',{configurable:true,value:{origin:url.origin,assign:(s:string)=>{url=new URL(s)}}});
 const original=globalThis.fetch;
 try{
  const id='a'.repeat(32);
  await authorizeSpotify(id);
  await assert.rejects(finishSpotify(new URLSearchParams({state:'unrelated',code:'123'})));
  assert.equal(spotifyConnected(),false);
  await authorizeSpotify(id);
  let requests=0;
  globalThis.fetch=async (endpoint,options)=>{
   requests++;
   if(requests===1){
    const body=options?.body as URLSearchParams;
    const bytes=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(body.get('code_verifier')!));
    assert.equal(Buffer.from(bytes).toString('base64url'),url.searchParams.get('code_challenge'));
    assert.equal(body.get('redirect_uri'),url.searchParams.get('redirect_uri'));
    return Response.json({access_token:'first',refresh_token:'renew',expires_in:1});
   }
   if(requests===2){
    assert.equal((options?.body as URLSearchParams).get('refresh_token'),'renew');
    return Response.json({access_token:'second',expires_in:3600});
   }
   assert.equal(String(endpoint),'https://api.spotify.com/v1/me/player');
   assert.equal(new Headers(options?.headers).get('Authorization'),'Bearer second');
   return new Response(null,{status:204});
  };
  await finishSpotify(new URLSearchParams({state:url.searchParams.get('state')!,code:'example'}));
  assert.equal(spotifyConnected(),true);
  assert.equal(await currentTrack(new AbortController().signal),null);
  assert.equal(requests,3);
  values.clear();assert.equal(spotifyConnected(),true,'the connection survives a new browser session');
  disconnectSpotify();assert.equal(spotifyConnected(),false);
 }finally{globalThis.fetch=original;Reflect.deleteProperty(globalThis,'sessionStorage');Reflect.deleteProperty(globalThis,'location')}
});
