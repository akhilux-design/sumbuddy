package com.expenses.app.ui.screens.home

import com.expenses.app.ui.screens.lend.LendSamples
import java.time.LocalDate
import java.time.YearMonth

/**
 * Home with the note about the banks' SMS for small payments, and What's new in 1.0.0, as design/spec/v1.0.0 D 70 to
 * D 81 and G 229 draw them, for previews and tests: Monday 16 Nov 2026, Arjun, the main design's Home (₹2,500 to Priya
 * Nair waiting, ₹18,240 spent) and, in manual mode, Dinner at Truffles.
 */
object SmsCutNoteSamples {
    /** The note in SMS mode before 1 Jan 2027, nothing done yet, its sheet closed. */
    private val note = SmsCutNote(
        date = NoteDate.FromJanuary,
        manual = false,
        tileAdded = false,
        notifications = PaymentNotificationsNote.Off,
    )

    /** D 70 "Home with the note": the banner between the greeting and the month total, the rest of Home pushed down. */
    val home: HomeUiState = LendSamples.homeWaiting.copy(note = note)

    /** D 71 "Home after the update": "Updated to 1.0.0" with See first, then the banner. */
    val homeAfterUpdate: HomeUiState = home.copy(whatsNew = WhatsNewBar(WhatsNew100))

    /** D 78 "The note": the sheet over D 70, SMS mode, before 1 Jan. */
    val sheet: HomeUiState = home.copy(note = note.copy(sheet = NoteSheet.Note))

    /** D 72 "The note (tile added)": the first row is the tick "Quick Settings tile added". */
    val sheetTileAdded: HomeUiState = home.copy(note = note.copy(tileAdded = true, sheet = NoteSheet.Note))

    /** D 73 "The note (both done)": payment notifications are on too, reading 5 apps. */
    val sheetBothDone: HomeUiState = home.copy(
        note = note.copy(tileAdded = true, notifications = PaymentNotificationsNote.On(apps = 5), sheet = NoteSheet.Note),
    )

    /** D 74 "Home, manual mode, with the note": the banner; the Auto-tracking tip waits until Got it. */
    val manual: HomeUiState = HomeSamples.manualMode.copy(
        content = (HomeSamples.manualMode.content as HomeContent.Manual).copy(showTrackingTip = false),
        ringAmounts = listOf(HomeSamples.manualMode.spentMinor),
        note = note.copy(manual = true),
    )

    /** D 79 "The note (manual mode)": the sheet over D 74. */
    val manualSheet: HomeUiState = manual.copy(note = note.copy(manual = true, sheet = NoteSheet.Note))

    /** D 75 "The note (from 1 Jan)": Monday 4 Jan 2027, "since January", SPENT IN JANUARY behind it. */
    val sheetSinceJanuary: HomeUiState = sheet.copy(
        today = LocalDate.of(2027, 1, 4),
        month = YearMonth.of(2027, 1),
        note = note.copy(date = NoteDate.SinceJanuary, sheet = NoteSheet.Note),
    )

    /** Not drawn: the banner from 1 Jan 2027 on Home itself, "₹500 or less, since January". */
    val homeSinceJanuary: HomeUiState = sheetSinceJanuary.copy(note = note.copy(date = NoteDate.SinceJanuary))

    /**
     * D 76 "What's new in 1.0.0": the sheet from See on D 71, at its top, with the six notes of plan-1.0.md 2.6. At
     * Android's largest font size, scrolled to its end, it is G 229.
     */
    val whatsNewSheet: HomeUiState = homeAfterUpdate.copy(whatsNew = WhatsNewBar(WhatsNew100, sheetOpen = true))

    /**
     * D 81 "Home: Family side, the note": no family on this phone (F 156); the banner under the greeting, above the
     * Family spent card, as on Me.
     */
    val family: HomeUiState = HomeSamples.familyNoFamily.copy(note = note)

    /** Not drawn: D 81 in manual mode: the banner above the Family spent card; no tip while the note shows (D 74). */
    val familyManual: HomeUiState = HomeSamples.familyNoFamily.copy(
        content = HomeContent.Manual(
            showTrackingTip = false,
            latest = (HomeSamples.familyNoFamily.content as HomeContent.Tracking).latest,
        ),
        note = note.copy(manual = true),
    )

    /**
     * Not drawn: the family month (06-family/02, plan-1.0.md 2.1 "Family month") with the banner under the greeting,
     * above the family spent card.
     */
    val familyMonth: HomeUiState = HomeSamples.familyMonthRing.copy(note = note)

    /** Not drawn (B 37 over Home): Android 12 and older, after the first row, the steps to add the tile by hand. */
    val tileSteps: HomeUiState = home.copy(note = note.copy(sheet = NoteSheet.TileSteps))
}
