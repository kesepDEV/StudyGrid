import test from "node:test";
import assert from "node:assert/strict";
import {codeFrom} from "../lib/guardian";
test("guardian codes come from QR links or typed digits",()=>{
 assert.equal(codeFrom('https://stdgrid.vercel.app/?guardian=482913'),'482913');
 assert.equal(codeFrom('482 913'),'482913');
 assert.equal(codeFrom(' 482913 '),'482913');
 assert.equal(codeFrom('48291'),null);
 assert.equal(codeFrom('https://example.com/'),null);
});
