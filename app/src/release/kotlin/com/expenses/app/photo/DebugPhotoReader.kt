package com.expenses.app.photo

import android.content.Context

/**
 * Release builds always read photos with [real] (ML Kit). Debug builds can put a made-up reading in its place for checks
 * on an emulator (`src/debug`, 1.0.0 part F, S14).
 */
@Suppress("UNUSED_PARAMETER")
internal fun debugPhotoReader(context: Context, real: PhotoReader): PhotoReader = real
