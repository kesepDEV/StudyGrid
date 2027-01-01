import test from "node:test";
import assert from "node:assert/strict";
import {collect,reconcile} from "../../../shared/sync";
import {emptyStore} from "../lib/model";
import {snapshot,project} from "../lib/backup";
import {ambientDefaults} from "../app/planner";
test("two replica edits survive restart, replay and concurrent removal",()=>{
 const data=snapshot(emptyStore(),{plans:[],goals:{math:30}},ambientDefaults).data;
 const initial=collect(data,{},()=>crypto.randomUUID());
 const a=reconcile(data,initial.pending!);
 assert.equal(collect(a.data,a.journal,()=>crypto.randomUUID()).pending!.length,0);
 const edit=collect({...a.data,goals:{math:60}},a.journal,()=>crypto.randomUUID());
 const del=collect({...a.data,goals:{}},a.journal,()=>crypto.randomUUID());
 const history=[...initial.pending!,...JSON.parse(JSON.stringify(edit.pending)),...del.pending!];
 assert.deepEqual(reconcile(data,history).data.goals,{});
 assert.deepEqual(reconcile(data,history.reverse()).data.goals,{});
});
test("overlapping confirmed sessions count each millisecond once",()=>{
 const store=emptyStore();store.sessions=['a','b'].map((id,i)=>({id,plan:null,subject:'math',spans:[[1700000000000+i*500,1000]]}));
 const total=Object.values(project(store).cells).reduce((n,c)=>n+Object.values(c.portions||{}).reduce((a,b)=>a+b,0),0);
 assert.equal(total,1500);
});
test("archived subject wins against an independently seeded active copy",()=>{
 const data=snapshot(emptyStore(),{plans:[],goals:{}},ambientDefaults).data;
 const seed=collect(data,{},()=>crypto.randomUUID());
 const replica=reconcile(data,seed.pending!);
 replica.data.subjects=replica.data.subjects.map(s=>({...s,archived:true}));
 const archived=collect(replica.data,replica.journal,()=>crypto.randomUUID());
 const stale=collect(data,{},()=>crypto.randomUUID());
 assert(reconcile(data,[...seed.pending!,...archived.pending!,...stale.pending!]).data.subjects.every(s=>s.archived));
});
test("a later session wins where it overlaps an earlier, forgotten one",()=>{
 const store=emptyStore(),t0=new Date('2026-11-25T14:50:00').getTime(),h=3600000;
 store.subjects=[...store.subjects,{id:'physics',name:'물리',color:'#f472b6'},{id:'bio',name:'생명',color:'#60a5fa'}];
 store.sessions=[{id:'p',plan:null,subject:'physics',spans:[[t0,7*h]]},{id:'b',plan:null,subject:'bio',spans:[[t0+1.5*h,h]]}];
 const cells=Object.values(project(store).cells);
 const count=(id:string)=>cells.filter(c=>c.subject===id).length;
 assert.equal(count('bio'),12);
 assert.equal(count('physics'),72);
 const total=cells.reduce((n,c)=>n+Object.values(c.portions||{}).reduce((a,b)=>a+b,0),0);
 assert.equal(total,7*h);
});
const id=()=>crypto.randomUUID();
test("Ambient settings stay on the device and old setting entries are not turned into deletions",()=>{
 const data=snapshot(emptyStore(),{plans:[],goals:{}},ambientDefaults).data;
 const old={change_id:'s',kind:'setting',entity_id:'brightness',parent_ids:[],modified_at:new Date().toISOString(),deleted:false,payload:{value:100}};
 const merged=reconcile(data,[...collect(data,{},id).pending!,old]);
 assert.equal(merged.data.settings.brightness,ambientDefaults.brightness);
 const legacy={base:{...merged.journal.base,'["setting","brightness"]':{value:100}},heads:{}};
 assert.equal(collect({...data,...merged.data},legacy,id).pending!.length,0);
});
test("a new install's default subjects never undo a rename",()=>{
 const data=snapshot(emptyStore(),{plans:[],goals:{}},ambientDefaults).data,first=collect(data,{},id).pending!,a=reconcile(data,first);
 const renamed={...a.data,subjects:a.data.subjects.map(s=>s.id==='math'?{...s,name:'수학 II',color:'#ff0000'}:s)};
 const edit=collect(renamed,a.journal,id).pending!;
 // Android's default copies carry archived:false
 const fresh=collect({...data,subjects:data.subjects.map(s=>({...s,archived:false}))},{},id).pending!;
 const out=reconcile(data,[...first,...edit,...fresh]).data.subjects.find(s=>s.id==='math')!;
 assert.equal(out.name,'수학 II');assert.equal(out.color,'#ff0000');
});
test("a store that failed to load does not delete everything",()=>{
 const store=emptyStore();store.subjects.push({id:'phy',name:'물리',color:'#b45387'});store.sessions=[{id:'x',plan:null,subject:'phy',spans:[[1700000000000,1000]]}];
 const data=snapshot(store,{plans:[],goals:{}},ambientDefaults).data,a=reconcile(data,collect(data,{},id).pending!);
 const blank=snapshot(emptyStore(),{plans:[],goals:{}},ambientDefaults).data;
 for(const d of [blank,{...blank,subjects:[]}])assert(!collect(d,a.journal,id).pending!.some(e=>e.deleted));
 // Removing the only session by hand still syncs as a deletion.
 assert.equal(collect({...a.data,sessions:[]},a.journal,id).pending!.filter(e=>e.deleted).length,1);
});
