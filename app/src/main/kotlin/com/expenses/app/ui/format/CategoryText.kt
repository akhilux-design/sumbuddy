package com.expenses.app.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.ui.icons.AppIcon

/**
 * The name a screen shows for an expense's category: the person's own category's name ("Pets") when it is in one,
 * else the built-in [category]'s ("Food").
 *
 * @param category the built-in category, Other for one of the person's own.
 * @param custom the person's own category, or null.
 */
@Composable
fun categoryName(category: Category, custom: CustomCategory?): String = custom?.name ?: stringResource(category.label)

/**
 * The 3D icon a screen shows for an expense's category: the person's own category's icon when it is in one, else the
 * built-in [category]'s.
 *
 * @param category the built-in category, Other for one of the person's own.
 * @param custom the person's own category, or null.
 */
fun categoryIcon(category: Category, custom: CustomCategory?): AppIcon = custom?.appIcon ?: category.icon
