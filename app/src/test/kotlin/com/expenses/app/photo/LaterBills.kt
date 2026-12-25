package com.expenses.app.photo

/** Made-up bills written after the rules were, to see whether they hold for bills nobody had in mind. Part of [SampleBills.all]. */
object LaterBills {
    private val inIndia = listOf(
        SampleBill(
            "trader, the discount is printed above both sums", "850.00",
            """
            MANGAL TRADERS
            Rice | 500.00
            Oil | 400.00
            Total Discount | 50.00
            Gross Amount | 900.00
            Net Amount | 850.00
            """,
        ),
        SampleBill(
            "supermarket, taxes grouped above the items and in a table", "1,262.00",
            """
            GREENLEAF HYPERMARKET
            HSN | Particulars | Qty | Rate | Value
            1) CGST @ 2.50%, SGST @ 2.50%
            1006 | SONA RICE 5KG | 1 | 389.00 | 389.00
            1512 | SUN OIL 1L | 2 | 145.50 | 291.00
            2) CGST @ 9.00%, SGST @ 9.00%
            3401 | BATH SOAP 4X100G | 3 | 194.00 | 582.00
            Items: 3 | Qty: 6 | 1,262.00
            <--- GST Breakup Details --->
            GST IND | Taxable Amount | CGST | SGST | CESS | Total Amount
            1) | 647.62 | 16.19 | 16.19 | | 680.00
            2) | 493.22 | 44.39 | 44.39 | | 582.00
            T: | 1,140.84 | 60.58 | 60.58 | | 1,262.00
            *** Saved Rs. 158.00/- On MRP ***
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "supermarket, no word for the total, paid by card", "1,262.00",
            """
            GREENLEAF HYPERMARKET
            SONA RICE 5KG | 1 | 389.00 | 389.00
            SUN OIL 1L | 2 | 145.50 | 291.00
            BATH SOAP 4X100G | 3 | 194.00 | 582.00
            Items: 3 Qty: 6 | 1,262.00
            Card Payment : | 1,262.00
            GST Breakup Details
            GST IND | Taxable Amount | CGST | SGST | CESS | Total Amount
            1) | 647.62 | 16.19 | 16.19 | 680.00
            2) | 493.22 | 44.39 | 44.39 | 582.00
            T: | 1,140.84 | 60.58 | 60.58 | 1,262.00
            Saved Rs. 158.00/- On MRP
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "food app, a waived delivery fee and an offer", "437.80",
            """
            Order Summary
            Spice Court
            2 x Veg Biryani | ₹398
            1 x Raita | ₹45
            Item total | ₹443.00
            GST and restaurant packaging charges | ₹36.80
            Delivery partner fee | ₹35 FREE
            Platform fee | ₹8.00
            Offer applied | -₹50.00
            Paid | ₹437.80
            """,
        ),
        SampleBill(
            "food app, the total beside how it was paid", "312.00",
            """
            ORDER #18420931
            Delivered, 1 item
            Masala Dosa x 2 | ₹280.0
            Item Total | ₹280.00
            Order Packing Charges | ₹12.00
            Platform fee | ₹6.00
            Delivery Partner Fee | ₹44.00
            Discount Applied (TRYNEW) | - ₹44.00
            Taxes | ₹14.00
            Paid Via UPI | BILL TOTAL | ₹312.00
            """,
        ),
        SampleBill(
            "taxi app, the total above its parts", "318.45",
            """
            Thanks for riding, Asha
            Total | ₹318.45
            Trip charge | ₹287.10
            Subtotal | ₹287.10
            Booking fee | ₹17.00
            CGST 2.5% | ₹7.18
            SGST 2.5% | ₹7.17
            Payments
            UPI | ₹318.45
            """,
        ),
        SampleBill(
            "taxi app, the total above its parts, paid in whole rupees", "318.45",
            """
            Total | ₹318.45
            Trip fare | ₹287.10
            Booking fee | ₹17.00
            Taxes | ₹14.35
            Cash | ₹319.00
            """,
        ),
        SampleBill(
            "shoe shop, MRP total and taxes told below", "3,593.00",
            """
            CITY FOOTWEAR
            Invoice No CF/2611/118
            SPORT SHOE BLK 9 | 1 | 3,999.00
            SOCKS 3PK | 1 | 399.00
            MRP Total | 4,398.00
            Discount | 805.00
            Net Amt | 3,593.00
            CGST 9% | 274.04
            SGST 9% | 274.04
            Amount in words: Three thousand five hundred ninety three only
            Tender: Card | 3,593.00
            """,
        ),
        SampleBill(
            "fuel pump, meter readings under the amount", "1,500.00",
            """
            SRI BALAJI FUELS
            Pump No: 03 | Nozzle: 2
            Product: PETROL
            Rate(Rs/L): 102.86
            Volume(L): 14.58
            Amount(Rs): 1500.00
            Atot: 4482910.22
            Vtot: 91822.10
            Vehicle No: KA01AB4821
            """,
        ),
        SampleBill(
            "hospital, a concession of nothing", "3,210.00",
            """
            LOTUS HOSPITAL
            OP BILL
            Consultation | 1 | 700.00 | 700.00
            X-RAY CHEST | 1 | 650.00 | 650.00
            CBC | 1 | 360.00 | 360.00
            Injection charges | 1 | 1,500.00 | 1,500.00
            Bill Amount | 3,210.00
            Concession | 0.00
            Net Amount | 3,210.00
            Amount Paid | 3,210.00
            Balance | 0.00
            """,
        ),
        SampleBill(
            "parking, one amount", "40.00",
            """
            CITY MALL PARKING
            Ticket 004821
            IN 10:20 OUT 12:45
            2 Wheeler
            Amount Rs. 40.00
            """,
        ),
        SampleBill(
            "parking, whole rupees below a number plate", "40",
            """
            CITY MALL PARKING
            Vehicle KA 05 HB 4821
            IN 15/11 10:20
            OUT 15/11 12:45
            Total | 40
            """,
        ),
        SampleBill(
            "tailor, whole rupees", "1,450",
            """
            NEW STYLE TAILORS
            Shirt stitching | 2 | 900
            Pant alteration | 1 | 150
            Blouse | 1 | 400
            Total | 1450
            """,
        ),
        SampleBill(
            "tailor, whole rupees and an advance", "950",
            """
            NEW STYLE TAILORS
            Shirt stitching | 2 | 900
            Pant alteration | 1 | 150
            Blouse | 1 | 400
            Total | 1450
            Advance | 500
            Balance | 950
            """,
        ),
        SampleBill(
            "electricity, charges and net payable", "1,284.00",
            """
            STATE POWER COMPANY
            Units consumed | 164
            Fixed charges | 110.00
            Energy charges | 1,042.60
            FAC charges | 32.80
            Tax 9% | 98.60
            Net payable | 1,284.00
            Due date | 02/12/2026
            """,
        ),
        SampleBill(
            "bar, two totals and three taxes", "2,363.00",
            """
            THE HOPS HOUSE
            Food Total | 1,150.00
            Liquor Total | 900.00
            CGST 2.5% | 28.75
            SGST 2.5% | 28.75
            VAT 10% | 90.00
            Service Charge | 165.50
            Grand Total | 2,363.00
            """,
        ),
        SampleBill(
            "book shop, prices off and rounding down", "745.00",
            """
            READERS CORNER
            Novel | 1 | 499.00 | 449.10
            Pens | 4 | 20.00 | 80.00
            Diary | 1 | 240.00 | 216.00
            Total Amt | 745.10
            Rnd | -0.10
            Net | 745.00
            """,
        ),
        SampleBill(
            "electronics, a bank offer below the total", "23,490.00",
            """
            TAX INVOICE
            43 inch LED TV | 1 | 24,990.00
            Taxable value | 19,523.44
            CGST 14% | 2,733.28
            SGST 14% | 2,733.28
            Total | 24,990.00
            Bank offer | 1,500.00
            EMI card swiped | 23,490.00
            """,
        ),
        SampleBill(
            "hotel, the word total before and after tax", "7,840.00",
            """
            HOTEL LAKEVIEW
            Room 204
            15 Nov Room rent | 3,500.00
            16 Nov Room rent | 3,500.00
            Total | 7,000.00
            CGST 6% | 420.00
            SGST 6% | 420.00
            Total | 7,840.00
            """,
        ),
        SampleBill(
            "kirana, a slip written by hand", "386",
            """
            2 kg sugar | 90
            1 L oil | 145
            soap | 36
            dal 1 kg | 115
            Total = 386
            """,
        ),
        SampleBill(
            "fruit shop, weights in the items", "386.00",
            """
            SRI FRUITS
            Apple 1.2kg | 216.00
            Banana 1 dozen | 60.00
            Grapes 0.5kg | 110.00
            TOTAL Rs | 386.00
            THANK YOU
            """,
        ),
        SampleBill(
            "shopping app, MRP total and two discounts", "1,717.00",
            """
            Price Details (2 Items)
            Total MRP | ₹3,498
            Discount on MRP | -₹1,651
            Coupon Discount | -₹150
            Platform Fee | ₹20
            Total Amount | ₹1,717
            """,
        ),
        SampleBill(
            "grocery app, delivery for free", "523.00",
            """
            Bill details
            MRP | ₹612
            Product discount | -₹98
            Item total | ₹514
            Handling charge | +₹9
            Delivery charges | FREE
            Bill total | ₹523
            """,
        ),
        SampleBill(
            "train app, fees with their tax", "1,488.60",
            """
            Electronic Reservation Slip
            PNR 4218830912
            Ticket Fare | ₹1,465.00
            Convenience Fee (Incl. of GST) | ₹23.60
            Travel Insurance Premium (Incl. of GST) | ₹0.00
            Total Fare (all inclusive) | ₹1,488.60
            """,
        ),
        SampleBill(
            "gym, valid until a day", "9,440.00",
            """
            IRON HOUSE FITNESS
            Membership 6 months | 8,000.00
            GST 18% | 1,440.00
            Total | 9,440.00
            Valid till 14 May 2027
            """,
        ),
        SampleBill(
            "laundry, half paid", "360",
            """
            CLEAN N PRESS
            Shirt | 5 | 20 | 100
            Trouser | 4 | 40 | 160
            Saree | 1 | 100 | 100
            Total pcs | 10
            Total | 360
            Paid | 200
            Balance | 160
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "restaurant, count and sub total in one row", "954.00",
            """
            ANAND BHAVAN
            Item | Qty | Rate | Amt
            Meals | 4 | 160.00 | 640.00
            Coffee | 4 | 35.00 | 140.00
            Vada | 3 | 43.00 | 129.00
            Total Qty: 11 | Sub Total | 909.00
            CGST@2.5 | 22.73
            SGST@2.5 | 22.73
            Round off | -0.46
            Grand Total | ₹954.00
            """,
        ),
        SampleBill(
            "restaurant, a note about the service charge", "1,155.00",
            """
            OLIVE KITCHEN
            Pasta | 1 | 450.00
            Pizza | 1 | 550.00
            Subtotal | 1,000.00
            S.Chrg 10% | 100.00
            CGST 2.5% | 27.50
            SGST 2.5% | 27.50
            Bill Total | 1,155.00
            Service charge is voluntary
            """,
        ),
        SampleBill(
            "phone repair, a warranty below", "1,800",
            """
            Mobile Care
            Display change | 1500
            Labour | 300
            Total Rs. 1800/-
            7 days warranty
            """,
        ),
        SampleBill(
            "bus app, total amount paid", "1,148.00",
            """
            Onward fare | ₹1,200.00
            GST | ₹60.00
            Discount | - ₹112.00
            Total amount paid | ₹1,148.00
            """,
        ),
        SampleBill(
            "post office, two amounts in one line", "82.60",
            """
            POST COUNTER
            Speed Post
            Weight: 240 gms
            Amt: 70.00, Tax: 12.60
            Amt. Paid: 82.60 (Cash)
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "pharmacy, a discount of nothing and rounding up", "287.00",
            """
            SAI MEDICALS
            PARACET 650 | 15 | 30.24
            AZITHRO 500 | 3 | 118.50
            COUGH SYP | 1 | 137.80
            Total | 286.54
            Disc | 0.00
            R.Off | 0.46
            Net Amt | 287.00
            CGST 15.35 SGST 15.35
            Get well soon
            """,
        ),
        SampleBill(
            "pharmacy, rounded without saying so", "258.00",
            """
            SAI MEDICALS
            PARACET 650 | 15 | 30.24
            AZITHRO 500 | 3 | 118.50
            COUGH SYP | 1 | 137.80
            Gross | 286.54
            Disc 10% | 28.65
            Net Amt | 258.00
            """,
        ),
        SampleBill(
            "canteen, what is left in the wallet", "85.00",
            """
            TECH PARK FOOD COURT
            TOKEN NO 118
            Veg Meals | 1 | 85.00
            Amount | 85.00
            Wallet balance | 415.00
            """,
        ),
        SampleBill(
            "payment app, the amount beside a name", "640.00",
            """
            Transaction Successful
            10:22 am on 15 Nov 2026
            Paid to
            Sharma Stores | ₹640
            Banking name: Ramesh Kumar
            Transaction ID T2611151022
            Debited from
            XXXXXX4821 | ₹640
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "jeweller, making charges", "18,540.00",
            """
            GOLD PALACE
            Ring 22K 2.150 g | 15,480.00
            Making charges | 2,520.00
            Total | 18,000.00
            CGST 1.5% | 270.00
            SGST 1.5% | 270.00
            Net payable | 18,540.00
            """,
        ),
        SampleBill(
            "jeweller, old gold taken off", "8,540.00",
            """
            GOLD PALACE
            Ring 22K 2.150 g | 15,480.00
            Making charges | 2,520.00
            Total | 18,000.00
            CGST 1.5% | 270.00
            SGST 1.5% | 270.00
            Net amount | 18,540.00
            Less old gold | 10,000.00
            Amount payable | 8,540.00
            """,
        ),
        SampleBill(
            "school, the sum in words", "14,500.00",
            """
            SUNRISE SCHOOL
            Fee receipt
            Tuition fee | 12,000.00
            Lab fee | 1,500.00
            Library fee | 1,000.00
            Total | 14,500.00
            Rupees fourteen thousand five hundred only
            """,
        ),
        SampleBill(
            "shop, totals before and after tax", "236.00",
            """
            QUICK MART
            Chips | 1 | 20.00
            Juice | 2 | 180.00
            Total before tax | 200.00
            Total tax | 36.00
            Total after tax | 236.00
            """,
        ),
        SampleBill(
            "travel desk, amount charged with the card fee", "2,040.00",
            """
            TRAVEL DESK
            Package | 2,000.00
            Total | 2,000.00
            Card surcharge 2% | 40.00
            Amount charged | 2,040.00
            """,
        ),
        SampleBill(
            "salon, discount and tax between bill and total", "1,652.00",
            """
            GLOW SALON
            Hair cut | 400.00
            Facial | 1,200.00
            Bill Amount | 1,600.00
            Discount 12.5% | 200.00
            Taxable | 1,400.00
            CGST 9% | 126.00
            SGST 9% | 126.00
            Total Amount | 1,652.00
            Paid by card | 1,652.00
            """,
        ),
        SampleBill(
            "grocer, counts below the total", "560.00",
            """
            FRESH BASKET
            Milk | 60.00
            Bread | 50.00
            Ghee | 450.00
            TOTAL | 560.00
            NO OF ITEMS | 3
            TOTAL QTY | 3.000
            CASH | 600.00
            BALANCE | 40.00
            """,
        ),
        SampleBill(
            "shop, the currency in the total's words", "1,276.00",
            """
            NAVRANG STORES
            Rice | 876.00
            Oil | 400.00
            TOTAL AMT(INR) | 1,276.00/-
            """,
        ),
        SampleBill(
            "shop, whole rupees with a dash", "1276",
            """
            NAVRANG STORES
            Rice | 876
            Oil | 400
            Total Rs.1276/-
            """,
        ),
        SampleBill(
            "jeweller, over a lakh", "1,24,500.00",
            """
            GOLD PALACE
            Necklace | 1,18,000.00
            Making | 2,873.79
            Total | 1,20,873.79
            CGST 1.5% | 1,813.11
            SGST 1.5% | 1,813.11
            Round off | -0.01
            Grand Total | 1,24,500.00
            """,
        ),
        SampleBill(
            "gas, by and after the due date", "1,540.00",
            """
            CITY GAS
            Gas charges | 1,466.67
            VAT 5% | 73.33
            Payable by due date 05 Jan 2027 | 1,540.00
            Payable after due date | 1,580.00
            """,
        ),
        SampleBill(
            "restaurant, the share of each person", "1,800.00",
            """
            TERRACE GRILL
            Food | 1,500.00
            Drinks | 214.28
            GST 5% | 85.72
            Grand Total | 1,800.00
            Per person (4) | 450.00
            """,
        ),
        SampleBill(
            "office shop, taxes that name what they are on", "1,180.00",
            """
            OFFICE DEPOT INDIA
            Chair | 1,000.00
            CGST 9% on 1,000.00 | 90.00
            SGST 9% on 1,000.00 | 90.00
            Invoice Value | 1,180.00
            """,
        ),
        SampleBill(
            "office shop, three totals", "1,180.00",
            """
            OFFICE DEPOT INDIA
            Total Taxable Value | 1,000.00
            Total GST | 180.00
            Total Invoice Value | 1,180.00
            """,
        ),
        SampleBill(
            "burger shop, how many items in the sub total", "525.00",
            """
            BIG BELLY
            Burger | 300.00
            Fries | 200.00
            Subtotal (2 items) | 500.00
            GST (5%) | 25.00
            Total (incl. GST) | 525.00
            """,
        ),
        SampleBill(
            "shop, a rounding with a plus", "452.00",
            """
            NEW MART
            Soap | 200.60
            Oil | 251.00
            Total | 451.60
            Round-off | +0.40
            Net Payable | 452.00
            """,
        ),
        SampleBill(
            "shop, cash and balance in one row", "450.00",
            """
            NEW MART
            Soap | 200.00
            Oil | 250.00
            Total | 450.00
            Cash 500.00 | Bal 50.00
            """,
        ),
        SampleBill(
            "furniture, balance to pay after an advance", "1,500.00",
            """
            FURNITURE HOME
            Table | 2,000.00
            Total | 2,000.00
            Less: Adv | 500.00
            Bal. to pay | 1,500.00
            """,
        ),
        SampleBill(
            "furniture, thousands without a comma", "24,500",
            """
            FURNITURE HOME
            Sofa | 1 | 22000
            Table | 1 | 2500
            Total | 2 | 24500
            """,
        ),
        SampleBill(
            "resort, a total for each day", "9,520.00",
            """
            HILL VIEW RESORT
            10 Jan Room | 4,000.00
            Food | 250.00
            Day total | 4,250.00
            11 Jan Room | 4,000.00
            Food | 250.00
            Day total | 4,250.00
            Sub total | 8,500.00
            GST 12% | 1,020.00
            Net Amount | 9,520.00
            """,
        ),
        SampleBill(
            "bazaar, savings told above the total", "850.00",
            """
            VALUE BAZAAR
            Rice | 500.00
            Oil | 350.00
            You have saved | 150.00
            Total | 850.00
            """,
        ),
        SampleBill(
            "bazaar, savings told between two sums", "850.00",
            """
            VALUE BAZAAR
            Rice | 500.00
            Oil | 350.00
            Sub Total | 850.00
            Your savings | 150.00
            Net Amount | 850.00
            """,
        ),
        SampleBill(
            "corner shop, TOTAI", "612.00",
            """
            CORNER SHOP
            Tea | 212.00
            Coffee | 400.00
            TOTAI | 612.00
            """,
        ),
        SampleBill(
            "corner shop, GRAND T0TAL", "612.00",
            """
            CORNER SHOP
            Tea | 212.00
            Coffee | 400.00
            GRAND T0TAL : | 612.00
            """,
        ),
        SampleBill(
            "corner shop, the sign apart from the number", "612.00",
            """
            CORNER SHOP
            Tea | 212.00
            Coffee | 400.00
            Total : Rs. | 612.00
            """,
        ),
        SampleBill(
            "phone shop, paid online and nothing due", "1,416.00",
            """
            MOBILE SHOP
            Cover | 200.00
            Earphones | 1,000.00
            Taxable Amt | 1,200.00
            CGST@9% | 108.00
            SGST@9% | 108.00
            Bill Amt | 1,416.00
            Paid Online | 1,416.00
            Due | 0.00
            """,
        ),
        SampleBill(
            "shop, cash and UPI", "1,000.00",
            """
            SRI STORES
            Rice | 1,000.00
            Total | 1,000.00
            Cash | 400.00
            UPI | 600.00
            """,
        ),
        SampleBill(
            "shop, UPI, cash and change", "1,000.00",
            """
            SRI STORES
            Rice | 1,000.00
            Total | 1,000.00
            UPI | 600.00
            Cash | 500.00
            Change | 100.00
            """,
        ),
        SampleBill(
            "hair salon, taxes included", "750.00",
            """
            HAIR LOUNGE
            Hair cut | 750.00
            Total | 750.00
            Inclusive of CGST 57.20 SGST 57.20
            """,
        ),
        SampleBill(
            "cooking gas, no subsidy", "903.00",
            """
            LPG CASH MEMO
            Cylinder 14.2 kg | 860.00
            CGST 2.5% | 21.50
            SGST 2.5% | 21.50
            Total | 903.00
            Subsidy | 0.00
            """,
        ),
        SampleBill(
            "clothes, MRP beside each price", "598.00",
            """
            STYLE HUB
            T-shirt MRP 999.00 | 299.00
            T-shirt MRP 999.00 | 299.00
            Total MRP | 1,998.00
            Total Discount | 1,400.00
            Payable Amount | 598.00
            """,
        ),
        SampleBill(
            "clothes, half off", "1,299.00",
            """
            STYLE HUB
            Jacket | 2,599.00
            Offer 50% | -1,300.00
            Total | 1,299.00
            Total Savings | 1,300.00
            """,
        ),
        SampleBill(
            "park, persons in the total's words", "600.00",
            """
            NATURE PARK
            Date 25-12-2026
            Adult x 2 | 500.00
            Child x 1 | 100.00
            Total 3 persons | 600.00
            """,
        ),
        SampleBill(
            "park, a count before every amount", "600.00",
            """
            NATURE PARK
            Adult 2 500.00
            Child 1 100.00
            Total 3 600.00
            """,
        ),
        SampleBill(
            "tea stall, a token and a counter", "120.00",
            """
            CHAI CORNER
            Token 48
            Tea | 2 | 60.00
            Bun | 2 | 60.00
            Total | 4 | 120.00
            Pay at counter 2
            """,
        ),
        SampleBill(
            "shoe shop, a note on credit", "899.00",
            """
            SHOE BOX
            Sandal | 899.00
            Total | 899.00
            Credit note valid for 90 days
            No cash refund
            """,
        ),
        SampleBill(
            "caterer, a note on an advance", "5,000.00",
            """
            CATERERS PLUS
            Lunch 50 plates | 5,000.00
            Total | 5,000.00
            50% advance to be paid on booking
            """,
        ),
        SampleBill(
            "pharmacy, batches and dates in the items", "233.50",
            """
            CURE PHARMACY
            DOLO 650 | B12 | 11/27 | 33.50
            SYRUP 100ML | C44 | 05/28 | 200.00
            Total Items 2 | Total Qty 3
            Net Amt | 233.50
            """,
        ),
        SampleBill(
            "metro card, balances before and after", "200.00",
            """
            METRO CARD
            Recharge Amount | 200.00
            Previous balance | 45.00
            Current balance | 245.00
            """,
        ),
        SampleBill(
            "apartments, a late fee", "2,100.00",
            """
            GREEN APARTMENTS
            Maintenance | 2,000.00
            Late fee | 100.00
            Total Amount Due | 2,100.00
            Pay before 10/12/2026
            """,
        ),
        SampleBill(
            "pizza shop, two things for free", "300.00",
            """
            PIZZA BOX
            Pizza | 300.00
            Garlic bread | FREE
            Total | 300.00
            Delivery | FREE
            """,
        ),
        SampleBill(
            "restaurant, loyalty discount and points", "945.00",
            """
            SPICE ROUTE
            Food total | 1,000.00
            Loyalty discount 10% | 100.00
            Net | 900.00
            GST 5% | 45.00
            Total | 945.00
            Points earned | 94
            Points balance | 1,204
            """,
        ),
        SampleBill(
            "restaurant, count beside the first total", "378.00",
            """
            UDUPI GRAND
            KOT 45 Table 7
            Idli | 3 | 120.00
            Dosa | 2 | 240.00
            Total | 5 | 360.00
            CGST 2.5% | 9.00
            SGST 2.5% | 9.00
            Net Total | 378.00
            """,
        ),
        SampleBill(
            "restaurant, a note about tax", "360.00",
            """
            UDUPI GRAND
            Idli | 3 | 120.00
            Dosa | 2 | 240.00
            Total | 360.00
            Composition taxable person, not eligible to collect tax
            """,
        ),
        SampleBill(
            "vegetable shop, rounded in the words of the net amount", "450.00",
            """
            VEG BASKET
            Tomato 1.250 kg | 49.75
            Mango 4 kg | 400.00
            Total | 449.75
            Net Amount (Rounded) | 450.00
            """,
        ),
        SampleBill(
            "payment app, the amount above its state", "1,250.00",
            """
            To SHARMA STORES
            ₹1,250
            Completed
            15 Nov 2026, 6:42 pm
            UPI transaction ID
            633212345678
            """,
            mayBeEmpty = true, printed = true,
        ),
        SampleBill(
            "studio, amount due on a day", "11,800.00",
            """
            WEB STUDIO
            Site design | 10,000.00
            Subtotal | 10,000.00
            IGST 18% | 1,800.00
            Total | 11,800.00
            Amount Due (INR) | 11,800.00
            Due on 5 Jan 2027
            """,
        ),
        SampleBill(
            "juice bar, INR before the number", "350.00",
            """
            JUICE JUNCTION
            Mango | 150.00
            Apple | 200.00
            Total | INR 350.00
            """,
        ),
        SampleBill(
            "shopping app, the total above the items", "700.00",
            """
            ORDER 48210
            Total amount ₹700.00
            Shirt | ₹400.00
            Cap | ₹300.00
            Payment method UPI
            """,
        ),
        SampleBill(
            "recharge, cashback told", "640.00",
            """
            RECHARGE HUB
            Bill amount | 640.00
            Cashback earned | 25.00
            Paid from UPI | 640.00
            """,
        ),
        SampleBill(
            "grocery app, a delivery fee struck out", "389.00",
            """
            QUICK CART
            Item total | ₹380
            Delivery fee | ₹25 | ₹0
            Handling fee | ₹9
            To pay | ₹389
            """,
        ),
        SampleBill(
            "grocery app, a total struck out", "389.00",
            """
            QUICK CART
            Item total | ₹450 | ₹380
            Handling fee | ₹9
            To pay | ₹459 | ₹389
            """,
            mayBeEmpty = true,
        ),
    )

    private val abroad = listOf(
        SampleBill(
            "Dubai, totals without and with VAT", "57.75",
            """
            PALM CAFETERIA
            TRN 100234567800003
            2 Chicken Shawarma | 20.00
            1 Fresh Juice | 15.00
            1 Biryani | 20.00
            Total Excl VAT | 55.00
            VAT 5% | 2.75
            Total Incl VAT AED | 57.75
            Cash AED | 100.00
            Change AED | 42.25
            """,
            form = "AED", currency = "AED",
        ),
        SampleBill(
            "American diner, a total before and after the tip", "46.13",
            """
            BLUE PLATE DINER
            Server: Kim | Table 12
            2 Burger | $27.90
            1 Fries | $4.95
            2 Soda | $5.90
            Subtotal | $38.75
            Tax | $3.38
            Total | $42.13
            Tip | $4.00
            Total | $46.13
            """,
            form = "USD", currency = "USD",
        ),
        SampleBill(
            "American diner, tips suggested below", "42.13",
            """
            BLUE PLATE DINER
            2 Burger | $27.90
            1 Fries | $4.95
            2 Soda | $5.90
            Subtotal | $38.75
            Tax | $3.38
            Total | $42.13
            Suggested tip
            15% = $5.81
            18% = $6.98
            20% = $7.75
            """,
            form = "USD", currency = "USD",
        ),
        SampleBill(
            "British pub, change of nothing", "31.40",
            """
            THE COPPER KETTLE
            Fish and chips | £14.95
            Pie of the day | £12.45
            Half ale | £4.00
            Total | £31.40
            Visa Debit | £31.40
            Change | £0.00
            VAT @ 20% | £5.23
            """,
            form = "GBP", currency = "GBP",
        ),
        SampleBill(
            "Thailand, a total before VAT", "428.00",
            """
            SIAM NOODLE
            Pad thai | 180.00
            Tom yum | 220.00
            Total | 400.00
            VAT 7% | 28.00
            Grand Total | 428.00
            """,
            form = "THB",
        ),
        SampleBill(
            "German inn, VAT told below", "23.40",
            """
            GASTHAUS LINDE
            Schnitzel | 15,90
            Bier | 7,50
            Summe EUR | 23,40
            Bar | 50,00
            Rückgeld | 26,60
            inkl. 19% MwSt | 3,74
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "German inn, Netto and Brutto", "23.80",
            """
            GASTHAUS LINDE
            Netto | 20,00 €
            MwSt 19% | 3,80 €
            Brutto | 23,80 €
            """,
            form = "EUR", currency = "EUR", mayBeEmpty = true,
        ),
        SampleBill(
            "British restaurant, service on top", "61.88",
            """
            THE LARDER
            Starters | £15.00
            Mains | £40.00
            Subtotal | £55.00
            Service charge 12.5% | £6.88
            Total due | £61.88
            """,
            form = "GBP", currency = "GBP",
        ),
        SampleBill(
            "American card slip, amount, tip and total", "24.00",
            """
            JOES DINER
            Amount | $20.00
            Tip | $4.00
            Total | $24.00
            """,
            form = "USD", currency = "USD",
        ),
        SampleBill(
            "American supermarket, change due", "17.32",
            """
            FOOD BARN
            MILK | 3.49
            BREAD | 2.99
            BEEF | 9.99
            SUBTOTAL | 16.47
            TAX | 0.85
            TOTAL | 17.32
            CASH TEND | 20.00
            CHANGE DUE | 2.68
            # ITEMS SOLD 3
            """,
            form = "USD",
        ),
    )

    val all: List<SampleBill> = inIndia + abroad
}
