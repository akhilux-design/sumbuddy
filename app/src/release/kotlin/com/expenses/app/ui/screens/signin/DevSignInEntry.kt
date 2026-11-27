package com.expenses.app.ui.screens.signin

import androidx.compose.runtime.Composable

/** Release builds have no development sign-in: nothing is drawn. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DevSignInEntry(onSignIn: (name: String, withPicture: Boolean) -> Unit) = Unit
