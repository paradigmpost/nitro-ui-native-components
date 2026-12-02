package com.margelo.nitro.nitroui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat

/**
 * Finds an app drawable by name, as React Native's `ResourceDrawableIdHelper` does: the name is
 * lower-cased with `-` as `_`, and the identifier is cached. Shared code cannot use React Native's,
 * because the NitroUI host has no React Native.
 */
internal object NitroUiDrawables {
  private val ids = HashMap<String, Int>()

  @SuppressLint("DiscouragedApi")
  @Synchronized
  fun resourceId(context: Context, name: String?): Int {
    if (name.isNullOrEmpty()) return 0
    val normalized = name.lowercase().replace("-", "_")
    ids[normalized]?.let { return it }
    val id = context.resources.getIdentifier(normalized, "drawable", context.packageName)
    ids[normalized] = id
    return id
  }

  fun drawable(context: Context, name: String?): Drawable? {
    val id = resourceId(context, name)
    return if (id > 0) ResourcesCompat.getDrawable(context.resources, id, context.theme) else null
  }
}
