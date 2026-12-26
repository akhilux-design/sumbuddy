package com.expenses.app

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** THIRD_PARTY_NOTICES.md names what the libraries put into the app under another licence than their own. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ThirdPartyNoticesTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val source = "https://publicsuffix.org/list/public_suffix_list.dat"

    @Test fun thePublicSuffixListOfOkHttpIsNamedWithItsLicenceAndSource() {
        assertTrue("OkHttp no longer brings the list: take it out of the notices", LIST in assets.list("").orEmpty())
        val notices = File("../THIRD_PARTY_NOTICES.md").readText()
        for (part in listOf(LIST, "Mozilla Public License", "https://mozilla.org/MPL/2.0/", source)) {
            assertTrue("$part is not in the notices", part in notices)
        }
        // And in the APK, beside the licences of the fonts and icons.
        val shipped = assets.open("licenses/MPL-PublicSuffixList.txt").bufferedReader().readText()
        for (part in listOf(LIST, "https://mozilla.org/MPL/2.0/", source)) assertTrue("$part is not in the APK's text", part in shipped)
    }

    private companion object {
        const val LIST = "PublicSuffixDatabase.list"
    }
}
