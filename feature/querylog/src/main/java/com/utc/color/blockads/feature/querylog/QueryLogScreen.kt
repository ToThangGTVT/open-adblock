package com.utc.color.blockads.feature.querylog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.data.AppsRepository
import com.utc.color.blockads.core.data.DEFAULT_REQUEST_CAPTURE_MINUTES
import com.utc.color.blockads.core.data.QueryLogRepository
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppChoice
import com.utc.color.blockads.core.designsystem.AppContentTabs
import com.utc.color.blockads.core.designsystem.AppFilterChip
import com.utc.color.blockads.core.designsystem.AppFilterRow
import com.utc.color.blockads.core.designsystem.AppIcon
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppTabContent
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import com.utc.color.blockads.core.filter.FilterRepository
import kotlinx.coroutines.delay
import com.utc.color.blockads.core.common.R as L10n

@Composable
fun QueryLogScreen(
    title: String,
    queries: QueryLogRepository,
    filters: FilterRepository,
    settings: SettingsRepository,
    apps: AppsRepository,
    onAppRequests: (Int?, String) -> Unit,
) {
    val strings = rememberAppStrings()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var status by rememberSaveable { mutableIntStateOf(0) }
    var uid by rememberSaveable { mutableIntStateOf(-1) }
    var period by rememberSaveable { mutableIntStateOf(0) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val historyScroll = rememberLazyListState()
    val statisticsScroll = rememberLazyListState()
    val installed by apps.apps.collectAsStateWithLifecycle()
    val options = remember(installed) { installed.distinctBy { it.uid } }
    val choices = remember(options, strings) {
        listOf(AppChoice(strings.getString(L10n.string.all))) +
            options.map { app -> AppChoice(app.label) { AppIcon(app.packageName, apps::cachedIcon, apps::icon) } }
    }
    fun labels(vararg ids: Int) = ids.map { AppChoice(strings.getString(it)) }

    AppPage(
        title = title,
        topContent = {
            Column {
                AppContentTabs(listOf(strings.getString(L10n.string.queries), strings.getString(L10n.string.app_statistics)), tab) { tab = it }
                AppFilterRow {
                    if (tab == 0) {
                        AppFilterChip(strings.getString(L10n.string.status),
                            labels(L10n.string.all, L10n.string.blocked, L10n.string.allowed), status) { status = it }
                        AppFilterChip(strings.getString(L10n.string.apps), choices, options.indexOfFirst { it.uid == uid } + 1,
                            searchHint = strings.getString(L10n.string.search_apps)) { uid = if (it == 0) -1 else options[it - 1].uid }
                    } else {
                        AppFilterChip(strings.getString(L10n.string.time_range),
                            labels(L10n.string.last_day, L10n.string.seven_days), period) { period = it }
                        AppFilterChip(strings.getString(L10n.string.sort_by),
                            labels(L10n.string.most_requests, L10n.string.most_blocks), sort) { sort = it }
                    }
                }
            }
        },
    ) {
        AppTabContent(tab) { shown -> if (shown == 0) {
            val pages = remember(queries, status, uid) { queries.searchPages("", StatusFilter[status], uid) }
            QueryHistory(pages, queries, filters, settings, apps, historyScroll)
        } else {
            AppStatistics(queries, apps, period, sort, statisticsScroll, onAppRequests)
        } }
    }
}

/** All retained requests of one app, with an optional timed capture of their contents. */
@Composable
fun AppRequestsScreen(
    title: String,
    queries: QueryLogRepository,
    filters: FilterRepository,
    settings: SettingsRepository,
    apps: AppsRepository,
    uid: Int?,
    onBack: () -> Unit,
) {
    val strings = rememberAppStrings()
    var status by rememberSaveable { mutableIntStateOf(0) }
    val minutes by settings.requestCaptureMinutes.collectAsStateWithLifecycle(DEFAULT_REQUEST_CAPTURE_MINUTES)
    // Not saveable: leaving the page always ends the capture.
    var activeMinutes by remember(uid) { mutableStateOf<Int?>(null) }
    val duration = activeMinutes
    if (uid != null && duration != null) {
        DisposableEffect(queries, uid) {
            queries.setRequestCapture(uid, duration)
            onDispose { queries.setRequestCapture(null) }
        }
        LaunchedEffect(uid) {
            delay(duration * 60_000L)
            activeMinutes = null
        }
    }
    AppPage(
        title = title,
        onBack = onBack,
        topContent = {
            Column {
                if (uid != null) RequestCaptureControls(settings, minutes, duration != null) { activeMinutes = minutes.takeIf { _ -> it } }
                AppFilterRow {
                    AppFilterChip(strings.getString(L10n.string.status),
                        listOf(L10n.string.all, L10n.string.blocked, L10n.string.allowed).map { AppChoice(strings.getString(it)) },
                        status) { status = it }
                }
            }
        },
    ) {
        val pages = remember(queries, status, uid) { queries.appPages(uid, StatusFilter[status]) }
        QueryHistory(pages, queries, filters, settings, apps, rememberLazyListState(), appOnly = true, capturing = duration != null)
    }
}

/** Repository status argument for the entries All, Blocked and Allowed. */
private val StatusFilter = listOf(-1, 1, 0)
