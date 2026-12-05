package com.utc.color.blockads.core.tunnel

import android.content.*
import com.utc.color.blockads.core.data.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Turns protection back on after a reboot (when auto start is enabled) and after an app update
 * (when protection was on before it: installing a new version kills the running tunnel).
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        val wanted: suspend () -> Boolean =
            when (intent.action) {
                Intent.ACTION_BOOT_COMPLETED -> { { settings.autoStart.first() } }
                Intent.ACTION_MY_PACKAGE_REPLACED -> { { settings.protectionOn.first() } }
                else -> return
            }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (wanted() && android.net.VpnService.prepare(context) == null)
                    context.startForegroundService(
                        Intent(context, BlockAdsVpnService::class.java)
                            .setAction(BlockAdsVpnService.Start)
                    )
            } catch (_: RuntimeException) {
                /* Consent or OEM policy may require opening the app. */
            } finally {
                pending.finish()
            }
        }
    }
}
