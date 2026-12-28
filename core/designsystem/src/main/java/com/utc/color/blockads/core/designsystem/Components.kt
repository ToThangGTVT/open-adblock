package com.utc.color.blockads.core.designsystem

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.utc.color.blockads.core.common.R as L10n
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.CardListGroup
import io.github.suqi8.coui.kmp.basic.CardListGroupScope
import io.github.suqi8.coui.kmp.basic.DropdownArrowEndAction
import io.github.suqi8.coui.kmp.basic.DropdownEntry
import io.github.suqi8.coui.kmp.basic.DropdownItem
import io.github.suqi8.coui.kmp.basic.FloatingActionButton
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.LinearProgressIndicator
import io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults
import io.github.suqi8.coui.kmp.basic.TabRowDefaults
import io.github.suqi8.coui.kmp.basic.TabRowWithContour
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.preference.ArrowPreference
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.SwitchLoadingPreference
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.theme.COUITheme

private val PageMargin = 16.dp
private val CardGap = 16.dp

// ---- Text ----

@Composable
fun AppText(text: String, modifier: Modifier = Modifier, prominent: Boolean = false) {
    Text(
        text = text,
        modifier = modifier,
        style = if (prominent) COUITheme.textStyles.headlineXS else COUITheme.textStyles.bodyL,
        color = COUITheme.colorScheme.labelPrimary,
    )
}

/** Secondary line for hints that should not compete with content. */
@Composable
fun AppHint(text: String, modifier: Modifier = Modifier, color: Color = COUITheme.colorScheme.labelSecondary) {
    Text(text = text, modifier = modifier, style = COUITheme.textStyles.bodyS, color = color)
}

/** Text the user may want to copy, e.g. a fingerprint or a captured request. */
@Composable
fun AppSelectableHint(text: String) {
    SelectionContainer { AppHint(text) }
}

/** Plain hint on the page background, aligned with the text of the cards around it. */
@Composable
fun AppPageHint(text: String) {
    AppHint(text, Modifier.padding(horizontal = PageMargin * 2).padding(bottom = 12.dp))
}

/** Title above a card. [help] adds an information icon with usage guidance. */
@Composable
fun AppSectionTitle(text: String, help: String? = null, helpLabel: String? = null) {
    PreferenceCategory(
        title = text,
        endWidget = help?.let { { AppHelpTooltip(it, helpLabel ?: stringResource(L10n.string.help)) } },
    )
}

// ---- Cards ----

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = CardGap)) {
        AppGroupContent(content)
    }
}

/** Declares the rows of an [AppPreferenceGroup]. */
interface AppGroupScope {
    fun item(content: @Composable () -> Unit)
}

private class GroupScope(private val rows: CardListGroupScope) : AppGroupScope {
    override fun item(content: @Composable () -> Unit) = rows.item(content = content)
}

/** A card of rows. COUI draws the dividers and gives the first and last row their outer padding. */
@Composable
fun AppPreferenceGroup(modifier: Modifier = Modifier, content: AppGroupScope.() -> Unit) {
    Card(modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = CardGap)) {
        CardListGroup { GroupScope(this).content() }
    }
}

/** Padded free content inside a card, e.g. text fields under a choice. */
@Composable
fun AppGroupContent(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

// ---- Rows ----

@Composable
fun AppSwitchPreference(
    title: String,
    checked: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
    /** Non-null for settings that take time to apply: true shows progress in the switch. */
    loading: Boolean? = null,
    icon: (@Composable () -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    if (loading == null) SwitchPreference(
        title = title,
        summary = summary,
        checked = checked,
        enabled = enabled,
        startAction = icon,
        onCheckedChange = onCheckedChange,
    ) else SwitchLoadingPreference(
        title = title,
        summary = summary,
        checked = checked,
        enabled = enabled,
        isLoading = loading,
        startAction = icon,
        onCheckedChange = onCheckedChange,
    )
}

/** Opens another page or runs an action. */
@Composable
fun AppArrowPreference(title: String, summary: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    ArrowPreference(title = title, summary = summary, enabled = enabled, onClick = onClick)
}

/** Picks one of a few entries from a menu. Lists of apps use [AppChoiceSheet]. */
@Composable
fun AppChoicePreference(
    title: String,
    entries: List<String>,
    selected: Int,
    entrySummary: (Int) -> String? = { null },
    onSelected: (Int) -> Unit,
) {
    OverlayDropdownPreference(
        title = title,
        entry = DropdownEntry(
            entries.mapIndexed { index, label ->
                DropdownItem(
                    text = label,
                    summary = entrySummary(index),
                    selected = index == selected,
                    onClick = { onSelected(index) },
                )
            },
        ),
    )
}

@Composable
fun AppSliderPreference(
    title: String,
    summary: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onFinished: () -> Unit,
) {
    SliderPreference(
        title = title,
        summary = summary,
        value = value.toFloat(),
        onValueChange = { onValueChange(Math.round(it)) },
        onValueChangeFinished = onFinished,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = range.last - range.first - 1,
        showKeyPoints = false,
    )
}

/** Header row that names the app or item the rows below belong to. */
@Composable
fun AppItemHeader(title: String, summary: String? = null, icon: (@Composable () -> Unit)? = null) {
    BasicComponent(title = title, summary = summary, startAction = icon)
}

/** One log entry. Blocked requests are marked by the red card instead of a status label. */
@Composable
fun AppQueryRow(
    domain: String,
    details: String,
    blocked: Boolean,
    icon: (@Composable () -> Unit)?,
    onClick: () -> Unit,
) {
    val state = stringResource(if (blocked) L10n.string.blocked else L10n.string.allowed)
    val dark = appUsesDarkColors()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = 8.dp)
            .testTag("query_row").semantics { stateDescription = state },
        colors = when {
            !blocked -> CardDefaults.defaultColors()
            dark -> CardDefaults.defaultColors(color = Color(0xFF43262A), pressedColor = Color(0xFF55343A))
            else -> CardDefaults.defaultColors(color = Color(0xFFFDE4E2), pressedColor = Color(0xFFF3CFCC))
        },
    ) {
        BasicComponent(title = domain, summary = details, startAction = icon, onClick = onClick)
    }
}

