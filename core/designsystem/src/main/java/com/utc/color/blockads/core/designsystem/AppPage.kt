@file:OptIn(ExperimentalScrollBarApi::class)

package com.utc.color.blockads.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.utc.color.blockads.core.common.R as L10n
import io.github.suqi8.coui.kmp.basic.COUIScrollBehavior
import io.github.suqi8.coui.kmp.basic.Icon
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.ScrollBehavior
import io.github.suqi8.coui.kmp.basic.TopAppBar
import io.github.suqi8.coui.kmp.basic.TopAppBarSearchBar
import io.github.suqi8.coui.kmp.basic.VerticalScrollBar
import io.github.suqi8.coui.kmp.basic.rememberScrollBarAdapter
import io.github.suqi8.coui.kmp.basic.rememberTopAppBarSearchState
import io.github.suqi8.coui.kmp.basic.topAppBarSearchContent
import io.github.suqi8.coui.kmp.basic.topAppBarSearchResults
import io.github.suqi8.coui.kmp.blur.TopAppBarGlow
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.effect.LocalPanelMaterialBlur
import io.github.suqi8.coui.kmp.effect.LocalPopupMaterialBlur
import io.github.suqi8.coui.kmp.icon.COUIIcons
import io.github.suqi8.coui.kmp.icon.extended.Back
import io.github.suqi8.coui.kmp.interfaces.ExperimentalScrollBarApi
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.rememberCOUIFlingBehavior
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic

/** What the body of an [AppPage] needs to scroll under the page chrome. */
@Stable
class AppPageScope internal constructor(
    val contentPadding: PaddingValues,
    internal val scrollBehavior: ScrollBehavior,
)

/** Search under the page title, linked with the bar like the ColorOS settings search. */
@Stable
class AppSearch(
    val query: String,
    val expanded: Boolean,
    val label: String,
    val onQueryChange: (String) -> Unit,
    val onExpandedChange: (Boolean) -> Unit,
    /** Rows for the current query, shown over the page while the search is open. */
    val results: LazyListScope.() -> Unit,
)

/**
 * A COUI page with a collapsing title. [topContent] stays pinned under the bar, e.g. tabs. Dialogs
 * and sheets belong in [body] beside the list, never in a lazy item that can scroll away.
 */
@Composable
fun AppPage(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    topContent: @Composable () -> Unit = {},
    search: AppSearch? = null,
    body: @Composable AppPageScope.() -> Unit,
) {
    val colors = COUITheme.colorScheme
    val backdrop = rememberPageBackdrop()
    val scrollBehavior = COUIScrollBehavior()
    val panelBlur = rememberPanelBlur(backdrop)
    val searchState = rememberTopAppBarSearchState(active = search?.expanded == true)
    // Sub-pages hide the tab bar, so only tab pages leave room for it.
    val tabBar = if (onBack == null) LocalTabBarHeight.current else 0.dp
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = title,
                color = if (backdrop != null) Color.Transparent else colors.backgroundWithCard,
                scrollBehavior = scrollBehavior,
                fadeLargeTitleOnCollapse = search != null,
                searchState = searchState.takeIf { search != null },
                glow = backdrop?.let {
                    {
                        TopAppBarGlow(
                            backdrop = it,
                            scrollOffsetPx = { scrollBehavior.state.glowScrollOffsetPx },
                            isDark = colors.isDark,
                            baseColor = colors.backgroundWithCard,
                            enabled = true,
                        )
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(COUIIcons.Back, stringResource(L10n.string.back), tint = colors.labelPrimary)
                    }
                },
                actions = actions,
                bottomContent = {
                    if (search != null) TopAppBarSearchBar(
                        query = search.query,
                        onQueryChange = search.onQueryChange,
                        expanded = search.expanded,
                        onExpandedChange = search.onExpandedChange,
                        cancelText = stringResource(L10n.string.cancel),
                        label = search.label,
                        modifier = Modifier.testTag("search"),
                    )
                    topContent()
                },
            )
        },
    ) { innerPadding ->
        val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val padding = remember(innerPadding, navigation, tabBar) {
            PagePadding(innerPadding, maxOf(navigation, tabBar))
        }
        val scope = remember(padding, scrollBehavior) { AppPageScope(padding, scrollBehavior) }
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            CompositionLocalProvider(
                LocalPopupMaterialBlur provides panelBlur,
                LocalPanelMaterialBlur provides panelBlur,
            ) {
                if (search == null || searchState.isContentVisible) {
                    Box(Modifier.fillMaxSize().topAppBarSearchContent(searchState)) { scope.body() }
                }
                if (search != null && searchState.isResultsVisible) {
                    Box(Modifier.fillMaxSize().topAppBarSearchResults(searchState)) {
                        scope.PageList(tag = "search_results", content = search.results)
                    }
                }
            }
        }
    }
}

/** The page's list with COUI over-scroll, fling and scroll bar. */
@Composable
fun AppPageScope.PageList(
    state: LazyListState = rememberLazyListState(),
    tag: String = "page_list",
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = state,
            modifier = Modifier
                .testTag(tag)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .fillMaxSize(),
            contentPadding = contentPadding,
            flingBehavior = rememberCOUIFlingBehavior(),
            content = content,
        )
        VerticalScrollBar(
            adapter = rememberScrollBarAdapter(state),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            trackPadding = contentPadding,
        )
    }
}

/** A page without a top bar that draws behind the status bar. */
@Composable
fun AppBarePage(content: @Composable BoxScope.(bottomPadding: Dp) -> Unit) {
    val backdrop = rememberPageBackdrop()
    val panelBlur = rememberPanelBlur(backdrop)
    val tabBar = LocalTabBarHeight.current
    Scaffold(Modifier.fillMaxSize()) { _ ->
        Box(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            CompositionLocalProvider(
                LocalPopupMaterialBlur provides panelBlur,
                LocalPanelMaterialBlur provides panelBlur,
            ) { content(tabBar) }
        }
    }
}

/** Reads the scaffold padding at layout time, so the list moves in step with the collapsing bar. */
@Stable
private class PagePadding(private val scaffold: PaddingValues, private val bottom: Dp) : PaddingValues {
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = scaffold.calculateLeftPadding(layoutDirection)
    override fun calculateTopPadding() = scaffold.calculateTopPadding() + 12.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = scaffold.calculateRightPadding(layoutDirection)
    override fun calculateBottomPadding() = maxOf(scaffold.calculateBottomPadding(), bottom) + 16.dp
}
