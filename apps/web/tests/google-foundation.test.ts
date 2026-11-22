import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {PGlite} from '@electric-sql/pglite';
import {createHash} from 'node:crypto';
import {createGoogleNonce,finishGoogleLogin} from '../lib/google-auth';

test('GIS receives a SHA-256 nonce while Supabase receives the raw challenge',async()=>{
 const first=await createGoogleNonce();
 const second=await createGoogleNonce();
 assert.match(first.raw,/^[0-9a-f]{64}$/);
 assert.notEqual(first.raw,second.raw);
 assert.equal(first.hashed,createHash('sha256').update(first.raw).digest('hex'));
});

test('OAuth callback handles cancellation and absent code',async()=>{
 await assert.rejects(finishGoogleLogin(new URL('https://example.com/auth/callback?error=access_denied')),/취소/);
 await assert.rejects(finishGoogleLogin(new URL('https://example.com/auth/callback')),/다시 시작/);
});

test('Foundation isolates rows and supports tombstones',async()=>{
 const db=new PGlite();
 try{
  await db.exec(`create role anon; create role authenticated; create schema auth;
   create table auth.users(id uuid primary key);
   create function auth.uid() returns uuid language sql as $$select current_setting('app.uid',true)::uuid$$;
   grant usage on schema auth to authenticated;
   insert into auth.users values ('00000000-0000-0000-0000-000000000001'),('00000000-0000-0000-0000-000000000002');`);
  await db.exec(await readFile(new URL('../../../supabase/migrations/20261123000100_studygrid_auth_foundation.sql',import.meta.url),'utf8'));
  await db.exec("set role authenticated; set app.uid='00000000-0000-0000-0000-000000000001'; insert into studygrid_subjects(name,color) values ('Math','#FFFFFF'); update studygrid_subjects set deleted_at=now()");
  assert.equal((await db.query('select id from studygrid_subjects where deleted_at is not null')).rows.length,1);
  await db.exec("set app.uid='00000000-0000-0000-0000-000000000002'");
  assert.equal((await db.query('select id from studygrid_subjects')).rows.length,0);
  await assert.rejects(db.exec("insert into studygrid_subjects(user_id,name,color) values ('00000000-0000-0000-0000-000000000001','Math','#FFFFFF')"),/row-level security/);
 }finally{await db.close();}
});
