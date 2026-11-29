package com.stash.data.cloud.provider.gdrive

/** What came back from Google's picker. */
sealed interface GooglePickerResult {
    /** [fileIds] may be empty (the user confirmed without picking anything). */
    data class Picked(val accessToken: String, val fileIds: List<String>) : GooglePickerResult
    data object Cancelled : GooglePickerResult
    data class Failed(val message: String) : GooglePickerResult
}

/**
 * Platform-independent silent token refresh & cache-clear hook for Google Drive.
 * Android extends this in [GoogleAuthorizer] with Play Services picker IntentSender methods.
 */
interface GoogleSilentAuthorizer {
    suspend fun silentToken(accountName: String?, stale: String?): String?
    suspend fun clearToken(token: String)
}
