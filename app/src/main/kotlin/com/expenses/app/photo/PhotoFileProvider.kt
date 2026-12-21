package com.expenses.app.photo

import android.content.Context
import androidx.core.content.FileProvider
import com.expenses.app.R
import java.io.File

/**
 * Hands the camera app the one empty file it may write the photo into (`spec-F.md` b4): a `content://` address under
 * the authority `<application id>.photos`, for files in the photo cache only (`res/xml/photo_paths.xml`). Not exported;
 * the camera app gets write access to that one address through the intent. Kept photos are never shared through it.
 * Its own class, so the manifest can hold it beside the export's FileProvider.
 */
class PhotoFileProvider : FileProvider(R.xml.photo_paths) {
    /** The provider's address. */
    companion object {
        /** The authority in the manifest: the application id, so debug and release builds each have their own. */
        fun authority(context: Context): String = "${context.packageName}.photos"

        /** The `content://` address of [file], a file in the photo cache. */
        fun uriOf(context: Context, file: File): String = getUriForFile(context, authority(context), file).toString()
    }
}
