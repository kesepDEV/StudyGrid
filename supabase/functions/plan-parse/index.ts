// One-line plan entry. POST {text, today:'YYYY-MM-DD', now:minutes since local midnight, subjects:[{id,name}]}
// → {items:[{title,subject,day,startTime,estimate,target}], via:'rule'|'ai'}
// The rule reader (shared with the web app) answers first. Only when it cannot tell the subject, and the caller is
// signed in, a small model on Cloudflare Workers AI reads the line (free daily allowance; 40 requests a day per account).
// Secrets: CF_ACCOUNT_ID, CF_AI_TOKEN (a Cloudflare API token with Workers AI · Read). Without them, rules only.
import {createClient} from 'npm:@supabase/supabase-js@2';
import {parsePlans} from '../_shared/plan-rules.js';

const allowed=new Set(['https://stdgrid.vercel.app','http://localhost:3000']);
const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});
const MODEL='@cf/meta/llama-3.3-70b-instruct-fp8-fast';
const DAILY=40;

function reply(req:Request,status:number,body:unknown){
 const origin=req.headers.get('origin')||'';
 return new Response(body===null?null:JSON.stringify(body),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store',Vary:'Origin',
  ...(allowed.has(origin)||origin.endsWith('-hsdylanyu.vercel.app')?{'Access-Control-Allow-Origin':origin}:{}),
  'Access-Control-Allow-Headers':'authorization, apikey, content-type','Access-Control-Allow-Methods':'POST, OPTIONS'}});
}
type Subject={id:string;name:string};
type Item={title:string;subject:string|null;day:string;startTime:string;estimate:number;target:number};
const day=/^\d{4}-\d{2}-\d{2}$/,clock=/^([01]\d|2[0-3]):[0-5]\d$/;

async function ai(text:string,today:string,open:string,now:number,subjects:Subject[]):Promise<Item[]|null>{
 const account=Deno.env.get('CF_ACCOUNT_ID'),token=Deno.env.get('CF_AI_TOKEN');
 if(!account||!token)return null;
 const names=subjects.map(s=>s.name);
 const weekday='일월화수목금토'[new Date(today+'T12:00:00Z').getUTCDay()];
 const schema={type:'object',properties:{plans:{type:'array',items:{type:'object',properties:{
  title:{type:'string'},subject:{type:'string',enum:[...names,'']},date:{type:'string'},start:{type:'string'},minutes:{type:'integer'},count:{type:'integer'}},
  required:['title','subject','date','start','minutes','count']}}},required:['plans']};
 const system=`너는 한국 학생의 공부 계획 입력을 JSON으로 바꾸는 도구다. 오늘은 ${today} (${weekday}요일), 지금 ${String(Math.floor(now/60)).padStart(2,'0')}:${String(now%60).padStart(2,'0')}.
과목 목록: ${names.join(', ')}. 날짜가 없으면 date는 ${open}. subject는 이 목록 중 가장 가까운 것(예: 미적분→수학, 단어→영어, 문학→국어). 정말 모르면 "".
date는 YYYY-MM-DD, start는 HH:MM(없으면 ""), minutes는 예상 공부 시간(분, 없으면 30), count는 문제·쪽·개 수(없으면 0).
title은 할 일을 짧게(날짜·시간 표현은 빼고). 입력에 할 일이 여러 개면 plans에 여러 개.`;
 const res=await fetch(`https://api.cloudflare.com/client/v4/accounts/${account}/ai/run/${MODEL}`,{method:'POST',
  headers:{Authorization:`Bearer ${token}`,'Content-Type':'application/json'},signal:AbortSignal.timeout(15000),
  body:JSON.stringify({messages:[{role:'system',content:system},{role:'user',content:text}],max_tokens:600,temperature:0,
   response_format:{type:'json_schema',json_schema:schema}})}).catch(()=>null);
 if(!res?.ok)return null;
 const out=await res.json().catch(()=>null) as {result?:{response?:unknown}}|null;
 let value=out?.result?.response;
 if(typeof value==='string')try{value=JSON.parse(value)}catch{return null}
 const plans=(value as {plans?:unknown[]})?.plans;
 if(!Array.isArray(plans))return null;
 const items:Item[]=[];
 for(const raw of plans.slice(0,10)){
  const p=raw as Record<string,unknown>;
  const title=String(p.title||'').trim().slice(0,100);
  if(!title||typeof p.date!=='string'||!day.test(p.date))continue;
  items.push({title,subject:subjects.find(s=>s.name===p.subject)?.id??null,day:p.date,
   startTime:typeof p.start==='string'&&clock.test(p.start)?p.start:'',
   estimate:Math.min(1440,Math.max(5,Math.round(Number(p.minutes)||30))),target:Math.min(100000,Math.max(0,Math.round(Number(p.count)||0)))});
 }
 return items.length?items:null;
}

Deno.serve(async req=>{
 if(req.method==='OPTIONS')return reply(req,204,null);
 if(req.method!=='POST')return reply(req,405,{error:'method'});
 const body=await req.json().catch(()=>({})) as {text?:unknown;today?:unknown;day?:unknown;now?:unknown;subjects?:unknown;rulesOnly?:unknown};
 const text=String(body.text||'').trim().slice(0,300);
 const today=typeof body.today==='string'&&day.test(body.today)?body.today:new Date().toISOString().slice(0,10);
 const fallback=typeof body.day==='string'&&day.test(body.day)?body.day:today;
 const now=Math.min(1439,Math.max(0,Math.round(Number(body.now)||0)));
 const subjects=(Array.isArray(body.subjects)?body.subjects:[]).slice(0,50).map(s=>({id:String((s as Subject).id||'').slice(0,64),name:String((s as Subject).name||'').trim().slice(0,40)})).filter(s=>s.id&&s.name);
 if(!text)return reply(req,400,{error:'text'});
 const rules=parsePlans(text,{today,day:fallback,now,subjects});
 if(rules.complete||body.rulesOnly===true)return reply(req,200,{items:rules.items,via:'rule'});

 // The model is only for signed-in accounts, so the free allowance can't be spent by strangers.
 const jwt=(req.headers.get('authorization')||'').replace(/^Bearer\s+/i,'');
 const {data:{user}}=jwt?await admin.auth.getUser(jwt):{data:{user:null}};
 if(!user)return reply(req,200,{items:rules.items,via:'rule'});
 const since=new Date(Date.now()-864e5).toISOString();
 const {count}=await admin.from('ai_requests').select('user_id',{count:'exact',head:true}).eq('user_id',user.id).gt('at',since);
 if((count||0)>=DAILY)return reply(req,200,{items:rules.items,via:'rule',limited:true});
 await admin.from('ai_requests').insert({user_id:user.id});
 await admin.from('ai_requests').delete().lt('at',new Date(Date.now()-3*864e5).toISOString());
 const items=await ai(text,today,fallback,now,subjects);
 return reply(req,200,items?{items,via:'ai'}:{items:rules.items,via:'rule'});
});
