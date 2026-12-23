package com.expenses.app.groups.sync

import com.expenses.app.data.category.Category
import com.expenses.app.groups.api.ApiError
import com.expenses.app.groups.api.ApiJson
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is sent again to a server that does not know the categories of 0.3.3 (OlderServers.kt). */
class OlderServersTest {
    @Test fun theFirstServersNamesAreTheSevenBefore033() {
        // The categories a payment can have; an income category is never sent to a server (1.0.0 part I).
        assertEquals(Category.spending.map { it.name }.toSet() - setOf("MEDICAL", "CARD_BILL"), CATEGORIES_EVERY_SERVER_TAKES)
    }

    @Test fun onlyARefusedCategoryCounts() {
        assertTrue(ApiError(400, "bad_request", "category").refusesCategory())
        assertTrue(ApiError(400, "bad_request", "items[3].category").refusesCategory())
        assertFalse(ApiError(400, "bad_request", "description").refusesCategory())
        assertFalse(ApiError(400, "shares_mismatch", "category").refusesCategory())
        assertFalse(ApiError(409, "bad_request", "category").refusesCategory())
        assertFalse(ApiError(400, "bad_request", null).refusesCategory())
    }

    @Test fun newerCategoriesBecomeOtherEverywhereInTheBody() {
        val body = """{"items":[{"kind":"expense","category":"MEDICAL","description":"Doctor"},""" +
            """{"kind":"expense","category":"FOOD"},{"kind":"settlement","method":"UPI"}],"category":"CARD_BILL"}"""
        val older = ApiJson.parseToJsonElement(olderServerBody(body, ApiJson)!!).jsonObject
        val items = older.getValue("items").jsonArray.map { it.jsonObject }
        assertEquals("OTHER", items[0].getValue("category").jsonPrimitive.content)
        assertEquals("Doctor", items[0].getValue("description").jsonPrimitive.content)
        assertEquals("FOOD", items[1].getValue("category").jsonPrimitive.content)
        assertEquals("UPI", items[2].getValue("method").jsonPrimitive.content)
        assertEquals("OTHER", older.getValue("category").jsonPrimitive.content)
    }

    @Test fun nothingToChangeIsNull() {
        assertNull(olderServerBody("""{"category":"FOOD","description":"MEDICAL"}""", ApiJson))
        assertNull(olderServerBody(null, ApiJson))
        assertNull(olderServerBody("not json", ApiJson))
    }
}
