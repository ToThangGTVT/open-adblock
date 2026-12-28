package com.utc.color.blockads.feature.certificate

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.certificate.CertificateRepository
import com.utc.color.blockads.core.common.HttpsSettings
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.AppsRepository
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppDeleteDialog
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppIcon
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPageHint
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.AppSelectableHint
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.utc.color.blockads.core.common.R as L10n

@Composable
fun CertificateScreen(
    title: String,
    repository: CertificateRepository,
    settings: SettingsRepository,
    apps: AppsRepository,
    onBack: () -> Unit,
    onApps: () -> Unit,
) {
    val strings = rememberAppStrings()
    val context = LocalContext.current
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val state by repository.state.collectAsStateWithLifecycle()
    val config by settings.https.collectAsStateWithLifecycle(HttpsSettings())
    val installed by apps.apps.collectAsStateWithLifecycle()
    val unsupported by apps.httpsUnsupported.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    fun perform(
        success: Int? = null,
        fallback: Int = L10n.string.action_failed,
        onFinished: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        scope.launch {
            try {
                block()
                success?.let { messages.show(strings.getString(it)) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                messages.show(failure.userMessage(strings) ?: strings.getString(fallback))
            } finally {
                onFinished()
            }
        }
    }

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-x509-ca-cert"),
    ) { uri ->
        if (uri != null) perform(L10n.string.ca_exported) {
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(repository.exportCertificate()) }
                    ?: error(strings.getString(L10n.string.file_open_failed))
            }
        }
    }
    val selectable = remember(installed, config.apps) {
        val suggested = HttpsSettings().apps
        installed.filter { it.packageName in suggested || it.packageName in config.apps }
    }

    AppPage(title = title, onBack = onBack) {
        PageList {
            item(key = "intro") {
                AppCard {
                    AppHint(strings.getString(L10n.string.https_trust_hint))
                    AppHint(strings.getString(L10n.string.https_sensitive_hint))
                    AppHint(strings.getString(L10n.string.https_css_hint))
                }
                state.error?.let { AppCard { AppHint(it) } }
            }
            item(key = "create") {
                AppSectionTitle(strings.getString(L10n.string.ca_step_create))
                AppCard {
                    if (state.created) {
                        AppHint(strings.getString(if (state.hardwareBacked) L10n.string.ca_hardware_key else L10n.string.ca_keystore_key))
                        state.fingerprint?.let { AppSelectableHint("SHA-256 $it") }
                    } else {
                        AppHint(strings.getString(L10n.string.ca_key_hint))
                        AppAction(strings.getString(L10n.string.ca_create), primary = true, enabled = !creating && !deleting) {
                            creating = true
                            perform(L10n.string.ca_created, onFinished = { creating = false }) { repository.create() }
                        }
                    }
                }
            }
            item(key = "install") {
                AppSectionTitle(strings.getString(L10n.string.ca_step_install))
                AppPreferenceGroup {
                    if (state.created) item {
                        AppArrowPreference(
                            strings.getString(L10n.string.ca_export), strings.getString(L10n.string.ca_export_hint),
                        ) { export.launch("OpenAdBlock-CA.crt") }
                    }
                    item {
                        AppArrowPreference(
                            strings.getString(L10n.string.open_settings), strings.getString(L10n.string.ca_install_path),
                        ) {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                                .onFailure { messages.show(strings.getString(L10n.string.settings_open_failed)) }
                        }
                    }
                    item {
                        AppArrowPreference(
                            strings.getString(L10n.string.check_again),
                            strings.getString(if (state.installed) L10n.string.ca_installed else L10n.string.ca_not_installed),
                        ) { perform { repository.refresh() } }
                    }
                }
            }
            item(key = "apps") {
                AppSectionTitle(strings.getString(L10n.string.ca_step_apps))
                AppPreferenceGroup {
                    selectable.forEach { app ->
                        item {
                            val supported = app.packageName !in unsupported
                            val selected = app.packageName in config.apps
                            AppSwitchPreference(
                                title = app.label,
                                summary = if (supported) app.packageName else strings.getString(L10n.string.https_app_unsupported),
                                checked = selected && supported,
                                enabled = supported || selected,
                                icon = { AppIcon(app.packageName, apps::cachedIcon, apps::icon) },
                            ) {
                                perform {
                                    val saved = settings.https.first()
                                    val packages = if (selected || !supported) saved.apps - app.packageName
                                        else (saved.apps + app.packageName).distinct()
                                    settings.setHttps(saved.copy(apps = packages))
                                }
                            }
                        }
                    }
                    item { AppArrowPreference(strings.getString(L10n.string.add_apps), onClick = onApps) }
                }
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.https_enable),
                            summary = strings.getString(L10n.string.https_enable_hint),
                            checked = config.enabled && state.installed,
                            enabled = !deleting,
                        ) { enable -> perform { repository.setEnabled(enable) } }
                    }
                }
            }
            item(key = "delete") {
                AppPreferenceGroup {
                    item {
                        AppArrowPreference(
                            strings.getString(if (deleting) L10n.string.ca_deleting else L10n.string.ca_delete_saved),
                            strings.getString(L10n.string.ca_delete_hint),
                            enabled = !creating && !deleting,
                        ) { confirmDelete = true }
                    }
                }
                AppPageHint(strings.getString(L10n.string.ca_uninstall_hint))
            }
        }
        AppDeleteDialog(
            show = confirmDelete,
            title = strings.getString(L10n.string.ca_delete_confirm),
            message = listOf(L10n.string.ca_delete_warning, L10n.string.ca_delete_system_hint, L10n.string.ca_recreate_hint)
                .joinToString("\n\n", transform = strings::getString),
            confirm = strings.getString(L10n.string.ca_delete),
            onDismiss = { confirmDelete = false },
        ) {
            confirmDelete = false
            deleting = true
            perform(L10n.string.ca_deleted, L10n.string.ca_delete_failed, onFinished = { deleting = false }) { repository.delete() }
        }
    }
}
