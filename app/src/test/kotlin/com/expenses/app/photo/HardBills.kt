package com.expenses.app.photo

/**
 * Made-up bills whose amount is easily read wrongly: numbers in the words of the total, change by another name, misread
 * digits, tax tables, lines that only tell something. Part of [SampleBills.all].
 */
object HardBills {
    /** A bill of [rows]; `|` is between columns. */
    private fun bill(
        name: String,
        right: String?,
        vararg rows: String,
        mayBeEmpty: Boolean = false,
        form: String = "INR",
        currency: String? = null,
        printed: Boolean = false,
    ) = SampleBill(name, right, rows.joinToString("\n"), mayBeEmpty, form, currency, printed)

    private val numbersInTheTotalsWords = listOf(
        bill("cinema, tickets in the total's words", "611.80", "GALAXY CINEMAS", "Screen 3 Seat F12 F13", "Total (2 Tickets) | Rs. 611.80"),
        bill("hotel, nights in the total's words", "6,720", "HOTEL SEA BREEZE", "Total for 2 nights | ₹6,720"),
        bill("bus, seats in the total's words", "1,890", "BLUE HILLS TRAVELS", "Total Amount (2 seats) | ₹1,890"),
        bill(
            "restaurant, guests in the total's words", "1,176.00",
            "SPICE COURT", "Sub Total | 1,120.00", "CGST 2.5% | 28.00", "SGST 2.5% | 28.00", "Grand Total (4 Pax) | 1,176.00",
        ),
        bill("gym, months in the total's words", "11,988.00", "IRON HOUSE GYM", "Total for 12 months | 11,988.00"),
        bill("tour, adults and children in the total's words", "14,500.00", "BLUE HILLS TRAVELS", "Total for 2 adults and 1 child | 14,500.00"),
        bill("due day in the total's words", "943.00", "FIBERNET", "Total amount due by 28 Dec 2026 | ₹943.00"),
        bill("due day with dashes", "943.00", "FIBERNET", "Amount payable by 28-Dec-2026 | 943.00"),
        bill("please pay by a day", "943.00", "FIBERNET", "Please pay by 28 Dec 2026 | ₹943.00"),
        bill("to be paid before a day", "943.00", "FIBERNET", "Amount to be paid before 28 Dec 2026 | ₹943.00"),
        bill("the total of a month", "1,250.00", "CITY LIBRARY CAFE", "Total for December 2026 | 1,250.00"),
        bill("nights and guests in the total's words", "8,400.00", "HOTEL SEA BREEZE", "Grand Total 3 nights 2 guests | 8,400.00"),
        bill("days in the total's words", "2,250.00", "SUNRISE HOSTEL", "Total for 15 days | 2,250.00"),
        bill("a room in the total's words", "7,840.00", "HOTEL SEA BREEZE", "Total for Room 204 | 7,840.00"),
        bill("nights and no number", null, "HOTEL SEA BREEZE", "Total for 2 nights"),
        bill(
            "a stray letter before the number", "588.00",
            "SPICE COURT", "Sub Total | 560.00", "CGST 2.5% | 14.00", "SGST 2.5% | 14.00", "Total | l 588.00",
        ),
        bill(
            "a boxed bill whose border is read as letters", "588.00",
            "SPICE COURT", "Sub Total | I 560.00 I", "CGST 2.5% | I 14.00 I", "SGST 2.5% | I 14.00 I", "Total | I 588.00 I",
        ),
        bill("a rupee sign read as a letter", "342.00", "CURRY LEAF KITCHEN", "To Pay | z 342"),
    )

