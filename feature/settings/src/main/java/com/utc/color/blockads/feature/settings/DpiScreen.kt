package com.utc.color.blockads.feature.settings

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.utc.color.blockads.core.common.DpiMode
import com.utc.color.blockads.core.common.DpiSettings
import com.utc.color.blockads.core.common.label
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppCard
import com.utc.color.blockads.core.designsystem.AppChoicePreference
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppPage
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.AppSliderPreference
import com.utc.color.blockads.core.designsystem.AppSwitchPreference
import com.utc.color.blockads.core.designsystem.AppTextInput
import com.utc.color.blockads.core.designsystem.LocalAppMessages
import com.utc.color.blockads.core.designsystem.PageList
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

/**
 * Goodbye DPI options, kept short on purpose: on/off, Standard or Strong, the decoy TTL for
 * Strong, and an optional site list. The engine supports every GoodbyeDPI switch, but the
 * presets are all most people need.
 */
@Composable
fun DpiScreen(title: String, settings: SettingsRepository, onBack: () -> Unit, onEnable: () -> Unit) {
    val strings = rememberAppStrings()
    val messages = LocalAppMessages.current
    val scope = rememberCoroutineScope()
    val dpi by settings.dpi.collectAsStateWithLifecycle(DpiSettings())
    // Null while the field or slider shows the saved value.
    var sitesDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var ttlDraft by remember(dpi.fakeTtl) { mutableStateOf<Int?>(null) }
    val modes = listOf(DpiMode.Basic, DpiMode.Strong)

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

    AppPage(title = title, onBack = onBack) {
        PageList {
            item(key = "options") {
                AppPreferenceGroup {
                    item {
                        AppSwitchPreference(
                            title = strings.getString(L10n.string.home_dpi_bypass),
                            summary = strings.getString(L10n.string.home_dpi_description),
                            checked = dpi.enabled,
                        ) { enable ->
                            perform {
                                settings.updateDpi { it.copy(enabled = enable) }
                                if (enable) onEnable()
                            }
                        }
                    }
                    item {
                        // Settings matching no preset still show their name; it is not offered for picking.
                        val shown = if (dpi.mode in modes) modes else modes + dpi.mode
                        AppChoicePreference(
                            title = strings.getString(L10n.string.dpi_mode),
                            entries = shown.map { strings.getString(it.label) },
                            selected = shown.indexOf(dpi.mode),
                            entrySummary = { index -> shown[index].description?.let(strings::getString) },
                        ) { index -> perform { settings.updateDpi(shown[index]::apply) } }
                    }
                    if (dpi.fake) item {
                        val ttl = ttlDraft ?: dpi.fakeTtl
                        AppSliderPreference(
                            title = strings.getString(L10n.string.dpi_fake_ttl_value, ttl),
                            summary = strings.getString(L10n.string.dpi_fake_ttl_hint),
                            value = ttl,
                            range = DpiSettings.TTLS.first()..DpiSettings.TTLS.last(),
                            onValueChange = { ttlDraft = it },
                            onFinished = { ttlDraft?.let { chosen -> perform { settings.updateDpi { it.copy(fakeTtl = chosen) } } } },
                        )
                    }
                }
            }
            item(key = "sites") {
                AppSectionTitle(strings.getString(L10n.string.dpi_section_sites))
                AppCard {
                    AppHint(strings.getString(L10n.string.dpi_sites_hint))
                    val sites = sitesDraft ?: dpi.blacklist.joinToString("\n")
                    AppTextInput(
                        value = sites,
                        label = strings.getString(L10n.string.dpi_sites),
                        multiline = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                    ) { sitesDraft = it }
                    AppAction(strings.getString(L10n.string.save), primary = true) {
                        perform(L10n.string.dpi_sites_saved) {
                            val parsed = DpiSettings.parseSites(sites)
                            settings.updateDpi { it.copy(blacklist = parsed) }
                            sitesDraft = null
                        }
                    }
                }
            }
        }
    }
}

private val DpiMode.description: Int?
    get() = when (this) {
        DpiMode.Basic -> L10n.string.dpi_mode_basic_hint
        DpiMode.Strong -> L10n.string.dpi_mode_strong_hint
        DpiMode.Custom -> null
    }
