package com.expenses.app.photo

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Take a photo" on Add expense (1.0.0 part F, build/keep/v1.0.0/spec-F.md b4, F3): the app may see the phone's camera
 * apps (Android 11 and later show only apps a manifest lists), and asks for no camera permission: the camera app writes
 * into the one empty file the app hands it. `app/build.gradle.kts` also stops a build whose merged manifest asks for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TakeAPhotoManifestTest {
    private val main = File("src/main/AndroidManifest.xml").readText()

    @Test fun theCameraAppsAreVisible() {
        val queries = Regex("""<queries>.*?</queries>""", RegexOption.DOT_MATCHES_ALL).find(main)?.value.orEmpty()
        assertTrue(queries.contains("""<action android:name="android.media.action.IMAGE_CAPTURE" />"""))
    }

    @Test fun theAppAsksForNoCameraPermission() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        @Suppress("DEPRECATION")
        val requested = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        assertTrue("the merged manifest was read", requested.contains("android.permission.INTERNET"))
        assertFalse(requested.contains("android.permission.CAMERA"))
        assertFalse(main.contains("android.permission.CAMERA"))
    }

    @Test fun theBuildChecksTheMergedManifest() {
        val build = File("build.gradle.kts").readText()
        assertTrue(build.contains("toTransform(SingleArtifact.MERGED_MANIFEST)"))
        assertTrue(build.contains("""android\.permission\.CAMERA"""))
    }
}
