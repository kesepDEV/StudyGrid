// Settings (Ambient brightness and items) belong to each device, so they are not synced.
const groups={subject:"subjects",record:"manualRecords",session:"sessions",plan:"plans",goal:"goals"};
// The subjects every new install starts with. A device's untouched copy must never beat a real edit.
const factory={math:["수학","#6366f1"],english:["영어","#0d9488"],korean:["국어","#db7c30"]};
function untouched(kind,id,item){
 const f=kind==="subject"&&factory[id];
 return !!f&&item.name===f[0]&&String(item.color).toLowerCase()===f[1]&&!item.archived;
}
/** A store that failed to load looks freshly installed (no records, sessions or plans, subjects missing)
 * while the journal still knows real data. Subjects are only ever archived, so this is never a real edit. */
function unloaded(data,base){
 if((data.sessions||[]).length||(data.manualRecords||[]).length||(data.plans||[]).length)return false;
 const keys=Object.keys(base).map(k=>JSON.parse(k)),have=new Set((data.subjects||[]).map(s=>s.id));
 return keys.some(([k])=>k==="session"||k==="record"||k==="plan")&&keys.some(([k,id])=>k==="subject"&&!have.has(id));
}
function flatten(data){
 const map={};
 for(const [kind,field] of Object.entries(groups)){
  const items=data[field];
  if(!items)continue;
  if(Array.isArray(items))for(const item of items){
   const id=kind==="record"?item.day+"/"+item.slot:item.id;
   map[JSON.stringify([kind,String(id)])]=item;
  }else for(const [id,value] of Object.entries(items))map[JSON.stringify([kind,id])]={value};
 }
 return map;
}
function canonical(value){
 if(Array.isArray(value))return value.map(canonical);
 if(value&&typeof value==="object")return Object.fromEntries(Object.keys(value).sort().map(k=>[k,canonical(value[k])]));
 return value;
}
function collect(data,journal,uuid){
 if(unloaded(data,journal.base||{}))journal={pending:journal.pending};
 const local=flatten(data),base=journal.base||{},pending=[...(journal.pending||[])];
 for(const key of new Set([...Object.keys(base),...Object.keys(local)])){
  if(JSON.stringify(canonical(base[key]))===JSON.stringify(canonical(local[key])))continue;
  const [kind,entity_id]=JSON.parse(key),parents=journal.heads?.[key]||[];
  if(!groups[kind])continue;
  const last=pending.filter(e=>e.kind===kind&&e.entity_id===entity_id).slice(-1)[0];
  pending.push({change_id:uuid(),kind,entity_id,parent_ids:last?[last.change_id]:parents,modified_at:!(key in base)&&!parents.length&&untouched(kind,entity_id,local[key])?"1970-01-01T00:00:00.000Z":new Date().toISOString(),deleted:!(key in local),payload:local[key]??null});
 }
 return {...journal,base:local,pending};
}
function priority(e){return e.deleted?2:e.kind==="subject"&&e.payload?.archived?1:0}
function reconcile(data,events){
 const superseded=new Set(events.flatMap(e=>e.parent_ids)),heads={},winners={};
 for(const e of events){
  if(superseded.has(e.change_id)||!groups[e.kind])continue;
  const k=JSON.stringify([e.kind,e.entity_id]),prev=winners[k];
  (heads[k]??=[]).push(e.change_id);
  if(!prev||priority(e)>priority(prev)||priority(e)===priority(prev)&&(Date.parse(e.modified_at)>Date.parse(prev.modified_at)||Date.parse(e.modified_at)===Date.parse(prev.modified_at)&&e.change_id>prev.change_id))winners[k]=e;
 }
 const result={...data,subjects:[],manualRecords:[],sessions:[],plans:[],goals:{},settings:data.settings||{}};
 for(const e of Object.values(winners))if(!e.deleted){
  const dest=result[groups[e.kind]];
  if(Array.isArray(dest))dest.push(e.payload);else Object.defineProperty(dest,e.entity_id,{value:e.payload.value,enumerable:true,configurable:true});
 }
 return {data:result,journal:{base:flatten(result),heads,pending:[]}};
}
if(typeof module!=="undefined")module.exports={collect,reconcile};
