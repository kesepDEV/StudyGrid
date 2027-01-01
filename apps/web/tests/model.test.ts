import test from 'node:test';
import assert from 'node:assert/strict';
import {cellKey,emptyStore,paint,merge,stopTimer,totals,withRunning} from '../lib/model';
test('24 hours contain exactly 288 distinct five minute cells',()=>{const s=paint(emptyStore(),'2026-11-21',Array.from({length:288},(_,i)=>i),'math',1);assert.equal(Object.keys(s.cells).length,288);assert.equal(totals(s,'2026-11-21').math,1440);assert.throws(()=>paint(s,'2026-11-21',[288],'math'));});
test('erase remains a tombstone and newer edits win',()=>{const a=paint(emptyStore(),'2026-11-21',[0],'math',100);const b=paint(emptyStore(),'2026-11-21',[0],null,200);assert.equal(merge(a,b).cells[cellKey('2026-11-21',0)].subject,null);assert.equal(merge(b,a).cells[cellKey('2026-11-21',0)].subject,null);assert.deepEqual(totals(b,'2026-11-21'),{});});
test('server value wins timestamp ties so devices converge',()=>{const local=paint(emptyStore(),'2026-11-21',[0],'math',100);const server=paint(emptyStore(),'2026-11-21',[0],'english',100);assert.equal(merge(local,server).cells[cellKey('2026-11-21',0)].subject,'english');});
test('timer records completed blocks across midnight without rounding up',()=>{const start=new Date(2026,10,21,23,55).getTime();const s=stopTimer(emptyStore(),{start,subject:'math'},start+11*60000);assert.equal(totals(s,'2026-11-21').math,5);assert.equal(totals(s,'2026-11-22').math,5);assert.deepEqual(stopTimer(emptyStore(),{start,subject:'math'},start+299999).cells,{});});
test('statistics filter exact inclusive dates and overwrites do not double count',()=>{let s=paint(emptyStore(),'2026-11-20',[0,1],'math',1);s=paint(s,'2026-11-21',[0],'english',2);s=paint(s,'2026-11-21',[0],'korean',3);assert.deepEqual(totals(s,'2026-11-20','2026-11-21'),{math:10,korean:5});assert.deepEqual(totals(s,'2026-11-21'),{korean:5});});

test("today's totals include only today's part of a running session",()=>{
 const day='2026-11-29',midnight=new Date(day+'T00:00:00').getTime();
 const base={math:30};
 assert.deepEqual(withRunning(base,day,null,midnight+3600e3),base);
 assert.deepEqual(withRunning(base,day,{start:midnight+600e3,subject:'math'},midnight+1800e3),{math:50});
 // Started 61 minutes before midnight: only the 12 minutes after midnight count today.
 assert.deepEqual(withRunning({},day,{start:midnight-61*60e3,subject:'bio'},midnight+12*60e3),{bio:12});
});
test('a paused timer keeps its finished stretches and a long one asks',async()=>{
 const {runSpans,runElapsed,forgotten,trimSpans,withRunning}=await import('../lib/model');
 const h=3600000,t=new Date('2026-12-01T10:00:00').getTime();
 const paused={start:t,subject:'math',parts:[[t,h]] as [number,number][],since:null};
 assert.equal(runElapsed(paused,t+9*h),h);assert.equal(forgotten(paused,t+9*h),false);
 const resumed={...paused,since:t+2*h};
 assert.deepEqual(runSpans(resumed,t+3*h),[[t,h],[t+2*h,h]]);
 assert.deepEqual(runSpans(resumed,t+h/2),[[t,h/2]]);
 assert.equal(withRunning({},'2026-12-01',resumed,t+3*h).math,120);
 // A timer saved by an older version has neither parts nor since.
 const old={start:t,subject:'math'};
 assert.equal(runElapsed(old,t+5*h),5*h);assert.equal(forgotten(old,t+5*h),true);assert.equal(forgotten(old,t+3*h),false);
 assert.deepEqual(trimSpans([[t,h],[t+2*h,h]],t+2.5*h),[[t,h],[t+2*h,h/2]]);
});
