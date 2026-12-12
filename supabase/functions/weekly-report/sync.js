const groups={subject:"subjects",record:"manualRecords",session:"sessions",plan:"plans",goal:"goals",setting:"settings"};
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
 const local=flatten(data),base=journal.base||{},pending=[...(journal.pending||[])];
 for(const key of new Set([...Object.keys(base),...Object.keys(local)])){
  if(JSON.stringify(canonical(base[key]))===JSON.stringify(canonical(local[key])))continue;
  const [kind,entity_id]=JSON.parse(key),parents=journal.heads?.[key]||[];
  const last=pending.filter(e=>e.kind===kind&&e.entity_id===entity_id).slice(-1)[0];
  pending.push({change_id:uuid(),kind,entity_id,parent_ids:last?[last.change_id]:parents,modified_at:new Date().toISOString(),deleted:!(key in local),payload:local[key]??null});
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
 const result={...data,subjects:[],manualRecords:[],sessions:[],plans:[],goals:{},settings:{}};
 for(const e of Object.values(winners))if(!e.deleted){
  const dest=result[groups[e.kind]];
  if(Array.isArray(dest))dest.push(e.payload);else Object.defineProperty(dest,e.entity_id,{value:e.payload.value,enumerable:true,configurable:true});
 }
 return {data:result,journal:{base:flatten(result),heads,pending:[]}};
}
if(typeof module!=="undefined")module.exports={collect,reconcile};
export default {collect,reconcile};
