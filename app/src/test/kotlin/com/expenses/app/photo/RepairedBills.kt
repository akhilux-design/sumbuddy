package com.expenses.app.photo

/**
 * Made-up bills on which the amount was once wrong or missing, with bills much like them on which it was right. Part of
 * [SampleBills.all].
 */
object RepairedBills {
    /** A total below the bill's own that only adds up the taxes, fees or discounts listed above it. */
    private val taxesAndFeesAddedUp = listOf(
        SampleBill(
            "added up below, taxes added up, breakdown", "1,262.00",
            """
            GREENLEAF MART
            Sona Rice 5kg | 680.00
            Bath soap | 582.00
            Total | 1,262.00
            UPI | 1,262.00
            Tax Breakdown
            GST 5% | 32.38
            GST 18% | 88.78
            Total | 121.16
            """,
        ),
        SampleBill(
            "added up below, taxes added up, breakdown, no payment", "1,262.00",
            """
            GREENLEAF MART
            Sona Rice 5kg | 680.00
            Bath soap | 582.00
            Total | 1,262.00
            Tax Breakdown
            GST 5% | 32.38
            GST 18% | 88.78
            Total | 121.16
            """,
        ),
        SampleBill(
            "added up below, no heading", "450.00",
            """
            KAVERI STORES
            Grand Total | 450.00
            Cash | 500.00
            Change | 50.00
            CGST | 10.71
            SGST | 10.71
            Total | 21.42
            """,
        ),
        SampleBill(
            "added up below, no heading, no payment", "450.00",
            """
            KAVERI STORES
            Rice | 450.00
            Total | 450.00
            CGST | 10.71
            SGST | 10.71
            Total | 21.42
            """,
        ),
        SampleBill(
            "added up below, GST Breakdown", "450.00",
            """
            KAVERI STORES
            Total | 450.00
            GST Breakdown
            CGST 2.5% | 10.71
            SGST 2.5% | 10.71
            Total | 21.42
            """,
        ),
        SampleBill(
            "added up below, Taxes included in above", "450.00",
            """
            KAVERI STORES
            Total | 450.00
            Taxes included in above
            CGST 2.5% | 10.71
            SGST 2.5% | 10.71
            Total | 21.42
            """,
        ),
        SampleBill(
            "added up below, Tax Info", "450.00",
            """
            KAVERI STORES
            Total | Rs. 450.00
            Tax Info
            CGST 2.5% | Rs. 10.71
            SGST 2.5% | Rs. 10.71
            Total | Rs. 21.42
            """,
        ),
        SampleBill(
            "added up below, Inclusive of GST, total amt", "450.00",
            """
            KAVERI STORES
            Total | 450.00
            (Inclusive of GST)
            CGST 2.5% | 10.71
            SGST 2.5% | 10.71
            Total Amt | 21.42
            """,
        ),
        SampleBill(
            "added up below, fees added up below", "540.00",
            """
            CURRY LEAF KITCHEN
            Order total | 540.00
            Delivery fee | 30.00
            Packing | 10.00
            Total | 40.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "added up below, fees added up below, items above", "540.00",
            """
            CURRY LEAF KITCHEN
            Thali | 500.00
            Order total | 540.00
            Delivery fee | 30.00
            Packing | 10.00
            Total | 40.00
            """,
        ),
        SampleBill(
            "added up below, last total misread", null,
            """
            SPICE COURT
            Total | 900.00
            CGST | 22.50
            SGST | 22.50
            Net Amt | 45.00
            """,
        ),
        SampleBill(
            "added up below, last total misread, plain", null,
            """
            SPICE COURT
            Total | 900.00
            CGST | 22.50
            SGST | 22.50
            Total | 45.00
            """,
        ),
        SampleBill(
            "added up below, Tax% Tax Amt table", "1,262.00",
            """
            GREENLEAF MART
            Sona Rice 5kg | 680.00
            Bath soap | 582.00
            Total | 1,262.00
            Tax% | Tax Amt
            5% | 32.38
            18% | 88.78
            Total | 121.16
            """,
        ),
        SampleBill(
            "added up below, GST% CGST SGST Total table", "450.00",
            """
            KAVERI STORES
            Total | 450.00
            GST% | CGST | SGST | Total
            5% | 10.71 | 10.71 | 21.42
            Total | 10.71 | 10.71 | 21.42
            """,
        ),
        SampleBill(
            "added up below, fee break-up", "566.72",
            """
            CURRY LEAF KITCHEN
            Item total | ₹480.00
            Taxes and charges | ₹86.72
            To Pay | ₹566.72
            Fee break-up
            Delivery fee | ₹35.00
            Platform fee | ₹10.00
            GST | ₹41.72
            Total | ₹86.72
            """,
        ),
        SampleBill(
            "added up below, fee break-up, paid", "566.72",
            """
            CURRY LEAF KITCHEN
            Bill total | ₹566.72
            Paid by UPI | ₹566.72
            Fee break-up
            Delivery fee | ₹35.00
            Platform fee | ₹10.00
            GST | ₹41.72
            Total | ₹86.72
            """,
        ),
    )

    /** A fare or an amount with extras the reader knows no word for, and what was paid. */
    private val extrasAndPayments = listOf(
        SampleBill(
            "with extras, train ticket, Total Paid", "1,515.00",
            """
            Ticket Fare | 1,245.00
            Reservation | 40.00
            Superfast | 45.00
            Catering | 185.00
            Total Paid | 1,515.00
            """,
        ),
        SampleBill(
            "with extras, train ticket, Amount Paid", "1,515.00",
            """
            Ticket Fare | 1,245.00
            Reservation | 40.00
            Superfast | 45.00
            Catering | 185.00
            Amount Paid | 1,515.00
            """,
        ),
        SampleBill(
            "with extras, air", "5,050.00",
            """
            Air Fare | 4,500.00
            Seat selection | 300.00
            Meal | 250.00
            Amount Paid | 5,050.00
            """,
        ),
        SampleBill(
            "with extras, cab", "415.00",
            """
            Trip Fare | 320.00
            Toll | 65.00
            Parking | 30.00
            Amount Paid | 415.00
            """,
        ),
        SampleBill(
            "with extras, clinic", "760.00",
            """
            Consultation Amount | 500.00
            Dressing | 260.00
            Amount Paid | 760.00
            """,
        ),
        SampleBill(
            "with extras, both ways", "1,100.00",
            """
            Onward Fare | 500.00
            Return Fare | 600.00
            Amount Paid | 1,100.00
            """,
        ),
        SampleBill(
            "with extras, bus cash", "545.00",
            """
            Fare | 500.00
            Reservation | 20.00
            Superfast | 25.00
            Cash | 545.00
            """,
        ),
        SampleBill(
            "with extras, bus cash collected", "545.00",
            """
            Fare | 500.00
            Reservation | 20.00
            Superfast | 25.00
            Cash collected | 545.00
            """,
        ),
        SampleBill(
            "with extras, extras misread", null,
            """
            Fare | 500.00
            Reservation | 20.00
            Superfast | 75.00
            Amount Paid | 545.00
            """,
        ),
    )

    /** A space read for the comma of an amount with a sign before it. */
    private val spacesForCommas = listOf(
        SampleBill(
            "space for a comma, card slip", "1,250.00",
            """
            CORNER CAFE
            AMOUNT: RS. 1 250.00
            APPROVED
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "space for a comma, card slip Rs 12 500", "12,500.00",
            """
            CORNER CAFE
            AMOUNT Rs 12 500.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "space for a comma, fuel", "1,000.00",
            """
            HIGHWAY FUELS
            Petrol
            Sale: Rs. 1 000.00
            """,
        ),
        SampleBill(
            "space for a comma, payment screen", "1,250",
            """
            ₹1 250
            Paid to Kumar Stores
            """,
        ),
        SampleBill(
            "space for a comma, payment screen one line only", "1,250",
            """
            ₹1 250
            """,
            printed = true,
        ),
        SampleBill(
            "space for a comma, total rs lakh", "1,24,500.00",
            """
            SHARMA MOTORS
            Total | Rs. 1,24 500.00
            """,
        ),
        SampleBill(
            "space for a comma, app bill", "1,457.00",
            """
            CURRY LEAF KITCHEN
            Item total | ₹1 398.00
            Delivery fee | ₹49.00
            Platform fee | ₹10.00
            To Pay | ₹1 457.00
            """,
        ),
        SampleBill(
            "space for a comma, no sign stays empty", "1,250.00",
            """
            CORNER CAFE
            AMOUNT | 1 250.00
            """,
            mayBeEmpty = true,
        ),
    )

    /** A fee that is printed and not asked for. */
    private val freeOfCharge = listOf(
        SampleBill(
            "waived fee, free in its own cell", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | ₹25 | FREE
            Bill total | ₹284
            """,
        ),
        SampleBill(
            "waived fee, free before", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | FREE | ₹25
            Bill total | ₹284
            """,
        ),
        SampleBill(
            "waived fee, free before joined", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | FREE ₹25
            Bill total | ₹284
            """,
        ),
        SampleBill(
            "waived fee, free after joined", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | ₹25 FREE
            Bill total | ₹284
            """,
        ),
        SampleBill(
            "waived fee, zero after", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | ₹25 ₹0
            Bill total | ₹284
            """,
        ),
        SampleBill(
            "waived fee, zero before", "284",
            """
            QUICK GROCER
            Item total | ₹280
            Handling charge | ₹4
            Delivery charge | ₹0 | ₹25
            Bill total | ₹284
            """,
        ),
    )

