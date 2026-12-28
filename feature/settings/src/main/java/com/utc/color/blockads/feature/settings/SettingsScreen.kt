package com.utc.color.blockads.feature.settings

import android.Manifest
import android.app.LocaleManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.common.BlockResponse
import com.utc.color.blockads.core.common.DnsSettings
import com.utc.color.blockads.core.common.DnsUpstream
import com.utc.color.blockads.core.common.DpiSettings
import com.utc.color.blockads.core.common.ThemeMode
import com.utc.color.blockads.core.common.label
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.GitHubUpdateRepository
import com.utc.color.blockads.core.data.QueryLogRepository
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppChoicePreference
import com.utc.color.blockads.core.designsystem.AppGroupContent
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.AppText
import com.utc.color.blockads.core.designsystem.AppTextInput
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import com.utc.color.blockads.core.filter.FilterRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.utc.color.blockads.core.common.R as L10n

private const val MaxImportBytes = 2 * 1024 * 1024
private val LanguageTags = listOf("", "vi", "en")
private val RetentionDays = listOf(1, 7, 30)

/** What Android currently allows; it can change in system settings while the app is in the background. */
private data class SystemAccess(val battery: Boolean, val notifications: Boolean, val promoted: Boolean)

@Composable
fun SettingsScreen(
    title: String,
    theme: ThemeMode,
    onTheme: (ThemeMode) -> Unit,
    engineVersion: String,
    error: String?,
    settings: SettingsRepository,
    filters: FilterRepository,
    queries: QueryLogRepository,
    onApps: () -> Unit,
    onCertificate: () -> Unit,
    onDpi: () -> Unit,
) {
    val strings = rememberAppStrings()
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val dns by settings.dns.collectAsStateWithLifecycle(DnsSettings())
    val dpi by settings.dpi.collectAsStateWithLifecycle(DpiSettings())
    val autoStart by settings.autoStart.collectAsStateWithLifecycle(false)
    val ipv6 by settings.ipv6.collectAsStateWithLifecycle(true)
    val bypassLan by settings.bypassLan.collectAsStateWithLifecycle(true)
    val blockQuic by settings.blockQuic.collectAsStateWithLifecycle(true)
    val liveUpdates by settings.liveUpdates.collectAsStateWithLifecycle(true)
    val retention by settings.logRetentionDays.collectAsStateWithLifecycle(7)
    val locales = remember(context) { context.getSystemService(LocaleManager::class.java) }
    val notifications = remember(context) { context.getSystemService(NotificationManager::class.java) }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    val updates = remember(context) { GitHubUpdateRepository(context) }
    // Null while a field shows the saved value.
    var urlDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var bootstrapDraft by rememberSaveable { mutableStateOf<String?>(null) }

    fun access() = SystemAccess(
        battery = power.isIgnoringBatteryOptimizations(context.packageName),
        notifications = notifications.areNotificationsEnabled(),
        promoted = Build.VERSION.SDK_INT >= 36 && notifications.canPostPromotedNotifications(),
    )
    var access by remember { mutableStateOf(access()) }
    LifecycleResumeEffect(Unit) {
        access = access()
        onPauseOrDispose {}
    }

    fun perform(success: Int? = null, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                success?.let { messages.show(strings.getString(it)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(L10n.string.settings_action_failed))
            }
        }
    }

    fun open(intent: Intent, failure: Int) {
        runCatching { context.startActivity(intent) }.onFailure { messages.show(strings.getString(failure)) }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { access = access() }
    val batteryPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { access = access() }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) perform(L10n.string.configuration_exported) {
            withContext(Dispatchers.IO) {
                val json = settings.exportConfiguration()
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    ?: error(strings.getString(L10n.string.file_open_failed))
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) perform(L10n.string.configuration_imported) {
            withContext(Dispatchers.IO) {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MaxImportBytes + 1) }
                    ?: error(strings.getString(L10n.string.file_open_failed))
                require(bytes.size <= MaxImportBytes) { strings.getString(L10n.string.file_too_large) }
                filters.importConfiguration(bytes.toString(Charsets.UTF_8))
            }
        }
    }

    fun changeBatteryExemption(exempt: Boolean) {
        val app = Uri.parse("package:${context.packageName}")
        val intent = if (exempt) Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app)
            else Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { batteryPermission.launch(intent) }
            .recoverCatching { batteryPermission.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }
            .onFailure { messages.show(strings.getString(L10n.string.battery_settings_failed)) }
    }

    val updateSection = rememberGitHubUpdateSection(updates)

    AppPage(title = title) {
        PageList {
            item(key = "protection") {
                AppSectionTitle(strings.getString(L10n.string.protection))
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.background_priority),
                            summary = strings.getString(if (access.battery) L10n.string.battery_exempt else L10n.string.battery_exempt_hint),
                            checked = access.battery,
                            onCheckedChange = ::changeBatteryExemption,
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.auto_start),
                            summary = strings.getString(L10n.string.vpn_permission_required),
                            checked = autoStart,
                        ) { perform { settings.setAutoStart(it) } }
                    }
                    item {
                        AppSwitchPreference("IPv6", ipv6, strings.getString(L10n.string.ipv6_hint)) {
                            perform { settings.setIpv6(it) }
                        }
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.bypass_lan),
                            summary = strings.getString(L10n.string.bypass_lan_hint),
                            checked = bypassLan,
                        ) { perform { settings.setBypassLan(it) } }
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.block_quic),
                            summary = strings.getString(L10n.string.block_quic_hint),
                            checked = blockQuic,
                        ) { perform { settings.setBlockQuic(it) } }
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.home_dpi_bypass), strings.getString(dpi.mode.label), onClick = onDpi)
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.apps), strings.getString(L10n.string.app_filtering_hint), onClick = onApps)
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.https_filtering),
                            strings.getString(L10n.string.https_filtering_hint), onClick = onCertificate)
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.always_on_vpn), strings.getString(L10n.string.system_settings)) {
                            open(Intent(Settings.ACTION_VPN_SETTINGS), L10n.string.vpn_settings_failed)
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 36) item(key = "notifications") {
                AppSectionTitle(
                    strings.getString(L10n.string.notifications),
                    help = strings.getString(L10n.string.live_updates_help),
                    helpLabel = strings.getString(L10n.string.live_updates_help_label),
                )
                val problem = when {
                    liveUpdates && !access.notifications -> L10n.string.notifications_not_allowed
                    liveUpdates && !access.promoted -> L10n.string.live_updates_disabled
                    else -> null
                }
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.live_updates),
                            summary = problem?.let(strings::getString),
                            checked = liveUpdates,
                        ) { enable ->
                            perform { settings.setLiveUpdates(enable) }
                            if (enable && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                    if (problem != null) item {
                        AppArrowPreference(strings.getString(L10n.string.android_notification_settings)) {
                            open(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                                L10n.string.notification_settings_failed,
                            )
                        }
                    }
                }
            }
            item(key = "dns") {
                AppSectionTitle("DNS")
                AppPreferenceGroup {
                    item {
                        AppChoicePreference(
                            title = strings.getString(L10n.string.dns_upstream),
                            entries = DnsUpstream.entries.map { strings.getString(it.titleRes) },
                            selected = dns.upstream.ordinal,
                            entrySummary = { strings.getString(DnsUpstream.entries[it].descriptionRes) },
                        ) { index -> perform { settings.setDns(dns.copy(upstream = DnsUpstream.entries[index])) } }
                    }
                    if (dns.upstream == DnsUpstream.Custom) item {
                        AppGroupContent {
                            val options = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)
                            AppTextInput(urlDraft ?: dns.customUrl, strings.getString(L10n.string.dns_url), keyboardOptions = options) {
                                urlDraft = it
                            }
                            AppTextInput(bootstrapDraft ?: dns.customBootstrap, strings.getString(L10n.string.bootstrap_ip), keyboardOptions = options) {
                                bootstrapDraft = it
                            }
                            AppAction(strings.getString(L10n.string.save), primary = true) {
                                perform(L10n.string.custom_dns_saved) {
                                    settings.setDns(dns.copy(
                                        customUrl = urlDraft ?: dns.customUrl,
                                        customBootstrap = bootstrapDraft ?: dns.customBootstrap,
                                    ))
                                    urlDraft = null
                                    bootstrapDraft = null
                                }
                            }
                        }
                    }
                    item {
                        AppChoicePreference(
                            title = strings.getString(L10n.string.block_response),
                            entries = listOf("0.0.0.0 / ::", "NXDOMAIN"),
                            selected = dns.blockResponse.ordinal,
                        ) { index -> perform { settings.setDns(dns.copy(blockResponse = BlockResponse.entries[index])) } }
                    }
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.connection_log),
                            summary = strings.getString(L10n.string.on_device_only),
                            checked = dns.logging,
                        ) { perform { settings.setDns(dns.copy(logging = it)) } }
                    }
                }
            }
            item(key = "appearance") {
                AppSectionTitle(strings.getString(L10n.string.appearance))
                AppPreferenceGroup {
                    item {
                        val chosen = locales.applicationLocales
                        AppChoicePreference(
                            title = strings.getString(L10n.string.language),
                            entries = listOf(L10n.string.follow_system, L10n.string.language_vietnamese, L10n.string.language_english)
                                .map(strings::getString),
                            selected = if (chosen.isEmpty) 0 else LanguageTags.indexOf(chosen[0].language).coerceAtLeast(0),
                        ) { locales.applicationLocales = LocaleList.forLanguageTags(LanguageTags[it]) }
                    }
                    item {
                        AppChoicePreference(
                            title = strings.getString(L10n.string.theme),
                            entries = listOf(L10n.string.follow_system, L10n.string.theme_light, L10n.string.theme_dark)
                                .map(strings::getString) + "Monet",
                            selected = theme.ordinal,
                        ) { onTheme(ThemeMode.entries[it]) }
                    }
                }
                error?.let { AppCard { AppHint(it) } }
            }
            item(key = "data") {
                AppSectionTitle(strings.getString(L10n.string.data))
                AppPreferenceGroup {
                    item {
                        AppChoicePreference(
                            title = strings.getString(L10n.string.log_retention),
                            entries = listOf(L10n.string.one_day, L10n.string.seven_days, L10n.string.thirty_days).map(strings::getString),
                            selected = RetentionDays.indexOf(retention).coerceAtLeast(0),
                        ) { index ->
                            perform {
                                settings.setLogRetentionDays(RetentionDays[index])
                                queries.prune()
                            }
                        }
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.export_configuration), strings.getString(L10n.string.json_file)) {
                            export.launch("blockads-config.json")
                        }
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.import_configuration), strings.getString(L10n.string.import_json_hint)) {
                            importer.launch(arrayOf("application/json", "text/plain"))
                        }
                    }
                    item {
                        AppArrowPreference(strings.getString(L10n.string.clear_logs)) {
                            perform(L10n.string.logs_cleared) { queries.clearLogs() }
                        }
                    }
                }
            }
            item(key = "updates") { updateSection() }
            item(key = "about") {
                AppSectionTitle(strings.getString(L10n.string.about))
                AppCard {
                    AppText("${strings.getString(L10n.string.app_display_name)} ${updates.currentVersion}", prominent = true)
                    AppHint("Rust JNI · $engineVersion")
                }
            }
        }
    }
}

private val DnsUpstream.descriptionRes: Int
    get() = when (this) {
        DnsUpstream.System -> L10n.string.dns_system_description
        DnsUpstream.Cloudflare -> L10n.string.dns_cloudflare_description
        DnsUpstream.CloudflareDoH -> L10n.string.dns_cloudflare_doh_description
        DnsUpstream.CloudflareDoT -> L10n.string.dns_cloudflare_dot_description
        DnsUpstream.Quad9 -> L10n.string.dns_quad9_description
        DnsUpstream.AdGuardDoH -> L10n.string.dns_adguard_doh_description
        DnsUpstream.AdGuardDoQ -> L10n.string.dns_adguard_doq_description
        DnsUpstream.Custom -> L10n.string.dns_custom_description
    }
