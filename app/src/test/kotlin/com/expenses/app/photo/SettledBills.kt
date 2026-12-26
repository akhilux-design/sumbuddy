package com.expenses.app.photo

/**
 * Made-up bills with a word that the app does not know or that was misread, and small slips, tags and receipts, with bills much like
 * them: the amount is what the bill comes to, or it stays empty. Part of [SampleBills.all].
 */
object SettledBills {
    /** A bill paid in two ways, the first with a word that is not read: the second is not what the bill comes to. */
    private val twoPayments = listOf(
        SampleBill(
            "paid in two ways, meal card and phone", "640.00",
            """
            ANNA FOODS
            Meals | 400.00
            Juice | 240.00
            Total | 640.00
            Sodexo | 500.00
            UPI | 140.00
            """,
        ),
        SampleBill(
            "paid in two ways, cheque and phone", "24,500.00",
            """
            SRI FURNITURE
            Dining Table | 24,500.00
            Grand Total | 24,500.00
            Cheque | 20,000.00
            UPI | 4,500.00
            """,
        ),
        SampleBill(
            "paid in two ways, finance and card", "41,990.00",
            """
            CITY MOBILES
            Laptop | 41,990.00
            Invoice Total | 41,990.00
            BAJAJ FINSERV | 30,000.00
            CREDIT CARD | 11,990.00
            """,
        ),
        SampleBill(
            "paid in two ways, bank transfer and card", "60,000.00",
            """
            CITY COLLEGE
            Total | 60,000.00
            NEFT 12/12/2026 | 40,000.00
            Card | 20,000.00
            """,
        ),
        SampleBill(
            "paid in two ways, meal card and card", "1,284.00",
            """
            GREEN MART
            Groceries | 1,284.00
            Net Amount | 1,284.00
            PLUXEE | 1,000.00
            HDFC CARD | 284.00
            """,
        ),
        SampleBill(
            "paid in two ways, cash misread", "640.00",
            """
            ANNA FOODS
            Meals | 400.00
            Juice | 240.00
            Total | 640.00
            Casb | 500.00
            UPI | 140.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "paid in two ways, phone misread", "640.00",
            """
            ANNA FOODS
            Meals | 400.00
            Juice | 240.00
            Total | 640.00
            VPI | 500.00
            Card | 140.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "a benefit no word tells, then a card", "590.00",
            """
            ANNA FOODS
            Meals | 400.00
            Juice | 240.00
            Total | 640.00
            Member benefit | 50.00
            Card | 590.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "groceries, cash and phone", "845.00",
            """
            SRI LAKSHMI STORES
            Toor Dal | 320.00
            Groundnut Oil | 525.00
            Total | 845.00
            Cash | 500.00
            UPI | 345.00
            """,
        ),
        SampleBill(
            "electronics, exchange before the total", "12,499.00",
            """
            CITY ELECTRONICS
            Washing Machine | 14,499.00
            Less Exchange | 2,000.00
            Net Amount | 12,499.00
            Cheque | 10,000.00
            Cash | 2,499.00
            """,
        ),
        SampleBill(
            "hospital, insurer paid most", null,
            """
            CITY HOSPITAL
            Room Rent | 12,000.00
            Medicines | 4,350.00
            Total Bill | 16,350.00
            Insurer Share | 14,000.00
            Patient Share | 2,350.00
            """,
        ),
        SampleBill(
            "hospital, insurance and payable", "2,350.00",
            """
            CITY HOSPITAL
            Room Rent | 12,000.00
            Medicines | 4,350.00
            Total Bill | 16,350.00
            TPA Approved | 14,000.00
            Net Payable | 2,350.00
            """,
        ),
        SampleBill(
            "food, unknown discount and to pay", "361.00",
            """
            CURRY LEAF KITCHEN
            Item total | 398.00
            Zinger Pass | 37.00
            To Pay | 361.00
            """,
        ),
        SampleBill(
            "sofa, neft and balance due", null,
            """
            WOOD CRAFT
            Sofa Set | 65,000.00
            Total | 65,000.00
            NEFT 04/12/2026 | 40,000.00
            Balance Due | 25,000.00
            """,
        ),
        SampleBill(
            "cheque number whole rupees", "24,500",
            """
            SRI FURNITURE
            Dining Table | 24,500
            Grand Total | 24,500
            Cheque No 445566
            Cheque | 24,500
            """,
        ),
        SampleBill(
            "cheque and its number", "24,500",
            """
            SRI FURNITURE
            Dining Table | 24,500
            Grand Total | 24,500
            Cheque 445566 | 24,500
            """,
        ),
        SampleBill(
            "finance charges are a fee", "10,450.00",
            """
            CITY ELECTRONICS
            Mixer | 10,000.00
            Finance charges | 450.00
            Total | 10,450.00
            Card | 10,450.00
            """,
        ),
        SampleBill(
            "zeta pen", "150.00",
            """
            PEN WORLD
            Zeta Pen | 50.00
            Notebook | 100.00
            Total | 150.00
            """,
        ),
        SampleBill(
            "split by two at a cafe", "700.00",
            """
            CORNER CAFE
            Pasta | 400.00
            Pizza | 300.00
            Total | 700.00
            HDFC Card | 350.00
            ICICI Card | 350.00
            """,
        ),
        SampleBill(
            "paid with two unknown ways", null,
            """
            CORNER CAFE
            Pasta | 400.00
            Pizza | 300.00
            Total | 700.00
            Quikpay | 400.00
            Slicey | 300.00
            """,
        ),
        SampleBill(
            "total and meal pass and the rest by cash with change", "640.00",
            """
            ANNA FOODS
            Meals | 640.00
            Total | 640.00
            Sodexo | 500.00
            Cash | 200.00
            Change | 60.00
            """,
        ),
        SampleBill(
            "bought on instalments, one payment", "24,999.00",
            """
            VISION STORES
            LED TV | 24,999.00
            Total | 24,999.00
            Bajaj Finserv | 24,999.00
            """,
        ),
        SampleBill(
            "hotel, advance by card and rest by upi", "8,000.00",
            """
            HOTEL SEA BREEZE
            Room 2 nights | 7,000.00
            Food | 1,000.00
            Grand Total | 8,000.00
            HDFC Card | 5,000.00
            UPI | 3,000.00
            """,
        ),
        SampleBill(
            "hospital, tpa between total and card", null,
            """
            CITY HOSPITAL
            Room Rent | 12,000.00
            Medicines | 4,350.00
            Total Bill | 16,350.00
            TPA Approved | 14,000.00
            Card | 2,350.00
            """,
        ),
        SampleBill(
            "wallet and phone", "540.00",
            """
            CURRY LEAF KITCHEN
            Item total | 600.00
            Delivery fee | 40.00
            Grand Total | 640.00
            Wallet | 100.00
            UPI | 540.00
            """,
        ),
        SampleBill(
            "gift card, then a card named by its bank", "1,000.00",
            """
            VASTRA FASHIONS
            Kurta | 1,500.00
            Total | 1,500.00
            Gift Card | 500.00
            HDFC Card | 1,000.00
            """,
        ),
        SampleBill(
            "total paid by icici card and cash", "2,000.00",
            """
            VASTRA FASHIONS
            Kurta | 2,000.00
            Net Amount | 2,000.00
            ICICI | 1,500.00
            Cash | 500.00
            """,
        ),
        SampleBill(
            "parking by cash and unknown", "60",
            """
            MALL PARKING
            Level 2
            Slot 12
            Amount | 60
            Cash | 60
            """,
        ),
        SampleBill(
            "card slip with tip", "1,650.00",
            """
            THE COPPER POT
            AMOUNT | Rs. 1,500.00
            TIP | Rs. 150.00
            TOTAL | Rs. 1,650.00
            """,
        ),
    )

    /** The number of things between the sign and the total: "Total Rs. 12 720.00". */
    private val countsBesideTheTotal = listOf(
        SampleBill(
            "count beside a signed total, columns", "720.00",
            """
            UDUPI PARK
            Item Qty Amount
            Idli 6 240.00
            Vada 4 180.00
            Coffee 2 300.00
            Total Rs. 12 720.00
            Thank You
            """,
        ),
        SampleBill(
            "count of 21 beside a signed total", "385.00",
            """
            UDUPI PARK
            Idli 6 275.00
            Vada 4 80.00
            Coffee 11 30.00
            Total Rs. 21 385.00
            """,
        ),
        SampleBill(
            "count beside a signed amount", "720.00",
            """
            UDUPI PARK
            Idli 240.00
            Vada 180.00
            Coffee 300.00
            Amount Rs. 3 720.00
            """,
        ),
        SampleBill(
            "count beside a signed total", "720.00",
            """
            UDUPI PARK
            Idli 240.00
            Vada 180.00
            Coffee 300.00
            Total Rs. 3 720.00
            """,
        ),
        SampleBill(
            "count beside a signed total, paid", "720.00",
            """
            UDUPI PARK
            Idli 240.00
            Vada 180.00
            Coffee 300.00
            Total ₹ 3 720.00
            UPI 720.00
            """,
        ),
        SampleBill(
            "count beside a signed total, taxes after", "756.00",
            """
            UDUPI PARK
            Idli 240.00
            Vada 180.00
            Coffee 300.00
            Total INR 3 720.00
            CGST 18.00
            SGST 18.00
            Grand Total 756.00
            Cash 756.00
            """,
        ),
        SampleBill(
            "thousands with a space, twice", "1,250.00",
            """
            UDUPI PARK
            Room Rs. 1 250.00
            Total Rs. 1 250.00
            """,
        ),
        SampleBill(
            "count before sign, whole", "720",
            """
            UDUPI PARK
            Idli | 6 | 240
            Vada | 4 | 180
            Coffee | 2 | 300
            Total 12 ₹720
            """,
        ),
        SampleBill(
            "count after sign, no items", null,
            """
            UDUPI PARK
            Total Rs. 12 720.00
            Thank you
            """,
        ),
        SampleBill(
            "comma lost with items", "1,276.00",
            """
            KUMAR STORES
            Rice | 850.00
            Oil | 426.00
            Total Rs. 1 276.00
            """,
        ),
        SampleBill(
            "comma lost, three items beside", "3,720.00",
            """
            KUMAR STORES
            Rice | 2,850.00
            Oil | 426.00
            Ghee | 444.00
            Total Rs. 3 720.00
            """,
        ),
        SampleBill(
            "comma lost with taxes", "1,276.00",
            """
            SPICE COURT
            Sub Total | Rs. 1 215.24
            CGST 2.5% | Rs. 30.38
            SGST 2.5% | Rs. 30.38
            Grand Total | Rs. 1 276.00
            """,
        ),
        SampleBill(
            "comma lost and card", "3,720.00",
            """
            KUMAR STORES
            Total Rs. 3 720.00
            Card Rs. 3 720.00
            """,
        ),
        SampleBill(
            "supermarket, item count in the total", "1,234.00",
            """
            GREEN MART
            Rice 5kg | 1 | 640.00
            Oil 1L | 2 | 594.00
            Total 3 1,234.00
            """,
        ),
        SampleBill(
            "total inr with pieces, table with rates", "1,650.00",
            """
            SHREE GARMENTS
            Shirt | 2 | 450.00 | 900.00
            Vest | 5 | 150.00 | 750.00
            Total INR 7 1,650.00
            """,
        ),
        SampleBill(
            "total rs and pieces under a thousand", "750.00",
            """
            SHREE GARMENTS
            Vest | 5 | 150.00 | 750.00
            Total Rs. 5 750.00
            """,
        ),
        SampleBill(
            "total rs, one thing", "640.00",
            """
            GREEN MART
            Rice 5kg | 1 | 640.00
            Total Rs. 1 640.00
            """,
        ),
        SampleBill(
            "comma lost, one thing above", "1,640.00",
            """
            GREEN MART
            Rice 25kg | 1 | 1,640.00
            Total Rs. 1 640.00
            """,
        ),
        SampleBill(
            "bakery with tray and unit words", "1,150.00",
            """
            SWEET CORNER
            Kaju Katli | 1 kg | 900.00 | kg | 900.00
            Samosa | 10 pcs | 25.00 | pcs | 250.00
            Total | 1,150.00
            """,
        ),
    )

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

    /** What is left below a total, a discount or a fee, in words that are not read. */
    private val discountsBelowTheTotal = listOf(
        SampleBill(
            "after discount below the bill amount", "2,250.00",
            """
            MOBILE CARE
            Display replacement | 2,500.00
            Bill Amount | 2,500.00
            Discount | 250.00
            After Discount | 2,250.00
            """,
        ),
        SampleBill(
            "net misread below the bill amount", "1,116.00",
            """
            GREEN MART
            Rice | 840.00
            Oil | 400.00
            Bill Amount | 1,240.00
            Discount 10% | 124.00
            Net Arnount | 1,116.00
            """,
        ),
        SampleBill(
            "net payable misread below the grand total", "1,116.00",
            """
            CURTAIN HOUSE
            Curtain cloth | 840.00
            Stitching | 400.00
            Grand Total | 1,240.00
            Discount | 124.00
            Net Payble | 1,116.00
            """,
        ),
        SampleBill(
            "net value below the grand total", "1,116.00",
            """
            CURTAIN HOUSE
            Curtain cloth | 840.00
            Stitching | 400.00
            Grand Total | 1,240.00
            Discount | 124.00
            Net Value | 1,116.00
            """,
        ),
        SampleBill(
            "final below the total bill", "1,116",
            """
            CURTAIN HOUSE
            Curtain cloth | 840
            Stitching | 400
            Total Bill | 1,240
            Coupon | 124
            Final | 1,116
            """,
        ),
        SampleBill(
            "bill amount, discount, net unreadable", null,
            """
            GREEN MART
            Rice | 840.00
            Oil | 400.00
            Bill Amount | 1,240.00
            Discount | 124.00
            Net Arnount
            """,
        ),
        SampleBill(
            "grand total, discount told below", "1,116.00",
            """
            GREEN MART
            Rice | 840.00
            Oil | 400.00
            Discount | 124.00
            Grand Total | 1,116.00
            Total Discount | 124.00
            """,
        ),
        SampleBill(
            "discount and round off to a misread word", "1,116.00",
            """
            GREEN MART
            Rice | 840.50
            Oil | 400.00
            Bill Amount | 1,240.50
            Discount | 124.05
            Round off | -0.45
            Net Arnount | 1,116.00
            """,
        ),
        SampleBill(
            "discount rounded without a word", "1,116.00",
            """
            GREEN MART
            Rice | 840.50
            Oil | 400.00
            Bill Amount | 1,240.50
            Discount | 124.05
            Net Arnount | 1,116.00
            """,
        ),
        SampleBill(
            "discount, then paid the rest", "2,250.00",
            """
            MOBILE CARE
            Display replacement | 2,500.00
            Bill Amount | 2,500.00
            Discount | 250.00
            After Discount | 2,250.00
            Cash | 2,300.00
            Change | 50.00
            """,
        ),
        SampleBill(
            "sub total misread total", "540.00",
            """
            CURRY LEAF KITCHEN
            Item total | 500.00
            Delivery fee | 40.00
            Tctal | 540.00
            """,
        ),
        SampleBill(
            "fare, reservation, unread word for the total", "585",
            """
            SOUTH EXPRESS TRAVELS
            Fare | 500
            Reservation | 40
            Superfast | 45
            Tctal | 585
            """,
        ),
        SampleBill(
            "fare with extras, no total", null,
            """
            SOUTH EXPRESS TRAVELS
            Fare | 500.00
            Reservation | 40.00
            Superfast | 45.00
            """,
        ),
        SampleBill(
            "taxi with toll", "438.00",
            """
            CITY CABS
            Trip Fare | 398.00
            Toll | 40.00
            Tctal | 438.00
            """,
        ),
        SampleBill(
            "discount below grand total, net amt misread", "950.00",
            """
            VASTRA FASHIONS
            Kurta | 1,000.00
            Grand Total | 1,000.00
            Special Discount | 50.00
            Nel Amt | 950.00
            Card | 950.00
            """,
        ),
        SampleBill(
            "two discounts and an unnamed rest", "1,700.00",
            """
            VASTRA FASHIONS
            Saree | 2,000.00
            Bill Amount | 2,000.00
            Discount | 200.00
            Coupon | 100.00
            Amt after all | 1,700.00
            """,
        ),
        SampleBill(
            "discount and gst then a misread total", "1,062.00",
            """
            VASTRA FASHIONS
            Saree | 1,000.00
            Sub Total | 1,000.00
            Discount | 100.00
            GST 18% | 162.00
            Tolol | 1,062.00
            """,
        ),
        SampleBill(
            "grand total with the discount in it", "900.00",
            """
            VASTRA FASHIONS
            Saree | 1,000.00
            Discount | 100.00
            Grand Total | 900.00
            Your discount today | 100.00
            """,
        ),
        SampleBill(
            "total discounts with a minus, no total after", null,
            """
            SHOP ONLINE
            Total Product Price | ₹482
            Total Discounts | -₹50
            """,
        ),
    )

    /** Slips with one amount beside a seat, a lane, a nozzle or a rate. */
    private val smallSlips = listOf(
        SampleBill(
            "fuel, nozzle, whole rupees", "1000",
            """
            SAI FUELS
            PETROL
            Nozzle | 2
            Rate | 102.92
            Volume | 9.72
            Amount | 1000
            """,
        ),
        SampleBill(
            "gas, rate and weight", "612.72",
            """
            CNG STATION
            Gas Kg | 8.00
            Rate | 76.59
            Amount | 612.72
            """,
        ),
        SampleBill(
            "card slip, version of the machine", "1499.00",
            """
            STORE
            SALE
            AMOUNT Rs. 1499.00
            PAX VER 8.50
            """,
        ),
        SampleBill(
            "bus, seat", "354",
            """
            CITY BUS
            Seat 14
            Fare 354
            """,
        ),
        SampleBill(
            "parking, slot", "60",
            """
            MALL PARKING
            Slot 12
            Amount 60
            """,
        ),
        SampleBill(
            "bus, stage", "22",
            """
            CITY BUS
            Stage 4
            Fare 22
            """,
        ),
        SampleBill(
            "toll, lane", "85",
            """
            TOLL PLAZA
            Lane 3
            Amount 85
            """,
        ),
        SampleBill(
            "parking, level", "60",
            """
            MALL PARKING
            Level 2
            Amount 60
            """,
        ),
        SampleBill(
            "fare and seat", "640",
            """
            KSRTC
            Seat 14
            Coach 1145
            Fare | 640
            """,
        ),
        SampleBill(
            "fuel, signs on the amount", "1,000.00",
            """
            HIGHWAY FUELS
            Nozzle 4
            Petrol
            Rate | 102.92
            Volume | 9.72
            Amount | Rs. 1,000.00
            """,
        ),
        SampleBill(
            "ev charging", "212.40",
            """
            EV CHARGE POINT
            Energy | 11.80
            Tariff | 18.00
            Amount | 212.40
            """,
        ),
        SampleBill(
            "fuel, lpg auto", "540.00",
            """
            AUTO GAS
            Rate | 54.00
            Ltrs | 10.00
            Amount | 540.00
            """,
        ),
        SampleBill(
            "fuel with a slip number", "500",
            """
            HIGHWAY FUELS
            Slip 4821
            Petrol
            Rate | 102.92
            Volume | 4.86
            Amount | 500
            """,
        ),
        SampleBill(
            "parking with hours and rate", "60",
            """
            MALL PARKING
            Hours 3
            Rate 20
            Amount 60
            """,
        ),
        SampleBill(
            "fare in signs and an unknown charge in signs", null,
            """
            CITY CABS
            Fare | ₹300.00
            Night | ₹60.00
            """,
        ),
        SampleBill(
            "fare, unknown charge and card", "360.00",
            """
            CITY CABS
            Fare | ₹300.00
            Night | ₹60.00
            Card | ₹360.00
            """,
        ),
        SampleBill(
            "bus slip whole, pay phone", "118",
            """
            CITY BUS
            Route 335
            Stage 4 to 12
            Pax 2
            Fare 118
            UPI 118
            """,
        ),
    )

    /** A rate or a price that is a hundredth of a total in whole rupees, and totals that did lose their point. */
    private val hundredths = listOf(
        SampleBill(
            "fuel, rate a hundredth of the amount", "1000",
            """
            SHREE FUELS
            PETROL
            Rate | 100.00
            Litres | 10.00
            Amount | 1000
            """,
        ),
        SampleBill(
            "copies, price a hundredth of the total", "200",
            """
            SAI XEROX
            A4 copies | 100 | 2.00
            Total | 200
            """,
        ),
        SampleBill(
            "fuel, point lost", null,
            """
            HIGHWAY FUELS
            Petrol
            Rate | 102.92
            Volume | 9.72
            Amount | 100038
            """,
        ),
        SampleBill(
            "xerox with prices", "230.00",
            """
            SAI XEROX
            A4 copies | 100 | 2.00
            Binding | 1 | 30.00
            Total | 230.00
            """,
        ),
        SampleBill(
            "xerox whole total", "230",
            """
            SAI XEROX
            A4 copies | 100 | 2.00
            Binding | 1 | 30.00
            Total | 230
            """,
        ),
        SampleBill(
            "point lost with quantity", null,
            """
            SAI STORES
            Sugar | 2 | 46.00
            Total | 9200
            """,
        ),
        SampleBill(
            "photocopy, rate a hundredth", "500",
            """
            SAI XEROX
            Colour copies | 100 | 5.00
            Total | 500
            """,
        ),
        SampleBill(
            "milk card, thirty litres", "1800",
            """
            NANDINI DAIRY
            Milk 30 | 60.00
            Total | 1800
            """,
        ),
        SampleBill(
            "point lost of a lone item", null,
            """
            PEN WORLD
            Pen Set | 480.00
            Total | 48000
            """,
        ),
        SampleBill(
            "a count and a fee make a hundredth of the total by chance", "3,211",
            """
            MADE UP STORES
            Cotton Kurta | 1,056
            Notebook | 557
            Umbrella | 1 | 543
            Sunflower Oil 1L | 2 | 696
            Items | 4
            Sub-Total | 2,852
            CGST 6.0 | 171
            SGST 6.0 | 171
            Delivery fee | 8
            Packing charges | 9
            Total | 3,211
            GST Details
            GST% | Taxable | CGST | SGST | Total
            5 | 3057.76 | 76.44 | 76.44 | 3210.64
            Total | 3057.76 | 76.44 | 76.44 | 3210.64
            """,
        ),
    )

    /** A small number in a line above the items: a class, guests, a room. */
    private val headings = listOf(
        SampleBill(
            "fee receipt, class", "1,500",
            """
            FEE RECEIPT
            Student: Anu
            Class 8
            Tuition fee Dec 2026 | 1,500
            Total | 1,500
            """,
        ),
        SampleBill(
            "mess, number of guests", "480",
            """
            ANNA MESS
            Pax 2
            Veg Meals | 480
            Total | 480
            """,
        ),
        SampleBill(
            "flat number above", "480",
            """
            ANNA MESS
            Flat 4
            Water | 480
            Total | 480
            """,
        ),
        SampleBill(
            "lodge, room and nights", "2480",
            """
            SEA LODGE
            Room 4
            Nights 2
            Stay | 2480
            Total | 2480
            """,
        ),
        SampleBill(
            "school, class and two fees", "1,850",
            """
            SCHOOL FEE RECEIPT
            Class 8
            Tuition fee | 1,500
            Bus fee | 350
            Total | 1,850
            """,
        ),
        SampleBill(
            "mess, pax and two things", "520",
            """
            ANNA MESS
            Pax 2
            Veg Meals | 480
            Curd | 40
            Total | 520
            """,
        ),
        SampleBill(
            "mess, total a digit off", null,
            """
            ANNA MESS
            Veg Meals | 480
            Curd | 40
            Total | 560
            """,
        ),
        SampleBill(
            "hostel, room and mess", "6,300",
            """
            SUNRISE HOSTEL
            Room 4
            Rent | 4,500
            Mess | 1,800
            Total | 6,300
            """,
        ),
        SampleBill(
            "clinic, token and age", "550",
            """
            CITY CLINIC
            Token 14
            Age 34
            Consultation | 400
            Injection | 150
            Total | 550
            """,
        ),
        SampleBill(
            "total a digit off below a room number", null,
            """
            SUNRISE HOSTEL
            Room 4
            Rent | 4,500
            Mess | 1,800
            Total | 6,800
            """,
        ),
    )

    /** A table of taxes without its heading below the bill's total. */
    private val taxTables = listOf(
        SampleBill(
            "tax table without a heading, two taxes", "5,900.00",
            """
            STEEL WORLD
            Steel Almirah | 5,000.00
            Output CGST | 450.00
            Output SGST | 450.00
            Total | 1 nos | ₹ 5,900.00
            9403 | 5,000.00 | 9% | 450.00 | 9% | 450.00 | 900.00
            Total | 5,000.00 | 450.00 | 450.00 | 900.00
            """,
        ),
        SampleBill(
            "tax table without heading, igst", "11,800.00",
            """
            STEEL WORLD
            Office Table | 10,000.00
            IGST 18% | 1,800.00
            Total | ₹ 11,800.00
            9403 | 10,000.00 | 18% | 1,800.00 | 1,800.00
            Total | 10,000.00 | 1,800.00 | 1,800.00
            """,
        ),
        SampleBill(
            "tax table without heading, half read", "5,900.00",
            """
            STEEL WORLD
            Steel Almirah | 5,000.00
            Output CGST | 450.00
            Output SGST | 450.00
            Total | ₹ 5,900.00
            9403 | 5,000.00 | 450.00 | 450.00
            Total | 5,000.00 | 450.00 | 450.00
            """,
        ),
        SampleBill(
            "gst invoice, table without a heading, two rates", "2,300.00",
            """
            STEEL WORLD
            Rack | 1,000.00
            Lamp | 1,000.00
            CGST | 150.00
            SGST | 150.00
            Total | 2,300.00
            9403 | 1,000.00 | 90.00 | 90.00 | 180.00
            9405 | 1,000.00 | 60.00 | 60.00 | 120.00
            Total | 2,000.00 | 150.00 | 150.00 | 300.00
            """,
        ),
    )

    /** "NET" alone: before the taxes, or after a discount. */
    private val beforeTaxes = listOf(
        SampleBill(
            "pub, tax misread", "31.50",
            """
            THE OLD PUB
            2 Pint Lager | £11.00
            1 Fish & Chips | £14.50
            1 Side Salad | £6.00
            TOTAL | £31.50
            VISA CONTACTLESS | £31.50
            VOT @ 20% | £5.25
            NET | £26.25
            """,
            form = "GBP",
        ),
        SampleBill(
            "pub, no total", "31.50",
            """
            THE OLD PUB
            2 Pint Lager | £11.00
            1 Fish & Chips | £14.50
            1 Side Salad | £6.00
            VISA CONTACTLESS | £31.50
            VAT @ 20% | £5.25
            NET | £26.25
            """,
            form = "GBP",
        ),
        SampleBill(
            "pub, total not read", "31.50",
            """
            THE OLD PUB
            2 Pint Lager | £11.00
            1 Fish & Chips | £14.50
            1 Side Salad | £6.00
            TOTAL
            VISA CONTACTLESS | £31.50
            VAT @ 20% | £5.25
            NET | £26.25
            """,
            form = "GBP",
        ),
        SampleBill(
            "uk, net below vat, no card", null,
            """
            THE OLD PUB
            VAT @ 20% | £5.25
            NET | £26.25
            """,
            form = "GBP",
        ),
        SampleBill(
            "uk, vat misread and no card", "31.50",
            """
            THE OLD PUB
            2 Pint Lager | £11.00
            1 Fish & Chips | £14.50
            1 Side Salad | £6.00
            TOTAL | £31.50
            VOT @ 20% | £5.25
            NET | £26.25
            """,
            mayBeEmpty = true,
            form = "GBP",
        ),
        SampleBill(
            "small printer, net after the discount", "551.00",
            """
            SPICE COURT
            Dosa | 280.00
            Idli | 300.00
            Total | 580.00
            Disc 5% | 29.00
            NET | 551.00
            """,
        ),
        SampleBill(
            "small printer, net after taxes", "588.00",
            """
            SPICE COURT
            Thali | 560.00
            CGST | 14.00
            SGST | 14.00
            NET | 588.00
            """,
        ),
        SampleBill(
            "uk shop, goods and vat below", "31.50",
            """
            THE OLD PUB
            Pie | £12.00
            Ale | £19.50
            Total | £31.50
            Goods | £26.25
            VAT | £5.25
            """,
            form = "GBP",
        ),
        SampleBill(
            "german, netto and mwst below", "23.80",
            """
            BAECKEREI
            Brot | 11,90 €
            Kuchen | 11,90 €
            Summe | 23,80 €
            Netto | 20,00 €
            MwSt 19% | 3,80 €
            EC Karte | 23,80 €
            """,
            form = "EUR",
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

    /** Something above the total is more than it: a price struck out, a thing before its discount, a sum insured, a pump's meters. */
    private val oldPrices = listOf(
        SampleBill(
            "order screen, old price struck out", "13,499",
            """
            Order Confirmed
            moto g64 5G
            ₹13,499 ₹17,999
            Listing price | ₹17,999
            Special price | ₹13,499
            Total amount | ₹13,499
            """,
        ),
        SampleBill(
            "order screen, two prices of a thing", "299",
            """
            Women Kurti
            ₹299 ₹650
            Order Total | ₹299
            """,
        ),
        SampleBill(
            "grocery app, old price beside the new one", "274",
            """
            Bru Coffee | ₹249 ₹310
            Handling charge | ₹9
            Delivery charge | ₹16
            Grand total | ₹274
            """,
        ),
        SampleBill(
            "clothes in a sale, half price in a line nobody knows", "1,199.00",
            """
            CITY TRENDS
            Jacket | 2,398.00
            EOSS 50% | 1,199.00
            Net Amount | 1,199.00
            """,
        ),
        SampleBill(
            "buffet, a club's tenth off", "899.10",
            """
            CITY GRILL
            Lunch Buffet | 999.00
            Dining Club 10% | 99.90
            Total | 899.10
            """,
        ),
        SampleBill(
            "insurance premium, sum assured", "6,218.00",
            """
            CITY LIFE INSURANCE
            Sum Assured | 500000.00
            Premium | 6084.00
            CGST | 67.00
            SGST | 67.00
            Total Amount | 6218.00
            """,
        ),
        SampleBill(
            "fuel, meters above the amount", "500.00",
            """
            HIGHWAY FUELS
            Petrol
            Atot | 45231.00
            Vtot | 987654.32
            Rate | 102.92
            Volume | 4.86
            Amount | 500.00
            """,
        ),
    )

    /** A delivery fee with how far it was, in kilometres. */
    private val feesByTheKilometre = listOf(
        SampleBill(
            "food app, fee for 3.4 kms in the price's line", "356",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery Fee | 3.4 kms ₹35
            Extra discount for you | -₹60
            Platform fee | ₹13
            GST & Restaurant Charges | ₹39
            To Pay | ₹356
            """,
        ),
        SampleBill(
            "food app, fee for 3.4 kms in its own line", "356",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery Fee | 3.4 kms | ₹35
            Extra discount for you | -₹60
            Platform fee | ₹13
            GST & Restaurant Charges | ₹39
            To Pay | ₹356
            """,
        ),
        SampleBill(
            "food app, fee for 5 kms", "370",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery charge for 5 kms | ₹41
            To Pay | ₹370
            """,
        ),
        SampleBill(
            "food app, fee with its kms in brackets", "374",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery fee (2.4 kms) | ₹45
            To Pay | ₹374
            """,
        ),
    )

    /** A delivery that is free, with a minus before its price: it is taken off the fee that is on the bill, or only told. */
    private val freeDeliveries = listOf(
        SampleBill(
            "online order, free delivery taken off", "1,299.00",
            """
            Order Summary
            Items: | ₹1,299.00
            Delivery: | ₹40.00
            Total: | ₹1,339.00
            Free Delivery | -₹40.00
            Order Total: | ₹1,299.00
            """,
        ),
        SampleBill(
            "online order, free delivery and a promotion taken off", "1,049.00",
            """
            Order Summary
            Items: | ₹1,299.00
            Delivery: | ₹40.00
            Total: | ₹1,339.00
            Free Delivery | -₹40.00
            Promotion Applied: | -₹250.00
            Order Total: | ₹1,049.00
            """,
        ),
        SampleBill(
            "food app, free delivery and a platform fee", "342",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery fee | ₹35
            Free delivery | -₹35
            Platform fee | ₹13
            To Pay | ₹342
            """,
        ),
        SampleBill(
            "food app, free delivery that was never added", "342",
            """
            CURRY HOUSE
            Item Total | ₹329
            Delivery fee FREE | -₹35
            Platform fee | ₹13
            To Pay | ₹342
            """,
        ),
        SampleBill(
            "online order, free delivery told below the total", "1,299.00",
            """
            Order Summary
            Items: | ₹1,299.00
            Order Total: | ₹1,299.00
            Free Delivery | -₹40.00
            """,
        ),
    )

