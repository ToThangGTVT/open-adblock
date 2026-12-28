package com.utc.color.blockads.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.utc.color.blockads.core.common.R as L10n
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private enum class PanelPosition { Collapsed, Expanded }

private const val HeroFadeMillis = 300

/** Hero colors, which stay dark in both themes: brand artwork, not theme tokens. */
private class HeroColors(val top: Color, val bottom: Color, val disc: Color, val onDisc: Color, val glow: Color, val glowAlpha: Float)

private val ProtectedHero = HeroColors(
    Color(0xFF123E2D), Color(0xFF082F26), ProtectedAccents.accent, ProtectedAccents.deep, ProtectedAccents.accent, 0.08f,
)

// The red disc is dark enough for its white label (4.6:1).
private val UnprotectedHero = HeroColors(
    Color(0xFF45171A), Color(0xFF2E0C10), Color(0xFFD93A3A), Color.White, Color(0xFFFF5A4F), 0.1f,
)

/**
 * Home's protection hero with a panel that slides over it. The panel follows drags on its handle
 * and hands over to its own scrolling once it is open.
 */
@Composable
fun AppHomeDashboard(
    status: String,
    checked: Boolean,
    canToggle: Boolean,
    rules: String,
    blocked: String,
    total: String,
    bottomPadding: Dp,
    onProtection: (Boolean) -> Unit,
    onSettings: () -> Unit,
    notices: @Composable ColumnScope.() -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    statistics: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var wasExpanded by rememberSaveable { mutableStateOf(false) }
    val panel = remember {
        AnchoredDraggableState(if (wasExpanded) PanelPosition.Expanded else PanelPosition.Collapsed)
    }
    LaunchedEffect(panel.settledValue) { wasExpanded = panel.settledValue == PanelPosition.Expanded }
    var heroHeight by remember { mutableIntStateOf(0) }
    val bodyScroll = rememberScrollState()
    val hero = if (checked) ProtectedHero else UnprotectedHero
    val top by animateColorAsState(hero.top, tween(HeroFadeMillis))
    val bottom by animateColorAsState(hero.bottom, tween(HeroFadeMillis))

    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds().background(Brush.verticalGradient(listOf(top, bottom))),
    ) {
        val height = constraints.maxHeight.toFloat()
        val statusBar = WindowInsets.statusBars.getTop(density)
        val minPeek = with(density) { 220.dp.toPx() + bottomPadding.toPx() }
        val expandedTop = (statusBar + with(density) { 56.dp.toPx() }).coerceAtMost(height)
        val collapsedTop = (if (heroHeight > 0) heroHeight.toFloat() else height * 0.55f)
            .coerceAtMost(height - minPeek).coerceAtLeast(expandedTop)
        val anchors = remember(expandedTop, collapsedTop) {
            DraggableAnchors {
                PanelPosition.Expanded at expandedTop
                PanelPosition.Collapsed at collapsedTop
            }
        }
        SideEffect { panel.updateAnchors(anchors) }
        val nestedScroll = remember(panel, expandedTop, collapsedTop) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                    if (source == NestedScrollSource.UserInput && available.y < 0f) {
                        Offset(0f, panel.dispatchRawDelta(available.y))
                    } else Offset.Zero

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        Offset(0f, panel.dispatchRawDelta(available.y))
                    } else Offset.Zero

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (available.y >= 0f || panel.requireOffset() <= expandedTop) return Velocity.Zero
                    panel.animateTo(PanelPosition.Expanded)
                    return available
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    val offset = panel.requireOffset()
                    val between = offset > expandedTop && offset < collapsedTop
                    if (!between && (available.y <= 0f || bodyScroll.value > 0)) return Velocity.Zero
                    val collapse = available.y > 0f || offset > (expandedTop + collapsedTop) / 2f
                    panel.animateTo(if (collapse) PanelPosition.Collapsed else PanelPosition.Expanded)
                    return available
                }
            }
        }

        Hero(status, checked, canToggle, rules, blocked, total, hero, onProtection, onSettings,
            Modifier.onSizeChanged { heroHeight = it.height })

        Column(
            Modifier.fillMaxWidth()
                // The visible height changes as the panel moves. Read the drag offset in layout.
                .layout { measurable, constraints ->
                    val y = (panel.offset.takeUnless { it.isNaN() } ?: collapsedTop)
                        .roundToInt().coerceIn(0, constraints.maxHeight)
                    val visible = constraints.maxHeight - y
                    val placeable = measurable.measure(constraints.copy(minHeight = visible, maxHeight = visible))
                    layout(placeable.width, constraints.maxHeight) { placeable.placeWithLayer(0, y) }
                }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(COUITheme.colorScheme.backgroundWithCard)
                .testTag("home_panel")
                .nestedScroll(nestedScroll)
                .anchoredDraggable(panel, Orientation.Vertical),
        ) {
            val expanded = panel.targetValue == PanelPosition.Expanded
            val handleLabel = stringResource(if (expanded) L10n.string.collapse_dashboard else L10n.string.expand_dashboard)
            Box(
                Modifier.fillMaxWidth().height(24.dp).testTag("panel_handle")
                    .clickable(interactionSource = null, indication = null) {
                        scope.launch { panel.animateTo(if (expanded) PanelPosition.Collapsed else PanelPosition.Expanded) }
                    }
                    .semantics { contentDescription = handleLabel },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(36.dp).height(4.dp).background(COUITheme.colorScheme.dragHandle, CircleShape))
            }
            AppContentTabs(
                labels = listOf(stringResource(L10n.string.home_actions), stringResource(L10n.string.home_statistics)),
                selected = tab,
            ) {
                tab = it
                scope.launch {
                    bodyScroll.scrollTo(0)
                    // The collapsed panel only fits the top of the chart; open it for statistics.
                    if (it == 1) panel.animateTo(PanelPosition.Expanded)
                }
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).testTag("home_panel_content")
                    .verticalScroll(bodyScroll)
                    .padding(top = 12.dp, bottom = bottomPadding),
            ) {
                notices()
                AppTabContent(tab) { shown -> Column { if (shown == 0) actions() else statistics() } }
            }
        }
    }
}

