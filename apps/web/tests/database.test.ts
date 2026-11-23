import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {PGlite} from '@electric-sql/pglite';

test('PostgreSQL migration: isolation, timestamps, tombstones, constraints',async()=>{
 const db=new PGlite();
 try{
 await db.exec(`create role anon; create role authenticated;
 create schema auth; create table auth.users(id uuid primary key);
 create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
 grant usage on schema auth,public to authenticated,anon; grant execute on function auth.uid() to authenticated;
 insert into auth.users values ('11111111-1111-4111-8111-111111111111'),('22222222-2222-4222-8222-222222222222');`);
 await db.exec(await readFile(new URL('../../../supabase/migrations/001_studygrid.sql',import.meta.url),'utf8'));
 const a='11111111-1111-4111-8111-111111111111',b='22222222-2222-4222-8222-222222222222';
 await db.exec(await readFile(new URL('../../../supabase/migrations/20261123000200_studygrid_changes.sql',import.meta.url),'utf8'));
 await db.exec(`set role authenticated; set request.jwt.claim.sub='${a}';`);
 const append="insert into studygrid_changes(change_id,kind,entity_id,modified_at,payload) values($1,'plan','plan1',now(), '{}')";
 await db.query(append,[a]);
 await assert.rejects(db.query(append,[a]));
 await db.exec(`set request.jwt.claim.sub='${b}'`);
 assert.equal((await db.query('select * from studygrid_changes')).rows.length,0);
 await db.query(append,[a]); // Same operation ID is independent in each account.
 await assert.rejects(db.query('delete from studygrid_changes')); await db.exec(`set role authenticated; set request.jwt.claim.sub='${a}'; insert into public.subjects values('${a}','math','수학','#6366f1');`);
 const write=(uid:string,slot:number,subject:string|null,time:number)=>db.query('select public.merge_cells($1::jsonb)',[JSON.stringify([{user_id:uid,day:'2026-11-21',slot,subject,updated_at:time}])]);
 await write(a,0,'math',200);await write(a,0,'math',100);
 assert.equal((await db.query<{updated_at:number}>('select updated_at from public.cells')).rows[0].updated_at,200);
 await write(a,0,null,300);await write(a,0,'math',250);
 assert.equal((await db.query<{subject:string|null}>('select subject from public.cells')).rows[0].subject,null);
 await assert.rejects(write(b,0,null,400),/row-level security/);
 await assert.rejects(write(a,288,null,400),/check constraint/);
 await db.exec(`set request.jwt.claim.sub='${b}';`);
 assert.equal((await db.query('select * from public.cells')).rows.length,0);
 assert.equal((await db.query('select * from public.subjects')).rows.length,0);
 await db.exec('reset role; set role anon');
 await assert.rejects(db.query(`select public.merge_cells('[]'::jsonb)`),/permission denied/);
 }finally{await db.close()}
});
