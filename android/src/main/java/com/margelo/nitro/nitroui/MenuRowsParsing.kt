package com.margelo.nitro.nitroui

import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CheckableDropdownMenuItem
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.margelo.nitro.nitroui.core.nitroUiIcon
import com.margelo.nitro.nitroui.core.toRgbHex
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

// Reads the rows React Native sends. The row types themselves are in shared/ (MenuRows.kt).

/** Reads one of React Native's rows; the parsing itself is shared (MenuRows.kt). */
internal fun NitroUiMenuRow.toMenuRowData(): MenuRowData =
  MenuRowData(
    id = id,
    kind = kind,
    title = title,
    parentId = parentId?.asSecondOrNull(),
    disabled = disabled,
    destructive = destructive,
    systemImage = systemImage?.asSecondOrNull(),
    androidIcon = androidIcon?.asSecondOrNull(),
    subtitle = subtitle?.asSecondOrNull(),
    checked = checked?.asFirstOrNull(),
  )

internal fun parseMenuRows(rows: Array<NitroUiMenuRow>): List<MenuEntry> =
  parseMenuRows(rows.map { it.toMenuRowData() })
