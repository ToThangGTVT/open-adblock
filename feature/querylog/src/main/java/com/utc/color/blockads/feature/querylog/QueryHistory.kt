package com.utc.color.blockads.feature.querylog

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.AppsRepository
import com.utc.color.blockads.core.data.MAX_REQUEST_CAPTURE_MINUTES
import com.utc.color.blockads.core.data.QueryEntity
import com.utc.color.blockads.core.data.QueryLogRepository
import com.utc.color.blockads.core.data.RequestPreview
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppBackToTopButton
import com.utc.color.blockads.core.designsystem.AppBottomSheet
import com.utc.color.blockads.core.designsystem.AppButton
import com.utc.color.blockads.core.designsystem.AppButtonRow
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppIcon
import com.utc.color.blockads.core.designsystem.AppPageScope
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppQueryRow
import com.utc.color.blockads.core.designsystem.AppSelectableHint
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.AppText
import com.utc.color.blockads.core.designsystem.AppTextInput
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.appListEntrance
import com.utc.color.blockads.core.designsystem.rememberAppListEntrance
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import com.utc.color.blockads.core.filter.FilterRepository
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

// Larger bursts are shown at once so the list never lags behind live traffic.
private const val MaxAnimatedRequests = 6
private const val RequestStaggerMillis = 70
private val RequestOrder = compareBy(QueryEntity::timestamp, QueryEntity::id)

@Composable
internal fun AppPageScope.QueryHistory(
    pages: Flow<PagingData<QueryEntity>>,
    queries: QueryLogRepository,
    filters: FilterRepository,
    settings: SettingsRepository,
    apps: AppsRepository,
    listState: LazyListState,
    appOnly: Boolean = false,
    capturing: Boolean = false,
) {
    val strings = rememberAppStrings()
    val locale = strings.configuration.locales[0]
    val time = remember(locale, appOnly) {
        if (appOnly) DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM, locale)
        else DateFormat.getTimeInstance(DateFormat.DEFAULT, locale)
    }
    val installed by apps.apps.collectAsStateWithLifecycle()
    val appsByUid = remember(installed) { installed.associateBy { it.uid } }
    fun fallbackName(uid: Int?) = uid?.let { "UID $it" } ?: strings.getString(L10n.string.unknown)
    val rows = pages.collectAsLazyPagingItems()
    var selected by remember { mutableStateOf<QueryEntity?>(null) }

    val snapshot = rows.itemSnapshotList
    val head = snapshot.items.firstOrNull()?.takeIf { snapshot.placeholdersBefore == 0 }
    // Newest request already on screen; anything newer in this snapshot just arrived.
    var shownHead by remember(rows) { mutableStateOf<QueryEntity?>(null) }
    val previous = shownHead
    val arrivals = if (head == null || previous == null) 0
    else snapshot.items.indexOfFirst { RequestOrder.compare(it, previous) <= 0 }.let { if (it < 0) snapshot.items.size else it }
    // Paging may hand new rows to the list before this recomposes; the list then keeps the old head
    // in view at index `arrivals`. Treat that as still following the head.
    val atTop = !listState.canScrollBackward || (
        arrivals > 0 && listState.firstVisibleItemIndex == arrivals && listState.firstVisibleItemScrollOffset == 0
        )
    val animated = if (atTop && arrivals <= MaxAnimatedRequests) arrivals else 0
    SideEffect {
        // Keep following the head like a console instead of the old first row's key.
        if (atTop && arrivals > 0) listState.requestScrollToItem(0)
        if (head != null) shownHead = head
    }

    PageList(listState, tag = "query_list") {
        if (rows.itemCount == 0) item(key = "status") {
            val refresh = rows.loadState.refresh
            AppCard {
                AppHint(
                    when (refresh) {
                        LoadState.Loading -> strings.getString(L10n.string.requests_loading)
                        is LoadState.Error -> refresh.error.userMessage(strings) ?: strings.getString(L10n.string.action_failed)
                        is LoadState.NotLoading -> strings.getString(if (appOnly) L10n.string.app_requests_empty else L10n.string.logs_empty)
                    },
                )
            }
        }
        items(rows.itemCount, key = rows.itemKey { it.id }, contentType = { "query" }) { index ->
            val row = rows[index]
            if (row == null) {
                // Unloaded pages keep their place for jumps back to the start.
                Spacer(Modifier.fillMaxWidth().height(80.dp))
                return@items
            }
            // The oldest request of a burst opens first, newer ones follow above it.
            val entrance = rememberAppListEntrance(
                key = row.id,
                enabled = index < animated,
                delayMillis = (animated - 1 - index) * RequestStaggerMillis,
            )
            val app = appsByUid[row.uid]
            Box(Modifier.appListEntrance(entrance)) {
                AppQueryRow(
                    domain = row.domain,
                    details = "${app?.label ?: fallbackName(row.uid)} · ${time.format(Date(row.timestamp))} · ${row.protocol.uppercase()}",
                    blocked = row.blocked,
                    icon = app?.let { { AppIcon(it.packageName, apps::cachedIcon, apps::icon) } },
                ) { selected = row }
            }
        }
    }
    Box(Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding(), end = 16.dp)) {
        AppBackToTopButton(!atTop, Modifier.align(Alignment.BottomEnd)) { listState.requestScrollToItem(0) }
    }

    AppBottomSheet(value = selected, title = { it.domain }, onDismiss = { selected = null }) { row ->
        val owner = installed.filter { it.uid == row.uid }.joinToString { it.label }.ifBlank { fallbackName(row.uid) }
        AppText(strings.getString(if (row.blocked) L10n.string.blocked else L10n.string.allowed), prominent = true)
        AppHint(strings.getString(L10n.string.matched_rule, row.matchedRule ?: strings.getString(L10n.string.no_matching_rule)))
        AppHint(strings.getString(L10n.string.app_prefix) + owner + " · " + row.protocol.uppercase())
        if (appOnly) {
            AppHint(time.format(Date(row.timestamp)))
            // Ending the capture also clears the previews in the repository.
            val preview = if (capturing) {
                remember(queries, row.id) { queries.requestPreview(row.id) }.collectAsStateWithLifecycle(null).value
            } else null
            if (preview == null) AppHint(strings.getString(L10n.string.request_preview_unavailable)) else RequestPreviewDetails(preview)
        }
        RuleButtons(row.domain, filters, settings) { selected = null }
    }
}

