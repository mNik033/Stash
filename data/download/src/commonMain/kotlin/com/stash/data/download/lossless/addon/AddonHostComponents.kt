package com.stash.data.download.lossless.addon

import com.stash.core.addons.AddonInstallSigner
import com.stash.core.addons.AddonMediaRefusals
import com.stash.core.addons.AddonRateGate
import com.stash.core.addons.AddonTrust
import com.stash.core.addons.DefaultAddonEntry
import com.stash.core.addons.DefaultAddons
import com.stash.core.addons.HttpAddonClient
import com.stash.core.addons.MediaRefusal
import com.stash.data.download.lossless.AggregatorRateLimiter
import com.stash.data.download.lossless.relay.LosslessConfigFetcher
import com.stash.data.download.lossless.relay.RelaySigner
import com.stash.data.download.lossless.tidal.TidalDebugSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RefsMediaRefusals @Inject constructor(
    private val refs: dagger.Lazy<AddonRefs>,
) : AddonMediaRefusals {
    override fun refused(streamUrl: String, why: MediaRefusal) {
        runBlocking { withTimeoutOrNull(WRITE_TIMEOUT_MS) { refs.get().refusedOnTheWire(streamUrl, why) } }
    }

    private companion object {
        const val WRITE_TIMEOUT_MS = 2_000L
    }
}

@Singleton
class RateLimiterAddonGate @Inject constructor(
    private val limiter: AggregatorRateLimiter,
) : AddonRateGate {
    override suspend fun admit(key: String, paced: Boolean): Boolean =
        if (paced) limiter.acquire(key) else !limiter.stateOf(key).isCircuitBroken

    override suspend fun onAnswer(key: String) = limiter.reportSuccess(key)

    override suspend fun onRateLimited(key: String, retryAfterMs: Long?) = limiter.reportRateLimited(key, retryAfterMs)

    override suspend fun onFailure(key: String) = limiter.reportFailure(key)

    override suspend fun reset(key: String) = limiter.reset(key)
}

@Singleton
class SignedConfigDefaultAddons @Inject constructor(
    config: LosslessConfigFetcher,
    debug: TidalDebugSettings,
) : DefaultAddons {
    override val entries: StateFlow<List<DefaultAddonEntry>> =
        combine(config.defaultAddons, config.tidalRelay, debug.state) { list, relay, _ ->
            val override = debug.addonEntry(relay) ?: return@combine list
            listOf(override) + list.filterNot { it.firstParty }
        }.stateIn(CoroutineScope(SupervisorJob() + Dispatchers.IO), SharingStarted.Eagerly, config.defaultAddons.value)
}

@Singleton
class SignedConfigAddonTrust @Inject constructor(
    private val config: LosslessConfigFetcher,
    private val defaults: DefaultAddons,
) : AddonTrust {
    override fun isFirstParty(base: String): Boolean {
        val listed = defaults.entries.value.any { e ->
            e.enabled && e.firstParty && HttpAddonClient.baseOf(e.manifestUrl)?.let { sameBase(it, base) } == true
        }
        if (listed) return true
        val relay = config.tidalRelay.value?.takeIf { !it.userOwned }?.base ?: return false
        return isUnder(base, relay)
    }

    internal companion object {
        fun isUnder(base: String, root: String): Boolean {
            val b = base.toHttpUrlOrNull() ?: return false
            val r = root.toHttpUrlOrNull() ?: return false
            if (b.scheme != r.scheme || b.host != r.host || b.port != r.port) return false
            val rootPath = r.encodedPath.trimEnd('/')
            val path = b.encodedPath.trimEnd('/')
            return path == rootPath || path.startsWith("$rootPath/")
        }

        fun sameBase(a: String, b: String): Boolean {
            val x = a.toHttpUrlOrNull() ?: return false
            val y = b.toHttpUrlOrNull() ?: return false
            return x.scheme == y.scheme && x.host == y.host && x.port == y.port && x.encodedPath == y.encodedPath
        }
    }
}

@Singleton
class RelayAddonSigner @Inject constructor(
    private val signer: RelaySigner,
) : AddonInstallSigner {
    internal var nowMs: () -> Long = System::currentTimeMillis

    override suspend fun sign(builder: Request.Builder, payload: String): Boolean {
        signer.appBuild(builder)
        val signed = signer.sign(builder, payload, nowMs())
        signer.entitle(builder)
        return signed
    }

    override fun adoptServerTime(response: Response): Boolean = signer.adoptServerTime(response, nowMs())
}
