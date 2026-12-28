package com.utc.color.blockads.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.certificate.CertificateRepository
import com.utc.color.blockads.core.common.DpiSettings
import com.utc.color.blockads.core.common.FilterStatus
import com.utc.color.blockads.core.common.HttpsSettings
import com.utc.color.blockads.core.common.TunnelState
import com.utc.color.blockads.core.common.TunnelStatus
import com.utc.color.blockads.core.common.label
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.QueryLogRepository
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.data.TopDomain
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppBarePage
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppDomainRow
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppHomeDashboard
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.AppText
import com.utc.color.blockads.core.designsystem.AppTrafficChart
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

/** Domains shown at first and added by each "Show more". */
private const val TopPage = 5

private val running = setOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Reconnecting)

@Composable
fun HomeScreen(
    tunnel: TunnelState,
    filter: FilterStatus,
    queries: QueryLogRepository,
    settings: SettingsRepository,
    certificates: CertificateRepository,
    onProtection: (Boolean) -> Unit,
    onCertificate: () -> Unit,
    onSettings: () -> Unit,
    onPrivateDns: () -> Unit,
    onDpiOptions: () -> Unit,
) {
    val strings = rememberAppStrings()
    val locale = strings.configuration.locales[0]
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val stats by queries.today.collectAsStateWithLifecycle()
    val https by settings.https.collectAsStateWithLifecycle(HttpsSettings())
    val dpi by settings.dpi.collectAsStateWithLifecycle(DpiSettings())
    val certificate by certificates.state.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val checked = tunnel.status in running
    val canToggle = tunnel.status != TunnelStatus.Connecting
    val httpsOn = https.enabled && certificate.installed && checked && canToggle
    val dpiOn = dpi.enabled && checked && canToggle

    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.userMessage(strings) ?: strings.getString(L10n.string.action_failed)
            } finally {
                busy = false
            }
        }
    }

    AppBarePage { bottomPadding ->
        AppHomeDashboard(
            status = strings.getString(
                when (tunnel.status) {
                    TunnelStatus.Off -> L10n.string.home_protection_off
                    TunnelStatus.Connecting -> L10n.string.connecting
                    TunnelStatus.Connected -> if (filter.loaded > 0) L10n.string.protecting else L10n.string.vpn_no_rules
                    TunnelStatus.Reconnecting -> L10n.string.network_waiting
                    TunnelStatus.Revoked -> L10n.string.vpn_revoked
                    TunnelStatus.Error -> L10n.string.vpn_connection_failed
                },
            ),
            checked = checked,
            canToggle = canToggle,
            rules = if (filter.loading) strings.getString(L10n.string.filters_preparing)
            else strings.getQuantityString(L10n.plurals.rules_in_use, filter.loaded, number.format(filter.loaded)),
            blocked = number.format(stats.blocked),
            total = number.format(stats.total),
            bottomPadding = bottomPadding,
            onProtection = onProtection,
            onSettings = onSettings,
            notices = {
                listOfNotNull(error, tunnel.detail, filter.error).forEach { AppCard { AppHint(it) } }
                if (tunnel.privateDns) AppCard {
                    AppText(strings.getString(L10n.string.private_dns_on), prominent = true)
                    AppHint(strings.getString(L10n.string.private_dns_hint))
                    AppAction(strings.getString(L10n.string.open_settings), primary = true, onClick = onPrivateDns)
                }
            },
            actions = {
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.home_dns_protection),
                            summary = strings.getString(L10n.string.home_dns_description),
                            checked = checked,
                            enabled = canToggle,
                            onCheckedChange = onProtection,
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.home_https_protection),
                            summary = strings.getString(L10n.string.home_https_description),
                            checked = httpsOn,
                            enabled = !busy && canToggle,
                        ) { enable ->
                            perform {
                                certificates.refresh()
                                val ca = certificates.state.value
                                if (enable && (!ca.created || !ca.installed || https.apps.isEmpty())) {
                                    onCertificate()
                                } else {
                                    certificates.setEnabled(enable)
                                    if (enable && !checked) onProtection(true)
                                }
                            }
                        }
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.home_dpi_bypass),
                            summary = strings.getString(L10n.string.home_dpi_description),
                            checked = dpiOn,
                            enabled = !busy && canToggle,
                        ) { enable ->
                            perform {
                                settings.updateDpi { it.copy(enabled = enable) }
                                if (enable && !checked) onProtection(true)
                            }
                        }
                    }
                    item {
                        AppArrowPreference(
                            title = strings.getString(L10n.string.home_dpi_options),
                            summary = strings.getString(dpi.mode.label),
                            onClick = onDpiOptions,
                        )
                    }
                }
            },
            statistics = { Statistics(queries, number) },
        )
    }
}

@Composable
private fun Statistics(queries: QueryLogRepository, number: NumberFormat) {
    val strings = rememberAppStrings()
    val locale = strings.configuration.locales[0]
    val percent = remember(locale) { NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 } }
    val week by queries.week.collectAsStateWithLifecycle()
    var limit by rememberSaveable { mutableIntStateOf(TopPage) }
    // One extra row tells whether another page exists.
    val pages = remember(queries, limit) { queries.topDomains(limit + 1).map { limit to it } }
    val (shownLimit, rows) = pages.collectAsStateWithLifecycle(null).value.orLast()
    val top = rows.take(shownLimit)

    AppSectionTitle(strings.getString(L10n.string.last_seven_days))
    AppCard { AppTrafficChart(week) }
    AppSectionTitle(strings.getString(L10n.string.most_blocked))
    AppCard {
        if (top.isEmpty()) AppHint(strings.getString(L10n.string.none_yet))
        val max = top.firstOrNull()?.count?.coerceAtLeast(1) ?: 1
        top.forEach { item ->
            val count = number.format(item.count)
            val share = percent.format(item.count.toDouble() / item.totalBlocked.coerceAtLeast(item.count).coerceAtLeast(1))
            AppDomainRow(
                domain = item.domain,
                count = strings.getString(L10n.string.domain_blocked_share, count, share),
                fraction = item.count.toFloat() / max,
                description = strings.getString(L10n.string.domain_blocked_description, item.domain, count, share),
            )
        }
        if (rows.size > shownLimit) AppAction(strings.getString(L10n.string.show_more)) { limit += TopPage }
    }
}

/** Keeps the shown page while the next one loads, so the list does not flash empty. */
@Composable
private fun Pair<Int, List<TopDomain>>?.orLast(): Pair<Int, List<TopDomain>> {
    var last by remember { mutableStateOf(TopPage to emptyList<TopDomain>()) }
    if (this != null) last = this
    return last
}