    /** "Nett Amt": as sure as "Net Amt", also when a medicine's row reads as an id ("Pan 40"). */
    private val nettAmounts = listOf(
        SampleBill(
            "pharmacy, nett amt and a medicine called like an id", "612.40",
            """
            CITY PHARMACY
            Dolo 650 | 15 | 30.75
            Augmentin 625 | 10 | 204.00
            Pan 40 | 15 | 166.50
            Cetaphil | 1 | 405.00
            Gross Amount | 806.25
            Discount | 193.85
            Nett Amt | 612.40
            """,
        ),
        SampleBill(
            "shop, nett amt before its taxes", "252.00",
            """
            CITY STORES
            Rice | 240.00
            Nett Amt | 240.00
            CGST | 6.00
            SGST | 6.00
            Total | 252.00
            """,
        ),
    )

    /** A pump's slip that calls petrol "MS" or by its brand, and its sum "SALE": the word for the nozzle says what it is. */
    private val fuelByItsShortName = listOf(
        SampleBill(
            "fuel, MS and sale", "1,000.00",
            """
            HIGHWAY FUELS
            NOZL NO: 1
            FUEL: MS
            DENSITY: 743.2 KG/M3
            PRESET: Rs. 1000
            RATE: Rs. 104.21
            SALE: Rs. 1000.00
            VOLUME: 9.60 L
            """,
        ),
        SampleBill(
            "fuel, a brand and sale", "1,000.00",
            """
            HIGHWAY FUELS
            NOZL NO: 1
            FUEL: POWER 95
            DENSITY: 743.2 KG/M3
            PRESET: Rs. 1000
            RATE: Rs. 104.21
            SALE: Rs. 1000.00
            VOLUME: 9.60 L
            """,
        ),
    )

    val all: List<SampleBill> =
        twoPayments + countsBesideTheTotal + tags + discountsBelowTheTotal + smallSlips + hundredths + headings + taxTables +
            beforeTaxes + nothingDue + oldPrices + feesByTheKilometre + freeDeliveries + nettAmounts +
            fuelByItsShortName
}