    private val moneyGivenBack = listOf(
        bill("item total, the change is called balance", "924.00", "KUMAR STORES", "Item Total | 924.00", "Amount Paid | 1000.00", "Balance | 76.00"),
        bill(
            "sub total, the change is called balance", "924.00",
            "KUMAR STORES", "Sub Total | 924.00", "Amount Received | 1000.00", "Balance | 76.00",
        ),
        bill(
            "a misread total and a balance", "450.00",
            "KUMAR STORES", "Rice 5kg | 350.00", "Dal 1kg | 100.00", "T0TAL | 450.00", "Amount Received | 500.00", "Balance | 50.00",
        ),
        bill(
            "net pay and a balance", "450.00",
            "KUMAR STORES", "Rice 5kg | 350.00", "Dal 1kg | 100.00", "Net Pay | 450.00", "Amount Received | 500.00", "Balance | 50.00",
        ),
        bill(
            "a total read with letters and a balance", "450.00",
            "KUMAR STORES", "Rice 5kg | 350.00", "Dal 1kg | 100.00", "Total | 45O.OO", "Amount Received | 500.00", "Balance | 50.00",
            mayBeEmpty = true,
        ),
        bill(
            "a total read with letters and a refund", "450.00",
            "KUMAR STORES", "Rice 5kg | 350.00", "Dal 1kg | 100.00", "Total | 45O.OO", "Amount Received | 500.00", "Refund | 50.00",
            mayBeEmpty = true,
        ),
        bill("a total read with letters, part paid", null, "KUMAR STORES", "Total | 2,5OO.00", "Amount Paid | 1,000.00", "Balance | 1,500.00"),
        bill("a total with unknown words, part paid", null, "KUMAR STORES", "Order value | 2,500.00", "Amount Paid | 1,000.00", "Balance | 1,500.00"),
        bill("more was paid than the bill, nothing read above", null, "KUMAR STORES", "Amount Received | 1,000.00", "Balance | 76.00"),
    )

    private val misread = listOf(
        bill(
            "a digit of the grand total misread", null,
            "SPICE COURT", "Sub Total | 560.00", "CGST 2.5% | 14.00", "SGST 2.5% | 14.00", "Grand Total | 688.00",
        ),
        bill(
            "the point of the grand total lost", null,
            "SPICE COURT", "Sub Total | 560.00", "CGST 2.5% | 14.00", "SGST 2.5% | 14.00", "Grand Total | 58800",
        ),
        bill("the net amount is more after a discount", null, "KUMAR STORES", "Total | 1,200.00", "Discount | 150.00", "Net Amount | 1,850.00"),
        bill("the total is less than its sub total", null, "KUMAR STORES", "Sub Total | 450.00", "Total | 150.00"),
        bill("the point of the only total lost", null, "KUMAR STORES", "Rice 5kg | 350.00", "Dal 1kg | 100.00", "Total | 45000"),
        bill(
            "a digit misread, and the payment tells", "588.00",
            "SPICE COURT", "Sub Total | 560.00", "CGST 2.5% | 14.00", "SGST 2.5% | 14.00", "Grand Total | 688.00", "UPI | 588.00",
        ),
        bill("a space after the comma", "1,276.00", "ANNAPURNA SUPER BAZAAR", "Total | 1, 276.00"),
        bill("a space instead of the comma", "1,276.00", "ANNAPURNA SUPER BAZAAR", "Total | 1 276.00", mayBeEmpty = true),
        bill("a space after the second comma", "1,24,500.00", "SHARMA MOTORS", "Total | 1,24, 500.00"),
        bill("a space after the point", "276.50", "ANNAPURNA SUPER BAZAAR", "Total | 276. 50"),
        bill(
            "a space after the comma below its sub total", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Sub Total | 1,215.24", "CGST 2.5% | 30.38", "SGST 2.5% | 30.38", "Grand Total | 1, 276.00",
        ),
        bill(
            "a space instead of the comma below its sub total", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Sub Total | 1,215.24", "CGST 2.5% | 30.38", "SGST 2.5% | 30.38", "Grand Total | 1 276.00",
        ),
        bill(
            "a space after the comma of a signed amount", "2,343.74",
            "ANNAPURNA SUPER BAZAAR", "Rice | ₹1,200.00", "Oil | ₹943.74", "Soap | ₹200.00", "Sub-Total | ₹2,343.74", "Final Amount | ₹2, 343.74",
        ),
        bill("one thing in the total's row", "276.00", "KUMAR STORES", "Bucket | 1 | 276.00", "Total 1 276.00"),
        bill("a space in the middle of the total", "1,276.00", "KUMAR STORES", "Rice | 876.00", "Oil | 400.00", "Total | 1,27 6.00"),
        bill("a digit put in the total", null, "KUMAR STORES", "Rice | 450.00", "Oil | 100.00", "Total | 5,500.00"),
        bill("a digit of the total lost", null, "KUMAR STORES", "Rice | 450.00", "Oil | 100.00", "Total | 50.00"),
        bill("the first digit of the total lost", null, "KUMAR STORES", "Rice | 1,450.00", "Oil | 100.00", "Total | 550.00"),
        bill("the total lost and a count beside it", null, "KUMAR STORES", "Rice | 450.00", "Oil | 100.00", "Total | 2"),
        bill("the total lost and a count beside it, whole rupees", null, "KUMAR STORES", "Rice | 450", "Oil | 100", "Total | 2"),
        bill(
            "the total and its payment agree, the items do not", "550.00",
            "KUMAR STORES", "Rice | 460.00", "Oil | 100.00", "Total | 550.00", "UPI | 550.00",
        ),
    )

