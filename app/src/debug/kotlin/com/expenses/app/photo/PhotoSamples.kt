package com.expenses.app.photo

/**
 * Made-up photo readings for previews and tests (debug builds only; never a real bill). The bill is the design's Sample
 * Photo (`design/spec/README.md`, Group/01: Apollo Pharmacy, Grand Total ₹612.40, 15/11/26; the sample day is 16 Nov
 * 2026), the others stand for F 167 (a coffee cup), F 168 (a price tag) and F 173 (a bill in dollars). Boxes are in the
 * pixels of a 1,200 x 1,600 photo.
 */
object PhotoSamples {
    /** F 165: a pharmacy bill. Reads ₹612.40, "Apollo Pharmacy", Medical, 15 Nov 2026. */
    val bill: PhotoText = PhotoText(
        lines = listOf(
            PhotoLine("APOLLO PHARMACY", 300, 120, 900, 180),
            PhotoLine("Bill 0482 · 15/11/26", 380, 210, 820, 250),
            PhotoLine("Dolo 650 Tablet 15s", 120, 330, 640, 370),
            PhotoLine("30.50", 900, 330, 1060, 370),
            PhotoLine("Cough Syrup 100 ml", 120, 390, 600, 430),
            PhotoLine("118.00", 880, 390, 1060, 430),
            PhotoLine("Grand Total", 120, 760, 420, 810),
            PhotoLine("₹612.40", 820, 760, 1080, 810),
            PhotoLine("Thank you", 460, 900, 740, 940),
        ),
        labels = listOf(PhotoLabel("Receipt", 0.91f), PhotoLabel("Paper", 0.78f)),
    )

    /** F 167: a coffee cup, no text. Reads "Coffee" and Food, no amount. */
    val coffee: PhotoText = PhotoText(
        lines = emptyList(),
        labels = listOf(PhotoLabel("Cup", 0.88f), PhotoLabel("Coffee", 0.83f), PhotoLabel("Tableware", 0.71f)),
    )

    /** F 168: a clothing tag. Reads the printed price ₹1,299 and "Zudio", Shopping. */
    val priceTag: PhotoText = PhotoText(
        lines = listOf(
            PhotoLine("ZUDIO", 360, 200, 840, 320),
            PhotoLine("Size M", 420, 420, 780, 470),
            PhotoLine("MRP ₹1,299.00", 300, 560, 900, 620),
            PhotoLine("Inclusive of all taxes", 320, 640, 880, 680),
        ),
        labels = listOf(PhotoLabel("Textile", 0.64f)),
    )

    /** F 173: a cafe bill in US dollars. Reads "Harbour Cafe" and Food; the amount is left for the person. */
    val dollarBill: PhotoText = PhotoText(
        lines = listOf(
            PhotoLine("HARBOUR CAFE", 320, 120, 880, 190),
            PhotoLine("Flat white", 120, 330, 500, 370),
            PhotoLine("$4.50", 900, 330, 1060, 370),
            PhotoLine("Total", 120, 600, 320, 650),
            PhotoLine("$12.75", 880, 600, 1060, 650),
        ),
    )

    /** F 170: a photo with nothing to read (the sky). */
    val nothing: PhotoText = PhotoText(lines = emptyList(), labels = listOf(PhotoLabel("Sky", 0.95f), PhotoLabel("Cloud", 0.9f)))
}
