package com.stash.data.download.lossless.addon

import com.stash.core.addons.AddonCatalog
import com.stash.core.addons.AddonHostOptions
import com.stash.core.addons.AddonTrust
import com.stash.core.addons.BlockReason
import com.stash.core.addons.DefaultAddons
import com.stash.core.addons.HttpAddonClient
import com.stash.core.addons.OfficialEntry
import com.stash.core.addons.Trust
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SignedIndexAddonCatalog internal constructor(
    private val fetcher: AddonIndexFetcher,
    private val defaults: DefaultAddons,
    private val trust: AddonTrust,
    /** This app's build (versionCode): an entry with a higher `min_build` is not offered. */
    private val build: Long,
) : AddonCatalog {
    @Inject constructor(
        fetcher: AddonIndexFetcher,
        defaults: DefaultAddons,
        trust: AddonTrust,
        hostOptions: AddonHostOptions,
    ) : this(fetcher, defaults, trust, hostOptions.appBuildCode)

    override fun trustOf(base: String, id: String?): Trust {
        if (trust.isFirstParty(base)) return Trust.FIRST_PARTY
        if (isDefault(base)) return Trust.OFFICIAL
        val index = fetcher.index.value ?: return Trust.UNOFFICIAL
        if (blockIn(index, base, id) != null) return Trust.BLOCKED
        val listed = index.addons.any { e ->
            e.manifest != null && e.offeredTo(build) &&
                HttpAddonClient.baseOf(e.manifest)?.let { SignedConfigAddonTrust.sameBase(it, base) } == true
        }
        return if (listed) Trust.OFFICIAL else Trust.UNOFFICIAL
    }

    override fun blockReason(base: String, id: String?): BlockReason? {
        if (trust.isFirstParty(base) || isDefault(base)) return null
        return fetcher.index.value?.let { blockIn(it, base, id) }?.reason
    }

    private fun isDefault(base: String): Boolean = defaults.entries.value.any { e ->
        e.enabled && HttpAddonClient.baseOf(e.manifestUrl)?.let { SignedConfigAddonTrust.sameBase(it, base) } == true
    }

    private fun blockIn(index: AddonIndex, base: String, id: String?): AddonIndex.Block? {
        val origin = AddonIndex.originOf(base) ?: return null
        return index.blockOf(origin, id)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val official: StateFlow<List<OfficialEntry>> = fetcher.index
        .map { index -> index?.addons.orEmpty().filter { !it.isDefault && it.offeredTo(build) }.map(::entry) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun described(id: String): OfficialEntry? = fetcher.index.value?.addons?.firstOrNull { it.id == id }?.let(::entry)

    private fun entry(e: AddonIndex.Entry) = OfficialEntry(e.id, e.name, e.summary, e.icon, e.manifest)

    override val changes: Flow<Any?> = fetcher.index

    override suspend fun awaitLoaded() = fetcher.loadCached()
}
