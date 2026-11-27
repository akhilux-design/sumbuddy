package com.expenses.app.ui.screens.update

import com.expenses.app.update.UpdateProblem
import java.time.LocalDate
import java.time.LocalDateTime

/** Sample states of App update, one per design state of v0.3.3 group 09, with the design's numbers. */
object UpdateSamples {
    private val today: LocalDate = LocalDate.of(2026, 11, 16)
    private val checked = CheckedLine.At(LocalDateTime.of(2026, 11, 16, 9, 12), today)
    private val notes = listOf(
        "Reads card bill messages from more banks",
        "Statistics opens faster on older phones",
        "Small fixes to the theme switch",
    )

    /** 60: SumBuddy 0.3.4, 4.2 MB, three notes, "Download and install". */
    val available: UpdateUiState = UpdateUiState(
        installedName = "0.3.3",
        card = UpdateCard.Available("0.3.4", 4_200_000),
        notes = notes,
        problem = null,
        checksOn = true,
        checked = checked,
        otherStoreOff = false,
        footer = UpdateFooter.DOWNLOAD,
    )

    /** 61: 2.6 of 4.2 MB · 62%, Cancel. */
    val downloading: UpdateUiState = available.copy(
        card = UpdateCard.Downloading("0.3.4", 2_604_000, 4_200_000),
        footer = UpdateFooter.CANCEL,
    )

    /** 62: downloaded and checked, Install. */
    val ready: UpdateUiState = available.copy(card = UpdateCard.Ready("0.3.4"), footer = UpdateFooter.INSTALL)

    /** 63: the one-time Android step. */
    val allowInstalls: UpdateUiState = available.copy(allowStep = true)

    /** 64: Could not download. */
    val couldNotDownload: UpdateUiState = available.copy(problem = UpdateProblem.DOWNLOAD_FAILED, footer = UpdateFooter.TRY_AGAIN)

    /** 65: The download did not match. */
    val didNotMatch: UpdateUiState = available.copy(problem = UpdateProblem.MISMATCH, footer = UpdateFooter.TRY_AGAIN)

    /** 66: You're offline. */
    val offline: UpdateUiState = available.copy(problem = UpdateProblem.OFFLINE, footer = UpdateFooter.TRY_AGAIN)

    /** 67: SumBuddy 0.3.3, up to date, Check now. */
    val upToDate: UpdateUiState = available.copy(card = UpdateCard.UpToDate, notes = emptyList(), footer = UpdateFooter.CHECK_NOW)

    /** 68: checking off, as another app store installed the app. */
    val checkingOff: UpdateUiState = upToDate.copy(
        card = UpdateCard.NotChecking,
        checksOn = false,
        checked = CheckedLine.Off,
        otherStoreOff = true,
    )

    /** Not drawn: on, but no check has had an answer yet. */
    val notCheckedYet: UpdateUiState = upToDate.copy(card = UpdateCard.NotCheckedYet, checked = CheckedLine.On)

    /** Not drawn: "Check now" running. */
    val checking: UpdateUiState = upToDate.copy(footer = UpdateFooter.CHECKING)

    /** Not drawn: "Check now" with no connection, nothing found before. */
    val checkOffline: UpdateUiState = upToDate.copy(problem = UpdateProblem.OFFLINE)

    /** Not drawn: Android's installer refused the update. */
    val couldNotInstall: UpdateUiState = ready.copy(problem = UpdateProblem.INSTALL_FAILED, footer = UpdateFooter.TRY_AGAIN)
}
