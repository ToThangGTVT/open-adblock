package com.utc.color.blockads.feature.filters

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppBottomSheet
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppContentTabs
import com.utc.color.blockads.core.designsystem.AppGroupContent
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppLoadingSlot
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPageHint
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.AppTabContent
import com.utc.color.blockads.core.designsystem.AppText
import com.utc.color.blockads.core.designsystem.AppTextInput
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import com.utc.color.blockads.core.filter.FilterRepository
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

private enum class Editor { Dns, Browser, Rules }

private const val BrowserTab = 1
/** The tab with actions shared by DNS and browser lists. */
private const val SharedTab = 2

/** The persisted rules can be up to 1 MB. Larger drafts are not kept in the saved-state parcel. */
private val DraftSaver = Saver<String?, String>(save = { it?.takeIf { text -> text.length <= 64_000 } }, restore = { it })

@Composable
fun FiltersScreen(
    title: String,
    filters: FilterRepository,
    settings: SettingsRepository,
    onCatalog: (browser: Boolean) -> Unit,
) {
    val strings = rememberAppStrings()
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val locale = strings.configuration.locales[0]
    val date = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.DEFAULT, DateFormat.DEFAULT, locale) }
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val lists by filters.lists.collectAsStateWithLifecycle(emptyList())
    val status by filters.status.collectAsStateWithLifecycle()
    val savedRules by settings.customRules.collectAsStateWithLifecycle("")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scrolls = List(3) { rememberLazyListState() }
    var editor by rememberSaveable { mutableStateOf<Editor?>(null) }
    var dnsUrl by rememberSaveable { mutableStateOf("") }
    var browserUrl by rememberSaveable { mutableStateOf("") }
    var rulesDraft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf(null) }
    var editorError by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    fun perform(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(L10n.string.operation_failed))
            }
        }
    }

    fun open(target: Editor) {
        editorError = null
        editor = target
    }

    fun submit(fallback: Int, block: suspend () -> Unit) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                block()
                editor = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                editorError = failure.userMessage(strings) ?: strings.getString(fallback)
            } finally {
                saving = false
            }
        }
    }

    AppPage(
        title = title,
        topContent = {
            Column {
                AppLoadingSlot(status.loading || status.downloading.isNotEmpty(), strings.getString(L10n.string.filters_loading))
                AppContentTabs(
                    listOf(L10n.string.filter_tab_dns, L10n.string.filter_tab_browser, L10n.string.filter_tab_manage).map(strings::getString),
                    tab,
                ) { tab = it }
            }
        },
    ) {
        AppTabContent(tab) { shown -> PageList(scrolls[shown]) {
            val browser = shown == BrowserTab
            status.error?.let { item(key = "error") { AppCard { AppText(it) } } }
            if (shown == SharedTab) {
                item(key = "shared") {
                    AppPreferenceGroup {
                        item {
                            AppArrowPreference(
                                strings.getString(L10n.string.update_all),
                                // Until the first load ends the count is unknown, not zero.
                                if (status.loading && status.loaded == 0) strings.getString(L10n.string.filters_preparing)
                                else strings.getQuantityString(L10n.plurals.loaded_rules_summary, status.loaded, number.format(status.loaded)),
                                enabled = !status.loading,
                            ) { perform { filters.updateAll() } }
                        }
                        item {
                            AppArrowPreference(
                                strings.getString(L10n.string.custom_rules), strings.getString(L10n.string.custom_rules_shared),
                            ) { open(Editor.Rules) }
                        }
                        if (status.ignored > 0) item {
                            AppGroupContent {
                                AppHint(strings.getQuantityString(
                                    L10n.plurals.unsupported_rules_ignored, status.ignored, number.format(status.ignored),
                                ))
                            }
                        }
                    }
                }
                return@PageList
            }
            val visible = lists.filter { it.browser == browser }
            item(key = "overview") {
                AppPageHint(
                    strings.getString(if (browser) L10n.string.browser_https_required else L10n.string.all_apps_dns_hint) + "\n" +
                        strings.getQuantityString(L10n.plurals.lists_enabled, visible.size, visible.count { it.enabled }, visible.size),
                )
                AppPreferenceGroup {
                    item {
                        AppArrowPreference(
                            strings.getString(L10n.string.choose_from_catalog),
                            strings.getString(if (browser) L10n.string.adguard_browser_filters else L10n.string.adguard_dns_lists),
                        ) { onCatalog(browser) }
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.add_by_url), strings.getString(L10n.string.filter_url_hint)) {
                            open(if (browser) Editor.Browser else Editor.Dns)
                        }
                    }
                }
                AppSectionTitle(strings.getString(L10n.string.added_lists))
                if (visible.isEmpty()) AppCard {
                    AppText(strings.getString(L10n.string.filters_empty))
                    AppHint(strings.getString(L10n.string.filters_empty_hint))
                }
            }
            items(visible, key = { it.id }, contentType = { "filter" }) { list ->
                val downloading = list.id in status.downloading
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = list.name,
                            summary = if (downloading) strings.getString(L10n.string.filter_downloading) else list.error
                                ?: (strings.getQuantityString(L10n.plurals.filter_rules_prefix, list.ruleCount, number.format(list.ruleCount)) +
                                    if (list.updatedAt == 0L) strings.getString(L10n.string.not_downloaded) else date.format(Date(list.updatedAt))),
                            checked = list.enabled,
                            loading = downloading,
                        ) { enable -> perform { filters.setEnabled(list.id, enable) } }
                    }
                }
            }
        } }

        AppBottomSheet(
            value = editor,
            title = {
                strings.getString(when (it) {
                    Editor.Dns -> L10n.string.add_dns_filter
                    Editor.Browser -> L10n.string.add_browser_filter
                    Editor.Rules -> L10n.string.custom_rules
                })
            },
            onDismiss = { editor = null },
            locked = saving,
        ) { target ->
            if (target == Editor.Rules) {
                AppHint(strings.getString(L10n.string.custom_rules_help))
                AppTextInput(
                    value = rulesDraft ?: savedRules,
                    label = strings.getString(L10n.string.one_rule_per_line),
                    multiline = true,
                    enabled = !saving,
                    error = editorError,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                ) {
                    rulesDraft = it
                    editorError = null
                }
                AppAction(strings.getString(if (saving) L10n.string.saving else L10n.string.save_rules), primary = true, enabled = !saving) {
                    submit(L10n.string.rules_save_failed) {
                        filters.saveCustom(rulesDraft ?: savedRules)
                        rulesDraft = null
                    }
                }
            } else {
                val forBrowser = target == Editor.Browser
                AppTextInput(
                    value = if (forBrowser) browserUrl else dnsUrl,
                    label = strings.getString(L10n.string.filter_url),
                    enabled = !saving,
                    error = editorError,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                ) {
                    if (forBrowser) browserUrl = it else dnsUrl = it
                    editorError = null
                }
                AppAction(strings.getString(if (saving) L10n.string.adding else L10n.string.add_filter), primary = true, enabled = !saving) {
                    submit(L10n.string.filter_add_failed) {
                        filters.addUrl(if (forBrowser) browserUrl else dnsUrl, browser = forBrowser)
                        if (forBrowser) browserUrl = "" else dnsUrl = ""
                    }
                }
            }
        }
    }
}
