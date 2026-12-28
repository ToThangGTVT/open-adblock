package com.utc.color.blockads.feature.apps

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.common.AppFilterMode
import com.utc.color.blockads.core.common.HttpsSettings
import com.utc.color.blockads.core.common.InstalledApp
import com.utc.color.blockads.core.common.resolveAppPolicy
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.AppsRepository
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppChoicePreference
import com.utc.color.blockads.core.designsystem.AppGroupContent
import com.utc.color.blockads.core.designsystem.AppHelpTooltip
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppIcon
import com.utc.color.blockads.core.designsystem.AppItemHeader
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSearch
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

/** Which per-app settings the list edits. */
enum class AppsMode {
    /** Filter policy and HTTPS filtering for every app. */
    Policy,
    /** Network access only. */
    Firewall,
    /** HTTPS filtering, listing only apps that trust user CAs. */
    Https,
}

@Composable
fun AppsScreen(
    title: String,
    repository: AppsRepository,
    settings: SettingsRepository,
    mode: AppsMode,
    onBack: (() -> Unit)?,
) {
    val strings = rememberAppStrings()
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val apps by repository.apps.collectAsStateWithLifecycle()
    val policies by repository.policies.collectAsStateWithLifecycle()
    val blocked by repository.blockedApps.collectAsStateWithLifecycle()
    val unsupported by repository.httpsUnsupported.collectAsStateWithLifecycle()
    val https by settings.https.collectAsStateWithLifecycle(HttpsSettings())
    val httpsApps = if (mode == AppsMode.Https) repository.httpsApps.collectAsStateWithLifecycle().value else null
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var showSystem by rememberSaveable { mutableStateOf(false) }

    val blockedUids = remember(apps, policies, blocked) { resolveAppPolicy(apps, policies, blocked).blockedUids }
    val sharedUids = remember(apps) { apps.groupingBy { it.uid }.eachCount().filterValues { it > 1 }.keys }
    // Only a handful of apps trust user CAs, and browsers such as Chrome are often system apps.
    val listed = remember(apps, httpsApps, showSystem, mode) {
        if (mode == AppsMode.Https) httpsApps.orEmpty() else apps.filter { showSystem || !it.system }
    }
    val found = remember(listed, query) {
        listed.filter { it.label.contains(query, true) || it.packageName.contains(query, true) }
    }

    fun save(fallback: Int, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(fallback))
            }
        }
    }

    fun LazyListScope.rows(rows: List<InstalledApp>) = items(rows, key = { it.packageName }, contentType = { "app" }) { app ->
        val isBlocked = app.uid in blockedUids
        val supported = app.packageName !in unsupported
        val filtered = app.packageName in https.apps
        AppPreferenceGroup(Modifier.testTag("app_row")) {
            item {
                AppItemHeader(app.label, app.packageName) {
                    AppIcon(app.packageName, repository::cachedIcon, repository::icon)
                }
            }
            if (mode == AppsMode.Firewall) {
                item {
                    AppSwitchPreference(
                        title = strings.getString(L10n.string.allow_network),
                        summary = strings.getString(
                            when {
                                app.uid in sharedUids -> L10n.string.shared_uid_policy
                                isBlocked -> L10n.string.network_blocked
                                else -> L10n.string.network_allowed
                            },
                        ),
                        checked = !isBlocked,
                    ) { allow -> save(L10n.string.firewall_save_failed) { repository.setNetworkAllowed(app, allow) } }
                }
                return@AppPreferenceGroup
            }
            item {
                // An app that only trusts system CAs would show a certificate error on every new host.
                AppSwitchPreference(
                    title = strings.getString(L10n.string.https_filtering),
                    summary = strings.getString(if (supported) L10n.string.ca_required else L10n.string.https_app_unsupported),
                    checked = filtered && supported,
                    enabled = supported || filtered,
                ) {
                    save(L10n.string.action_failed) {
                        val saved = settings.https.first()
                        val packages = if (filtered || !supported) saved.apps - app.packageName
                            else (saved.apps + app.packageName).distinct()
                        settings.setHttps(saved.copy(apps = packages))
                    }
                }
            }
            if (mode == AppsMode.Policy) {
                item {
                    AppChoicePreference(
                        title = strings.getString(L10n.string.app_policy_title, app.label),
                        entries = AppFilterMode.entries.map { strings.getString(it.titleRes) },
                        selected = (policies[app.packageName] ?: AppFilterMode.Filter).ordinal,
                    ) { index ->
                        save(L10n.string.app_policy_save_failed) { repository.setMode(app, AppFilterMode.entries[index]) }
                    }
                }
                if (isBlocked) item {
                    AppGroupContent { AppHint(strings.getString(L10n.string.network_blocked_policy_hint)) }
                }
            }
        }
    }

    AppPage(
        title = title,
        onBack = onBack,
        actions = {
            if (mode == AppsMode.Firewall) AppHelpTooltip(
                text = strings.getString(L10n.string.firewall_help),
                label = strings.getString(L10n.string.firewall_help_label),
            )
        },
        search = AppSearch(
            query = query,
            expanded = searching,
            label = strings.getString(L10n.string.search_apps),
            onQueryChange = { query = it },
            onExpandedChange = {
                searching = it
                if (!it) query = ""
            },
            results = { rows(found) },
        ),
    ) {
        PageList {
            if (mode != AppsMode.Https) item(key = "system") {
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.show_system_apps),
                            summary = strings.getString(L10n.string.network_apps_only),
                            checked = showSystem,
                        ) { showSystem = it }
                    }
                }
            }
            rows(listed)
        }
    }
}
