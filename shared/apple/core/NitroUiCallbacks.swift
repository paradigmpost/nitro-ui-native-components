// A JS callback prop arrives as a Nitro `Callback`. The controls keep plain Swift closures, so
// each prop setter adapts it once. `callAndForget` never waits on JS, and reports an error to
// Nitro's global handler.

import NitroModules

func nitroUiFunction(_ callback: (any Callback<(), Void>)?) -> (() -> Void)? {
  guard let callback else { return nil }
  return { callback.callAndForget(()) }
}

func nitroUiFunction<A>(_ callback: (any Callback<A, Void>)?) -> ((A) -> Void)? {
  guard let callback else { return nil }
  return { a in callback.callAndForget(a) }
}

func nitroUiFunction<A, B>(_ callback: (any Callback<(A, B), Void>)?) -> ((A, B) -> Void)? {
  guard let callback else { return nil }
  return { a, b in callback.callAndForget((a, b)) }
}

func nitroUiFunction<A, B, C>(_ callback: (any Callback<(A, B, C), Void>)?) -> ((A, B, C) -> Void)? {
  guard let callback else { return nil }
  return { a, b, c in callback.callAndForget((a, b, c)) }
}

func nitroUiFunction<A, B, C, D>(
  _ callback: (any Callback<(A, B, C, D), Void>)?
) -> ((A, B, C, D) -> Void)? {
  guard let callback else { return nil }
  return { a, b, c, d in callback.callAndForget((a, b, c, d)) }
}
