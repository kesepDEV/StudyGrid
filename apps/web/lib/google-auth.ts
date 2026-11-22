import {createClient} from '@supabase/supabase-js';
const url=process.env.NEXT_PUBLIC_SUPABASE_URL;
const key=process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY;
export const googleAuth=url&&key?createClient(url,key,{auth:{
 flowType:'pkce',storageKey:'studygrid-google-auth',detectSessionInUrl:false,
}}).auth:null;

export async function finishGoogleLogin(location:URL){
 const error=location.searchParams.get('error') || new URLSearchParams(location.hash.slice(1)).get('error');
 if(error)throw new Error(error==='access_denied'?'Google 로그인이 취소됐어요.':'Google 인증에 실패했어요.');
 const code=location.searchParams.get('code');
 if(!code || !googleAuth)throw new Error('Google 로그인을 다시 시작해 주세요.');
 const result=await googleAuth.exchangeCodeForSession(code);
 if(result.error)throw new Error('인증이 만료됐어요. Google 로그인을 다시 시작해 주세요.');
}
