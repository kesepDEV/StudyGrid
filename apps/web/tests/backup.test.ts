import test from 'node:test';
import assert from 'node:assert/strict';
import {restoreBackup} from '../../../shared/backup';
import {snapshot,project,commit} from '../lib/backup';
import {emptyStore} from '../lib/model';
import {ambientDefaults} from '../app/planner';
const base=()=>snapshot(emptyStore(),{plans:[],goals:{}},ambientDefaults);
for(const source of ['android','web'])for(const target of ['android','web'])test(source+' → '+target+' keeps ms, references and idempotent merge',()=>{
 const current=base(),file=base();current.sourcePlatform=target;file.sourcePlatform=source;
 file.data.subjects[0].name='다른 과목';
 file.data.plans.push({id:'p',title:'학습',subject:'math',estimate:15,day:'2026-11-23',done:true,progress:2,target:4,actualSeconds:3});
 file.data.sessions.push({id:'s',subject:'math',plan:'p',spans:[[1795435200123,12345]]});
 file.data.calendarLinks.push({calendar:'cal',event:'a',plan:'p',start:1,end:2,updatedAt:0});
 const data=restoreBackup(current,file,false);
 assert.equal(data.sessions[0].subject,data.plans[0].subject);assert.notEqual(data.plans[0].subject,'math');
 assert.deepEqual(restoreBackup({...current,data},file,false),data);
 assert.deepEqual(restoreBackup(current,file,true).sessions,file.data.sessions);
 const view=project({...emptyStore(),sessions:data.sessions});assert.equal(Object.values(view.cells).reduce((sum,c)=>sum+Object.values(c.portions||{}).reduce((a,b)=>a+b,0),0),12345);
});
test('invalid file and quota failure leave destination untouched',()=>{
 const current=base();assert.throws(()=>restoreBackup(current,{...current,schemaVersion:7},true));
 const bad=base();bad.data.sessions=[{id:'a',subject:'unknown',plan:null,spans:[[0,123]]}];assert.throws(()=>restoreBackup(current,bad,true));
 const before=JSON.stringify(current);Object.defineProperty(globalThis,'localStorage',{configurable:true,value:{setItem:()=>{throw Error('quota')}}});try{assert.throws(()=>commit(null,current.data));assert.equal(JSON.stringify(current),before)}finally{Reflect.deleteProperty(globalThis,'localStorage')}
});
