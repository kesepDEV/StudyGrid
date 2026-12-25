import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {parsePlans} from '../../../shared/plan-rules.js';

// 2026-12-25 is a Friday.
const subjects=[{id:'math',name:'수학'},{id:'en',name:'영어'},{id:'ko',name:'국어'},{id:'ch',name:'화학'}];
const p=(text:string,now=600)=>parsePlans(text,{today:'2026-12-25',now,subjects});

test('date, time, subject and duration in one line',()=>{
 const r=p('내일 7시 수학 2시간');
 assert.equal(r.complete,true);
 assert.deepEqual(r.items[0],{title:'수학 공부',subject:'math',day:'2026-12-26',startTime:'07:00',estimate:120,target:0});
});
test('afternoon words and half hours',()=>{
 assert.equal(p('오후 3시 반 영어 단어 50개').items[0].startTime,'15:30');
 assert.equal(p('저녁 8시 국어').items[0].startTime,'20:00');
 assert.equal(p('3시 화학').items[0].startTime,'15:00'); // bare 1–6 → afternoon
 assert.equal(p('밤 12시 수학').items[0].startTime,'00:00');
 assert.equal(p('19:30 영어').items[0].startTime,'19:30');
});
test('a morning hour that already passed today means tonight',()=>{
 assert.equal(p('8시 수학',10*60).items[0].startTime,'20:00');
 assert.equal(p('내일 8시 수학',10*60).items[0].startTime,'08:00');
});
test('ranges become the estimate',()=>{
 const i=p('내일 7시부터 9시까지 영어 독해').items[0];
 assert.equal(i.startTime,'07:00');assert.equal(i.estimate,120);assert.equal(i.title,'영어 독해');
 assert.equal(p('오후 2시~3시 반 수학').items[0].estimate,90);
});
test('durations in many forms',()=>{
 assert.equal(p('수학 1시간 반').items[0].estimate,90);
 assert.equal(p('수학 1.5시간').items[0].estimate,90);
 assert.equal(p('수학 두 시간').items[0].estimate,120);
 assert.equal(p('수학 45분').items[0].estimate,45);
 assert.equal(p('수학').items[0].estimate,30);
});
test('targets keep the words in the title',()=>{
 const i=p('수학 문제집 30문제').items[0];
 assert.equal(i.target,30);assert.equal(i.title,'수학 문제집 30문제');
 assert.equal(p('영어 단어 50개').items[0].target,50);
 assert.equal(p('국어 비문학 20쪽').items[0].target,20);
});
test('weekdays and dates',()=>{
 assert.equal(p('월요일 수학').items[0].day,'2026-12-28');
 assert.equal(p('금요일 수학').items[0].day,'2026-12-25');
 assert.equal(p('다음 주 수요일 영어').items[0].day,'2026-12-30');
 assert.equal(p('이번 주 토요일 영어').items[0].day,'2026-12-26');
 assert.equal(p('주말 국어').items[0].day,'2026-12-26');
 assert.equal(p('1월 3일 화학').items[0].day,'2027-01-03');
 assert.equal(p('1/5 화학').items[0].day,'2027-01-05');
 assert.equal(p('28일 수학').items[0].day,'2026-12-28');
 assert.equal(p('3일 수학').items[0].day,'2027-01-03');
 assert.equal(p('모레 수학').items[0].day,'2026-12-27');
});
test('several plans in one line share the date',()=>{
 const r=p('내일 수학 2시간, 영어 단어 30분 그리고 국어 비문학');
 assert.equal(r.items.length,3);
 assert.deepEqual(r.items.map(i=>[i.subject,i.day,i.estimate]),[['math','2026-12-26',120],['en','2026-12-26',30],['ko','2026-12-26',30]]);
});
test('unknown subject is left for the user (or AI) to pick',()=>{
 const r=p('내일 물리 문제집');
 assert.equal(r.complete,false);assert.equal(r.items[0].subject,null);assert.equal(r.items[0].title,'물리 문제집');
 assert.equal(p('').items.length,0);
});
test('the Edge Function copy is identical',()=>{
 assert.equal(readFileSync(new URL('../../../supabase/functions/_shared/plan-rules.js',import.meta.url),'utf8'),readFileSync(new URL('../../../shared/plan-rules.js',import.meta.url),'utf8'));
});
test('lines without a date go to the day open in the planner',()=>{
 const r=parsePlans('수학 2시간, 내일 영어',{today:'2026-12-25',day:'2026-12-31',now:600,subjects});
 assert.deepEqual(r.items.map(i=>i.day),['2026-12-31','2026-12-26']);
});
