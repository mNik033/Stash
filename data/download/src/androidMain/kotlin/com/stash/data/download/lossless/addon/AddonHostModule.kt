package com.stash.data.download.lossless.addon

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import com.stash.core.addons.AddonCatalog
import com.stash.core.addons.AddonHostOptions
import com.stash.core.addons.AddonInstallSigner
import com.stash.core.addons.AddonManifestStore
import com.stash.core.addons.AddonMediaRefusals
import com.stash.core.addons.AddonRateGate
import com.stash.core.addons.AddonSwitches
import com.stash.core.addons.AddonTrust
import com.stash.core.addons.DefaultAddons
import com.stash.core.addons.UserAddons
import com.stash.data.download.lossless.PlayOrderSwitches
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Binds `:core:addons`' host ports and registry inputs to the app's existing pieces, so the add-on
 * client paces, pauses and signs exactly as the lossless sources already do, and the registry
 * reads the signed config's defaults and the user's own add-ons.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AddonHostModule {
    @Binds @Singleton
    abstract fun bindRateGate(impl: RateLimiterAddonGate): AddonRateGate

    @Binds @Singleton
    abstract fun bindTrust(impl: SignedConfigAddonTrust): AddonTrust

    @Binds @Singleton
    abstract fun bindSigner(impl: RelayAddonSigner): AddonInstallSigner

    @Binds @Singleton
    abstract fun bindDefaultAddons(impl: SignedConfigDefaultAddons): DefaultAddons

    @Binds @Singleton
    abstract fun bindUserAddons(impl: EncryptedUserAddons): UserAddons

    @Binds @Singleton
    abstract fun bindManifestStore(impl: DataStoreAddonManifestStore): AddonManifestStore

    @Binds @Singleton
    abstract fun bindHostOptions(impl: BuildAddonHostOptions): AddonHostOptions

    /** The official list and the blocklist: the signed index (add-ons plan phase 4 §1.6). */
    @Binds @Singleton
    abstract fun bindCatalog(impl: SignedIndexAddonCatalog): AddonCatalog

    /** The switches of Settings › Add-ons for the add-ons Stash turns on by default (phase 4 §2.9). */
    @Binds @Singleton
    abstract fun bindSwitches(impl: PlayOrderSwitches): AddonSwitches

    @Binds @Singleton
    abstract fun bindMediaRefusals(impl: RefsMediaRefusals): AddonMediaRefusals
}

/**
 * SPEC.md 1.1's development exception (`http:` and `https:` on 127.0.0.1, localhost, [::1]) on
 * debuggable builds only: an add-on under `wrangler dev` on the PC, reached over `adb reverse`.
 * Release: https only, and the base rules for add-ons the user added. And the User-Agent.
 */
@Singleton
class BuildAddonHostOptions @Inject constructor(
    @ApplicationContext context: Context,
) : AddonHostOptions {
    override val allowLocalHttp: Boolean = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** `Stash/<versionName>` (add-ons plan phase 4 §2.3), read once from the package. */
    override val userAgent: String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() && it.all { c -> c in '!'..'~' } }
        ?.let { "${AddonHostOptions.DEFAULT_USER_AGENT}/$it" } ?: AddonHostOptions.DEFAULT_USER_AGENT

    override val appBuildCode: Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(0L)
}
