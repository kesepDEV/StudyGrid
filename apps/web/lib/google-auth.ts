import {AuthClient} from '@supabase/auth-js';
const url=process.env.NEXT_PUBLIC_SUPABASE_URL?.trim();
const key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
// Only Supabase Auth is used on the web, so load auth-js alone instead of all of supabase-js
// (database, realtime, storage, functions). Same endpoint, headers, storage key and options as
// createClient(url,key,{auth:{...}}).auth, so existing sign-ins carry over.
export const googleAuth=url&&key?new AuthClient({
 url:url.replace(/\/+$/,'')+'/auth/v1',
 headers:{Authorization:`Bearer ${key}`,apikey:key},
 storageKey:'studygrid-google-auth',autoRefreshToken:true,persistSession:true,
 flowType:'pkce',detectSessionInUrl:false,
}):null;

export async function createGoogleNonce() {
 const hex=(bytes:Uint8Array)=>Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');
 const raw=hex(crypto.getRandomValues(new Uint8Array(32)));
 const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(raw));
 return {raw,hashed:hex(new Uint8Array(digest))};
}

export async function finishGoogleLogin(location:URL){
 const error=location.searchParams.get('error') || new URLSearchParams(location.hash.slice(1)).get('error');
 if(error)throw new Error(error==='access_denied'?'Google 로그인이 취소됐어요.':'Google 인증에 실패했어요.');
 const code=location.searchParams.get('code');
 if(!code || !googleAuth)throw new Error('Google 로그인을 다시 시작해 주세요.');
 const result=await googleAuth.exchangeCodeForSession(code);
 if(result.error)throw new Error('인증이 만료됐어요. Google 로그인을 다시 시작해 주세요.');
}
