package com.utc.color.blockads.core.designsystem

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.NavDisplayTransitionEffects
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import com.utc.color.blockads.core.common.R as L10n
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarScrim
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.SnackbarHost
import io.github.suqi8.coui.kmp.basic.SnackbarHostState
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalMaterialBackdrop
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Settings
import io.github.suqi8.coui.kmp.icon.extended.SettingsFill
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppTab(@StringRes val label: Int, val tag: String) {
    Home(L10n.string.home, "home"),
    Log(L10n.string.log, "log"),
    Filters(L10n.string.filters, "filters"),
    Firewall(L10n.string.firewall, "firewall"),
    Settings(L10n.string.settings, "settings");

    internal val icon: ImageVector
        get() = when (this) {
            Home -> AppIcons.Home
            Log -> AppIcons.Log
            Filters -> AppIcons.Filters
            Firewall -> AppIcons.Firewall
            Settings -> COUIIcons.Settings
        }
    internal val selectedIcon: ImageVector
        get() = when (this) {
            Home -> AppIcons.HomeFill
            Log -> AppIcons.LogFill
            Filters -> AppIcons.FiltersFill
            Firewall -> AppIcons.FirewallFill
            Settings -> COUIIcons.SettingsFill
        }
}

/** Short feedback above the tab bar, for results of actions the user just took. */
@Stable
class AppMessages internal constructor(private val scope: CoroutineScope, internal val host: SnackbarHostState) {
    fun show(text: String) {
        scope.launch { host.showSnackbar(text) }
    }
}

val LocalAppMessages = staticCompositionLocalOf<AppMessages> { error("AppShell provides the messages") }

/** Height the floating tab bar covers at the bottom of tab pages. */
internal val LocalTabBarHeight = compositionLocalOf { 0.dp }

/**
 * Hosts the floating tab bar and messages outside the pages, so they stay put while pages change.
 * Sub-pages pass [showBar] false and the bar slides away.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AppShell(
    selectedTab: AppTab,
    onTab: (AppTab) -> Unit,
    showBar: Boolean = true,
    content: @Composable () -> Unit,
) {
    val backdrop = rememberPageBackdrop()
    val scope = rememberCoroutineScope()
    val messages = remember(scope) { AppMessages(scope, SnackbarHostState()) }
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    // Sheets and menus render in this root scaffold, so they cover the tab bar too. What
    // their content reads must be provided around it: they are not children of the page.
    CompositionLocalProvider(LocalAppMessages provides messages) {
        Scaffold(
            modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
            bottomBar = {
                CompositionLocalProvider(LocalMaterialBackdrop provides rememberMaterialBackdrop(backdrop)) {
                    AnimatedVisibility(showBar, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                        // Measured inside: the hidden bar keeps its height for the tab pages below.
                        Box(Modifier.onSizeChanged { barHeight = with(density) { it.height.toDp() } }) {
                            FloatingNavigationBar {
                                AppTab.entries.forEach { tab ->
                                    FloatingNavigationBarItem(
                                        selected = selectedTab == tab,
                                        onClick = { onTab(tab) },
                                        icon = tab.icon,
                                        selectedIcon = tab.selectedIcon,
                                        label = stringResource(tab.label),
                                        colors = FloatingNavigationBarDefaults.itemColors(selectedColor = COUITheme.colorScheme.primaryText),
                                        modifier = Modifier.testTag(tab.tag),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(messages.host) },
        ) { _ ->
            Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
                CompositionLocalProvider(LocalTabBarHeight provides barHeight, content = content)
                if (showBar) FloatingNavigationBarScrim(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

private const val TabKey = "blockads.tab"
private const val TabSettleMillis = 350L

/** NavEntry metadata distinguishes top-level tabs from pushed sub-pages. */
fun appTabMetadata(tab: AppTab): Map<String, Any> = mapOf(TabKey to tab.ordinal)

/** Tabs slide in their order in the bar. Null when a pushed page takes part. */
private fun <T : Any> AnimatedContentTransitionScope<Scene<T>>.tabTransition(): ContentTransform? {
    val from = initialState.metadata[TabKey] as? Int ?: return null
    val to = targetState.metadata[TabKey] as? Int ?: return null
    return tabSlide(forward = to > from)
}

@Composable
fun <T : Any> AppNavDisplay(
    backStack: List<T>,
    onBack: () -> Unit,
    entryProvider: (T) -> NavEntry<T>,
) {
    val push = defaultTransitionSpec<T>()
    val pop = defaultPopTransitionSpec<T>()
    val predictivePop = defaultPredictivePopTransitionSpec<T>()
    fun isTab(key: T) = TabKey in entryProvider(key).metadata
    // Dimming and corner clipping belong to pushed pages; a tab change has neither.
    val current = backStack.last()
    var previous by remember { mutableStateOf<T?>(null) }
    var tabEffects by remember(current) {
        mutableStateOf(previous.let { it == null || isTab(it) } && isTab(current))
    }
    SideEffect { previous = current }
    LaunchedEffect(current) {
        // Once settled, prepare for a predictive back gesture to the entry below.
        delay(TabSettleMillis)
        tabEffects = isTab(current) && backStack.getOrNull(backStack.lastIndex - 1)?.let(::isTab) != false
    }
    NavDisplay(
        backStack = backStack,
        onBack = onBack,
        transitionSpec = { tabTransition() ?: push() },
        popTransitionSpec = { tabTransition() ?: pop() },
        predictivePopTransitionSpec = { edge -> tabTransition() ?: predictivePop(edge) },
        transitionEffects =
            if (tabEffects) NavDisplayTransitionEffects.None else NavDisplayTransitionEffects.Default,
        entryProvider = entryProvider,
    )
}
