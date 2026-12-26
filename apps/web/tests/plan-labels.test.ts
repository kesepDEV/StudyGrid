import test from 'node:test';
import assert from 'node:assert/strict';
import {planLabels} from '../app/Calendar';

const subjects=[{id:'math',name:'수학',color:'#6366f1'},{id:'en',name:'영어',color:'#0d9488'}] as never;
const ev=(id:string,summary:string,s:string,e:string)=>({id,summary,start:{dateTime:'2026-12-30T'+s+':00+09:00'},end:{dateTime:'2026-12-30T'+e+':00+09:00'},etag:'',source:'c'}) as never;

test('one label per /sg event on its widest hour row, subject name first', ()=>{
 process.env.TZ='Asia/Seoul';
 const l=planLabels([ev('a','/sg수학 공수1 Th8~11','16:00','19:15'),ev('b','/sg영어 V 올인원 3강','19:30','20:40'),ev('c','가족 저녁','12:00','13:00')],subjects,'2026-12-30');
 assert.deepEqual(l.map(x=>[x.hour,x.from,x.len,x.text]),[[16,0,12,'수학 · 공수1 Th8~11'],[20,0,8,'영어 · V 올인원 3강']]);
});
