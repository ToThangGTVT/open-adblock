package com.utc.color.blockads.core.filter

import com.utc.color.blockads.core.common.userMessage
import com.utc.color.blockads.core.common.R as L10n
import android.app.ActivityManager
import android.content.Context
import com.utc.color.blockads.core.common.*
import com.utc.color.blockads.core.data.SettingsRepository
import com.utc.color.blockads.core.enginebridge.EngineBridge
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Where a catalog comes from; its lists are added as DNS or browser lists. */
enum class CatalogSource(val url: String, val cache: String, val browser: Boolean) {
    /** AdGuard Home's blocklist registry. */
    Dns("https://adguardteam.github.io/HostlistsRegistry/assets/filters.json", "catalog.json", false),
    /** The AdGuard browser extension's filters, in the uBlock Origin syntax the engine reads. */
    Browser(
        "https://filters.adtidy.org/extension/ublock/filters.json",
        "catalog-browser.json",
        true,
    ),
}

/** One list of a catalog; [group] is the catalog's groupId. */
data class CatalogEntry(
    val group: Int,
    val name: String,
    val url: String,
    val recommended: Boolean = false,
    val languages: List<String> = emptyList(),
)

class FilterRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val engine: EngineBridge,
) {
    private val directory = File(context.filesDir, "filters").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val compileLock = Mutex()
    private val downloadLock = Mutex()
    private val resourceLock = Mutex()
    private val ready = CompletableDeferred<Unit>()
    private val dnsReady = CompletableDeferred<Unit>()
    private var compiledSignature: String? = null

    /**
     * Total size of the lists in use. The engine reads them from disk, so the heap does not limit
     * it, but the compiled rules stay in memory: 94 MB of lists peak at about 330 MB.
     */
    private val maxListBytes: Long by lazy {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        (memory.totalMem / 64).coerceIn(32 * MB, 128 * MB)
    }
    val lists = settings.filterLists
    private val _status = MutableStateFlow(FilterStatus())
    val status = _status.asStateFlow()

    init {
        scope.launch {
            combine(settings.filterLists, settings.customRules) { lists, custom ->
                    lists.map { Triple(it.id, it.enabled, it.updatedAt) } to custom
                }
                .distinctUntilChanged()
                .collectLatest {
                    var error = tryReload()
                    ready.complete(Unit)
                    // Nothing else reloads until a list changes, so a passing failure (memory
                    // pressure, I/O) would otherwise leave the app at 0 rules.
                    for (wait in RetryDelays) {
                        if (error == null || !error.isTransient()) break
                        delay(wait)
                        error = tryReload()
                    }
                }
        }
        scope.launch {
            settings.dns.collect { value ->
                applyDns(value)
                if (!dnsReady.isCompleted) dnsReady.complete(Unit)
            }
        }
        scope.launch {
            // Default lists, and presets added by an update, download on first start.
            lists.first().filter { it.enabled && it.updatedAt == 0L }.forEach { download(it.id) }
        }
        scope.launch {
            resourceLock.withLock { runCatching { installResources() } }
            if (ResourceUrls.keys.any { !resource(it).exists() }) updateResources()
        }
    }

    // Scriptlet (`##+js`) and `$redirect` resources for HTTPS filtering: AdGuard Scriptlets
    // (GPL-3.0), downloaded at runtime like the filter lists and never bundled in the APK.
    private fun resource(name: String) = File(directory, "resources-$name.json")

    private fun resourceTag(name: String) = File(directory, "resources-$name.etag")

    private fun installResources(override: Map<String, String> = emptyMap()) {
        val text = { name: String ->
            override[name] ?: resource(name).takeIf { it.exists() }?.readText().orEmpty()
        }
        val result = JSONObject(engine.setResources(text("scriptlets"), text("redirects")))
        check(!result.has("error")) { result.getString("error") }
    }

    private data class Fetched(val content: String, val etag: String?)

    /** Null when the copy on disk is still current (HTTP 304). */
    private fun fetchResource(name: String, url: String): Fetched? {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = false
        if (resource(name).exists() && resourceTag(name).exists()) {
            connection.setRequestProperty("If-None-Match", resourceTag(name).readText())
        }
        return try {
            if (connection.responseCode == 304 && resource(name).exists()) return null
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            Fetched(
                connection.inputStream.use {
                    readLimited(it, 4 * 1024 * 1024, context.getString(L10n.string.resources_too_large))
                },
                connection.getHeaderField("ETag"),
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Downloads changed resources, installs them, and only then replaces the copies on disk. */
    suspend fun updateResources(): Boolean =
        detached {
            resourceLock.withLock {
                runCatching {
                        val fetched =
                            ResourceUrls.mapNotNull { (name, url) ->
                                fetchResource(name, url)?.let { name to it }
                            }
                        if (fetched.isEmpty()) return@runCatching
                        val contents = fetched.associate { it.first to it.second.content }
                        runCatching { installResources(contents) }
                            .onFailure {
                                // Keep the copies on disk active; the download is discarded.
                                runCatching { installResources() }
                                throw it
                            }
                        fetched.forEach { (name, update) ->
                            val temporary = File(directory, "resources-$name.tmp")
                            temporary.writeText(update.content)
                            check(temporary.renameTo(resource(name))) {
                                context.getString(L10n.string.resources_save_failed)
                            }
                            update.etag?.let { resourceTag(name).writeText(it) }
                                ?: resourceTag(name).delete()
                        }
                    }
                    .isSuccess
            }
        }

    private fun applyDns(value: DnsSettings) {
        val preset = value.upstream
        val custom =
            if (preset == DnsUpstream.Custom)
                parseDnsEndpoint(value.customUrl, value.customBootstrap)
            else null
        val config =
            JSONObject()
                .put("protocol", custom?.protocol ?: preset.protocol)
                .put("ip", custom?.bootstrap ?: preset.ip)
                .put("serverName", custom?.host ?: preset.serverName)
                .put("path", custom?.path ?: "/dns-query")
                .put("port", custom?.port ?: 0)
                .put("logging", value.logging)
                .put(
                    "blockMode",
                    if (value.blockResponse == BlockResponse.Zero) "zero" else "nxdomain",
                )
        check(engine.configureDns(config.toString())) { "DNS configuration rejected" }
    }

    suspend fun refreshDns() {
        applyDns(settings.dns.first())
    }

    suspend fun awaitReady() {
        ready.await()
        dnsReady.await()
    }

    /**
     * Called each time protection turns on, however it was started (app, Quick Settings tile,
     * boot, app update): retries a compile that failed when the process started, and fetches
     * enabled lists that have no copy on disk yet so the tunnel never runs without rules.
     */
    suspend fun ensureLoaded() {
        awaitReady()
        tryReload()
        val missing = lists.first().filter { it.enabled && !file(it.id).exists() }
        if (missing.isNotEmpty())
            scope.launch { missing.forEach { list -> if (list.id !in status.value.downloading) download(list.id) } }
    }

    /**
     * Downloads outlive the screen that started them: leaving a screen cancels its scope, and a
     * multi-megabyte browser list cancelled midway left no file and no error.
     */
    private suspend fun <T> detached(block: suspend CoroutineScope.() -> T): T =
        scope.async(block = block).await()

    private fun file(id: String) = File(directory, "$id.txt")

    /** Reloads and reports a failure in [status]; returns the failure, or null on success. */
    private suspend fun tryReload(): Throwable? =
        try {
            reload()
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) { // Includes OutOfMemoryError: large lists on a small heap.
            _status.update {
                it.copy(
                    loading = false,
                    error = error.userMessage(context.resources) ?: context.getString(L10n.string.filters_load_failed),
                )
            }
            error
        }

    /** Failed `require`/`check` (e.g. invalid custom rules) fail again unchanged. */
    private fun Throwable.isTransient() =
        this !is IllegalArgumentException && this !is IllegalStateException

    /** Hashes from disk in small chunks, so an unchanged set is never read into memory. */
    private fun signature(dns: List<File>, browser: List<File>, custom: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        listOf(dns, browser).forEach { files ->
            files.forEach { path ->
                path.inputStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                    }
                }
                digest.update('\n'.code.toByte())
            }
            digest.update(0)
        }
        digest.update(custom.toByteArray())
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun reload() = compileLock.withLock {
        _status.update { it.copy(loading = true, error = null) }
        val downloaded = lists.first().filter { it.enabled && file(it.id).exists() }
        // Lists grow upstream, so an update alone can pass the limit. Leave out only what does not
        // fit: refusing the whole set left the app at 0 rules.
        val active = fitting(downloaded, maxListBytes) { file(it.id).length() }
        val skipped = (downloaded - active.toSet()).joinToString { it.name }
        val warning = skipped.ifEmpty { null }?.let { 
            context.getString(L10n.string.filters_skipped_too_large, (maxListBytes / MB).toInt(), it)
        }
        fun files(browser: Boolean) = active.filter { it.browser == browser }.map { file(it.id) }
        val dns = files(browser = false)
        val browser = files(browser = true)
        val custom = settings.customRules.first()
        val signature = signature(dns, browser, custom)
        if (signature == compiledSignature) {
            _status.update { it.copy(loading = false, error = warning) }
            return@withLock
        }
        val result = engine.replaceRuleFiles(dns, browser, custom)
        check(result.optBoolean("applied")) {
            context.getString(L10n.string.custom_rules_compile_invalid, result.optJSONArray("errors"))
        }
        compiledSignature = signature
        _status.update {
            it.copy(
                loading = false,
                loaded = result.getInt("loaded"),
                ignored = result.getInt("ignored"),
                error = warning,
            )
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        settings.editLists {
            it.map { list -> if (list.id == id) list.copy(enabled = enabled) else list }
        }
        if (enabled && !file(id).exists()) download(id)
    }

    /**
     * Fetched at runtime and cached for 4 days (the registry's expiry), never bundled: AdGuard
     * Home's registry is GPL-3.0 and each list keeps its own license.
     */
    suspend fun catalog(source: CatalogSource): List<CatalogEntry> =
        withContext(Dispatchers.IO) {
            val cache = File(directory, source.cache)
            val fresh = System.currentTimeMillis() - cache.lastModified() < 4 * 24 * 3600 * 1000L
            val text =
                if (cache.exists() && fresh) cache.readText()
                else
                    runCatching { fetchCatalog(source.url) }
                        .onSuccess { cache.writeText(it) }
                        .getOrElse { if (cache.exists()) cache.readText() else throw it }
            val json = JSONObject(text)
            val tags = json.optJSONArray("tags")
            val recommended =
                (0 until (tags?.length() ?: 0))
                    .map { tags!!.getJSONObject(it) }
                    .firstOrNull { it.optString("keyword") == "recommended" }
                    ?.optInt("tagId")
            val filters = json.getJSONArray("filters")
            (0 until filters.length())
                .map { filters.getJSONObject(it) }
                .filter { !it.optBoolean("deprecated") }
                .sortedWith(
                    compareBy({ it.optInt("groupId") }, { it.optInt("displayNumber") })
                )
                .mapNotNull { item ->
                    val url =
                        (if (source.browser) Mirrored[item.optInt("filterId")] else null)
                            ?: item.optString("downloadUrl")
                    if (!url.startsWith("https://")) return@mapNotNull null
                    val tagIds = item.optJSONArray("tags")
                    val languages = item.optJSONArray("languages")
                    CatalogEntry(
                        item.optInt("groupId"),
                        item.getString("name").take(200),
                        url,
                        recommended != null &&
                            (0 until (tagIds?.length() ?: 0)).any {
                                tagIds!!.optInt(it) == recommended
                            },
                        (0 until (languages?.length() ?: 0)).map { languages!!.getString(it) },
                    )
                }
        }

    private fun fetchCatalog(url: String): String {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = false
        return try {
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.use { readLimited(it, 2 * 1024 * 1024, context.getString(L10n.string.list_too_large)) }
        } finally {
            connection.disconnect()
        }
    }

    /** Streams a download to [target], so a large list never sits in memory. */
    private fun save(input: java.io.InputStream, target: File, limit: Long, message: String) {
        target.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            var size = 0L
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                size += read
                check(size <= limit) { message }
                output.write(buffer, 0, read)
            }
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int, message: String): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            check(output.size() + read <= limit) { message }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    suspend fun remove(id: String) =
        downloadLock.withLock { if (settings.removeList(id)) file(id).delete() }

    suspend fun addUrl(url: String, name: String? = null, browser: Boolean = false) {
        val uri = URI(url.trim())
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null) {
            context.getString(L10n.string.https_url_invalid)
        }
        val normalized = uri.toASCIIString()
        require(normalized.length <= 4096) { context.getString(L10n.string.url_too_long) }
        val existing = lists.first()
        existing.firstOrNull { it.url == normalized && it.browser != browser }?.let {
            throw IllegalArgumentException(
                if (it.browser) context.getString(L10n.string.browser_filter_exists) else context.getString(L10n.string.dns_filter_exists)
            )
        }
        require(existing.any { it.url == normalized } || existing.size < 30) {
            context.getString(L10n.string.filter_list_limit)
        }
        val id =
            MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray()).joinToString("") {
                "%02x".format(it)
            }
        settings.editLists { all ->
            if (all.any { it.url == normalized }) all
            else
                all +
                    FilterList(id, name ?: uri.host, normalized, enabled = true, browser = browser)
        }
        download(id)
    }

    /** Every enabled list, then the scriptlet resources. */
    suspend fun updateAll() = detached {
        lists.first().filter { it.enabled }.forEach { download(it.id) }
        updateResources()
    }

    /** Returns whether the list was downloaded (or is unchanged) and applied. */
    suspend fun download(id: String): Boolean =
        detached {
            // Marked while queued too, so the row shows it is loading until its turn ends.
            _status.update { it.copy(downloading = it.downloading + id) }
            try { downloadLock.withLock {
                val list = lists.first().first { it.id == id }
                _status.update { it.copy(loading = true, error = null) }
                val result = runCatching {
                    val connection = URI(list.url).toURL().openConnection() as HttpURLConnection
                    connection.connectTimeout = 15000
                    connection.readTimeout = 15000
                    connection.instanceFollowRedirects = false
                    if (file(id).exists()) {
                        list.etag?.let { connection.setRequestProperty("If-None-Match", it) }
                        list.lastModified?.let {
                            connection.setRequestProperty("If-Modified-Since", it)
                        }
                    }
                    var etag: String? = null
                    var modified: String? = null
                    val temporary = File(directory, "$id.tmp")
                    try {
                        if (connection.responseCode == 304 && file(id).exists()) {
                            settings.editLists { all ->
                                all.map {
                                    if (it.id == id)
                                        it.copy(
                                            updatedAt = System.currentTimeMillis(),
                                            error = null,
                                        )
                                    else it
                                }
                            }
                            return@runCatching
                        }
                        check(connection.responseCode == 200) {
                            "HTTP ${connection.responseCode}"
                        }
                        etag = connection.getHeaderField("ETag")
                        modified = connection.getHeaderField("Last-Modified")
                        connection.inputStream.use {
                            save(it, temporary, MaxDownloadBytes, context.getString(L10n.string.filter_download_too_large))
                        }
                    } finally {
                        connection.disconnect()
                    }
                    val compiled =
                        listOf(temporary).let {
                            if (list.browser) engine.replaceRuleFiles(emptyList(), it, "", apply = false)
                            else engine.replaceRuleFiles(it, emptyList(), "", apply = false)
                        }
                    check(compiled.getInt("loaded") > 0) { context.getString(L10n.string.filter_rules_unsupported) }
                    check(temporary.renameTo(file(id))) { context.getString(L10n.string.filter_save_failed) }
                    settings.editLists { all ->
                        all.map {
                            if (it.id == id)
                                it.copy(
                                    updatedAt = System.currentTimeMillis(),
                                    ruleCount = compiled.getInt("loaded"),
                                    error = null,
                                    etag = etag,
                                    lastModified = modified,
                                )
                            else it
                        }
                    }
                }
                    .onFailure { error ->
                        settings.editLists { all ->
                            all.map {
                                if (it.id == id) it.copy(error = error.userMessage(context.resources) ?: context.getString(L10n.string.download_failed))
                                else it
                            }
                        }
                        _status.update {
                            it.copy(
                                loading = false,
                                error = error.userMessage(context.resources) ?: context.getString(L10n.string.filter_download_failed),
                            )
                        }
                    }
                tryReload() == null && result.isSuccess
            } } finally {
                File(directory, "$id.tmp").delete() // Left behind only by a failed download.
                _status.update { it.copy(downloading = it.downloading - id) }
            }
        }

    suspend fun importConfiguration(text: String) {
        val custom = JSONObject(text).optString("custom_rules", "")
        val validation =
            JSONObject(engine.replaceRules("", "", custom, apply = false)).getJSONArray("errors")
        require(validation.length() == 0) { context.getString(L10n.string.custom_rules_invalid, validation) }
        settings.importConfiguration(text)
        reload()
        scope.launch {
            lists.first().filter { it.enabled && !file(it.id).exists() }.forEach { download(it.id) }
        }
    }

    suspend fun saveCustom(text: String) {
        require(text.length <= 1024 * 1024) { context.getString(L10n.string.custom_rules_too_large) }
        val validation =
            JSONObject(engine.replaceRules("", "", text, apply = false)).getJSONArray("errors")
        require(validation.length() == 0) {
            (0 until validation.length()).joinToString("\n") { index ->
                validation.getJSONObject(index).let {
                    context.getString(L10n.string.custom_rule_line_error, it.getInt("line"), it.getString("message"))
                }
            }
        }
        settings.setCustomRules(text)
        reload()
    }

    private companion object {
        const val MB = 1024L * 1024
        const val MaxDownloadBytes = 50 * MB

        /** Waits (ms) between attempts after a transient load failure. */
        val RetryDelays = listOf(2_000L, 10_000L, 30_000L)

        /**
         * Browser catalog entries that are a preset under another URL: toggling one switches the
         * preset instead of adding a second copy.
         */
        val Mirrored =
            mapOf(
                101 to "https://easylist.to/easylist/easylist.txt",
                118 to "https://easylist.to/easylist/easyprivacy.txt",
                214 to "https://raw.githubusercontent.com/abpvn/abpvn/master/filter/abpvn.txt",
            )
        // Major version pinned: same JSON formats, fixes arrive without an app update.
        val ResourceUrls =
            mapOf(
                "scriptlets" to
                    "https://cdn.jsdelivr.net/npm/@adguard/scriptlets@2/dist/scriptlets.corelibs.json",
                "redirects" to
                    "https://cdn.jsdelivr.net/npm/@adguard/scriptlets@2/dist/redirects.json",
            )
    }
}

/** The [items] that fit into [limit] together, in their order. The largest are left out first. */
internal fun <T> fitting(items: List<T>, limit: Long, size: (T) -> Long): List<T> {
    var used = 0L
    val kept = items.indices.sortedBy { size(items[it]) }.takeWhile { used += size(items[it]); used <= limit }.toSet()
    return items.filterIndexed { index, _ -> index in kept }
}