    private const val HEADING = "GST% | Taxable | CGST | SGST | Total"
    private val taxTables = listOf(
        bill(
            "tax table with the sum before rounding", "5,511.00",
            "ANNAPURNA SUPER BAZAAR", "Total | 5,511.16", "Round Off | -0.16", "Grand Total | 5,511.00", "GST Details", HEADING,
            "12 | 4920.68 | 295.24 | 295.24 | 5511.16", "Total | 4920.68 | 295.24 | 295.24 | 5511.16",
        ),
        bill(
            "tax table with more than the net payable", "1,275.00",
            "ANNAPURNA SUPER BAZAAR", "Net Payable | 1,275.00", "GST Details", HEADING,
            "5 | 1214.63 | 30.37 | 30.37 | 1275.36", "Total | 1214.63 | 30.37 | 30.37 | 1275.36",
        ),
        bill(
            "tax table below a rounded total", "5,511.00",
            "ANNAPURNA SUPER BAZAAR", "Round Off | -0.16", "Total | 5,511.00", "GST Details", HEADING,
            "12 | 4920.68 | 295.24 | 295.24 | 5511.16", "Total | 4920.68 | 295.24 | 295.24 | 5511.16",
        ),
        bill(
            "tax table whose total lost its point", "5,511.16",
            "ANNAPURNA SUPER BAZAAR", "Total Amount | 5,511.16", "GST Details", HEADING,
            "12 | 4920.68 | 295.24 | 295.24 | 5511.16", "Total | 4920.68 | 295.24 | 29524",
        ),
        bill(
            "tax table with the gross amount", "900.00",
            "VASTRA FASHIONS", "Total | 900.00", "GST SUMMARY", "Gross | Disc | Taxable | Tax",
            "1,000.00 | 100.00 | 803.57 | 96.43", "Total | 1,000.00 | 100.00 | 803.57 | 96.43",
        ),
        bill(
            "tax table before the grand total", "5,511.00",
            "ANNAPURNA SUPER BAZAAR", "Sub Total | 5,511.16", "GST Details", HEADING,
            "12 | 4920.68 | 295.24 | 295.24 | 5511.16", "Total | 4920.68 | 295.24 | 295.24 | 5511.16", "Round Off | -0.16", "Grand Total | 5,511.00",
        ),
        bill(
            "tax details on top of the total", "1,180.00",
            "PATEL HARDWARE", "Total | 1,000.00", "Tax details", "CGST 9% | 90.00", "SGST 9% | 90.00", "Total | 1,180.00",
        ),
    )

