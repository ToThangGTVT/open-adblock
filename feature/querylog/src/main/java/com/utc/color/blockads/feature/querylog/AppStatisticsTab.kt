package com.utc.color.blockads.feature.querylog

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.data.AppQueryStats
import com.utc.color.blockads.core.data.AppsRepository
import com.utc.color.blockads.core.data.QueryLogRepository
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppIcon
import com.utc.color.blockads.core.designsystem.AppPageHint
import com.utc.color.blockads.core.designsystem.AppPageScope
import com.utc.color.blockads.core.designsystem.AppStatisticsRow
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import java.text.NumberFormat
import com.utc.color.blockads.core.common.R as L10n

/** [period] 0 is the last day, 1 the last week. [sort] 0 ranks by requests, 1 by blocked requests. */
@Composable
internal fun AppPageScope.AppStatistics(
    queries: QueryLogRepository,
    apps: AppsRepository,
    period: Int,
    sort: Int,
    listState: LazyListState,
    onAppRequests: (Int?, String) -> Unit,
) {
    val strings = rememberAppStrings()
    val locale = strings.configuration.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }
    // Keyed, so changing the period clears the previous window at once.
    val stats = key(period) {
        remember(queries) { queries.appStatistics(if (period == 0) 24 else 168) }.collectAsStateWithLifecycle(null).value
    }
    val installed by apps.apps.collectAsStateWithLifecycle()
    val appsByUid = remember(installed) { installed.groupBy { it.uid } }
    val ranked = remember(stats, sort) {
        stats.orEmpty().sortedWith(
            compareByDescending<AppQueryStats> { if (sort == 0) it.total else it.blocked }
                .thenByDescending { it.total }.thenBy { it.uid ?: -1 },
        )
    }
    PageList(listState, tag = "app_statistics_list") {
        item(key = "hint") {
            AppPageHint(strings.getString(L10n.string.app_statistics_hint))
            if (ranked.isEmpty()) AppCard {
                AppHint(strings.getString(if (stats == null) L10n.string.statistics_loading else L10n.string.logs_period_empty))
            }
        }
        items(ranked, key = { it.uid ?: -1 }, contentType = { "app-stats" }) { item ->
            val matches = appsByUid[item.uid].orEmpty()
            val label = matches.joinToString { it.label }
                .ifBlank { item.uid?.let { "UID $it" } ?: strings.getString(L10n.string.unknown) }
            val share = if (item.total == 0L) 0f else (item.blocked.toDouble() / item.total).toFloat().coerceIn(0f, 1f)
            AppStatisticsRow(
                label = label,
                icon = matches.firstOrNull()?.let { { AppIcon(it.packageName, apps::cachedIcon, apps::icon) } },
                blockedShare = share,
                total = strings.getQuantityString(L10n.plurals.requests_count, if (item.total == 1L) 1 else 2, number.format(item.total)),
                blocked = strings.getString(L10n.string.blocked_count_percent, number.format(item.blocked), percent.format(share)),
            ) { onAppRequests(item.uid, label) }
        }
    }
}
