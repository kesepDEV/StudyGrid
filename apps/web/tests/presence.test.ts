import test from "node:test";
import assert from "node:assert/strict";
import {decide,type Presence} from "../lib/presence";

const p=(x:Partial<Presence>):Presence=>({state:'running',key:'k',device:'other',at:0,...x});
test("a newer session on another device ends this one at its start",()=>{
 assert.deepEqual(decide(p({start:2000,subject:'bio'}),{key:'me:1000',start:1000},'me').stopAt,2000);
});
test("an older remote session makes this device reclaim focus",()=>{
 assert.equal(decide(p({start:500}),{key:'me:1000',start:1000},'me').announce,'running');
});
test("idle device shows the remote session and clears a stale own claim",()=>{
 assert.equal(decide(p({start:1}),null,'me').remote?.device,'other');
 assert.equal(decide(p({device:'me'}),null,'me').announce,'idle');
 assert.equal(decide(p({state:'idle'}),null,'me').remote,null);
});
test("running device re-announces when the latest row is not its own session",()=>{
 assert.equal(decide(null,{key:'me:1',start:1},'me').announce,'running');
 assert.equal(decide(p({device:'me',key:'me:1'}),{key:'me:1',start:1},'me').announce,undefined);
});
