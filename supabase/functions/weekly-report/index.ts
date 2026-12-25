// Sunday-night weekly report push (21:00 KST, pg_cron in supabase/migrations/20261212000100_weekly_report.sql).
// For every student who studied in the last two weeks: this week's total, the change from last week and the top
// subject, to the student and to each linked guardian (who also sees how many LIVE checks they confirmed this week). The cron job leaves a one-time token in report_runs;
// a call without a fresh token does nothing.
// sync.js is a copy of shared/sync.js (the change-log reconcile used by the apps).
import {createClient} from 'npm:@supabase/supabase-js@2';
import {send} from '../_shared/fcm.ts';
import sync from './sync.js';

const secret=(()=>{try{return JSON.parse(Deno.env.get('SUPABASE_SECRET_KEYS')||'{}').default}catch{return undefined}})()||Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!;
const admin=createClient(Deno.env.get('SUPABASE_URL')!,secret,{auth:{persistSession:false,autoRefreshToken:false}});
const reply=(status:number,body:unknown)=>new Response(JSON.stringify(body),{status,headers:{'Content-Type':'application/json'}});
const KST=9*3600e3,DAY=864e5,SLOT=300e3;
const kstDay=(ms:number)=>new Date(ms+KST).toISOString().slice(0,10);
const hm=(m:number)=>{m=Math.round(m);return m>=60?`${Math.floor(m/60)}시간${m%60?` ${m%60}분`:''}`:`${m}분`};

type Event={change_id:string;kind:string;entity_id:string;parent_ids:string[];modified_at:string;deleted:boolean;payload:any};

/** Minutes per subject between two KST days (inclusive): focus sessions by time, plus painted 5-minute cells
 *  that no session covers (the apps let a session take over the cells it overlaps). */
function minutes(data:any,from:string,to:string){
 const out:Record<string,number>={},covered=new Set<string>();
 const lo=Date.parse(from+'T00:00:00Z')-KST,hi=Date.parse(to+'T00:00:00Z')-KST+DAY;
 for(const s of data.sessions||[])for(const [start,ms] of s.spans||[]){
  const a=Math.max(start,lo),b=Math.min(start+ms,hi);
  if(b>a&&s.subject){out[s.subject]=(out[s.subject]||0)+(b-a)/60000;for(let t=Math.floor(a/SLOT)*SLOT;t<b;t+=SLOT)covered.add(String(t))}
 }
 for(const c of data.manualRecords||[]){
  if(!c.subject||c.day<from||c.day>to)continue;
  const t=String(Date.parse(c.day+'T00:00:00Z')-KST+c.slot*SLOT);
  if(!covered.has(t))out[c.subject]=(out[c.subject]||0)+5;
 }
 return out;
}

Deno.serve(async req=>{
 if(req.method!=='POST')return reply(405,{error:'method'});
 // dry: compute and return the numbers without sending anything (used to check a run by hand).
 const {token,dry}=await req.json().catch(()=>({})) as {token?:string;dry?:boolean};
 const {data:run}=await admin.from('report_runs').delete().eq('token',token||'').gt('created_at',new Date(Date.now()-10*60e3).toISOString()).select();
 if(!run?.length)return reply(403,{error:'token'});

 const now=Date.now(),today=kstDay(now);
 const weekday=(new Date(today+'T00:00:00Z').getUTCDay()+6)%7;   // 0 = Monday
 const mon=new Date(Date.parse(today+'T00:00:00Z')-weekday*DAY).toISOString().slice(0,10);
 const sun=kstDay(Date.parse(mon+'T00:00:00Z')+6*DAY);
 const lastMon=kstDay(Date.parse(mon+'T00:00:00Z')-7*DAY),lastSun=kstDay(Date.parse(mon+'T00:00:00Z')-DAY);

 const since=new Date(now-15*DAY).toISOString();
 const {data:active}=await admin.from('studygrid_changes').select('user_id').in('kind',['record','session']).gt('modified_at',since);
 const users=[...new Set((active||[]).map(r=>r.user_id as string))];
 let sent=0;const results:unknown[]=[];
 for(const user of users){
  const events:Event[]=[];
  for(let from=0;;from+=1000){
   const {data}=await admin.from('studygrid_changes').select('change_id,kind,entity_id,parent_ids,modified_at,deleted,payload').eq('user_id',user).in('kind',['subject','record','session']).range(from,from+999);
   events.push(...(data||[]) as Event[]);if(!data||data.length<1000)break;
  }
  const data=sync.reconcile({},events).data;
  const week=minutes(data,mon,sun),last=minutes(data,lastMon,lastSun);
  const total=Object.values(week).reduce((a,b)=>a+b,0),before=Object.values(last).reduce((a,b)=>a+b,0);
  if(total<1&&before<1)continue;
  const top=Object.entries(week).sort((a,b)=>b[1]-a[1])[0];
  const topName=top?(data.subjects||[]).find((s:any)=>s.id===top[0])?.name:null;
  const diff=total-before;
  const change=before<1?'이번 주 첫 기록이에요':diff>=1?`지난주보다 ${hm(diff)} 늘었어요`:diff<=-1?`지난주보다 ${hm(-diff)} 줄었어요`:'지난주와 같아요';
  const body=[change,topName?`가장 많이 한 과목 ${topName}`:null].filter(Boolean).join(' · ');
  results.push({total:Math.round(total),before:Math.round(before),title:`이번 주 ${hm(total)} 공부했어요`,body});
  if(dry)continue;
  sent+=(await send(admin,user,{type:'weekly',title:`이번 주 ${hm(total)} 공부했어요`,body},undefined,12*3600).catch(()=>({sent:0}))).sent;
  const {data:links}=await admin.from('guardian_links').select('guardian_id,child_name').eq('child_id',user);
  // LIVE checks this guardian confirmed ("확인했어요") with this child during the week (KST Monday 00:00 onward).
  const weekStart=new Date(Date.parse(mon+'T00:00:00Z')-KST).toISOString();
  for(const l of links||[]){
   const {count}=await admin.from('live_requests').select('id',{count:'exact',head:true}).eq('guardian_id',l.guardian_id).eq('child_id',user).eq('ended_by','guardian:confirmed').gte('created_at',weekStart);
   const lines=[body,count?`LIVE 확인 ${count}회`:null].filter(Boolean).join(' · ');
   sent+=(await send(admin,l.guardian_id,{type:'weekly',title:`${l.child_name||'자녀'} 주간 리포트 · ${hm(total)}`,body:lines},undefined,12*3600).catch(()=>({sent:0}))).sent;
  }
 }
 return reply(200,{week:[mon,sun],users:results.length,sent,...(dry?{results}:{})});
});
