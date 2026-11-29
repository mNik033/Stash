package com.stash.data.cloud.upload

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidLocalAudioFiles @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocalAudioFiles {

    override suspend fun size(path: String): Long? = withContext(Dispatchers.IO) {
        try {
            if (isDocument(path)) {
                context.contentResolver.openFileDescriptor(Uri.parse(path), "r")?.use { it.statSize.takeIf { s -> s >= 0 } }
            } else {
                File(path).takeIf { it.isFile }?.length()
            }
        } catch (e: SecurityException) {
            null // the folder grant is gone: as good as no file
        } catch (e: IOException) {
            null
        }
    }

    override fun open(path: String, offset: Long): InputStream {
        val stream: FileInputStream = if (isDocument(path)) {
            val pfd = context.contentResolver.openFileDescriptor(Uri.parse(path), "r")
                ?: throw IOException("file not readable")
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        } else {
            FileInputStream(File(path))
        }
        // A seek, not a read-and-drop: resuming at 300 MB costs nothing.
        if (offset > 0) stream.channel.position(offset)
        return stream
    }

    private fun isDocument(path: String) = path.startsWith("content://")
}
