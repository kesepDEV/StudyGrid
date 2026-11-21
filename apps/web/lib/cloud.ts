import {createClient} from '@supabase/supabase-js';
import {cellKey,Cell,Store,Subject} from './model';
const url=process.env.NEXT_PUBLIC_SUPABASE_URL, key=process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
export const cloud=url&&key?createClient(url,key):null;
export async function exchange(userId:string,store:Store):Promise<Store>{
 if(!cloud)throw new Error('Supabase 설정이 필요합니다.');
 const subjects=store.subjects.map(s=>({user_id:userId,...s}));
 const sr=await cloud.from('subjects').upsert(subjects,{onConflict:'user_id,id'});if(sr.error)throw sr.error;
 const cells=Object.values(store.cells).map(c=>({user_id:userId,day:c.day,slot:c.slot,subject:c.subject,updated_at:c.updatedAt}));
 // SQL RPC checks timestamps atomically so a stale device cannot overwrite newer cells.
 for(let offset=0;offset<cells.length;offset+=500){const r=await cloud.rpc('merge_cells',{items:cells.slice(offset,offset+500)});if(r.error)throw r.error;}
 const s=await cloud.from('subjects').select('id,name,color');if(s.error)throw s.error;
 const remote:Store={subjects:s.data as Subject[],cells:{}};
 for(let offset=0;;offset+=1000){
  const c=await cloud.from('cells').select('day,slot,subject,updated_at').order('day').order('slot').range(offset,offset+999);if(c.error)throw c.error;
  for(const row of c.data){const value:Cell={day:row.day,slot:row.slot,subject:row.subject,updatedAt:Number(row.updated_at)};remote.cells[cellKey(value.day,value.slot)]=value;}
  if(c.data.length<1000)break;
 }
 return remote;
}
