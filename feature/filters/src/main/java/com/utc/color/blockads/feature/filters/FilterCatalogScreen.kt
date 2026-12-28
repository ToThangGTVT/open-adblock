package com.utc.color.blockads.feature.filters

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import com.utc.color.blockads.core.filter.CatalogEntry
import com.utc.color.blockads.core.filter.CatalogSource
import com.utc.color.blockads.core.filter.FilterRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

/** Registry groupId → title and summary, in AdGuard Home's order. */
private val dnsGroups =
    listOf(
        Triple(1, L10n.string.group_general, L10n.string.group_general_summary),
        Triple(2, L10n.string.other, L10n.string.group_other_dns_summary),
        Triple(3, L10n.string.group_regional, L10n.string.group_regional_summary),
        Triple(4, L10n.string.group_security, L10n.string.group_dns_security_summary),
    )

/** AdGuard browser extension groupId → title and summary, in the extension's order. */
private val browserGroups =
    listOf(
        Triple(1, L10n.string.group_ads, L10n.string.group_ads_summary),
        Triple(2, L10n.string.group_privacy, L10n.string.group_privacy_summary),
        Triple(3, L10n.string.group_social, L10n.string.group_social_summary),
        Triple(4, L10n.string.group_annoyances, L10n.string.group_annoyances_summary),
        Triple(5, L10n.string.group_security, L10n.string.group_security_summary),
        Triple(6, L10n.string.other, L10n.string.group_other_summary),
        Triple(7, L10n.string.group_language, L10n.string.group_language_summary),
    )

@Composable
fun FilterCatalogScreen(title: String, filters: FilterRepository, source: CatalogSource, onBack: () -> Unit) {
    val strings = rememberAppStrings()
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val lists by filters.lists.collectAsStateWithLifecycle(emptyList())
    val language = strings.configuration.locales[0].language
    var catalog by remember { mutableStateOf<List<CatalogEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var pending by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(attempt) {
        error = null
        try {
            catalog = filters.catalog(source)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.userMessage(strings) ?: strings.getString(L10n.string.catalog_load_failed)
        }
    }
    val added = remember(lists) { lists.filter { it.browser == source.browser }.associateBy { it.url } }
    // The device language's lists come first, as the extension suggests them.
    val grouped = remember(catalog, language) {
        catalog.orEmpty().sortedBy { language !in it.languages }.groupBy { it.group }
    }

    fun toggle(entry: CatalogEntry, enable: Boolean) {
        if (entry.url in pending) return
        pending = pending + entry.url
        scope.launch {
            try {
                val list = added[entry.url]
                when {
                    !enable -> list?.let { filters.remove(it.id) }
                    list != null -> filters.setEnabled(list.id, true)
                    else -> filters.addUrl(entry.url, entry.name, browser = source.browser)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(L10n.string.operation_failed))
            } finally {
                pending = pending - entry.url
            }
        }
    }

    AppPage(title = title, onBack = onBack) {
        PageList {
            if (catalog == null) item(key = "status") {
                AppCard {
                    AppHint(error ?: strings.getString(L10n.string.loading))
                    if (error != null) AppAction(strings.getString(L10n.string.retry)) { attempt++ }
                }
            }
            for ((id, label, description) in if (source.browser) browserGroups else dnsGroups) {
                val group = grouped[id].orEmpty()
                if (group.isEmpty()) continue
                val active = group.count { added[it.url]?.enabled == true }
                val summary = strings.getString(description)
                item(key = id, contentType = "group") {
                    AppPreferenceGroup {
                        item {
                            AppArrowPreference(
                                strings.getString(label),
                                if (active == 0) summary else strings.getString(L10n.string.catalog_group_active, summary, active),
                            ) { expanded = if (id in expanded) expanded - id else expanded + id }
                        }
                    }
                }
                if (id in expanded) items(group, key = { it.url }, contentType = { "entry" }) { entry ->
                    val busy = entry.url in pending
                    val details = listOfNotNull(
                        strings.getString(L10n.string.recommended).takeIf {
                            entry.recommended && (entry.languages.isEmpty() || language in entry.languages)
                        },
                        entry.languages.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    ).joinToString(" · ").ifEmpty { null }
                    AppPreferenceGroup {
                        item {
                            AppSwitchPreference(
                                title = entry.name,
                                summary = if (busy) strings.getString(L10n.string.filter_downloading) else details,
                                checked = added[entry.url]?.enabled == true,
                                loading = busy,
                            ) { toggle(entry, it) }
                        }
                    }
                }
            }
        }
    }
}
