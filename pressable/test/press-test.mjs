// Tests the press state machine and nested-press arbitration (src/pressSession.ts) without a
// device: recognizers are mocks driven through the state sequence NitroUI's
// LongPressGestureRecognizer reports, and taps from its TapGestureRecognizer (iOS).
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
// The session imports React only through instance.ts's and layout.ts's hooks, which it never calls.
const MOCKS = {
  'nitro-ui-renderer':
    'export const GestureRecognizerState = { Possible: 0, Began: 1, Changed: 2, Ended: 3, Cancelled: 4, Failed: 5 };',
  react: 'const hook = () => {}; export { hook as useCallback, hook as useImperativeHandle, hook as useLayoutEffect, hook as useMemo, hook as useRef };',
};
const bundle = await rolldown({
  input: path.join(root, 'src/pressSession.ts'),
  platform: 'node',
  logLevel: 'silent',
  plugins: [
    {
      name: 'mocks',
      resolveId: (id) => (id in MOCKS ? `\0mock:${id}` : null),
      load: (id) => (id.startsWith('\0mock:') ? MOCKS[id.slice('\0mock:'.length)] : null),
    },
  ],
});
const out = path.join(os.tmpdir(), `press-test-${process.pid}.mjs`);
const { output } = await bundle.generate({ format: 'esm' });
fs.writeFileSync(out, output[0].code);
const { attachPress } = await import(out);
fs.rmSync(out);

const State = { Began: 1, Ended: 3, Cancelled: 4 };
const view = { getFrameInWindow: () => ({ x: 10, y: 20, width: 100, height: 40 }) };
const nextTask = (ms = 0) => new Promise((resolve) => setTimeout(resolve, ms));

/** A mock recognizer at a nesting depth, recording which handlers ran. */
function pressable(depth, { handlers = true, delayLongPress } = {}) {
  const log = [];
  const recognizer = { state: 0, onLongPress: undefined };
  const tap = { onTap: undefined };
  const record = (name) => (event) => log.push(`${name}@${event.nativeEvent.pageX},${event.nativeEvent.pageY}`);
  const detach = attachPress(recognizer, {
    getDepth: () => depth,
    getHandlers: () =>
      handlers
        ? { onPressIn: record('in'), onPressOut: record('out'), onPress: record('press'), onLongPress: record('long'), delayLongPress }
        : {},
    getInstance: () => null,
    setPressed: (pressed) => log.push(pressed ? 'pressed' : 'released'),
  }, tap);
  const send = (state) => {
    recognizer.state = state;
    recognizer.onLongPress?.(recognizer, view);
  };
  const sendTap = () => tap.onTap?.(tap, view);
  return { log, send, sendTap, detach, recognizer, tap };
}

test('a single press runs press-in, press-out, then press, at the view centre', async () => {
  const p = pressable(1);
  p.send(State.Began);
  await nextTask();
  p.send(State.Ended);
  assert.deepEqual(p.log, ['pressed', 'in@60,40', 'released', 'out@60,40', 'press@60,40']);
});

test('nested pressables: only the deepest acts (overlay > content claim > item)', async () => {
  const overlay = pressable(1);
  const content = pressable(2, { handlers: false });
  const item = pressable(3);
  for (const p of [overlay, content, item]) p.send(State.Began);
  await nextTask();
  for (const p of [overlay, content, item]) p.send(State.Ended);
  assert.deepEqual(overlay.log, []);
  assert.deepEqual(content.log, []);
  assert.deepEqual(item.log, ['pressed', 'in@60,40', 'released', 'out@60,40', 'press@60,40']);
});

test('a claiming view stops the overlay behind it', async () => {
  const overlay = pressable(1);
  const content = pressable(2, { handlers: false });
  overlay.send(State.Began);
  content.send(State.Began);
  await nextTask();
  overlay.send(State.Ended);
  content.send(State.Ended);
  assert.deepEqual(overlay.log, []);
});

test('order of native callbacks does not matter', async () => {
  const item = pressable(3);
  const overlay = pressable(1);
  item.send(State.Began);
  overlay.send(State.Began);
  await nextTask();
  overlay.send(State.Ended);
  item.send(State.Ended);
  assert.deepEqual(overlay.log, []);
  assert.ok(item.log.includes('press@60,40'));
});

test('a press that ends before its group resolves still fires', () => {
  const p = pressable(1);
  p.send(State.Began);
  p.send(State.Ended);
  assert.deepEqual(p.log, ['pressed', 'in@60,40', 'released', 'out@60,40', 'press@60,40']);
});

test('a cancelled press (scroll, moved away) has no press', async () => {
  const p = pressable(1);
  p.send(State.Began);
  await nextTask();
  p.send(State.Cancelled);
  assert.deepEqual(p.log, ['pressed', 'in@60,40', 'released', 'out@60,40']);
});

test('a long press fires onLongPress after delayLongPress, and then no press', async () => {
  const p = pressable(1, { delayLongPress: 20 });
  p.send(State.Began);
  await nextTask(60);
  p.send(State.Ended);
  assert.deepEqual(p.log, ['pressed', 'in@60,40', 'long@60,40', 'released', 'out@60,40']);
});

test('separate touches resolve separately', async () => {
  const a = pressable(1);
  const b = pressable(5);
  a.send(State.Began);
  await nextTask();
  a.send(State.Ended);
  b.send(State.Began);
  await nextTask();
  b.send(State.Ended);
  assert.ok(a.log.includes('press@60,40'));
  assert.ok(b.log.includes('press@60,40'));
});

test('a tap (released before the long press began, iOS) runs the whole press', async () => {
  const p = pressable(1);
  p.sendTap();
  await nextTask();
  assert.deepEqual(p.log, ['pressed', 'in@60,40', 'out@60,40', 'press@60,40']);
  await nextTask(120);
  assert.deepEqual(p.log.at(-1), 'released');
});

test('nested taps: only the deepest acts', async () => {
  const overlay = pressable(1);
  const content = pressable(2, { handlers: false });
  const item = pressable(3);
  for (const p of [item, overlay, content]) p.sendTap();
  await nextTask();
  assert.deepEqual(overlay.log, []);
  assert.deepEqual(content.log, []);
  assert.deepEqual(item.log, ['pressed', 'in@60,40', 'out@60,40', 'press@60,40']);
});

test('detaching removes the callbacks', () => {
  const p = pressable(1);
  p.detach();
  assert.equal(p.recognizer.onLongPress, undefined);
  assert.equal(p.tap.onTap, undefined);
});
