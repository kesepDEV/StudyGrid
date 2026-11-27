import test from "node:test";
import assert from "node:assert/strict";
import {expired,type Live} from "../lib/live";
const row=(x:Partial<Live>):Live=>({id:'a',guardian_id:'g',child_id:'c',guardian_name:'엄마',state:'ringing',created_at:new Date(0).toISOString(),wait_until:null,offer:null,answer:null,ended_by:null,...x});
test("a request rings for 30 seconds and waits at most until wait_until",()=>{
 assert.equal(expired(row({}),29_000),false);
 assert.equal(expired(row({}),31_000),true);
 assert.equal(expired(row({state:'wait',wait_until:new Date(120_000).toISOString()}),100_000),false);
 assert.equal(expired(row({state:'wait',wait_until:new Date(120_000).toISOString()}),121_000),true);
 assert.equal(expired(row({state:'live'}),999_999),false);
});
