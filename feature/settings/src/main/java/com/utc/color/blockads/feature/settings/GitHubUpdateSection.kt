package com.utc.color.blockads.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.data.GitHubUpdate
import com.utc.color.blockads.core.data.GitHubUpdateRepository
import com.utc.color.blockads.core.designsystem.AppAction
import com.utc.color.blockads.core.designsystem.AppArrowPreference
import com.utc.color.blockads.core.designsystem.AppGroupContent
import com.utc.color.blockads.core.designsystem.AppHint
import com.utc.color.blockads.core.designsystem.AppPreferenceGroup
import com.utc.color.blockads.core.designsystem.AppSectionTitle
import com.utc.color.blockads.core.designsystem.rememberAppStrings
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.utc.color.blockads.core.common.R as L10n

/**
 * Update check, download and install. The state is remembered by the page, not by the lazy item that
 * shows the returned content, so scrolling away does not drop a running download.
 */
@Composable
internal fun rememberGitHubUpdateSection(repository: GitHubUpdateRepository): @Composable () -> Unit {
    val strings = rememberAppStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<GitHubUpdate?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    fun run(start: Int, failure: Int, task: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = strings.getString(start)
        scope.launch {
            try {
                task()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                message = error.userMessage(strings) ?: strings.getString(failure)
            } finally {
                busy = false
            }
        }
    }

    fun install() {
        val apk = downloaded ?: return
        val release = update ?: return
        runCatching {
            repository.validateApk(apk, release)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }.onFailure { message = it.userMessage(strings) ?: strings.getString(L10n.string.installer_open_failed) }
    }

    val installPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) install()
        else message = strings.getString(L10n.string.install_permission_required)
    }

    fun proceed(release: GitHubUpdate) {
        if (downloaded == null) run(L10n.string.downloading_apk, L10n.string.update_download_failed) {
            progress = 0
            downloaded = repository.download(release) { progress = it }
            message = strings.getString(L10n.string.apk_ready)
        } else if (context.packageManager.canRequestPackageInstalls()) {
            install()
        } else {
            runCatching {
                installPermission.launch(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                )
            }.onFailure { message = strings.getString(L10n.string.install_permission_open_failed) }
        }
    }

    return {
        AppSectionTitle(strings.getString(L10n.string.app_updates))
        val release = update
        val note = message
        AppPreferenceGroup {
            item {
                AppArrowPreference(
                    strings.getString(L10n.string.check_github_updates),
                    if (busy) strings.getString(L10n.string.processing)
                    else strings.getString(L10n.string.current_version, repository.currentVersion),
                    enabled = !busy,
                ) {
                    run(L10n.string.checking_releases, L10n.string.update_check_failed) {
                        val available = repository.check()
                        update = available
                        downloaded = null
                        message = if (available == null) strings.getString(L10n.string.no_update)
                        else strings.getString(L10n.string.update_available, available.versionName, "%.1f".format(available.size / 1048576.0))
                    }
                }
            }
            if (note != null || release != null) item {
                AppGroupContent {
                    note?.let { AppHint(it) }
                    if (release != null) AppAction(
                        when {
                            downloaded != null -> strings.getString(L10n.string.install_update)
                            busy -> strings.getString(L10n.string.download_progress, progress)
                            else -> strings.getString(L10n.string.download_version, release.versionName)
                        },
                        primary = true,
                        enabled = !busy,
                    ) { proceed(release) }
                }
            }
            item {
                AppArrowPreference(strings.getString(L10n.string.view_github), strings.getString(L10n.string.release_history)) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubUpdateRepository.ReleasesUrl)))
                    }.onFailure { message = strings.getString(L10n.string.github_open_failed) }
                }
            }
        }
    }
}