@Composable
private fun RuleButtons(domain: String, filters: FilterRepository, settings: SettingsRepository, onDone: () -> Unit) {
    val strings = rememberAppStrings()
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    var saving by remember(domain) { mutableStateOf(false) }
    fun save(rule: String) {
        saving = true
        scope.launch {
            try {
                filters.saveCustom(settings.customRules.first() + "\n" + rule)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(L10n.string.action_failed))
            } finally {
                saving = false
            }
            onDone()
        }
    }
    AppButtonRow {
        AppButton(strings.getString(L10n.string.allow_action), enabled = !saving) { save("@@||$domain^") }
        AppButton(strings.getString(L10n.string.block_action), primary = true, enabled = !saving) { save("||$domain^") }
    }
}

@Composable
private fun RequestPreviewDetails(preview: RequestPreview) {
    val strings = rememberAppStrings()
    AppSelectableHint("${preview.method} ${preview.path}")
    AppText(strings.getString(L10n.string.request_query_parameters))
    AppSelectableHint(
        preview.query?.takeIf(String::isNotEmpty)?.replace('&', '\n') ?: strings.getString(L10n.string.request_no_query_parameters),
    )
    if (preview.urlTruncated) AppHint(strings.getString(L10n.string.request_url_truncated))
    AppText(strings.getString(L10n.string.request_body))
    AppSelectableHint(preview.body ?: strings.getString(L10n.string.request_body_unavailable))
    if (preview.body != null && preview.bodyTruncated) AppHint(strings.getString(L10n.string.request_body_truncated))
}

@Composable
internal fun RequestCaptureControls(settings: SettingsRepository, minutes: Int, capturing: Boolean, onCapture: (Boolean) -> Unit) {
    val strings = rememberAppStrings()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val title = strings.getString(if (capturing) L10n.string.request_capture_next_duration else L10n.string.request_capture_duration)
    AppPreferenceGroup {
        item {
            AppSwitchPreference(
                title = strings.getString(L10n.string.request_capture),
                summary = strings.getString(L10n.string.request_capture_hint),
                checked = capturing,
                onCheckedChange = onCapture,
            )
        }
        item {
            AppArrowPreference(title, strings.getQuantityString(L10n.plurals.request_capture_minutes, minutes, minutes)) {
                error = null
                editing = minutes.toString()
            }
        }
    }
    AppBottomSheet(value = editing, title = { title }, onDismiss = { editing = null }, locked = saving) { value ->
        AppTextInput(
            value = value,
            label = strings.getString(L10n.string.request_capture_minute_range, MAX_REQUEST_CAPTURE_MINUTES),
            enabled = !saving,
            error = error,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        ) {
            editing = it
            error = null
        }
        AppAction(strings.getString(L10n.string.save), primary = true, enabled = !saving) {
            val chosen = value.trim().toIntOrNull()
            if (chosen == null || chosen !in 1..MAX_REQUEST_CAPTURE_MINUTES) {
                error = strings.getString(L10n.string.request_capture_invalid_minutes, MAX_REQUEST_CAPTURE_MINUTES)
                return@AppAction
            }
            saving = true
            scope.launch {
                try {
                    settings.setRequestCaptureMinutes(chosen)
                    editing = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.userMessage(strings) ?: strings.getString(L10n.string.action_failed)
                } finally {
                    saving = false
                }
            }
        }
    }
}