    /** A number of things times the price of one. */
    private val howMany = listOf(
        SampleBill(
            "how many, bus", "80.00",
            """
            HILLS TRANSPORT
            ADULT 2 x 40.00
            TOTAL 80.00
            """,
        ),
        SampleBill(
            "how many, bus cells", "80.00",
            """
            HILLS TRANSPORT
            ADULT | 2 x 40.00
            TOTAL | 80.00
            """,
        ),
        SampleBill(
            "how many, adult 3", "90.00",
            """
            CITY ZOO
            ADULT 3 x 30.00
            TOTAL 90.00
            """,
        ),
        SampleBill(
            "how many, car", "200.00",
            """
            CITY PARKING
            Car 2 @ 100.00
            Total 200.00
            """,
        ),
        SampleBill(
            "how many, idli", "80.00",
            """
            TIFFIN CORNER
            Idli 2 x 40.00
            Total 80.00
            """,
        ),
        SampleBill(
            "how many, idli no x", "80.00",
            """
            TIFFIN CORNER
            Idli | 2 | 40.00
            Total | 80.00
            """,
        ),
    )

    /** Vouchers are money off, not numbers of bills. */
    private val vouchers = listOf(
        SampleBill(
            "voucher", "350.00",
            """
            KUMAR STORES
            Subtotal | ₹400.00
            Voucher | -₹50.00
            Total | ₹350.00
            """,
        ),
        SampleBill(
            "voucher plus", "350.00",
            """
            KUMAR STORES
            Subtotal | ₹400.00
            Voucher | ₹50.00
            Total | ₹350.00
            """,
        ),
        SampleBill(
            "gift voucher", "800.00",
            """
            KUMAR STORES
            Total | 1,000.00
            Gift Voucher | 200.00
            Net Payable | 800.00
            """,
        ),
        SampleBill(
            "gift voucher cut", null,
            """
            KUMAR STORES
            Total | 1,000.00
            Gift Voucher | 200.00
            """,
        ),
    )

    /** Slips with one price, beside words of a fee or a payment. */
    private val loneSlips = listOf(
        SampleBill(
            "lone slip, toll fee", "85.00",
            """
            HIGHWAY TOLL PLAZA
            Fee: Rs. 85.00
            """,
        ),
        SampleBill(
            "lone slip, parking", "40.00",
            """
            CITY MALL
            Parking Charges Rs. 40.00
            """,
        ),
        SampleBill(
            "lone slip, entry", "50.00",
            """
            CITY ZOO
            Entry Fee ₹50.00
            """,
        ),
        SampleBill(
            "lone slip, paid", "450.00",
            """
            Asha Tailors
            Paid ₹450.00
            """,
        ),
        SampleBill(
            "lone slip, successful", "450.00",
            """
            Asha Tailors
            Payment of ₹450.00 is successful
            """,
        ),
        SampleBill(
            "lone slip, received", "500.00",
            """
            Received with thanks Rs. 500.00 from Asha
            """,
        ),
        SampleBill(
            "lone slip, rent", "18,000.00",
            """
            RENT RECEIPT
            Received from Asha a sum of Rs. 18,000.00
            """,
        ),
    )

    /** A total printed again as it was rounded. */
    private val roundings = listOf(
        SampleBill(
            "rounding, rounded off", "211.00",
            """
            SPICE COURT
            Total Amount : | 211.20
            Rounded off : | 211.00
            """,
        ),
        SampleBill(
            "rounding, round off amt", "211.00",
            """
            SPICE COURT
            Total Amount | 211.20
            Round off Amt | 211.00
            """,
        ),
        SampleBill(
            "rounding, round off total", "943.00",
            """
            SPICE COURT
            Total | 943.11
            Round Off Total | 943.00
            """,
        ),
        SampleBill(
            "rounding, rounded to", "943.00",
            """
            SPICE COURT
            Total | 943.11
            Rounded to | 943.00
            """,
        ),
        SampleBill(
            "rounding, rounded to paid", "943.00",
            """
            SPICE COURT
            Total | 943.11
            Rounded to | 943.00
            Cash | 1,000.00
            Change | 57.00
            """,
        ),
    )

    /** Fees with their tax in them, which are added as others are. */
    private val feesWithTheirTax = listOf(
        SampleBill(
            "tax in the fee, fee incl gst cut", null,
            """
            KUMAR STORES
            Total | 500.00
            Delivery charge (incl. GST) | 40.00
            """,
        ),
        SampleBill(
            "tax in the fee, convenience cut", null,
            """
            Ticket Fare | ₹1,245.00
            Convenience Fee (Incl. of GST) | ₹17.70
            """,
        ),
        SampleBill(
            "tax in the fee, convenience whole", "1,262.70",
            """
            Ticket Fare | ₹1,245.00
            Convenience Fee (Incl. of GST) | ₹17.70
            Total Fare | ₹1,262.70
            """,
        ),
    )

    /** Things with a bill's word in their name. */
    private val namesOfThings = listOf(
        SampleBill(
            "name of a thing, basic", "1,798.00",
            """
            VASTRA FASHIONS
            MENS BASIC TEE | 399.00
            JEANS SLIM | 999.00
            BELT | 600.00
            Discount | 200.00
            Total | 1,798.00
            """,
        ),
        SampleBill(
            "name of a thing, basic in the middle", "1,798.00",
            """
            VASTRA FASHIONS
            JEANS SLIM | 999.00
            MENS BASIC TEE | 399.00
            BELT | 600.00
            Discount | 200.00
            Total | 1,798.00
            """,
        ),
        SampleBill(
            "name of a thing, oil change", "1,500.00",
            """
            RAJ MOTORS
            Engine Oil Change | 1,200.00
            Filter | 300.00
            Total | 1,500.00
            UPI | 1,500.00
            """,
        ),
        SampleBill(
            "name of a thing, oil change no payment", "1,500.00",
            """
            RAJ MOTORS
            Engine Oil Change | 1,200.00
            Filter | 300.00
            Total | 1,500.00
            """,
        ),
    )

