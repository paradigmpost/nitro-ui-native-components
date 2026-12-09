package com.margelo.nitro.picker

import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull

// The parts of nitro-native-controls' `MenuRows.kt` that Picker's dropdown uses.

/** The leading check of a checked row, shared with Picker. One lambda for the process. */
internal val MenuLeadingCheck: @Composable () -> Unit = {
  Icon(
    imageVector = nitroUiIcon(nitroUiDrawable("nitroui_check")),
    contentDescription = null,
    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
  )
}

/** Test tags that [describeMenuSemantics] finds groups and labels by. */
internal const val MENU_GROUP_TAG = "nitroui.menu.group"
internal const val MENU_GROUP_LABEL_TAG = "nitroui.menu.group.label"
internal const val MENU_TITLE_TAG = "nitroui.menu.title"

/**
 * Set by the first test report or probe call. Until then the popup's semantics tree is not
 * walked on each layout, so an app never pays for it.
 */
internal object MenuDrawnWitness {
  @Volatile var wanted = false
}

/**
 * The open menu as its merged semantics tree, or `null` when [view] is not a composition
 * root. A row is `title[@subtitle]`, with `+` selected, `=` an unselected checkbox and `~`
 * disabled; a group is `(<label>:<rows>)` and the menu's title `#<title>`.
 */
internal fun describeMenuSemantics(view: View): String? {
  val owner = (view as? RootForTest)?.semanticsOwner ?: return null
  return describeNodes(owner.rootSemanticsNode.children).joinToString(",")
}

/** Marks a group label inside [describeNodes]'s output; never a row's first character. */
private const val LABEL_MARK = "\u0000"

private fun describeNodes(nodes: List<SemanticsNode>): List<String> {
  val parts = ArrayList<String>()
  for (node in nodes) {
    val config = node.config
    val tag = config.getOrNull(SemanticsProperties.TestTag)
    when {
      tag == MENU_GROUP_TAG -> {
        var label = ""
        val rows = ArrayList<String>()
        for (part in describeNodes(node.children)) {
          when {
            part.startsWith(LABEL_MARK) -> label = part.removePrefix(LABEL_MARK)
            // A menu's title rides in its first group: written ahead of the group.
            part.startsWith("#") -> parts.add(part)
            else -> rows.add(part)
          }
        }
        parts.add("($label:${rows.joinToString(",")})")
      }
      tag == MENU_GROUP_LABEL_TAG -> parts.add(LABEL_MARK + textOf(node))
      tag == MENU_TITLE_TAG -> parts.add("#" + textOf(node))
      config.contains(SemanticsActions.OnClick) -> parts.add(describeRow(node))
      else -> parts.addAll(describeNodes(node.children))
    }
  }
  return parts
}

/** Every text at or under [node], in order. */
private fun textOf(node: SemanticsNode): String =
  node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
    ?: node.children.joinToString("") { textOf(it) }

private fun describeRow(node: SemanticsNode): String {
  val config = node.config
  val texts = config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
  val out = StringBuilder(texts.getOrNull(0) ?: "?")
  val subtitle = texts.getOrNull(1)
  if (subtitle != null) {
    out.append('@').append(subtitle)
  }
  val selected = config.getOrNull(SemanticsProperties.Selected) == true
  when (config.getOrNull(SemanticsProperties.Role)) {
    Role.Checkbox -> out.append(if (selected) '+' else '=')
    Role.RadioButton -> if (selected) out.append('+')
    else -> Unit
  }
  if (config.contains(SemanticsProperties.Disabled)) {
    out.append('~')
  }
  return out.toString()
}
