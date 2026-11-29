package com.stash.data.cloud

import com.stash.core.common.Log
import com.stash.core.data.db.dao.CloudDao
import com.stash.core.data.db.dao.CloudFolderWithCount
import com.stash.core.data.db.dao.CloudRemoval
import com.stash.core.data.db.entity.CloudAccountEntity
import com.stash.core.data.db.entity.CloudFolderEntity
import com.stash.core.model.CloudProvider
import com.stash.data.cloud.auth.CloudAuthCoordinator
import com.stash.data.cloud.auth.CloudAuthEvent
import com.stash.data.cloud.auth.CloudTokenManager
import com.stash.data.cloud.provider.CloudEntry
import com.stash.data.cloud.provider.CloudStorageProvider
import com.stash.data.cloud.provider.gdrive.GooglePickStore
import com.stash.data.cloud.scan.CloudScanRunner
import com.stash.data.cloud.scan.CloudScanner
import com.stash.data.cloud.upload.CloudUploads
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Desktop entry point for cloud storage libraries (Dropbox & OneDrive):
 * connects accounts via system browser + local loopback OAuth callback server,
 * browses cloud folders, triggers background coroutine scans, and removes accounts/folders.
 */
@Singleton
class DesktopCloudLibrary @Inject constructor(
    private val config: CloudConfig,
    private val dao: CloudDao,
    private val providers: Map<CloudProvider, @JvmSuppressWildcards CloudStorageProvider>,
    private val coordinator: CloudAuthCoordinator,
    private val tokens: CloudTokenManager,
    private val scheduler: CloudScanRunner,
    private val scanner: CloudScanner,
    private val googlePickStore: GooglePickStore,
    private val uploads: CloudUploads,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var callbackServer: HttpServer? = null

    val enabledProviders: List<CloudProvider> get() = config.enabledProviders
    val isAvailable: Boolean get() = config.anyEnabled

    val accounts: Flow<List<CloudAccount>> = dao.observeAccounts().map { rows ->
        rows.mapNotNull { it.toAccount() }.filter { config.isEnabled(it.provider) }
    }

    val folders: Flow<List<CloudFolderWithCount>> = dao.observeFolders()
    val signInChanges: Flow<Long> get() = tokens.changes
    val authEvents: SharedFlow<CloudAuthEvent> get() = coordinator.events

    /** Opens [provider]'s PKCE sign-in page in the desktop browser and awaits the loopback callback. */
    fun connect(provider: CloudProvider) {
        check(config.isEnabled(provider)) { "${provider.displayName} isn't available in this build" }
        startLoopbackListener()
        val authUrl = coordinator.begin(provider)
        scope.launch {
            runCatching {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI(authUrl))
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to open browser for ${provider.id}: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun startLoopbackListener() {
        stopLoopbackListener()
        runCatching {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", LOOPBACK_PORT), 0)
            server.createContext("/oauth/") { exchange ->
                val fullUri = "http://127.0.0.1:$LOOPBACK_PORT${exchange.requestURI}"
                val html = """
                    <!DOCTYPE html>
                    <html><body style="font-family:sans-serif;background:#0e0e12;color:#f4f4f6;text-align:center;padding:48px;">
                    <h2>Signed in to Stash</h2>
                    <p>You can close this tab and return to Stash.</p>
                    </body></html>
                """.trimIndent().toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, html.size.toLong())
                exchange.responseBody.use { it.write(html) }
                coordinator.handleRedirect(fullUri)
                scope.launch { stopLoopbackListener() }
            }
            server.start()
            callbackServer = server
        }.onFailure { e ->
            Log.w(TAG, "Loopback OAuth server failed to bind port $LOOPBACK_PORT: ${e.javaClass.simpleName}")
        }
    }

    private fun stopLoopbackListener() {
        callbackServer?.let { runCatching { it.stop(1) } }
        callbackServer = null
    }

    suspend fun isSignedIn(account: CloudAccount): Boolean = tokens.hasToken(account.provider, account.id)

    suspend fun disconnectImpact(accountId: Long): Pair<Int, Int> {
        val total = dao.countItems(accountId)
        val downloaded = dao.countDownloadedItems(accountId)
        return (total - downloaded) to downloaded
    }

    suspend fun disconnect(accountId: Long): CloudRemoval {
        val account = dao.getAccount(accountId) ?: return CloudRemoval(0, 0)
        scheduler.cancelRunning()
        val folderIds = dao.getFolders(accountId).map { it.id }
        val kind = CloudProvider.fromId(account.provider)
        val removeWork: suspend () -> CloudRemoval = {
            withFolderLocks(folderIds) {
                kind?.let { tokens.forget(it, accountId) }
                for (id in folderIds) googlePickStore.clear(id)
                dao.removeAccount(accountId)
            }
        }
        val removal = if (kind == CloudProvider.GOOGLE_DRIVE) {
            uploads.removingAccount(accountId, removeWork)
        } else {
            removeWork()
        }
        resumeScans()
        return removal
    }

    suspend fun browse(accountId: Long, folderId: String?): List<CloudEntry> {
        val account = dao.getAccount(accountId) ?: return emptyList()
        val provider = providers[CloudProvider.fromId(account.provider)] ?: return emptyList()
        return provider.browse(accountId, folderId)
            .sortedWith(compareBy<CloudEntry> { !it.isFolder }.thenBy { it.name.lowercase() })
    }

    suspend fun addFolder(accountId: Long, folder: CloudEntry): Boolean {
        val existing = dao.getFolders(accountId)
        if (existing.any { overlaps(it.path, folder.path) }) return false
        val id = dao.insertFolder(
            CloudFolderEntity(
                accountId = accountId,
                itemId = folder.id,
                name = folder.name.ifEmpty { "My files" },
                path = folder.path,
                addedAt = System.currentTimeMillis(),
            ),
        )
        if (id <= 0) return false
        scheduler.scanNow(id)
        scheduler.ensurePeriodic()
        return true
    }

    suspend fun removeFolder(folderId: Long): CloudRemoval {
        scheduler.cancelRunning()
        val removal = scanner.withFolderLock(folderId) {
            googlePickStore.clear(folderId)
            dao.removeFolder(folderId)
        }
        resumeScans()
        return removal
    }

    suspend fun rescanAll() = scheduler.scanNow(null, full = true)

    private suspend fun resumeScans() {
        if (dao.getAllFolders().isEmpty()) return
        scheduler.scanNow(null)
        scheduler.ensurePeriodic()
    }

    private suspend fun <T> withFolderLocks(folderIds: List<Long>, block: suspend () -> T): T =
        if (folderIds.isEmpty()) block()
        else scanner.withFolderLock(folderIds.first()) { withFolderLocks(folderIds.drop(1), block) }

    private fun CloudAccountEntity.toAccount(): CloudAccount? =
        CloudProvider.fromId(provider)?.let { CloudAccount(id, it, displayName, email, connectedAt) }

    companion object {
        const val LOOPBACK_PORT = 48291
        const val ONEDRIVE_LOOPBACK_REDIRECT = "http://127.0.0.1:$LOOPBACK_PORT/oauth/onedrive"
        private const val TAG = "DesktopCloudLibrary"

        internal fun overlaps(a: String, b: String): Boolean {
            val x = a.trimEnd('/').lowercase()
            val y = b.trimEnd('/').lowercase()
            return x == y || y.startsWith("$x/") || x.startsWith("$y/") || x.isEmpty() || y.isEmpty()
        }
    }
}
