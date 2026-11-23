// Both clients use this pure codec. Android loads the same file from APK assets.
function restoreBackup(local, incoming, replace) {
 const fail=()=>{throw new Error('백업 형식, 날짜 또는 참조가 올바르지 않습니다.')};
 const check=v=>{if(!v)fail()};
 const int=(v,max=Number.MAX_SAFE_INTEGER)=>Number.isSafeInteger(v)&&v>=0&&v<=max;
 const str=(v,n=1024)=>typeof v==='string'&&v.length>0&&v.length<=n;
 const id=v=>str(v,512)&&!['__proto__','prototype','constructor'].includes(v);
 const day=v=>/^\d{4}-\d{2}-\d{2}$/.test(v)&&new Date(v+'T12:00:00Z').toISOString().startsWith(v);
 function validate(file){
  check(file?.format==='studygrid-backup'&&file.schemaVersion===1&&['android','web'].includes(file.sourcePlatform)&&str(file.exportedAt)&&Number.isFinite(Date.parse(file.exportedAt)));
  const d=file.data;
  for(const k of ['subjects','plans','sessions','manualRecords','calendarLinks'])check(Array.isArray(d[k])&&d[k].length<=100000);
  const subject=new Set(),plan=new Set(),sessions=new Set(),cells=new Set(),links=new Set();
  function unique(set,k){check(!set.has(k));set.add(k)}
  check(d.subjects.length>0);
  for(const s of d.subjects){check(id(s.id)&&str(s.name,80)&&/^#[0-9a-f]{6}$/i.test(s.color));unique(subject,s.id)}
  for(const p of d.plans){check(id(p.id)&&subject.has(p.subject)&&str(p.title)&&day(p.day)&&(!p.startTime||/^([01]\d|2[0-3]):[0-5]\d$/.test(p.startTime))&&int(p.estimate,1440)&&int(p.actualSeconds)&&int(p.progress)&&int(p.target)&&typeof p.done==='boolean'&&(!p.carriedFrom||day(p.carriedFrom)));unique(plan,p.id)}
  let slotBudget=0;
  for(const s of d.sessions){check(id(s.id)&&subject.has(s.subject)&&(!s.plan||plan.has(s.plan))&&Array.isArray(s.spans));unique(sessions,s.id);for(const [start,ms] of s.spans){check(int(start,8640000000000000)&&int(ms)&&start+ms<=8640000000000000);slotBudget+=Math.ceil(ms/300000)+1;check(slotBudget<=2000000)}}
  for(const c of d.manualRecords){check(day(c.day)&&int(c.slot,287)&&(c.subject===null||subject.has(c.subject))&&int(c.updatedAt));unique(cells,c.day+':'+c.slot)}
  for(const l of d.calendarLinks){check(plan.has(l.plan)&&str(l.calendar)&&str(l.event)&&int(l.start)&&int(l.end)&&l.end>l.start&&int(l.updatedAt));unique(links,l.plan)}
  check(d.goals&&typeof d.goals==='object'&&!Array.isArray(d.goals));for(const [s,g] of Object.entries(d.goals))check(subject.has(s)&&int(g,1440));
  check(typeof d.settings?.visible==='object'&&!Array.isArray(d.settings.visible));check(d.settings&&int(d.settings.brightness,100)&&d.settings.brightness>=5&&d.settings.visible&&Object.values(d.settings.visible).every(v=>typeof v==='boolean'));
 }
 validate(incoming);validate(local);
 const clean=d=>({
  subjects:d.subjects.map(({id,name,color,archived})=>({id,name,color,archived:archived===true})),
  plans:d.plans.map(({id,title,subject,day,estimate,actualSeconds,done,progress,target,carriedFrom,startTime})=>({id,title,subject,day,estimate,actualSeconds,done,progress,target,...(startTime?{startTime}:{}),...(carriedFrom?{carriedFrom}:{})})),
  sessions:d.sessions.map(({id,subject,plan,spans})=>({id,subject,plan:plan||null,spans:spans.map(([a,b])=>[a,b])})),
  manualRecords:d.manualRecords.map(({day,slot,subject,updatedAt})=>({day,slot,subject,updatedAt})),
  calendarLinks:d.calendarLinks.map(({plan,calendar,event,start,end,updatedAt,etag,state})=>({plan,calendar,event,start,end,updatedAt,...(str(etag)?{etag}:{}),state:state==="deleted"?"deleted":"linked"})),
  goals:{...d.goals},settings:{brightness:d.settings.brightness,visible:Object.fromEntries(Object.entries(d.settings.visible).filter(([k])=>['clock','focus','task','goal','calendarNow','calendarNext','spotify'].includes(k)))}
 });
 const src=clean(incoming.data),out=clean(local.data);if(replace)return src;
 function combine(rows,added){
  const index=new Map(rows.map(r=>[r.id,r])),mapping=new Map();
  for(const row of added){const initial=row.id;let n=1;
   while(index.has(row.id)&&JSON.stringify(index.get(row.id))!==JSON.stringify(row))row.id=initial+'~'+(++n);
   mapping.set(initial,row.id);if(!index.has(row.id)){index.set(row.id,row);rows.push(row)}
  }return mapping
 }
 const subjects=combine(out.subjects,src.subjects);
 for(const p of src.plans)p.subject=subjects.get(p.subject);
 const plans=combine(out.plans,src.plans);
 for(const s of src.sessions){s.subject=subjects.get(s.subject);if(s.plan)s.plan=plans.get(s.plan)}
 combine(out.sessions,src.sessions);
 const slots=new Set(out.manualRecords.map(c=>c.day+':'+c.slot));
 for(const c of src.manualRecords)if(!slots.has(c.day+':'+c.slot))out.manualRecords.push({...c,subject:c.subject&&subjects.get(c.subject)});
 for(const [k,v] of Object.entries(src.goals))out.goals[subjects.get(k)]??=v;
 for(const l of src.calendarLinks){l.plan=plans.get(l.plan);if(!out.calendarLinks.some(x=>x.plan===l.plan||x.event===l.event&&x.calendar===l.calendar))out.calendarLinks.push(l)}
 return out;
}
if(typeof module!=='undefined')module.exports={restoreBackup};
