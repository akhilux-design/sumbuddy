package com.expenses.app.ui.nav

import com.expenses.app.lend.LoanDirection
import java.io.File
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a route may carry (W6 review, build/keep/v1.0.0/questions.md BW6-2). Navigation finds the class of an enum
 * argument with `Class.forName` on its name when the graph is built; R8 renames app enums in a release build, so one
 * enum in any route stops the release app on start, while debug builds and tests never notice. Routes pass such values
 * as their name in a String, as `Statistics.scope` and `Lent.sideName` do.
 */
class RouteArgumentsTest {
    /** Every route declared in Routes.kt, as `ScreenTransitionsTest` reads them. */
    private val routes: List<Class<*>> = Regex("""@Serializable\s+data (?:object|class) (\w+)""")
        .findAll(File("src/main/kotlin/com/expenses/app/ui/nav/Routes.kt").readText())
        .map { Class.forName("com.expenses.app.ui.nav.${it.groupValues[1]}") }
        .toList()

    @Test fun noRouteHasAnEnumArgument() {
        assertTrue("routes found", routes.size > 50)
        val withEnums = routes.filter { route -> hasEnum(serializer(route).descriptor) }.map { it.simpleName }
        assertEquals("routes with an enum argument (pass its name as a String)", emptyList<String>(), withEnums)
    }

    @Test fun theLendingRoutesCarryTheSideByName() {
        assertEquals(LoanDirection.BORROWED, Lent(LoanDirection.BORROWED).side)
        assertEquals("BORROWED", Lent(LoanDirection.BORROWED).sideName)
        assertEquals(LoanDirection.LENT, Lent().side)
        assertEquals(LoanDirection.BORROWED, LentPerson(4, LoanDirection.BORROWED).side)
        assertEquals(LoanDirection.LENT, LentPerson(4).side)
        assertEquals(AddLoan(null, "BORROWED"), AddLoan(side = LoanDirection.BORROWED))
        assertEquals(LoanDirection.LENT, AddLoan(4).side)
        // A name it does not know opens on Lent.
        assertEquals(LoanDirection.LENT, Lent("SIDEWAYS").side)
    }

    private fun hasEnum(descriptor: SerialDescriptor): Boolean =
        descriptor.kind == SerialKind.ENUM || descriptor.elementDescriptors.any { it != descriptor && hasEnum(it) }
}
