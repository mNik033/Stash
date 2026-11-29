package com.stash.data.cloud.auth

import com.stash.core.auth.model.ServiceToken
import com.stash.core.auth.store.EncryptedTokenStore
import javax.inject.Inject

class EncryptedCloudTokenStore @Inject constructor(
    private val store: EncryptedTokenStore,
) : CloudTokenStore {
    override suspend fun get(key: String) = store.getCloudToken(key)
    override suspend fun save(key: String, token: ServiceToken) = store.saveCloudToken(key, token)
    override suspend fun clear(key: String) = store.clearCloudToken(key)
}
