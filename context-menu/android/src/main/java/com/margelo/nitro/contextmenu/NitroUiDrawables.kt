package com.margelo.nitro.contextmenu

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import androidx.core.content.res.ResourcesCompat

/**
 * Finds an app drawable by name, as React Native's `ResourceDrawableIdHelper` does: the name is
 * lower-cased with `-` as `_`, and the identifier is cached. Also finds this package's own
 * drawables (`android/src/main/res`): the Kotlin builds into NitroUI's runtime library, whose `R`
 * is in another package, and the app's resources hold them under their names.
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

  fun drawable(context: Context, resId: Int): Drawable? =
    if (resId > 0) ResourcesCompat.getDrawable(context.resources, resId, context.theme) else null
}