@Composable
private fun Hero(
    status: String,
    checked: Boolean,
    canToggle: Boolean,
    rules: String,
    blocked: String,
    total: String,
    colors: HeroColors,
    onProtection: (Boolean) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier,
) {
    val disc by animateColorAsState(colors.disc, tween(HeroFadeMillis))
    val glow by animateColorAsState(colors.glow, tween(HeroFadeMillis))
    val small = COUITheme.textStyles.bodyS
    Column(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 24.dp).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Shield, null, tint = LocalBrandAccents.current.accent, modifier = Modifier.size(24.dp))
            Text(
                stringResource(L10n.string.app_display_name),
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                style = COUITheme.textStyles.headlineM.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            IconButton(onClick = onSettings) {
                Icon(COUIIcons.Settings, stringResource(L10n.string.settings), tint = Color.White)
            }
        }
        Box(Modifier.padding(vertical = 8.dp).size(188.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(188.dp).background(glow.copy(alpha = colors.glowAlpha), CircleShape))
            Box(Modifier.size(164.dp).background(glow.copy(alpha = colors.glowAlpha * 1.7f), CircleShape))
            Column(
                Modifier.size(136.dp).clip(CircleShape).background(disc)
                    .toggleable(checked, enabled = canToggle, role = Role.Switch, onValueChange = onProtection)
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Icon(AppIcons.Shield, null, tint = colors.onDisc, modifier = Modifier.size(32.dp))
                Text(status, style = COUITheme.textStyles.buttonM, color = colors.onDisc, textAlign = TextAlign.Center)
            }
        }
        Text(
            stringResource(L10n.string.home_device_protection),
            style = COUITheme.textStyles.buttonM,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(rules, Modifier.padding(top = 6.dp, bottom = 16.dp), style = small, color = Color.White.copy(alpha = 0.78f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroMetric(blocked, stringResource(L10n.string.home_blocked_today))
            HeroMetric(total, stringResource(L10n.string.total_requests))
        }
    }
}

@Composable
private fun RowScope.HeroMetric(value: String, label: String) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.11f)).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = COUITheme.textStyles.displayXS.copy(fontWeight = FontWeight.Bold), color = Color.White)
        Text(label, style = COUITheme.textStyles.bodyS, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
    }
}
