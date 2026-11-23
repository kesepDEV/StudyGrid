import test from 'node:test';
import assert from 'node:assert/strict';
import {plannedSlots,studySubject} from '../app/Calendar';
const courses=[{id:'a',name:'화학',color:'#112233'},{id:'b',name:'화학 II',color:'#445566'}];
test('sg marker requires registered subject and uses longest whole name',()=>{
 assert.equal(studySubject('/sg화학 II 복습',courses)?.id,'b');
 assert.equal(studySubject('/sg화학',courses)?.id,'a');
 for(const t of ['화학',' /sg화학','/sg미술','/sg화학실험'])assert.equal(studySubject(t,courses),undefined);
});
test('five-minute projection follows edits and deletion without mutating records',()=>{
 const e={id:'e',etag:'v1',summary:'/sg화학 II 복습',source:'c',start:{dateTime:'2026-11-23T09:04:00'},end:{dateTime:'2026-11-23T09:10:00'}};
 assert.deepEqual([...plannedSlots([e],courses,'2026-11-23').keys()],[108,109]);
 assert.deepEqual([...plannedSlots([{...e,end:{dateTime:'2026-11-23T09:05:00'}}],courses,'2026-11-23').keys()],[108]);
 assert.equal(plannedSlots([],courses,'2026-11-23').size,0);
});
