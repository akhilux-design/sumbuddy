package com.expenses.app.data.category

import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.icons.AppIcon
import com.expenses.parser.Direction
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Categories of the person's own (v0.3.3 group 05): how a choice is kept, names compared and icons found. */
class CustomCategoryModelTest {
    @Test fun aChoiceComesBackFromItsText() {
        listOf(CategoryChoice(Category.FOOD), CategoryChoice(Category.CARD_BILL), CategoryChoice.custom(12)).forEach {
            assertEquals(it, CategoryChoice.decode(it.encode()))
        }
        assertEquals("FOOD", CategoryChoice(Category.FOOD).encode())
        assertEquals("custom:12", CategoryChoice.custom(12).encode())
        assertEquals(Category.OTHER, CategoryChoice.custom(12).category)
        assertTrue(CategoryChoice.custom(12).isCustom)
    }

    @Test fun textItNeverWroteIsNoChoice() {
        // An older build's name that is gone, a broken id or nothing: dropped, never a crash.
        assertNull(CategoryChoice.decode("PETS"))
        assertNull(CategoryChoice.decode("custom:x"))
        assertNull(CategoryChoice.decode(""))
        assertNull(CategoryChoice.decode(null))
    }

    @Test fun anOwnCategoryAlwaysFallsBackToOther() {
        val refused = runCatching { CategoryChoice(Category.FOOD, customId = 3) }.exceptionOrNull()
        assertTrue(refused is IllegalArgumentException)
    }

    @Test fun namesAreComparedWithoutCaseOrSpaces() {
        assertEquals("Card bill", CustomCategoryNames.clean("  Card   bill "))
        assertEquals(CustomCategoryNames.key("Card bill"), CustomCategoryNames.key("cardbill"))
        assertEquals(CustomCategoryNames.key("PETS"), CustomCategoryNames.key(" pets "))
        assertFalse(CustomCategoryNames.key("Pet") == CustomCategoryNames.key("Pets"))
    }

    @Test fun aNameIsNeverCutInsideACharacter() {
        val dog = "\uD83D\uDC15"
        // 23 letters and an emoji (two units): the emoji is left out whole, no lone half of it stays.
        assertEquals("Weekend trips with dogs", CustomCategoryNames.cut("Weekend trips with dogs$dog"))
        // It fits: kept.
        assertEquals("Trips with dogs $dog", CustomCategoryNames.cut("Trips with dogs $dog"))
        // A letter with a combining accent across the limit goes whole too.
        assertEquals("x".repeat(23), CustomCategoryNames.cut("x".repeat(23) + "e\u0301"))
        assertEquals("x".repeat(24), CustomCategoryNames.cut("x".repeat(40)))
        for (typed in listOf("Weekend trips with dogs$dog$dog", "x".repeat(22) + "$dog$dog")) {
            val cut = CustomCategoryNames.cut(typed)
            assertTrue(cut.length <= CustomCategoryNames.MAX_LENGTH)
            assertFalse(cut.last().isHighSurrogate())
        }
    }

    @Test fun iconsAreFoundByKeyAndAnUnknownOneIsOthers() {
        assertEquals(29, CustomCategoryIcons.all.size)
        assertEquals("sparkle", CustomCategoryIcons.defaultKey)
        assertEquals(AppIcon.Heart, CustomCategory(name = "Pets", icon = "heart").appIcon)
        assertEquals(Category.OTHER.icon, CustomCategory(name = "Old", icon = "unicorn").appIcon)
        assertEquals(CustomCategoryIcons.all.size, CustomCategoryIcons.all.map { it.key }.toSet().size)
        // Icons that already mean something in the app are not offered.
        val offered = CustomCategoryIcons.all.map { it.icon }.toSet()
        listOf(AppIcon.Users, AppIcon.User, AppIcon.Split, AppIcon.Repeat, AppIcon.Trash, AppIcon.Alert).forEach {
            assertFalse("$it", it in offered)
        }
    }

    @Test fun fourMoreIconsEndTheGridAndOnlyYourOwnCategoriesUseThem() {
        // Suggestion 10 (v0.3.3 94): pet, gift, fuel and school after the first 25, which keep their places.
        val keys = CustomCategoryIcons.all.map { it.key }
        assertEquals(listOf("pet", "gift", "fuel", "school"), keys.takeLast(4))
        assertEquals("medical", keys[24])
        assertEquals(
            listOf(AppIcon.Pet, AppIcon.Gift, AppIcon.Fuel, AppIcon.School),
            CustomCategoryIcons.all.takeLast(4).map { it.icon },
        )
        listOf("pet" to AppIcon.Pet, "gift" to AppIcon.Gift, "fuel" to AppIcon.Fuel, "school" to AppIcon.School)
            .forEach { (key, icon) ->
                assertTrue(key, CustomCategoryIcons.isKnown(key))
                assertEquals(icon, CustomCategory(name = "Mine", icon = key).appIcon)
            }
        // No built-in category of a payment draws them, so groups, Family and the friends' page never need them. (The
        // income category Gift of 1.0.0 draws the gift, and an income never reaches a group, Family or that page.)
        val builtIn = Category.spending.map { it.icon }.toSet()
        listOf(AppIcon.Pet, AppIcon.Gift, AppIcon.Fuel, AppIcon.School).forEach { assertFalse("$it", it in builtIn) }
        // Each has a spoken name of its own.
        val labels = CustomCategoryIcons.all.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test fun aBuiltInCategoryFromGroupDataKeepsTheOwnCategoryOnlyWhenItIsTheSame() {
        val pets = expense().withChoice(CategoryChoice.custom(7))
        assertSame(pets, pets.withCategory(Category.OTHER))
        val changed = pets.withCategory(Category.FOOD)
        assertEquals(Category.FOOD, changed.category)
        assertNull(changed.customCategoryId)
        assertEquals(CategoryChoice.custom(7), pets.categoryChoice)
        assertEquals(CategoryChoice(Category.FOOD), changed.categoryChoice)
    }

    private fun expense() = Expense(
        amountMinor = 54_000,
        direction = Direction.DEBIT,
        counterparty = "Supertails",
        category = Category.FOOD,
        occurredAt = Instant.parse("2026-11-16T06:30:00Z"),
        source = ExpenseSource.MANUAL,
        status = ExpenseStatus.ADDED,
    )
}