    /** Bills near the ones above, where a rule for those could do harm. */
    private val neighbours = listOf(
        SampleBill(
            "two taxes then plain total then payment methods", "1,262.00",
            """
            MART
            Total | 1,262.00
            GST 5% | 32.38
            GST 18% | 88.78
            Total | 121.16
            UPI | 1,262.00
            """,
        ),
        SampleBill(
            "taxes, total GST, with cess", "1,262.00",
            """
            MART
            Net Amount | 1,262.00
            CGST | 60.58
            SGST | 60.58
            CESS | 4.00
            Total | 125.16
            """,
        ),
        SampleBill(
            "tax columns in rows with total", "1,262.00",
            """
            MART
            Net Amount | 1,262.00
            Rate | Taxable Value | CGST | SGST
            5% | 647.62 | 16.19 | 16.19
            18% | 493.22 | 44.39 | 44.39
            Total | 1,140.84 | 60.58 | 60.58
            """,
        ),
        SampleBill(
            "tax columns no taxable word", "1,262.00",
            """
            MART
            Net Amount | 1,262.00
            GST% | Value | CGST | SGST
            5% | 647.62 | 16.19 | 16.19
            18% | 493.22 | 44.39 | 44.39
            Total | 1,140.84 | 60.58 | 60.58
            """,
        ),
        SampleBill(
            "tax table with one misread", "1,262.00",
            """
            MART
            Total | 1,262.00
            CGST | 60.58
            SGST | 60.53
            Total | 121.16
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "hsn summary", "1,262.00",
            """
            MART
            Total | 1,262.00
            HSN Summary
            1006 | 647.62 | 32.38
            3401 | 493.22 | 88.78
            Total | 1,140.84 | 121.16
            """,
        ),
        SampleBill(
            "total savings lists", "1,262.00",
            """
            MART
            Total | 1,262.00
            Product discount | 100.00
            Coupon | 50.00
            Total | 150.00
            """,
        ),
        SampleBill(
            "total savings list named", "1,262.00",
            """
            MART
            Total MRP | 1,412.00
            Total | 1,262.00
            Your savings
            Product discount | 100.00
            Coupon | 50.00
            Total savings | 150.00
            """,
        ),
        SampleBill(
            "discount on top misread", null,
            """
            MART
            Total | 1,000.00
            Discount | 100.00
            Total | 100.00
            """,
        ),
        SampleBill(
            "payments listed with a total", "1,262.00",
            """
            MART
            Total | 1,262.00
            Cash | 262.00
            Card | 1,000.00
            Total | 1,262.00
            """,
        ),
        SampleBill(
            "payments listed with a total paid", "1,262.00",
            """
            MART
            Grand Total | 1,262.00
            Cash | 262.00
            Card | 1,000.00
            Total Paid | 1,262.00
            """,
        ),
        SampleBill(
            "train tatkal with card", "1,415.00",
            """
            Ticket Fare | 1,245.00
            Tatkal charge | 170.00
            Card | 1,415.00
            """,
        ),
        SampleBill(
            "train with gst and unknown", "1,310.25",
            """
            Ticket Fare | 1,205.00
            Superfast | 45.00
            GST | 60.25
            Total Amount | 1,310.25
            """,
        ),
        SampleBill(
            "train with gst and unknown, paid", "1,310.25",
            """
            Ticket Fare | 1,205.00
            Superfast | 45.00
            GST | 60.25
            Amount Paid | 1,310.25
            """,
        ),
        SampleBill(
            "base fare cut", null,
            """
            Ticket Fare | 1,205.00
            Superfast | 45.00
            """,
        ),
        SampleBill(
            "room and extras", "4,120.00",
            """
            HOTEL SEA BREEZE
            Room Tariff | 3,500.00
            Extra bed | 500.00
            Water bottle | 120.00
            Paid | 4,120.00
            """,
        ),
        SampleBill(
            "clinic, paid cash", "760.00",
            """
            Doctor Fee | 500.00
            Dressing | 260.00
            Cash | 760.00
            """,
        ),
        SampleBill(
            "clinic, received", "760.00",
            """
            Consultation Amount | 500.00
            Dressing | 260.00
            Received Amount | 760.00
            """,
        ),
        SampleBill(
            "one fare, cash more", "142.00",
            """
            Fare | 142.00
            Cash | 200.00
            Change | 58.00
            """,
        ),
        SampleBill(
            "one fare, cash more, change lost", "142.00",
            """
            Fare | 142.00
            Cash | 200.00
            """,
        ),
        SampleBill(
            "fare, extras, cash more with change", "545.00",
            """
            Fare | 500.00
            Reservation | 20.00
            Superfast | 25.00
            Cash | 600.00
            Change | 55.00
            """,
        ),
        SampleBill(
            "fare, extras, cash more, change lost", null,
            """
            Fare | 500.00
            Reservation | 20.00
            Superfast | 25.00
            Cash | 600.00
            """,
        ),
        SampleBill(
            "total and note coin", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Cash | 550.00
            Change | 100.00
            """,
        ),
        SampleBill(
            "total, parking slip attached", null,
            """
            Total | 450.00
            Parking | 30.00
            Total | 30.00
            """,
        ),
        SampleBill(
            "two bills", null,
            """
            KUMAR STORES
            Rice | 450.00
            Total | 450.00
            SRI STORES
            Oil | 300.00
            Soap | 100.00
            Total | 400.00
            """,
        ),
        SampleBill(
            "one thousand signed, dollars", "1,250.00",
            """
            Total | $1 250.00
            """,
            mayBeEmpty = true,
            form = "USD", currency = "USD",
        ),
        SampleBill(
            "signed EUR", "1250.00",
            """
            Total | €1 250.00
            """,
            mayBeEmpty = true,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "INR code", "1,250.00",
            """
            Total | INR 1 250.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "sign with slash dash", "1,250",
            """
            Total | Rs. 1 250/-
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "pack with weight", "20",
            """
            CRUNCHY CHIPS
            MRP ₹20 100 g
            """,
            printed = true,
        ),
        SampleBill(
            "pack with weight no space", "20",
            """
            CRUNCHY CHIPS
            MRP Rs. 20 100g
            """,
            printed = true,
        ),
        SampleBill(
            "pack price and per", "45.00",
            """
            AMBER SOAP
            MRP Rs. 45.00 (incl. of all taxes)
            Net wt 100 g
            Packing date 11/2026
            """,
            printed = true,
        ),
        SampleBill(
            "tag", "1,299.00",
            """
            VASTRA
            Kurta
            MRP ₹1 299.00
            """,
            printed = true,
        ),
        SampleBill(
            "rate and amount one line", "100.00",
            """
            KUMAR STORES
            Rice Rs. 50 100.00
            Total 100.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "amount words one line", "1,250",
            """
            Paid ₹1 250 to Kumar Stores
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "voucher number", "450.00",
            """
            KUMAR STORES
            Voucher No 4821
            Total | 450.00
            """,
        ),
        SampleBill(
            "voucher code", "450.00",
            """
            KUMAR STORES
            Total | 500.00
            Voucher code SAVE50
            Voucher discount | 50.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "cash voucher heading", "450.00",
            """
            CASH VOUCHER
            Voucher No: 118
            Paid to Asha
            Amount | 450.00
            """,
        ),
        SampleBill(
            "payment voucher", "450.00",
            """
            PAYMENT VOUCHER
            Amount Rs. 450.00
            """,
        ),
        SampleBill(
            "bill voucher used", "300.00",
            """
            KUMAR STORES
            Bill Amount | 500.00
            Voucher used | 200.00
            Payable | 300.00
            """,
        ),
        SampleBill(
            "free gift item", "450.00",
            """
            KUMAR STORES
            Rice | 450.00
            Steel spoon | 40.00 | FREE
            Total | 450.00
            """,
        ),
        SampleBill(
            "free gift item before", "450.00",
            """
            KUMAR STORES
            Rice | 450.00
            Steel spoon | FREE | 40.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "buy one get one", "450.00",
            """
            KUMAR STORES
            Soap Buy 1 Get 1 Free | 450.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "free delivery line", "450.00",
            """
            KUMAR STORES
            Item total | 450.00
            Free delivery | 0.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "delivery free text after threshold", "474.00",
            """
            KUMAR STORES
            Item total | 450.00
            Delivery fee (free above 499) | 24.00
            Total | 474.00
            """,
        ),
        SampleBill(
            "delivery discount", "450.00",
            """
            KUMAR STORES
            Item total | 450.00
            Delivery fee | 25.00
            Delivery discount | -25.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "delivery free minus", "450.00",
            """
            KUMAR STORES
            Item total | ₹450.00
            Delivery fee | ₹25.00
            Free delivery | -₹25.00
            Total | ₹450.00
            """,
        ),
        SampleBill(
            "surge waived off", "455.00",
            """
            KUMAR STORES
            Item total | 450.00
            Surge fee | 20.00 | Waived off
            Platform fee | 5.00
            Total | 455.00
            """,
        ),
        SampleBill(
            "rounding up by a rupee", "450.00",
            """
            KUMAR STORES
            Total | 449.00
            Round off | 1.00
            Net | 450.00
            """,
        ),
        SampleBill(
            "rounding to five", "450.00",
            """
            KUMAR STORES
            Total | 448.00
            Round off | 2.00
            Net | 450.00
            """,
        ),
        SampleBill(
            "rounded down to ten", "440.00",
            """
            KUMAR STORES
            Total | 448.00
            Round off | -8.00
            Net Amount | 440.00
            """,
        ),
        SampleBill(
            "rounded off no unrounded", "211.00",
            """
            KUMAR STORES
            Items | 2
            Rounded off | 211.00
            """,
        ),
        SampleBill(
            "round off zero", "211.00",
            """
            KUMAR STORES
            Total | 211.00
            Round off | 0.00
            """,
        ),
        SampleBill(
            "rounded amount payable", "211.00",
            """
            KUMAR STORES
            Bill Amount | 211.20
            Rounded Amount Payable | 211.00
            """,
        ),
        SampleBill(
            "fee incl tax then total", "540.00",
            """
            KUMAR STORES
            Total | 500.00
            Delivery charge (incl. GST) | 40.00
            Total | 540.00
            """,
        ),
        SampleBill(
            "total incl gst then gst told", "540.00",
            """
            KUMAR STORES
            Total (incl. GST) | 540.00
            GST | 25.71
            """,
        ),
        SampleBill(
            "gst inclusive note number", "540.00",
            """
            KUMAR STORES
            Total | 540.00
            Incl. GST | 25.71
            """,
        ),
        SampleBill(
            "basic salary-like words", "12,980.00",
            """
            RAJ MOTORS
            Basic Amount | 11,000.00
            GST 18% | 1,980.00
            Total | 12,980.00
            """,
        ),
        SampleBill(
            "basic only then tax", "12,980.00",
            """
            RAJ MOTORS
            Basic | 11,000.00
            GST 18% | 1,980.00
            Total | 12,980.00
            """,
        ),
        SampleBill(
            "basic item with discount and GST", "1,888.00",
            """
            VASTRA FASHIONS
            MENS BASIC TEE | 400.00
            JEANS | 1,400.00
            Discount | 200.00
            GST 18% | 288.00
            Total | 1,888.00
            """,
        ),
        SampleBill(
            "exclusive item", "5,100.00",
            """
            VASTRA FASHIONS
            Exclusive Silk Saree | 4,500.00
            Blouse | 600.00
            Total | 5,100.00
            """,
        ),
        SampleBill(
            "exclusive item discount", "5,000.00",
            """
            VASTRA FASHIONS
            Blouse | 600.00
            Exclusive Silk Saree | 4,500.00
            Discount | 100.00
            Total | 5,000.00
            """,
        ),
        SampleBill(
            "without sugar", "200.00",
            """
            KUMAR STORES
            Juice Without Sugar | 120.00
            Biscuit | 80.00
            Total | 200.00
            """,
        ),
        SampleBill(
            "blade change", "350.00",
            """
            SAW MILL
            Blade change | 200.00
            Labour | 150.00
            Total | 350.00
            Cash | 500.00
            Change | 150.00
            """,
        ),
        SampleBill(
            "tyre change and return", "350.00",
            """
            RAJ MOTORS
            Tyre change | 200.00
            Labour | 150.00
            Total | 350.00
            Cash | 500.00
            Return | 150.00
            """,
        ),
        SampleBill(
            "goods returned", "250.00",
            """
            KUMAR STORES
            Rice | 450.00
            Return | 200.00
            Total | 250.00
            """,
        ),
        SampleBill(
            "goods return with name", "250.00",
            """
            KUMAR STORES
            Rice | 450.00
            Oil Return | 200.00
            Total | 250.00
            """,
        ),
        SampleBill(
            "change above cash", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Change | 50.00
            Cash | 500.00
            """,
        ),
        SampleBill(
            "return journey", "1,100.00",
            """
            BLUE HILLS TRAVELS
            Onward journey | 500.00
            Return journey | 600.00
            Total | 1,100.00
            """,
        ),
        SampleBill(
            "return ticket cash", "1,100.00",
            """
            BLUE HILLS TRAVELS
            Onward Fare | 500.00
            Return Fare | 600.00
            Total | 1,100.00
            Cash | 1,100.00
            """,
        ),
        SampleBill(
            "credit card holder", "799.00",
            """
            VASTRA FASHIONS
            Credit Card Holder | 299.00
            Belt | 500.00
            Total | 799.00
            """,
        ),
        SampleBill(
            "round table", "5,499.00",
            """
            HOME CENTRE
            Round Table | 4,999.00
            Table Cloth | 500.00
            Total | 5,499.00
            """,
        ),
        SampleBill(
            "gift voucher bought", "1,000.00",
            """
            VASTRA FASHIONS
            Gift Voucher | 1,000.00
            Total | 1,000.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "gift card bought, two things", "1,500.00",
            """
            VASTRA FASHIONS
            Gift Card | 1,000.00
            Belt | 500.00
            Total | 1,500.00
            UPI | 1,500.00
            """,
        ),
        SampleBill(
            "tip top rusk", "95.00",
            """
            KUMAR STORES
            Tip Top Rusk | 45.00
            Milk | 50.00
            Total | 95.00
            """,
        ),
        SampleBill(
            "no 1 rice", "540.00",
            """
            KUMAR STORES
            No 1 Rice | 500.00
            Salt | 40.00
            Total | 540.00
            """,
        ),
        SampleBill(
            "day cream", "548.00",
            """
            GLOW SALON
            Day Cream | 299.00
            Night Cream | 249.00
            Total | 548.00
            """,
        ),
        SampleBill(
            "day cream discount", "498.00",
            """
            GLOW SALON
            Day Cream | 299.00
            Night Cream | 249.00
            Discount | 50.00
            Total | 498.00
            """,
        ),
        SampleBill(
            "off by a digit really", null,
            """
            KUMAR STORES
            Rice | 40.00
            Total | 80.00
            """,
        ),
        SampleBill(
            "counts in columns", "90.00",
            """
            HILLS TRANSPORT
            Adult | 3 | 30.00
            Total | 90.00
            """,
        ),
        SampleBill(
            "two rates", "140.00",
            """
            HILLS TRANSPORT
            Adult 2 x 50.00
            Child 2 x 20.00
            Total 140.00
            """,
        ),
        SampleBill(
            "rate then star", "90.00",
            """
            HILLS TRANSPORT
            Adult 3 * 30.00
            Total 90.00
            """,
        ),
        SampleBill(
            "x glued", "90.00",
            """
            HILLS TRANSPORT
            ADULT 3x30.00
            TOTAL 90.00
            """,
        ),
        SampleBill(
            "X caps", "90.00",
            """
            HILLS TRANSPORT
            ADULT 3 X 30.00 = 90.00
            TOTAL 90.00
            """,
        ),
        SampleBill(
            "times misread total", null,
            """
            HILLS TRANSPORT
            ADULT 2 x 40.00
            TOTAL 30.00
            """,
        ),
        SampleBill(
            "whole rupees rate", "80",
            """
            HILLS TRANSPORT
            ADULT 2 x 40
            TOTAL 80
            """,
        ),
        SampleBill(
            "toll with gst number", "85.00",
            """
            HIGHWAY TOLL PLAZA
            GSTIN 29ABCDE1234F1Z5
            Fee: Rs. 85.00
            Vehicle KA05HB4821
            """,
        ),
        SampleBill(
            "toll both", "125.00",
            """
            HIGHWAY TOLL PLAZA
            Toll Fee | Rs. 85.00
            Return Fee | Rs. 40.00
            Total | Rs. 125.00
            """,
        ),
        SampleBill(
            "parking hours", "40.00",
            """
            CITY MALL PARKING
            2 hours
            Parking Fee Rs. 40.00
            """,
        ),
        SampleBill(
            "half read app bill", null,
            """
            CURRY LEAF KITCHEN
            Delivery fee ₹40.00
            Platform fee
            GST
            """,
        ),
        SampleBill(
            "half read, fee and total words", null,
            """
            CURRY LEAF KITCHEN
            Item total
            Restaurant charges ₹22.00
            Grand total
            """,
        ),
        SampleBill(
            "payment screen with charge", "450.00",
            """
            Paid ₹450.00
            Asha Tailors
            Fee ₹0.00
            """,
        ),
        SampleBill(
            "payment screen with sentence", "450.00",
            """
            ₹450.00 paid to Asha Tailors
            Banking name: ASHA R
            """,
        ),
        SampleBill(
            "debited", "450.00",
            """
            Payment successful
            ₹450.00 debited from XX4821
            """,
        ),
        SampleBill(
            "money back", "450.00",
            """
            Paid ₹450.00
            You earned cashback ₹10.00
            """,
        ),
        SampleBill(
            "property tax", "2,400.00",
            """
            CITY CORPORATION
            Property tax | 2,400.00
            Total | 2,400.00
            """,
        ),
        SampleBill(
            "water bill lone", "2,400.00",
            """
            CITY CORPORATION
            Water charges: Rs. 2,400.00
            """,
        ),
    )

    /** Ordinary bills, screens and slips on which the amount was wrong or empty before. */
    private val everyday = listOf(
        SampleBill(
            "food app, free delivery, a tip and a donation", "412.00",
            """
            Order ID: 5823 1194 22
            Spice Court
            1 x Paneer Butter Masala | ₹260
            2 x Butter Naan | ₹90
            Item total | ₹350.00
            GST and restaurant charges | ₹28.50
            Delivery partner fee | ₹35.00 | FREE
            Platform fee | ₹10.00
            Tip for delivery partner | ₹20.00
            Donate to a school | ₹3.50
            Grand total | ₹412.00
            Payment Paid via UPI
            """,
        ),
        SampleBill(
            "food app, free before the old fee, and a coupon", "243.00",
            """
            Curry Leaf Kitchen
            Veg Thali x 1 | ₹299.00
            Item Total | ₹299.00
            Order Packing Charges | ₹15.00
            Delivery Fee | FREE | ₹42.00
            Platform fee | ₹6.00
            Coupon Discount (SAVE90) | - ₹90.00
            GST | ₹13.00
            Bill Total | ₹243.00
            """,
        ),
        SampleBill(
            "grocery app, product discount and free delivery", "517",
            """
            Bill details
            MRP | ₹612
            Product discount | -₹104
            Item total | ₹508
            Handling charge | ₹9
            Delivery charge | ₹16 | FREE
            Bill total | ₹517
            Payment method | UPI
            """,
        ),
        SampleBill(
            "grocery app, old prices beside the new ones", "366",
            """
            Saved ₹85 on this order
            Item Total | ₹441 | ₹356
            Handling Fee | ₹15 | ₹10
            Delivery Fee | ₹30 | FREE
            To Pay | ₹366
            """,
        ),
        SampleBill(
            "grocery app, two fees waived", "298",
            """
            Item Total | ₹289
            Delivery Partner Fee | ₹25 | FREE
            Handling Fee | ₹9
            Late Night Fee | ₹15 | FREE
            Order Total | ₹298
            """,
        ),
        SampleBill(
            "pharmacy counter", "412.00",
            """
            HILLVIEW MEDICALS
            D.L.No KA-B12-2214
            Paracet 650 | 2 | 30.90 | 61.80
            Acidol 40 | 1 | 155.20 | 155.20
            Tensol 40 | 1 | 230.50 | 230.50
            Sub Total | 447.50
            Less Disc 8% | 35.80
            Net Amt | 411.70
            R.Off | 0.30
            Net Payable | 412.00
            """,
        ),
        SampleBill(
            "supermarket, a tax table with its own total", "845.50",
            """
            FRESH MART
            FARM BUTTER 500G | 285.00
            ATTA 10KG | 560.50
            TOTAL | 845.50
            CASH | 1000.00
            CHANGE | 154.50
            TAX RATE | TAXABLE | TAX AMT
            5% | 533.81 | 26.69
            12% | 254.46 | 30.54
            TOTAL | 788.27 | 57.23
            """,
        ),
        SampleBill(
            "more tax totals names", "845.50",
            """
            FRESH MART
            FARM BUTTER 500G | 285.00
            ATTA 10KG | 560.50
            TOTAL | 845.50
            Tax Component
            CGST | 28.62
            SGST | 28.61
            Total | 57.23
            """,
        ),
        SampleBill(
            "tax total with words", "845.50",
            """
            FRESH MART
            TOTAL | 845.50
            CGST | 28.62
            SGST | 28.61
            Total Tax | 57.23
            """,
        ),
        SampleBill(
            "tax slabs", "845.50",
            """
            FRESH MART
            FARM BUTTER 500G | 285.00
            ATTA 10KG | 560.50
            TOTAL | 845.50
            Tax Slab Wise
            GST@5% | 26.69
            GST@12% | 30.54
            Total | 57.23
            """,
        ),
        SampleBill(
            "rail ticket, insurance taken off", "1,262.65",
            """
            RAIL E-TICKET
            Ticket Fare (Rs.) | 1,245.00
            Rail Convenience Fee (Incl. of GST) | 17.70
            Travel Insurance | -0.05
            Total Fare (all inclusive) | 1,262.65
            """,
        ),
        SampleBill(
            "rail ticket in parts", "1,263.05",
            """
            Ticket Fare | Rs. 1,245.00
            Convenience Fee (Incl. of GST) | Rs. 17.60
            Travel Insurance Premium (Incl. of GST) | Rs. 0.45
            Total Fare | Rs. 1,263.05
            """,
        ),
        SampleBill(
            "bus app", "1,108.00",
            """
            BLUE HILLS TRAVELS
            Base Fare | ₹1,200.00
            Operator discount | -₹120.00
            GST | ₹54.00
            Reservation charges | ₹24.00
            Coupon | -₹50.00
            Total Amount Paid | ₹1,108.00
            """,
        ),
        SampleBill(
            "flight", "6,412.00",
            """
            SKYLINE AIR
            Base fare | ₹5,000
            Fuel charge | ₹650
            Aviation security fee | ₹236
            User development fee | ₹263
            GST | ₹263
            Total airfare | ₹6,412
            """,
        ),
        SampleBill(
            "flight by cells, unknown words", "6,412",
            """
            SKYLINE AIR
            Air fare | ₹5,650
            Aviation security | ₹236
            User development | ₹263
            GST | ₹263
            Amount paid | ₹6,412
            """,
        ),
        SampleBill(
            "cab app, cash", "318.45",
            """
            Thanks for riding
            Trip fare | ₹287.10
            Booking fee | ₹17.00
            Taxes | ₹14.35
            Total | ₹318.45
            Payments
            Cash | ₹318.45
            """,
        ),
        SampleBill(
            "outstation taxi", "3,350.00",
            """
            RAJU TOURS AND TRAVELS
            KM 312 x 13 | 4,056.00
            Driver Batta | 600.00
            Toll | 394.00
            Parking | 300.00
            Total | 5,350.00
            Advance | 2,000.00
            Balance | 3,350.00
            """,
        ),
        SampleBill(
            "fuel slip no sign", "2000.00",
            """
            HIGHWAY FUELS
            Nozzle No 3
            HSD
            Rate | 88.94
            Volume | 22.49
            Sale | 2000.00
            Thank you
            """,
        ),
        SampleBill(
            "fuel with atot", "500.00",
            """
            HIGHWAY FUELS
            Petrol
            RATE | 102.86
            SALE | Rs. 500.00
            VOLUME | 4.86
            ATOT 12831122.50
            VTOT 124221.44
            """,
        ),
        SampleBill(
            "hotel", "7,840.00",
            """
            HOTEL SEA BREEZE
            Room charges 2 nights | 7,000.00
            CGST 6% | 420.00
            SGST 6% | 420.00
            Total | 7,840.00
            Advance received | 0.00
            Balance | 7,840.00
            """,
        ),
        SampleBill(
            "hotel with advance", "5,840.00",
            """
            HOTEL SEA BREEZE
            Room Rent | 7,000.00
            CGST 6% | 420.00
            SGST 6% | 420.00
            Grand Total | 7,840.00
            Less Advance | 2,000.00
            Balance Payable | 5,840.00
            """,
        ),
        SampleBill(
            "hotel refundable deposit", "9,000.00",
            """
            SUNRISE HOSTEL
            Rent | 7,000.00
            Refundable deposit | 2,000.00
            Total | 9,000.00
            """,
        ),
        SampleBill(
            "restaurant, service charge optional", "1,298.00",
            """
            SPICE COURT
            Paneer Tikka | 1 | 320.00
            Dal Makhani | 1 | 280.00
            Naan | 4 | 200.00
            Jeera Rice | 2 | 300.00
            Food Total | 1,100.00
            Service Charge 10% | 110.00
            CGST 2.5% | 30.25
            SGST 2.5% | 30.25
            GST on SC | 27.50
            Grand Total | 1,298.00
            """,
        ),
        SampleBill(
            "restaurant food and liquor, simple", "2,200.00",
            """
            BREW HOUSE
            Food Total | 850.00
            Bar Total | 1,350.00
            Net Amount | 2,200.00
            """,
        ),
        SampleBill(
            "restaurant rounded", "211.00",
            """
            MORNING TIFFIN
            Idli | 2 | 80.00
            Vada | 1 | 45.00
            Coffee | 2 | 76.14
            Sub Total | 201.14
            CGST | 5.03
            SGST | 5.03
            Total | 211.20
            Rounded Off | 211.00
            """,
        ),
        SampleBill(
            "restaurant tip written", "900.00",
            """
            SPICE COURT
            Total | 850.00
            Tip | 50.00
            Total with Tip | 900.00
            """,
        ),
        SampleBill(
            "American restaurant, tip and tax", "52.68",
            """
            ROUTE 9 DINER
            Burger | $18.50
            Pasta | $22.00
            Subtotal | $40.50
            Tax 8.875% | $3.59
            Tip | $8.59
            Total | $52.68
            """,
            form = "USD", currency = "USD",
        ),
        SampleBill(
            "American signature slip", "48.10",
            """
            ROUTE 9 DINER
            VISA **** 4242
            AMOUNT | $40.10
            TIP | $8.00
            TOTAL | $48.10
            """,
            form = "USD",
        ),
        SampleBill(
            "French cafe, tax told", "34.50",
            """
            CAFE DU COIN
            2 Menu midi | 29,00 €
            1 Vin | 5,50 €
            Total TTC | 34,50 €
            dont TVA 10% | 3,14 €
            CB | 34,50 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "mobile bill", "588.82",
            """
            AIRWAVE
            Monthly rental | 499.00
            CGST 9% | 44.91
            SGST 9% | 44.91
            Total current charges | 588.82
            Previous balance | 0.00
            Amount due | 588.82
            """,
        ),
        SampleBill(
            "mobile recharge", "299",
            """
            Recharge successful
            Plan | ₹299
            Total | ₹299
            Cashback | ₹10
            """,
        ),
        SampleBill(
            "mobile recharge fee", "301",
            """
            Recharge amount | ₹299
            Platform fee | ₹2
            Total amount | ₹301
            """,
        ),
        SampleBill(
            "upi screen, balance shown", "450.00",
            """
            Paid ₹450.00
            Asha Tailors
            Available balance ₹12,480.00
            """,
        ),
        SampleBill(
            "card slip tip", "1,500.00",
            """
            BASE AMOUNT | 1,350.00
            TIP AMOUNT | 150.00
            TOTAL AMOUNT | 1,500.00
            """,
        ),
        SampleBill(
            "cinema tickets with a fee", "611.80",
            """
            MOONLIGHT CINEMAS
            Ticket Price | 2 x 236.00 | 472.00
            Convenience Fee | 118.00
            IGST | 21.80
            Total | 611.80
            """,
        ),
        SampleBill(
            "cinema snacks", "540.00",
            """
            MOONLIGHT CINEMAS
            Popcorn Tub | 320.00
            Cola | 220.00
            Total (Incl. GST) | 540.00
            CGST 2.5% | 12.86
            SGST 2.5% | 12.86
            Total | 25.72
            """,
        ),
        SampleBill(
            "salon", "1,298.00",
            """
            GLOW SALON
            Hair Cut | 600.00
            Hair Spa | 500.00
            Total | 1,100.00
            GST 18% | 198.00
            Net Total | 1,298.00
            """,
        ),
        SampleBill(
            "salon membership", "1,062.00",
            """
            GLOW SALON
            Hair Cut | 600.00
            Hair Spa | 400.00
            Membership benefit | 100.00
            Taxable | 900.00
            GST 18% | 162.00
            Grand Total | 1,062.00
            """,
        ),
        SampleBill(
            "clothes exchange", "500.00",
            """
            VASTRA FASHIONS
            Jeans | 1,999.00
            Total | 1,999.00
            Exchange value | 1,499.00
            Net Payable | 500.00
            """,
        ),
        SampleBill(
            "loyalty points", "1,100.00",
            """
            VASTRA FASHIONS
            Total | 1,200.00
            Points redeemed | 100.00
            Amount to pay | 1,100.00
            Points earned | 11
            """,
        ),
        SampleBill(
            "gift card and card", "200.00",
            """
            VASTRA FASHIONS
            Grand Total | 1,200.00
            Gift Card | 1,000.00
            Card | 200.00
            """,
        ),
        SampleBill(
            "electronics invoice", "24,999.00",
            """
            VOLTA ELECTRONICS
            Headphones | 1 | 21,185.59 | 21,185.59
            CGST 9% | 1,906.70
            SGST 9% | 1,906.70
            Rounding | 0.01
            Invoice Total | 24,999.00
            Amount in words: Twenty four thousand nine hundred ninety nine only
            """,
        ),
        SampleBill(
            "courier, fuel surcharge and tax", "126.00",
            """
            SWIFT COURIER
            Weight 0.500 kg
            Freight | 100.00
            Fuel surcharge | 6.78
            GST 18% | 19.22
            Total | 126.00
            """,
        ),
        SampleBill(
            "lab", "1,350.00",
            """
            CARE DIAGNOSTICS
            CBC | 350.00
            Lipid Profile | 800.00
            Vitamin D | 1,200.00
            Gross Amount | 2,350.00
            Discount | 1,000.00
            Net Amount | 1,350.00
            Paid | 1,350.00
            Balance | 0.00
            """,
        ),
        SampleBill(
            "lab part paid", null,
            """
            CARE DIAGNOSTICS
            Net Amount | 1,350.00
            Paid | 1,000.00
            Balance | 350.00
            """,
        ),
        SampleBill(
            "school fee", "24,500.00",
            """
            SUNRISE SCHOOL
            Tuition Fee | 18,000.00
            Lab Fee | 2,500.00
            Transport Fee | 4,000.00
            Total | 24,500.00
            Received by cheque
            """,
        ),
        SampleBill(
            "society", "4,250.00",
            """
            GREEN APARTMENTS
            Maintenance | 3,500.00
            Water charges | 450.00
            Sinking fund | 300.00
            Total | 4,250.00
            """,
        ),
        SampleBill(
            "corner shop, bare numbers", "385",
            """
            KUMAR STORES
            Rice 2 | 120
            Oil 1 | 165
            Sugar 2 | 100
            Total | 385/-
            """,
        ),
        SampleBill(
            "vegetables by weight", "118.50",
            """
            FRESH VEG
            Tomato 1.250 kg x 30.00 | 37.50
            Onion 2.000 kg x 28.00 | 56.00
            Potato 1.000 kg x 25.00 | 25.00
            Total | 118.50
            """,
        ),
        SampleBill(
            "stall weight only rates", "60.00",
            """
            FRESH VEG
            Tomato 2 x 30.00
            Total | 60.00
            """,
        ),
        SampleBill(
            "wallet above to pay", "180.00",
            """
            CURRY LEAF KITCHEN
            Total | ₹280.00
            Wallet balance used | -₹100.00
            To Pay | ₹180.00
            """,
        ),
        SampleBill(
            "wallet and upi", "180.00",
            """
            CURRY LEAF KITCHEN
            Total | ₹280.00
            Paid from wallet | ₹100.00
            Paid by UPI | ₹180.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "cash and card split", "1,500.00",
            """
            SPICE COURT
            Total | 1,500.00
            Cash | 500.00
            Card | 1,000.00
            """,
        ),
        SampleBill(
            "cash more than bill without change", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Cash | 500.00
            """,
        ),
        SampleBill(
            "leather wallet", "1,499.00",
            """
            VASTRA FASHIONS
            Leather Wallet | 899.00
            Belt | 600.00
            Total | 1,499.00
            """,
        ),
        SampleBill(
            "leather wallet, discount", "1,399.00",
            """
            VASTRA FASHIONS
            Leather Wallet | 899.00
            Belt | 600.00
            Sub Total | 1,499.00
            Discount | 100.00
            Total | 1,399.00
            """,
        ),
        SampleBill(
            "round neck tee", "998.00",
            """
            VASTRA FASHIONS
            Round Neck Tee | 399.00
            V Neck Tee | 599.00
            Total | 998.00
            """,
        ),
        SampleBill(
            "balance bike", "2,000.00",
            """
            TOY TOWN
            Balance Bike | 2,000.00
            Total | 2,000.00
            """,
        ),
        SampleBill(
            "balance bike and bell", "2,150.00",
            """
            TOY TOWN
            Balance Bike | 2,000.00
            Bell | 150.00
            Total | 2,150.00
            UPI | 2,150.00
            """,
        ),
        SampleBill(
            "after shave", "300.00",
            """
            KUMAR STORES
            After Shave Lotion | 250.00
            Soap | 50.00
            Total | 300.00
            """,
        ),
        SampleBill(
            "frying pan sub total", "943.20",
            """
            HOME CENTRE
            Frying Pan | 799.00
            Baking Tin | 249.00
            Sub Total | 1,048.00
            Disc 10% | 104.80
            Total | 943.20
            """,
        ),
        SampleBill(
            "mobile cover", "498.00",
            """
            FONE ZONE
            Mobile Cover | 199.00
            Phone Stand | 299.00
            Total | 498.00
            """,
        ),
        SampleBill(
            "sugar free", "165.00",
            """
            KUMAR STORES
            Sugar Free Gum | 45.00
            Gluten Free Bread | 120.00
            Total | 165.00
            """,
        ),
        SampleBill(
            "a paste with total in its name", "265.00",
            """
            KUMAR STORES
            Dento Total | 145.00
            Soap | 120.00
            Total | 265.00
            """,
        ),
        SampleBill(
            "a paste with total in its name, and a discount", "240.00",
            """
            KUMAR STORES
            Dento Total | 145.00
            Soap | 120.00
            Discount | 25.00
            Total | 240.00
            """,
        ),
        SampleBill(
            "service at a garage", "3,186.00",
            """
            RAJ MOTORS
            General Service | 1,200.00
            Engine Oil | 1,100.00
            Oil Filter | 400.00
            Sub Total | 2,700.00
            CGST 9% | 243.00
            SGST 9% | 243.00
            Total | 3,186.00
            """,
        ),
        SampleBill(
            "gym", "11,988.00",
            """
            IRON HOUSE GYM
            Annual plan | 14,400.00
            Offer discount | 2,412.00
            Total | 11,988.00
            Next payment due 15 Nov 2027
            """,
        ),
        SampleBill(
            "tailoring advance", "1,300.00",
            """
            ASHA TAILORS
            Blouse stitching | 800.00
            Kurta stitching | 1,000.00
            Total | 1,800.00
            Advance | 500.00
            Balance | 1,300.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "laundry", "340.00",
            """
            WHITE WASH
            Shirt 5 x 20.00 | 100.00
            Saree 2 x 120.00 | 240.00
            Total | 340.00
            """,
        ),
        SampleBill(
            "discount after tax", "1,050.00",
            """
            KUMAR STORES
            Total | 1,180.00
            GST 18% (incl.) | 180.00
            Special discount | 130.00
            Net Payable | 1,050.00
            """,
        ),
        SampleBill(
            "tax included words", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Includes CGST | 10.71
            Includes SGST | 10.71
            """,
        ),
        SampleBill(
            "mrp and your price", "450.00",
            """
            KUMAR STORES
            Total MRP Value | 520.00
            Your Savings | 70.00
            Total | 450.00
            """,
        ),
        SampleBill(
            "tea estate invoice", "2,360.00",
            """
            HILL TEA
            Taxable Amount | 2,000.00
            IGST @18% | 360.00
            Total Invoice Value | 2,360.00
            """,
        ),
        SampleBill(
            "total then roundoff then net, whole", "451",
            """
            KUMAR STORES
            Total | 450.60
            Round Off | 0.40
            Net Total | 451
            """,
        ),
        SampleBill(
            "insurance premium", "5,225.00",
            """
            SURAKSHA INSURANCE
            Premium | 5,000.00
            GST | 225.00
            Total Premium | 5,225.00
            """,
        ),
        SampleBill(
            "donation receipt", "501.00",
            """
            HILL TEMPLE TRUST
            Received donation of Rs. 501.00
            """,
        ),
        SampleBill(
            "rent receipt", "15,000",
            """
            RENT RECEIPT
            Received a sum of Rs. 15,000/- from Asha towards rent
            """,
        ),
        SampleBill(
            "doctor fee", "500.00",
            """
            CITY CLINIC
            Consultation Fee Rs. 500.00
            """,
        ),
        SampleBill(
            "exam fee", "1,200.00",
            """
            STATE BOARD
            Exam Fees: ₹1,200.00
            """,
        ),
        SampleBill(
            "whole rupees, total and tax total misread", "236",
            """
            SRI STORES
            Filter Coffee | 936
            Bill Total | 236
            CGST | 9.21
            SGST | 9.21
            Total | 18.42
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "total not read, taxes added up under words", "2,007.40",
            """
            KUMAR STORES
            Tray | 2,007.40
            Total Amt
            Taxes included in above
            GST 5% | 5.29
            GST 18% | 40.18
            Total | 45.47
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "fare, an extra and its price not read, cash", "3,612.00",
            """
            BLUE HILLS TRAVELS
            Onward Fare | 2,800.00
            Extra bed
            Cash collected | 3,612.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "item total and total bill the same with money off between", "422.00",
            """
            SPICE COURT
            Veg Roll | ₹274.00
            Curd Rice | ₹248.00
            Item total | ₹522.00
            Offer applied | -₹100.00
            Total Bill | ₹522.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "petrol slip, litres", "500.00",
            """
            HIGHWAY FUELS
            Pump | 3
            Nozzle | 2
            Rate | 105.26
            Litres | 4.75
            Amount | 500.00
            """,
        ),
        SampleBill(
            "petrol slip, litres below", "500.00",
            """
            HIGHWAY FUELS
            Amount Rs | 500.00
            Sale Ltr | 4.75
            Density | 748.20
            """,
        ),
        SampleBill(
            "gas for a car, by weight", "560.00",
            """
            HIGHWAY FUELS
            CNG Kg | 6.32
            Amount | 560.00
            """,
        ),
        SampleBill(
            "auto slip, kilometres", "85.00",
            """
            CITY AUTO
            Kms | 5.25
            Amount | 85.00
            """,
        ),
        SampleBill(
            "auto slip, the total distance", "85.00",
            """
            CITY AUTO
            Total Distance | 5.25
            Waiting Time | 3.20
            Fare | 85.00
            """,
        ),
        SampleBill(
            "hall by the hour", "1,200.00",
            """
            CITY HALL
            Hours | 1.50
            Amount | 1,200.00
            """,
        ),
        SampleBill(
            "electricity, readings and units", "842.00",
            """
            CITY POWER
            Previous Reading | 4397.00
            Present Reading | 4521.00
            Units Consumed | 124.00
            Sanctioned Load KW | 2.00
            Amount | 842.00
            """,
        ),
        SampleBill(
            "weighing slip", "60.00",
            """
            KUMAR WEIGHTS
            Gross Wt | 1.45
            Tare | 0.20
            Net Wt | 1.25
            Amount | 60.00
            """,
        ),
        SampleBill(
            "courier, the size of the box", "120.00",
            """
            CITY COURIER
            Length | 20.50
            Width | 14.50
            Height | 5.50
            Amount | 120.00
            """,
        ),
        SampleBill(
            "parking, in and out", "40.00",
            """
            CITY PARKING
            In | 10.20
            Out | 12.45
            Amount | 40.00
            """,
        ),
        SampleBill(
            "gas cylinder, base price and taxes below", "790.00",
            """
            CITY GAS
            Amount | 790.00
            Base price | 750.00
            CGST | 20.00
            SGST | 20.00
            """,
        ),
        SampleBill(
            "clinic, what it is made up of below", "650.00",
            """
            CITY CLINIC
            Amount | 650.00
            Consultation | 500.00
            Dressing | 150.00
            """,
        ),
        SampleBill(
            "bus ticket, two adults and a child below", "54.00",
            """
            CITY BUS
            Fare | 54.00
            Adult | 2 | 24.00
            Child | 1 | 6.00
            """,
        ),
        SampleBill(
            "a table's border read as a letter", "500.00",
            """
            CITY AUTO
            Distance | 5.25
            Total l | 500.00
            """,
        ),
        SampleBill(
            "total not read, taxes added up below what was paid", "660.00",
            """
            KUMAR STORES
            Steel Bucket | ₹660.00
            Total (Incl. of taxes)
            UPI | ₹660.00
            (Inclusive of GST)
            GST 5% | ₹23.56
            GST 18% | ₹16.48
            Total | ₹40.04
            """,
        ),
        SampleBill(
            "savings close to the total, a fee not read", "77.00",
            """
            SPICE COURT
            2 x Kumar Total | ₹25.00
            Items total | ₹25.00
            Small cart fee | ₹57.00
            Late night fee
            Platform fee | FREE | ₹14.00
            Voucher | ₹58.00
            Total Amount | ₹77.00
            Total savings | ₹78.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "a fee above a fare, the payment not read", "2,885.00",
            """
            CITY CLINIC
            Consultation Fee | 2,807.00
            Return Fare | 78.00
            Paid
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "a fare and its tax, the payment not read", "4,402.00",
            """
            BLUE HILLS TRAVELS
            Bus Fare | 4,267.00
            GST | 135.00
            Total Paid
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "the only thing with paise, the total lost its point", "523.00",
            """
            SRI STORES
            Tip Top Rusk | 523.00
            Bill Amount | 52300
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "prices with paise, the total lost its point", "474.00",
            """
            PAPER HOUSE
            Voucher Folder | 474.00
            Amount Payable | ₹47400
            """,
            mayBeEmpty = true,
        ),
    )

    val all: List<SampleBill> =
        taxesAndFeesAddedUp + extrasAndPayments + spacesForCommas + freeOfCharge + howMany + vouchers +
            loneSlips + roundings + feesWithTheirTax + namesOfThings + neighbours + everyday
}
