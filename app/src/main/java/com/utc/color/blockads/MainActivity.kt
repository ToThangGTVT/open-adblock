package com.utc.color.blockads

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.rememberNavBackStack
import com.utc.color.blockads.core.designsystem.AppTheme
import com.utc.color.blockads.core.designsystem.appUsesDarkColors
import com.utc.color.blockads.core.tunnel.BlockAdsTileService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val vpnPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.tunnel.start()
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { prepareVpn() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by viewModel.theme.collectAsStateWithLifecycle()
            val tunnel by viewModel.tunnel.state.collectAsStateWithLifecycle()
            val backStack = rememberNavBackStack(Destination.Home)
            AppTheme(theme, unprotected = !tunnel.protecting) {
                val dark = appUsesDarkColors()
                // Home's hero runs behind the status bar and stays dark in both themes.
                val onHome = backStack.last() == Destination.Home
                LaunchedEffect(dark, onHome) {
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark && !onHome
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                BlockAdsApp(viewModel, backStack, theme, tunnel, ::setProtection)
            }
        }
        if (savedInstanceState == null) handleTileLaunch(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTileLaunch(intent)
    }

    /** The Quick Settings tile hands over here when turning on needs a consent dialog. */
    private fun handleTileLaunch(intent: Intent?) {
        if (intent?.action != BlockAdsTileService.ActionStartProtection) return
        intent.action = Intent.ACTION_MAIN
        if (!viewModel.tunnel.state.value.protecting) setProtection(true)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { viewModel.certificates.refresh() }
    }

    private fun prepareVpn() {
        val consent = viewModel.tunnel.prepare()
        if (consent == null) viewModel.tunnel.start() else vpnPermission.launch(consent)
    }

    private fun setProtection(enabled: Boolean) {
        if (!enabled) {
            viewModel.tunnel.stop()
        } else if (
            Build.VERSION.SDK_INT >= 37 &&
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        ) {
            localNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        } else {
            prepareVpn()
        }
    }
}
