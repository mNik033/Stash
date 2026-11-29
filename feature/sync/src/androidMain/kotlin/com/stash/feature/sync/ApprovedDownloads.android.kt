package com.stash.feature.sync

import android.content.Context

internal fun approvedDownloadsTitle(d: ApprovedDownloads, context: Context?): String? {
    if (!d.active) return null
    return context?.resources?.getQuantityString(R.plurals.sync_approved_downloads_title, d.total, d.total)
        ?: approvedDownloadsTitle(d)
}

internal fun approvedDownloadsDetail(d: ApprovedDownloads, context: Context?): String {
    if (context == null) return approvedDownloadsDetail(d)
    val finished = d.done + d.failed
    return if (d.failed > 0) {
        context.resources.getQuantityString(
            R.plurals.sync_approved_downloads_detail_failed,
            d.failed,
            finished,
            d.total,
            d.failed,
        )
    } else {
        context.getString(R.string.sync_approved_downloads_detail_base, finished, d.total)
    }
}

internal fun approvedDownloadsFinishedMessage(d: ApprovedDownloads, context: Context?): String? {
    if (d.active || d.done <= 0) return null
    return context?.resources?.getQuantityString(R.plurals.sync_approved_downloads_finished, d.done, d.done)
        ?: approvedDownloadsFinishedMessage(d)
}