    private val noWordForTheTotal = listOf(
        bill(
            "supermarket, the total beside the counts and what was saved", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Rice | 1 | 489.00", "Oil | 2 | 786.66", "Items: 2 | Qty: 3 | 1275.66", "UPI | : | 1276.00", "** Saved Rs. 154.00/- On MRP **",
        ),
        bill(
            "net pay and what was saved", "450.00",
            "KUMAR STORES", "Rice 5kg | 1 | 350.00", "Dal 1kg | 1 | 100.00", "NET PAY | 450.00", "You saved Rs. 50.00",
        ),
        bill(
            "a misread total and what was saved", "450.00",
            "KUMAR STORES", "Rice 5kg | 1 | 350.00", "Dal 1kg | 1 | 100.00", "T0TAL | 450.00", "You saved Rs. 50.00",
        ),
        bill(
            "a misread total and savings on MRP", "450.00",
            "KUMAR STORES", "Rice 5kg | 1 | 350.00", "Dal 1kg | 1 | 100.00", "T0TAL | 450.00", "Savings on MRP | 50.00",
        ),
        bill(
            "a word nobody knows and savings on MRP", null,
            "KUMAR STORES", "Rice 5kg | 1 | 350.00", "Dal 1kg | 1 | 100.00", "Ttl | 450.00", "Savings on MRP | 50.00",
        ),
        bill("the tax alone has a sign", "588.00", "SRI SAI TIFFINS", "Meals | 560.00", "GST | Rs. 28.00", "Bill | 588.00"),
        bill("the delivery alone has a sign", "350.00", "PIZZA CORNER", "Farmhouse | 310.00", "Delivery | Rs. 40.00", "T0TAL | 350.00"),
        bill("only what was saved can be read", null, "KUMAR STORES", "You saved Rs. 50.00"),
        bill("only the fee can be read", null, "KUMAR STORES", "Delivery fee | Rs. 40.00"),
        bill("only the change can be read", null, "KUMAR STORES", "Change | Rs. 40.00"),
    )

