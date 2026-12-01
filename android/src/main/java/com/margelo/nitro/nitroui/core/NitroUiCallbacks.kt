package com.margelo.nitro.nitroui.core

import com.margelo.nitro.core.Callback
import com.margelo.nitro.core.callAndForget

// A JS callback prop arrives as a Nitro `Callback`. The controls keep plain Kotlin functions,
// so each prop setter adapts it once. `callAndForget` is what the call operator uses for a void
// callback: it never waits on JS, and reports an error to Nitro's global handler.

internal fun Callback<() -> Unit>.asFunction(): () -> Unit = { callAndForget() }

internal fun <P1> Callback<(P1) -> Unit>.asFunction(): (P1) -> Unit = { p1 -> callAndForget(p1) }

internal fun <P1, P2> Callback<(P1, P2) -> Unit>.asFunction(): (P1, P2) -> Unit =
  { p1, p2 -> callAndForget(p1, p2) }

internal fun <P1, P2, P3> Callback<(P1, P2, P3) -> Unit>.asFunction(): (P1, P2, P3) -> Unit =
  { p1, p2, p3 -> callAndForget(p1, p2, p3) }

internal fun <P1, P2, P3, P4> Callback<(P1, P2, P3, P4) -> Unit>.asFunction(): (P1, P2, P3, P4) -> Unit =
  { p1, p2, p3, p4 -> callAndForget(p1, p2, p3, p4) }
