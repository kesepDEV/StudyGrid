import {googleAuth} from './google-auth';

/** Public Firebase web config: identifies the project, grants nothing on its own. */
const config={apiKey:'AIzaSyDzdbQSLITh-mwH6-uwCDMgMv37-JuPekU',authDomain:'studygrid-515516.firebaseapp.com',projectId:'studygrid-515516',
 storageBucket:'studygrid-515516.firebasestorage.app',messagingSenderId:'127787444913',appId:'1:127787444913:web:0013a7e91aee59a6add090'};
const vapidKey='BL8D9KsO5y9m29jw_bpwlLz0jb_jmUHRJWWhk5P7-hN75MJyN8gl_I4PD-hoANVqbGDmvfAqKXR6maXTI0LTJP0';

export const pushSupported=()=>typeof window!=='undefined'&&'serviceWorker'in navigator&&'PushManager'in window&&'Notification'in window;

async function call(body:object){
 const s=(await googleAuth?.getSession())?.data.session;if(!s)throw Error('signin');
 const r=await fetch(process.env.NEXT_PUBLIC_SUPABASE_URL+'/functions/v1/push',{method:'POST',cache:'no-store',
  headers:{apikey:process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY!,Authorization:'Bearer '+s.access_token,'Content-Type':'application/json'},body:JSON.stringify(body)});
 return r.json() as Promise<{ok?:boolean;sent?:number;error?:string}>;
}

/** Registers this browser for the signed-in account. Asks for permission only when `ask` (call it from a click). */
export async function enablePush(ask:boolean):Promise<'on'|'denied'|'unsupported'|'off'>{
 if(!pushSupported())return 'unsupported';
 if(Notification.permission==='denied')return 'denied';
 if(Notification.permission!=='granted'){if(!ask)return 'off';if(await Notification.requestPermission()!=='granted')return 'denied'}
 const [{initializeApp,getApps},{getMessaging,getToken}]=await Promise.all([import('firebase/app'),import('firebase/messaging')]);
 const app=getApps()[0]??initializeApp(config);
 const registration=await navigator.serviceWorker.register('/sw.js');
 const token=await getToken(getMessaging(app),{vapidKey,serviceWorkerRegistration:registration});
 const r=await call({action:'register',token,platform:'web'});
 if(r.error)throw Error(r.error);
 return 'on';
}
export const testPush=()=>call({action:'test'});
