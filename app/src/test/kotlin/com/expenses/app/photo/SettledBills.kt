package com.expenses.app.photo

/**
 * Made-up bills with a word that the app does not know or that was misread, and small slips, tags and receipts, with bills much like
 * them: the amount is what the bill comes to, or it stays empty. Part of [SampleBills.all].
 */
object SettledBills {
    /** Tags that say "Price", with other amounts on them, and boards that name no single price. */
    private val tags = listOf(
        SampleBill(
            "price tag, instalment by the month", "14,999",
            """
            SMART TV 32
            Special Price ₹14,999
            EMI from ₹1,250/month
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, instalment starting at", "14,999",
            """
            Price ₹14,999
            EMI starting ₹1,250
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, longer warranty", "3,499",
            """
            MIXER GRINDER
            Our Price Rs. 3,499
            2 Year Extended Warranty Rs. 499
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, a lock beside it", "1,299",
            """
            TROLLEY BAG
            Selling Price Rs. 1,299
            Lock Rs. 150
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, something extra", "120",
            """
            Veg Thali
            Price Rs. 120
            Extra Papad Rs. 10
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, price alone", "499",
            """
            COTTON KURTI
            Price ₹499
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, size", "499.00",
            """
            Price: Rs. 499.00
            Size M
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, special price alone", "14,999",
            """
            SMART TV 32
            Special Price ₹14,999
            """,
            printed = true,
        ),
        SampleBill(
            "price tag, price by weight", "45.00",
            """
            TEA 250G
            Price ₹45.00
            Unit price ₹18.00/100g
            """,
            printed = true,
        ),
        SampleBill(
            "tag sale banner", "499",
            """
            COTTON KURTI
            DIWALI OFFER
            Price ₹499
            Size M
            """,
            printed = true,
        ),
        SampleBill(
            "tag mrp and sale", "899.00",
            """
            RUNNING SHOES
            MRP Rs. 1,499.00
            Sale Price Rs. 899.00
            You save Rs. 600.00
            """,
            printed = true,
        ),
        SampleBill(
            "tag old price no words", null,
            """
            RUNNING SHOES
            ₹2,999
            Sale Price ₹1,499
            """,
        ),
        SampleBill(
            "tag regular and offer", "1,199",
            """
            STEEL BOTTLE
            Regular Price ₹1,599
            Offer Price ₹1,199
            """,
            printed = true,
        ),
        SampleBill(
            "ticket price and unread total", "500",
            """
            GALAXY CINEMAS
            Ticket price ₹250
            Tctal ₹500
            """,
        ),
        SampleBill(
            "fuel board, rate only", null,
            """
            HIGHWAY FUELS
            Petrol
            Rate Rs. 102.92
            """,
        ),
        SampleBill(
            "two prices on a board", null,
            """
            JUICE CORNER
            Price small ₹40
            Price large ₹70
            """,
        ),
        SampleBill(
            "price with fees, total misread", "4,480",
            """
            YOUR BOOKING
            Room price | ₹4,000
            Taxes and fees | ₹480
            Tctal | ₹4,480
            """,
        ),
        SampleBill(
            "price per kg", null,
            """
            FRESH FRUITS
            Price per kg ₹120
            """,
        ),
        SampleBill(
            "mrp and price per unit", "180.00",
            """
            OLIVE SOAP 4 PACK
            MRP Rs. 180.00
            Price per unit Rs. 45.00
            """,
            printed = true,
        ),
        SampleBill(
            "tag, price and offers", "2,499",
            """
            SPORT SHOES
            Best Price ₹2,499
            Bank offer: 10% off
            Free delivery
            """,
            printed = true,
        ),
        SampleBill(
            "tag with price in two lines", "349.00",
            """
            WATER BOTTLE
            PRICE
            ₹349.00
            """,
            printed = true,
        ),
        SampleBill(
            "tag price and mrp inclusive", "899",
            """
            BACKPACK
            MRP ₹1,499
            Our Price ₹899
            Inclusive of all taxes
            """,
            printed = true,
        ),
        SampleBill(
            "tag, price struck", null,
            """
            BACKPACK
            Price ₹1,499 ₹899
            """,
        ),
        SampleBill(
            "tag foreign", "24.90",
            """
            SOMMERHUT
            Price €24.90
            Size M
            """,
            form = "EUR",
            printed = true,
        ),
        SampleBill(
            "tag of a rental, price by the day", null,
            """
            SCOOTER RENTAL
            Price per day ₹450
            Deposit ₹1,000
            """,
        ),
    )

    /** Receipts for money that say nothing is left to pay, and a minus in brackets. */
    private val nothingDue = listOf(
        SampleBill(
            "rent receipt, nothing due", "12,000",
            """
            RENT RECEIPT
            Received a sum of Rs. 12,000/- from Mr Kumar
            towards rent for December 2026
            Balance due: Nil
            """,
        ),
        SampleBill(
            "rent, balance nil and a total", "12,000.00",
            """
            RENT RECEIPT
            Rent | 11,500.00
            Water | 500.00
            Total | 12,000.00
            Paid | 12,000.00
            Balance | Nil
            """,
        ),
        SampleBill(
            "clinic, balance nil without a payment", "600.00",
            """
            CITY CLINIC
            Consultation | 600.00
            Total | 600.00
            Balance Due | NIL
            """,
        ),
        SampleBill(
            "invoice, bracketed minus", "4,756.00",
            """
            SHREE TRADERS
            Steel Rack | 2 nos | 2,500.00 | nos | 5,000.00
            Less : Trade Discount | (-)244.00
            Total | 2 nos | 4,756.00
            """,
        ),
        SampleBill(
            "school receipt, nil balance and fine", "5,250.00",
            """
            CITY SCHOOL
            Term fee | 5,250.00
            Fine | Nil
            Total | 5,250.00
            Balance | Nil
            """,
        ),
        SampleBill(
            "received with thanks and nil due", "4,500",
            """
            MAHILA MANDALI
            Received with thanks Rs. 4,500/-
            Balance: Nil
            """,
        ),
        SampleBill(
            "wages receipt, nothing due", "6,000",
            """
            SALARY RECEIPT
            Paid to Lakshmi Rs. 6,000/-
            for the month of December 2026
            Balance: Nil
            """,
        ),
    )

    val all: List<SampleBill> = tags + nothingDue
}