/** One app's share of blocked requests. */
@Composable
fun AppStatisticsRow(
    label: String,
    icon: (@Composable () -> Unit)?,
    blockedShare: Float,
    total: String,
    blocked: String,
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = PageMargin).padding(bottom = 8.dp)) {
        BasicComponent(
            title = label,
            startAction = icon,
            onClick = onClick,
            bottomAction = {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppProgressBar(blockedShare)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AppHint(total, Modifier.weight(1f))
                        AppHint(blocked, color = COUITheme.colorScheme.error)
                    }
                }
            },
        )
    }
}

/** A domain's share of all blocked requests, with a bar relative to the largest one. */
@Composable
fun AppDomainRow(domain: String, count: String, fraction: Float, description: String) {
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = domain,
                modifier = Modifier.weight(1f),
                style = COUITheme.textStyles.bodyM,
                color = COUITheme.colorScheme.labelPrimary,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            AppHint(count)
        }
        AppProgressBar(fraction)
    }
}

/** [fraction] null runs an endless animation for work of unknown length. */
@Composable
fun AppProgressBar(fraction: Float?, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        modifier = modifier.fillMaxWidth(),
        progress = fraction,
        colors = ProgressIndicatorDefaults.progressIndicatorColors(),
    )
}

/** Fixed slot for loading progress: showing or hiding the bar never moves the content below. */
@Composable
fun AppLoadingSlot(visible: Boolean, label: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = PageMargin).height(8.dp), Alignment.Center) {
        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
            AppProgressBar(null, Modifier.semantics { contentDescription = label })
        }
    }
}

// ---- App icons ----

/** Shows [cached] at once and swaps in the icon from [load]. */
@Composable
fun AppIcon(key: String, cached: (String) -> Bitmap?, load: suspend (String) -> Bitmap?) {
    val bitmap by produceState(cached(key), key) { value = load(key) }
    // The slot keeps its size, so rows do not jump when the icon arrives.
    Box(Modifier.size(36.dp)) {
        bitmap?.let { Image(remember(it) { it.asImageBitmap() }, contentDescription = null, Modifier.size(36.dp)) }
    }
}

// ---- Buttons and inputs ----

@Composable
fun AppButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun RowScope.AppButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        text = label,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.weight(1f),
        colors = if (primary) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
    )
}

/** Single full-width button. */
@Composable
fun AppAction(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    AppButtonRow { AppButton(label, primary, enabled, onClick) }
}

@Composable
fun AppTextInput(
    value: String,
    label: String,
    multiline: Boolean = false,
    enabled: Boolean = true,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onChange: (String) -> Unit,
) {
    Column {
        TextField(
            value = value,
            onValueChange = onChange,
            label = label,
            useLabelAsPlaceholder = false,
            enabled = enabled,
            isError = error != null,
            keyboardOptions = keyboardOptions,
            singleLine = !multiline,
            minLines = if (multiline) 3 else 1,
            maxLines = if (multiline) 8 else 1,
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { AppHint(it, Modifier.padding(top = 6.dp), color = COUITheme.colorScheme.error) }
    }
}

@Composable
fun AppBackToTopButton(visible: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AnimatedVisibility(visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        FloatingActionButton(onClick = onClick) {
            Icon(
                AppIcons.BackToTop,
                contentDescription = stringResource(L10n.string.back_to_top),
                tint = COUITheme.colorScheme.onPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

// ---- Tabs and filters under the page title ----

/** Segmented tabs shared by Home, the log and filters. */
@Composable
fun AppContentTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val accents = LocalBrandAccents.current
    TabRowWithContour(
        tabs = labels,
        selectedTabIndex = selected,
        onTabSelected = onSelect,
        modifier = modifier.fillMaxWidth().padding(horizontal = PageMargin),
        minWidth = 0.dp,
        colors = TabRowDefaults.tabRowColors(
            contentColor = COUITheme.colorScheme.labelSecondary,
            selectedBackgroundColor = accents.deep,
            selectedContentColor = accents.accent,
        ),
    )
}

@Composable
fun AppFilterRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** Compact picker: shows the current entry and opens a sheet with all of them. */
@Composable
fun RowScope.AppFilterChip(title: String, entries: List<AppChoice>, selected: Int, searchHint: String? = null, onSelected: (Int) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val palette = COUITheme.colorScheme
    val current = entries.getOrNull(selected)?.label.orEmpty()
    Row(
        modifier = Modifier.weight(1f)
            .clip(CircleShape)
            .background(palette.cardBackground)
            .clickable(role = Role.DropdownList) { shown = true }
            .semantics { stateDescription = current }
            .heightIn(min = 40.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppHint(title, color = palette.labelSecondary)
        Spacer(Modifier.size(8.dp))
        Text(
            text = current,
            modifier = Modifier.weight(1f),
            style = COUITheme.textStyles.buttonM,
            color = if (selected > 0) palette.primaryText else palette.labelPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DropdownArrowEndAction(actionColor = palette.labelTertiary)
    }
    AppChoiceSheet(shown, title, entries, selected, searchHint, onDismiss = { shown = false }, onSelected = onSelected)
}
