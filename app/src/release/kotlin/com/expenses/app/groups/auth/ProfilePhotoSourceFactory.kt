package com.expenses.app.groups.auth

import android.content.Context
import okhttp3.OkHttpClient

/** Release builds: the profile picture is only ever downloaded from the address Google gave (v0.3.3, 07). */
@Suppress("UNUSED_PARAMETER")
fun profilePhotoSource(context: Context, client: OkHttpClient): PhotoSource = HttpPhotoSource(client)
