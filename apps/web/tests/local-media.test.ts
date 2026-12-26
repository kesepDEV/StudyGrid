import test from 'node:test';
import assert from 'node:assert/strict';
import {appName,toTrack,LOCAL_MEDIA} from '../lib/localMedia';

test('PC media helper state becomes a player track', ()=>{
 assert.equal(toTrack({session:false}),null);
 const t=toTrack({session:true,app:'Spotify.exe',title:'Ditto',artist:'NewJeans',album:'OMG',playing:true,position:61000,duration:185000,observed:1000,prev:true,next:true,art:3});
 assert.equal(t?.name,'Ditto');assert.equal(t?.app,'Spotify');assert.equal(t?.art,LOCAL_MEDIA+'/art?v=3');assert.equal(t?.url,'');
 assert.equal(toTrack({session:true,app:'x',title:'',artist:'',album:'',playing:false,position:0,duration:0,observed:0,prev:false,next:false,art:0}),null);
 assert.equal(appName('Chrome'),'Chrome');assert.equal(appName('C:\\\\Apps\\\\Melon.exe'),'Melon');assert.equal(appName('Foo.exe'),'Foo');
});
