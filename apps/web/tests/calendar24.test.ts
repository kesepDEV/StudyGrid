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
test('next-event labels use minutes, then clock time, then dates',async()=>{
 const {eventLabel}=await import('../app/Calendar');
 const now=new Date(2026,10,25,10,0).getTime(),at=(d:number,h:number,m=0)=>({dateTime:new Date(2026,10,d,h,m).toISOString()});
 assert.equal(eventLabel({start:at(25,10,40)},now),'40분 후');
 assert.match(eventLabel({start:at(25,14,30)},now),/^오늘 14:30 · 4시간 후$/);
 assert.match(eventLabel({start:at(26,9)},now),/^내일 09:00$/);
 assert.match(eventLabel({start:at(27,9)},now),/^11월 27일 \(금\) 09:00$/);
 assert.equal(eventLabel({start:{date:'2026-11-25'}},now),'오늘 종일');
 assert.match(eventLabel({start:{date:'2026-11-28'}},now),/^11월 28일 \(토\) 종일$/);
});
