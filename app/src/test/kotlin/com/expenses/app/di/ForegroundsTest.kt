package com.expenses.app.di

import android.app.Activity
import com.expenses.app.ExpensesApplication
import com.expenses.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController

/**
 * `AppContainer.foregrounds` (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R31): one more each time the app starts or
 * comes back to the front, so a draft of yesterday ends then. Turning the phone makes the activity anew and is no return:
 * nothing may change under the person's eyes, also after midnight.
 */
@RunWith(RobolectricTestRunner::class)
class ForegroundsTest {
    private val count: Int get() = (RuntimeEnvironment.getApplication() as ExpensesApplication).container.foregrounds.value

    private fun ActivityController<out Activity>.leaves() = pause().stop()

    private fun ActivityController<out Activity>.comesBack() = restart().start().resume()

    @Test fun aStartAndAReturnCountAndATurnOfThePhoneDoesNot() {
        val before = count
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        assertEquals("the start", before + 1, count)

        activity.leaves()
        activity.comesBack()
        assertEquals("the return", before + 2, count)

        activity.recreate()
        assertEquals("the turn of the phone", before + 2, count)

        activity.leaves()
        activity.comesBack()
        assertEquals("the return after it", before + 3, count)
        activity.leaves().destroy()
    }
}
