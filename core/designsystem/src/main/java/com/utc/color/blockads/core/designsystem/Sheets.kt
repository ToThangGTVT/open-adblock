package com.utc.color.blockads.core.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.utc.color.blockads.core.common.R as L10n
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.InputField
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.basic.Check
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.overlay.OverlayDialog
import io.github.suqi8.coui.kmp.theme.COUITheme

private val SheetMargin = 24.dp

/**
 * COUI panel for [value]; null closes it. The last value stays on screen while the panel slides out.
 * [locked] keeps it open while its action runs.
 */
@Composable
fun <T : Any> AppBottomSheet(
    value: T?,
    title: @Composable (T) -> String,
    onDismiss: () -> Unit,
    locked: Boolean = false,
    content: @Composable ColumnScope.(T) -> Unit,
) {
    var last by remember { mutableStateOf(value) }
    SideEffect { if (value != null) last = value }
    val shown = value ?: last
    OverlayBottomSheet(
        show = value != null,
        title = shown?.let { title(it) },
        onDismissRequest = onDismiss,
        allowDismiss = !locked,
        showDragHandle = true,
    ) {
        if (shown != null) Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SheetMargin)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content(shown) }
    }
}

@Immutable
class AppChoice(val label: String, val icon: (@Composable () -> Unit)? = null)

/** Single choice from a list that may be long. [searchHint] adds a field that filters it. */
@Composable
fun AppChoiceSheet(
    show: Boolean,
    title: String,
    entries: List<AppChoice>,
    selected: Int,
    searchHint: String? = null,
    onDismiss: () -> Unit,
    onSelected: (Int) -> Unit,
) {
    val palette = COUITheme.colorScheme
    var query by remember(show) { mutableStateOf("") }
    OverlayBottomSheet(show = show, title = title, onDismissRequest = onDismiss, showDragHandle = true) {
        val visible = remember(entries, query) {
            entries.withIndex().filter { query.isBlank() || it.value.label.contains(query.trim(), ignoreCase = true) }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (searchHint != null) Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                InputField(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = {},
                    expanded = false,
                    onExpandedChange = {},
                    label = searchHint,
                )
            }
            LazyColumn(Modifier.weight(1f, fill = false).testTag("choice_list")) {
                itemsIndexed(visible, key = { _, entry -> entry.index }) { _, (index, entry) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = index == selected, role = Role.RadioButton) {
                                onDismiss()
                                onSelected(index)
                            }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = SheetMargin, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.icon?.invoke()
                        Text(
                            text = entry.label,
                            modifier = Modifier.weight(1f),
                            style = COUITheme.textStyles.bodyXL,
                            color = if (index == selected) palette.primaryText else palette.labelPrimary,
                        )
                        if (index == selected) {
                            Icon(COUIIcons.Basic.Check, contentDescription = null, tint = palette.primary, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
            Box(Modifier.padding(horizontal = SheetMargin).padding(bottom = 16.dp)) {
                AppAction(stringResource(L10n.string.cancel), onClick = onDismiss)
            }
        }
    }
}

/** Asks before something that cannot be undone. */
@Composable
fun AppDeleteDialog(show: Boolean, title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    OverlayDialog(show = show, title = title, summary = message, onDismissRequest = onDismiss) {
        DialogButtonBar(
            negative = DialogButtonBarAction(stringResource(L10n.string.cancel), onClick = onDismiss),
            positive = null,
            neutral = DialogButtonBarAction(confirm, onClick = onConfirm),
        )
    }
}
