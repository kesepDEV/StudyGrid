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