    private val onlyTold = listOf(
        bill("shop, a discount told in other words", "450.00", "KUMAR STORES", "Total | 450.00", "You got a discount of | 50.00"),
        bill(
            "shop, rounding with its minus in brackets", "588.00",
            "SPICE COURT", "Food | 560.40", "GST | 28.02", "Round off (-) | 0.42", "Total | 588.00",
        ),
        bill(
            "apartments, a late fee in whole hundreds", "2,100.00",
            "GREEN APARTMENTS", "Maintenance | 2,000.00", "Late fee | 100.00", "Total due | 2,100.00",
        ),
        bill(
            "milk, an old balance above this month", "1,450.00",
            "HILL DAIRY", "Previous balance | 250.00", "This month | 1,200.00", "Total | 1,450.00",
        ),
        bill(
            "milk, an old balance below this month", "1,450.00",
            "HILL DAIRY", "This month | 1,200.00", "Previous balance | 250.00", "Total due | 1,450.00",
        ),
        bill(
            "shop, a carry bag after the total", "460.00",
            "KUMAR STORES", "Rice | 450.00", "Total | 450.00", "Carry bag | 10.00", "Net Payable | 460.00",
        ),
        bill(
            "shop, a discount in brackets", "450.00",
            "CITY FOOTWEAR", "Sandal | 500.00", "Sub total | 500.00", "Discount | (50.00)", "Total | 450.00",
        ),
        bill("tea stall, counts and whole rupees", "1420", "UDUPI GRAND", "Idli | 2 | 60", "Dosa | 3 | 240", "Thali | 8 | 1120", "Total | 13 | 1420"),
        bill("a shop with Total in its name", "588.00", "TOTAL FITNESS 24", "Day pass | 588.00", "Net Amount | 588.00"),
        bill(
            "supermarket, total discount told below the total", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Rice | 1 | 489.00", "Oil | 2 | 787.00", "Total | 1,276.00", "Total Discount | 154.00",
        ),
        bill(
            "supermarket, the discount leads from the MRP to the total", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Total MRP | 1,430.00", "Total | 1,276.00", "Discount | 154.00",
        ),
        bill(
            "supermarket, the items at MRP and the discount below", "1,276.00",
            "ANNAPURNA SUPER BAZAAR", "Rice | 540.00", "Oil | 890.00", "Total | 1,276.00", "Discount | 154.00",
        ),
        bill(
            "restaurant, tax rates without a percent sign, cut below the taxes", null,
            "SPICE COURT", "Paneer | 320.00", "Naan | 240.00", "Total | 560.00", "CGST 2.5 | 14.00", "SGST 2.5 | 14.00",
        ),
        bill(
            "restaurant, tax rates with an at sign, cut below the taxes", null,
            "SPICE COURT", "Paneer | 320.00", "Naan | 240.00", "Total | 560.00", "CGST@2.5 | 14.00", "SGST@2.5 | 14.00",
        ),
        bill(
            "restaurant, tax rates without a percent sign and net pay", "588.00",
            "SPICE COURT", "Paneer | 320.00", "Naan | 240.00", "Total | 560.00", "CGST 2.5 | 14.00", "SGST 2.5 | 14.00", "Net Pay | 588.00",
        ),
        bill(
            "restaurant, tax rates and a last word nobody knows", "588.00",
            "SPICE COURT", "Paneer | 320.00", "Naan | 240.00", "Total | 560.00", "CGST 2.5 | 14.00", "SGST 2.5 | 14.00", "Ntpbl | 588.00",
        ),
        bill(
            "American restaurant, suggested tips with their totals", "25.72",
            "ROUTE 9 DINER", "Subtotal | $23.50", "Tax | $2.22", "Total | $25.72", "18%: (Tip $4.23 Total $29.95)", "20%: (Tip $4.70 Total $30.42)", "22%: (Tip $5.17 Total $30.89)",
            form = "USD",
        ),
        bill(
            "American restaurant, suggested tips in columns", "25.72",
            "ROUTE 9 DINER", "Subtotal | $23.50", "Tax | $2.22", "Total | $25.72", "Suggested | Tip | Total", "18% | $4.23 | $29.95", "20% | $4.70 | $30.42",
            form = "USD",
        ),
        bill(
            "a toothpaste with Total in its name", "450.00",
            "KUMAR STORES", "FRESHO TOTAL 120G | 1 | 99.00", "WASHING POWDER 1KG | 1 | 351.00", "TOTAL | 450.00",
        ),
        bill(
            "a toothpaste with Total in its name, last of the items", "450.00",
            "KUMAR STORES", "WASHING POWDER 1KG | 1 | 351.00", "FRESHO TOTAL 120G | 1 | 99.00", "TOTAL | 450.00",
        ),
        bill("bags counted above the total", "450.00", "KUMAR STORES", "Total Bags | 3", "Total | 450.00"),
        bill("visits counted below the total", "450.00", "GLOW SALON", "Total | 450.00", "Total Visits | 12"),
        bill("a member benefit nobody knows", "450.00", "KUMAR STORES", "Total | 500.00", "Member benefit | 50.00", "Grand Total | 450.00"),
        bill(
            "delivery that is not asked for", "336.00",
            "CURRY LEAF KITCHEN", "Item Total | ₹320", "Delivery fee | ₹25 FREE", "GST | ₹16", "To Pay | ₹336",
        ),
    )

    private val paidAbove = listOf(
        bill("an app's bill payment, paid on top", "2,142.00", "TABLE TIME", "You paid | ₹2,142", "Bill amount | ₹2,480", "Discount | ₹338"),
        bill(
            "an app's bill payment, amount paid on top", "2,142.00",
            "TABLE TIME", "Amount paid | ₹2,142", "Bill total | ₹2,480", "Offer applied | ₹338",
        ),
        bill(
            "an app's bill payment, the paid amount without words", "2,142.00",
            "TABLE TIME", "₹2,142", "Bill amount | ₹2,480", "Discount | -₹338", mayBeEmpty = true,
        ),
        bill("values above their labels, a saving below", null, "TABLE TIME", "₹2,142", "Total Amount", "₹338", "You saved"),
        bill("values above their labels, a discount below", null, "Order summary", "₹415", "Total", "₹40", "Discount"),
        bill("values above their labels, a tip", null, "₹1,180", "Bill amount", "₹120", "Tip", "₹1,300", "You paid"),
        bill("labels above their values", "420.00", "Order summary", "Subtotal", "₹400.00", "Tax", "₹20.00", "Total", "₹420.00"),
    )

