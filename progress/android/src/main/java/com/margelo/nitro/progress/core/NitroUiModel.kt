package com.margelo.nitro.progress.core

/**
 * A component's per-instance state. One model per view, never replaced: subclasses hold
 * `mutableStateOf` properties, so a write invalidates only the composables that read it.
 */
abstract class NitroUiModel {
  /**
   * Called on recycle: put every field back to its default, or the reused view shows the
   * previous row's state before its first props arrive.
   */
  abstract fun reset()
}
