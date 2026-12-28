package com.utc.color.blockads.core.designsystem

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Tooltip
import io.github.suqi8.coui.kmp.basic.TooltipAnchorPosition
import io.github.suqi8.coui.kmp.basic.TooltipBox
import io.github.suqi8.coui.kmp.basic.TooltipMode
import io.github.suqi8.coui.kmp.basic.rememberTooltipState
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Info
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.launch

/** Usage guidance behind an information icon. A tap elsewhere or Back closes it. */
@Composable
fun AppHelpTooltip(text: String, label: String) {
    val state = rememberTooltipState()
    val scope = rememberCoroutineScope()
    TooltipBox(
        state = state,
        placement = TooltipAnchorPosition.Below,
        dismissOnTouchOutside = true,
        tooltip = { Tooltip(text = text, mode = TooltipMode.Info) },
    ) {
        IconButton(onClick = { if (state.isVisible) state.dismiss() else scope.launch { state.show() } }) {
            Icon(
                COUIIcons.Info,
                contentDescription = label,
                tint = COUITheme.colorScheme.labelSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
