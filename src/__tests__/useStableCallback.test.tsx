import { describe, expect, it, jest } from '@jest/globals';

import { renderHook, run } from './renderHook';
import { useStableCallback } from '../core/useStableCallback';

type Handler = (value: boolean) => void;

describe('useStableCallback', () => {
  it('sends a function that does nothing for a missing handler', () => {
    const { result } = renderHook(() => useStableCallback<Handler>(undefined));
    expect(typeof result.current).toBe('function');
    expect(() => run(() => result.current(true))).not.toThrow();
  });

  it('sends the function itself, the way Nitro expects', () => {
    const { result } = renderHook(() => useStableCallback<Handler>(() => {}));
    expect(typeof result.current).toBe('function');
  });

  it('keeps one identity across renders', () => {
    const hook = renderHook(() => useStableCallback<Handler>(() => {}));
    const identity = hook.result.current;

    hook.rerender();
    hook.rerender();
    expect(hook.result.current).toBe(identity);
  });

  it('runs the handler of the latest render through the same function', () => {
    const seen: string[] = [];
    let handler: Handler = () => {
      seen.push('first');
    };
    const hook = renderHook(() => useStableCallback(handler));
    const wrapper = hook.result.current;

    run(() => wrapper(true));
    expect(seen).toEqual(['first']);

    handler = () => {
      seen.push('second');
    };
    hook.rerender();
    run(() => wrapper(true));

    expect(seen).toEqual(['first', 'second']);
    expect(hook.result.current).toBe(wrapper);
  });

  it('keeps its identity when a handler is added or removed', () => {
    const seen: string[] = [];
    let handler: Handler | undefined = () => {
      seen.push('called');
    };
    const hook = renderHook(() => useStableCallback(handler));
    const identity = hook.result.current;

    handler = undefined;
    hook.rerender();
    expect(hook.result.current).toBe(identity);
    run(() => identity(true));
    expect(seen).toEqual([]);

    handler = () => {
      seen.push('again');
    };
    hook.rerender();
    expect(hook.result.current).toBe(identity);
    run(() => identity(true));
    expect(seen).toEqual(['again']);
  });

  it('passes every argument through unchanged', () => {
    const handler = jest.fn((_value: boolean, _count: number) => {});
    const { result } = renderHook(() =>
      useStableCallback<(value: boolean, count: number) => void>(handler)
    );
    run(() => result.current(true, 7));
    expect(handler).toHaveBeenCalledWith(true, 7);
  });
});
