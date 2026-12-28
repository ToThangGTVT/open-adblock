package com.utc.color.blockads

import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.utc.color.blockads.core.common.ThemeMode
import com.utc.color.blockads.core.common.TunnelState
import com.utc.color.blockads.core.common.TunnelStatus
import com.utc.color.blockads.core.designsystem.AppNavDisplay
import com.utc.color.blockads.core.designsystem.AppShell
import com.utc.color.blockads.core.designsystem.AppTab
import com.utc.color.blockads.core.designsystem.appTabMetadata
import com.utc.color.blockads.core.filter.CatalogSource
import com.utc.color.blockads.feature.apps.AppsMode
import com.utc.color.blockads.feature.apps.AppsScreen
import com.utc.color.blockads.feature.certificate.CertificateScreen
import com.utc.color.blockads.feature.filters.FilterCatalogScreen
import com.utc.color.blockads.feature.filters.FiltersScreen
import com.utc.color.blockads.feature.home.HomeScreen
import com.utc.color.blockads.feature.querylog.AppRequestsScreen
import com.utc.color.blockads.feature.querylog.QueryLogScreen
import com.utc.color.blockads.feature.settings.DpiScreen
import com.utc.color.blockads.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable
import com.utc.color.blockads.core.common.R as L10n

@Serializable
internal enum class Destination(@StringRes val title: Int, val tab: AppTab? = null) : NavKey {
    Home(L10n.string.home, AppTab.Home),
    Log(L10n.string.log, AppTab.Log),
    Filters(L10n.string.filters, AppTab.Filters),
    Firewall(L10n.string.firewall, AppTab.Firewall),
    Settings(L10n.string.settings, AppTab.Settings),
    Apps(L10n.string.apps),
    Certificate(L10n.string.https_filtering),
    HttpsApps(L10n.string.add_apps),
    Catalog(L10n.string.dns_lists),
    BrowserCatalog(L10n.string.browser_filters),
    Dpi(L10n.string.home_dpi_bypass),
}

@Serializable
internal data class AppRequests(val uid: Int?, val label: String) : NavKey

/** These states count as protecting, as on Home's switch; anything else turns the app red. */
internal val TunnelState.protecting
    get() = status in setOf(TunnelStatus.Connected, TunnelStatus.Connecting, TunnelStatus.Reconnecting)

@Composable
internal fun BlockAdsApp(
    model: MainViewModel,
    backStack: NavBackStack<NavKey>,
    theme: ThemeMode,
    tunnel: TunnelState,
    onProtection: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val current = backStack.last()
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    // A second tap during the page transition must not push the same page twice.
    fun open(target: NavKey) {
        if (backStack.last() != target) backStack.add(target)
    }
    fun selectTab(tab: AppTab) {
        val target = Destination.entries.first { it.tab == tab }
        if (backStack.last() == target) return
        // Home stays the root, so back from another tab returns to it.
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (target != Destination.Home) backStack.add(target)
    }
    val tab = backStack.last { (it as? Destination)?.tab != null } as Destination

    AppShell(selectedTab = checkNotNull(tab.tab), onTab = ::selectTab, showBar = current == tab) {
        AppNavDisplay(
            backStack = backStack,
            onBack = back,
            entryProvider = entryProvider {
                entry<AppRequests> { request ->
                    AppRequestsScreen(request.label, model.queries, model.filters, model.settings, model.apps, request.uid, back)
                }
                entry<Destination>(metadata = { it.tab?.let(::appTabMetadata) ?: emptyMap() }) { destination ->
                    val title = stringResource(destination.title)
                    when (destination) {
                        Destination.Home -> {
                            val filter by model.filters.status.collectAsStateWithLifecycle()
                            HomeScreen(
                                tunnel, filter, model.queries, model.settings, model.certificates, onProtection,
                                onCertificate = { open(Destination.Certificate) },
                                onSettings = { selectTab(AppTab.Settings) },
                                onPrivateDns = { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
                                onDpiOptions = { open(Destination.Dpi) },
                            )
                        }
                        Destination.Log -> QueryLogScreen(title, model.queries, model.filters, model.settings, model.apps) { uid, label ->
                            open(AppRequests(uid, label))
                        }
                        Destination.Filters -> FiltersScreen(title, model.filters, model.settings) { browser ->
                            open(if (browser) Destination.BrowserCatalog else Destination.Catalog)
                        }
                        Destination.Catalog -> FilterCatalogScreen(title, model.filters, CatalogSource.Dns, back)
                        Destination.BrowserCatalog -> FilterCatalogScreen(title, model.filters, CatalogSource.Browser, back)
                        Destination.Firewall -> AppsScreen(title, model.apps, model.settings, AppsMode.Firewall, onBack = null)
                        Destination.Apps -> AppsScreen(title, model.apps, model.settings, AppsMode.Policy, back)
                        Destination.HttpsApps -> AppsScreen(title, model.apps, model.settings, AppsMode.Https, back)
                        Destination.Certificate -> CertificateScreen(title, model.certificates, model.settings, model.apps, back) {
                            open(Destination.HttpsApps)
                        }
                        Destination.Settings -> {
                            val version by model.version.collectAsStateWithLifecycle()
                            val error by model.error.collectAsStateWithLifecycle()
                            SettingsScreen(
                                title, theme, model::setTheme, version, error, model.settings, model.filters, model.queries,
                                onApps = { open(Destination.Apps) },
                                onCertificate = { open(Destination.Certificate) },
                                onDpi = { open(Destination.Dpi) },
                            )
                        }
                        Destination.Dpi -> DpiScreen(title, model.settings, back) { if (!tunnel.protecting) onProtection(true) }
                    }
                }
            },
        )
    }
}
