package com.expenses.app.groups.sync

import com.expenses.app.data.category.Category
import com.expenses.app.groups.api.ApiError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The category names every server takes: those of the first server (`0001_init.sql`). A category added later
 * (0.3.3: `MEDICAL`, `CARD_BILL`, `0004_categories.sql`) is refused by a server not yet deployed with it, with
 * `400 bad_request` and the field `category` (or `items[3].category` in an import, docs/server.md 4.7).
 */
val CATEGORIES_EVERY_SERVER_TAKES: Set<String> = setOf(
    Category.FOOD, Category.GROCERIES, Category.TRAVEL, Category.RENT_AND_BILLS, Category.SHOPPING, Category.FUN,
    Category.OTHER,
).mapTo(HashSet()) { it.name }

/** True when the server refused a request for a category it does not know (an older server, see above). */
fun ApiError.refusesCategory(): Boolean =
    status == HTTP_BAD_REQUEST && code == BAD_REQUEST && field?.substringAfterLast('.') == CATEGORY

/**
 * [bodyJson] with every `category` an older server may not know written as `OTHER`, or null when it has none (or no
 * body): the change [com.expenses.app.groups.sync.SyncEngine] sends again after [refusesCategory]. The server then
 * stores Other, and the next pull brings Other to this phone too, until the server is deployed with the new names.
 */
fun olderServerBody(bodyJson: String?, json: Json): String? {
    if (bodyJson == null) return null
    val body = runCatching { json.parseToJsonElement(bodyJson) }.getOrNull() ?: return null
    val older = withOlderCategories(body)
    return if (older == body) null else json.encodeToString(JsonElement.serializer(), older)
}

private fun withOlderCategories(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> JsonObject(
        element.mapValues { (key, value) ->
            val name = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (key == CATEGORY && name != null && name !in CATEGORIES_EVERY_SERVER_TAKES) {
                JsonPrimitive(Category.OTHER.name)
            } else {
                withOlderCategories(value)
            }
        },
    )
    is JsonArray -> JsonArray(element.map(::withOlderCategories))
    else -> element
}

private const val CATEGORY = "category"
private const val BAD_REQUEST = "bad_request"
private const val HTTP_BAD_REQUEST = 400
