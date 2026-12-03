// Tests the hitSlop layout split (src/hitSlop.ts) in Node.
// Usage, from nitro-primitives or a NitroUI checkout: node <this file>
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { createRequire } from 'node:module';
import os from 'node:os';

// This package installs nothing of its own: Rolldown comes from the checkout the test runs in
// (nitro-primitives, or a NitroUI checkout it is synced into).
const { rolldown } = await import(createRequire(path.join(process.cwd(), 'noop.js')).resolve('rolldown'));

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const bundle = await rolldown({ input: path.join(root, 'src/hitSlop.ts'), platform: 'node', logLevel: 'silent' });
const out = path.join(os.tmpdir(), `hitslop-test-${process.pid}.mjs`);
const { output } = await bundle.generate({ format: 'esm' });
fs.writeFileSync(out, output[0].code);
const { normalizeHitSlop, splitForHitSlop } = await import(out);
fs.rmSync(out);
console.warn = () => {}; // the dev warnings are expected here

test('a number or partial insets normalize; zero slop is none', () => {
  assert.deepEqual(normalizeHitSlop(4), { top: 4, right: 4, bottom: 4, left: 4 });
  assert.deepEqual(normalizeHitSlop({ top: 2 }), { top: 2, right: 0, bottom: 0, left: 0 });
  assert.equal(normalizeHitSlop(0), undefined);
  assert.equal(normalizeHitSlop(null), undefined);
});

test('placement goes to the wrapper, which is padded by the slop and pulled back by margins', () => {
  const { outer, inner } = splitForHitSlop({ position: 'absolute', top: 5, flex: 1, width: 20, padding: 2, margin: 4 }, normalizeHitSlop(10));
  assert.deepEqual(outer, {
    position: 'absolute', top: 5, flex: 1,
    marginTop: -6, paddingTop: 10, marginRight: -6, paddingRight: 10,
    marginBottom: -6, paddingBottom: 10, marginLeft: -6, paddingLeft: 10,
  });
  assert.deepEqual(inner, { width: 20, padding: 2 });
});

test('specific margins beat axis margins beat margin; auto margins keep no slop', () => {
  const { outer } = splitForHitSlop({ marginTop: 1, marginHorizontal: 2, margin: 3, marginBottom: 'auto' }, normalizeHitSlop(5));
  assert.equal(outer.marginTop, -4);
  assert.equal(outer.marginRight, -3);
  assert.equal(outer.marginLeft, -3);
  assert.equal(outer.marginBottom, 'auto');
  assert.equal(outer.paddingBottom, undefined);
});