    private val rowsOfSeveralSums = listOf(
        bill(
            "gross, discount and net in the total's row", "1,000.00",
            "VASTRA FASHIONS", "Kurta | 1,100.00 | 100.00 | 1,000.00", "Total | 1,100.00 | 100.00 | 1,000.00", mayBeEmpty = true,
        ),
        bill(
            "gross, a small discount and net", "1,000.00",
            "VASTRA FASHIONS", "Kurta | 1,050.00 | 50.00 | 1,000.00", "Total | 1,050.00 | 50.00 | 1,000.00", mayBeEmpty = true,
        ),
        bill("gross, a large discount and net", "2,000.00", "VASTRA FASHIONS", "Total | 2,200.00 | 200.00 | 2,000.00", mayBeEmpty = true),
        bill("gross, discount and net, and what was paid", "1,000.00", "VASTRA FASHIONS", "Total | 1,100.00 | 100.00 | 1,000.00", "UPI | 1,000.00"),
        bill("gross, discount and net, a tenth off", "900.00", "VASTRA FASHIONS", "Total | 1,000.00 | 100.00 | 900.00", mayBeEmpty = true),
    )

    /** Lines shops print below the total. Whatever they say, the bill above them comes to the same. */
    val notes: List<String> = listOf(
        "Exchange within 7 days with bill", "Return within 10 days", "Card payments above Rs. 200 only", "Free delivery above Rs. 500",
        "Offer valid till 31 Dec 2026", "Cash counter 3", "Credit not allowed beyond 30 days", "Payment within 15 days",
        "No exchange after 7 days", "No refund no exchange", "Goods once sold will not be taken back", "Return or exchange in 14 days",
        "Exchange only between 11 am and 4 pm", "Get Rs. 100 off on your next purchase above Rs. 1000", "Get 10% off on your next bill",
        "Discount coupon valid for 30 days", "Service within 24 hours", "Warranty 12 months", "Delivery in 3 to 5 days",
        "For home delivery call 98765 43210", "Customer care 1800 123 4567", "Tip: wash in cold water", "Thank you visit again",
        "Prices are inclusive of all taxes", "Cashier 4 Counter 2", "Points earned 12", "Points balance 240", "Win Rs. 1000 gift voucher",
        "Scan and pay by UPI", "Cash discount on orders above Rs. 2,000", "Gift voucher valid up to 90 days", "Minimum card payment Rs. 100",
        "E. & O.E.", "Subject to Pune jurisdiction", "Bill time 18:42", "Please check your change", "Alteration free within 15 days",
        "Advance once paid will not be returned", "GST rate 5% on garments below Rs. 1000", "Refund in 5 to 7 working days",
        "Special offer: buy 2 get 1", "You saved Rs. 200.00", "Credit note valid for 6 months",
    )

    private val withNotes = notes.flatMap { note ->
        listOf("Total", "Grand Total").map { total ->
            bill("clothes, $total and \"$note\"", "1,299.00", "VASTRA FASHIONS", "Kurta | 1 | 1,299.00", "$total | 1,299.00", note)
        } + bill("clothes, paid by UPI and \"$note\"", "1,299.00", "VASTRA FASHIONS", "Kurta | 1 | 1,299.00", "Total | 1,299.00", "UPI | 1,299.00", note)
    } + bill(
        "an invoice with its terms beside the taxes", "11,800.00",
        "VOLTA ELECTRONICS", "Taxable Value | 10,000.00", "Payment within 15 days | CGST 9% | 900.00", "Goods once sold | SGST 9% | 900.00", "Total | 11,800.00",
    )

    val all: List<SampleBill> = numbersInTheTotalsWords + moneyGivenBack + misread + taxTables + noWordForTheTotal + onlyTold + paidAbove +
        rowsOfSeveralSums + withNotes
}
