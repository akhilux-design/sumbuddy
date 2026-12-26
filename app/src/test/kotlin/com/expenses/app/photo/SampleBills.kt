package com.expenses.app.photo

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A made-up bill in the layout of a real one, and the amount a person paying it would type.
 *
 * @param right the amount, as printed, or null when nothing on the bill can be called its amount: the form then stays empty.
 * @param text one row of the bill a line; `|` is between columns.
 * @param mayBeEmpty true when an empty amount is good enough (two prices in one row, a total nobody printed). A wrong one never is.
 * @param form the currency the form is in.
 * @param printed true when the amount is a printed price, not a bill's total.
 */
class SampleBill(
    val name: String,
    val right: String?,
    val text: String,
    val mayBeEmpty: Boolean = false,
    val form: String = "INR",
    val currency: String? = null,
    val printed: Boolean = false,
) {
    override fun toString(): String = name
}

/**
 * How the reader may hand over a bill's rows: each layout gives the same amount.
 *
 * @param turn how far the photo is turned, in degrees, above 0 when its right side is lower.
 */
enum class SampleLayout(private val turn: Double = 0.0) {
    /** A label and its number are two lines of text, side by side. */
    COLUMNS,

    /** A row is one line of text, its words one space apart as the reader gives them. */
    ONE_LINE,

    /** Columns in a photo held a little askew. */
    ASKEW(0.7),

    /** Columns in a photo held so far askew that a number is level with the label of the row below, or above, its own. */
    TURNED_RIGHT(2.5),
    TURNED_LEFT(-3.0),
    ;

    /** The lines of [bill] with their boxes, on a photo 1,200 wide. */
    fun lay(bill: SampleBill): PhotoText = PhotoText(
        bill.text.trimIndent().lines().filter { it.isNotBlank() }.flatMapIndexed { row, printed ->
            val cells = printed.split('|').map(String::trim).filter(String::isNotEmpty)
            lay(if (this == ONE_LINE) listOf(cells.joinToString(" ")) else cells, top = 200 + row * 56)
        },
    )

    /** The first cell starts at the left edge and the last ends at the right one, as on a printed roll. */
    private fun lay(cells: List<String>, top: Int): List<PhotoLine> {
        val letter = minOf(22.0, 1000.0 / cells.sumOf { it.length + 1 })
        val gap = if (cells.size == 1) 0.0 else (1080 - letter * cells.sumOf { it.length }) / (cells.size - 1)
        var left = 60.0
        return cells.map { text ->
            turnedLine(text, left, top.toDouble(), left + letter * text.length, top + 38.0, turn).also { left += letter * text.length + gap }
        }
    }
}

/** A line of text on a photo turned by [turn] degrees about its top left corner: the box around it is wider and higher. */
fun turnedLine(text: String, left: Double, top: Double, right: Double, bottom: Double, turn: Double, angle: Float? = null): PhotoLine {
    val sin = sin(Math.toRadians(turn))
    val cos = cos(Math.toRadians(turn))
    val corners = listOf(left to top, right to top, right to bottom, left to bottom).map { (x, y) -> x * cos - y * sin to x * sin + y * cos }
    return PhotoLine(
        text,
        corners.minOf { it.first }.roundToInt(),
        corners.minOf { it.second }.roundToInt(),
        corners.maxOf { it.first }.roundToInt(),
        corners.maxOf { it.second }.roundToInt(),
        angle,
    )
}

/**
 * Bills in the layouts of Indian and foreign shops, restaurants, food and grocery apps, pharmacies, fuel stations, hotels,
 * taxis and card machines, with what is right on each. Every name and number is made up; no real bill is in the repository.
 */
object SampleBills {
    private val shops = listOf(
        SampleBill(
            "supermarket, tax table after the total", "450.00",
            """
            ANNAPURNA SUPER BAZAAR
            GSTIN 29ABCDE1234F1Z5
            Bill No: 4821 | Date: 15/11/2026
            Item | Qty | Rate | Amount
            Toor Dal 1kg | 1 | 160.00 | 160.00
            Sunflower Oil 1L | 2 | 145.00 | 290.00
            Total | 450.00
            GST Details
            GST% | Taxable | CGST | SGST | Total
            5.00 | 428.57 | 10.71 | 10.71 | 450.00
            Total | 428.57 | 10.71 | 10.71
            Thank you visit again
            """,
        ),
        SampleBill(
            "supermarket, the taxes added up after the total", "450.00",
            """
            KAVERI STORES
            Rice 5kg | 450.00
            Total | 450.00
            Tax summary
            CGST 2.5% | 10.71
            SGST 2.5% | 10.71
            Total | 21.42
            """,
        ),
        SampleBill(
            "supermarket, taxable value and tax in the last total", "450.00",
            """
            KAVERI STORES
            Rice 5kg | 450.00
            Grand Total | 450.00
            HSN | Taxable | GST
            1006 | 428.57 | 21.43
            Total | 428.57 | 21.43
            """,
        ),
        SampleBill(
            "supermarket, total MRP and discount before the net amount", "1,050.00",
            """
            SHARMA SUPERMARKET
            Total MRP | 1,200.00
            Discount | 150.00
            Net Amount | 1,050.00
            You have saved Rs. 150.00
            """,
        ),
        SampleBill(
            "supermarket, a row of counts before the total", "1,845.00",
            """
            MANGALA HYPERMART
            Atta 10kg | 1 | 520.00
            Items: 12 | Qty: 18 | Total: 1,845.00
            UPI | 1,845.00
            """,
        ),
        SampleBill(
            "supermarket, the counts are totals too", "1,845.00",
            """
            MANGALA HYPERMART
            Total Items | 12
            Total Qty | 18
            Total Amount | 1,845.00
            Total Savings | 2,115.00
            """,
        ),
        SampleBill(
            "shop, cash and change", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Cash | 500.00
            Change | 50.00
            """,
        ),
        SampleBill(
            "shop, the change is called balance", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Cash Received | 500.00
            Balance | 50.00
            """,
        ),
        SampleBill(
            "shop, the change is called balance amount and is more than the bill", "120.00",
            """
            KUMAR STORES
            Bill Amount | 120.00
            Cash Paid | 500.00
            Balance Amount | 380.00
            """,
        ),
        SampleBill(
            "shop, total paid is the money given", "450.00",
            """
            KUMAR STORES
            TOTAL | 450.00
            Total Paid | 500.00
            Return | 50.00
            """,
        ),
        SampleBill(
            "shop, total paid is the bill", "450.00",
            """
            KUMAR STORES
            TOTAL | 450.00
            Total Paid | 450.00
            Balance Due | 0.00
            """,
        ),
        SampleBill(
            "shop, total paid after a discount", "450.00",
            """
            KUMAR STORES
            Total | 500.00
            Discount | 50.00
            Total Amount Paid | 450.00
            """,
        ),
        SampleBill(
            "shop, grand total paid after a discount", "450.00",
            """
            KUMAR STORES
            Total | 500.00
            Discount | 50.00
            Grand Total Paid | 450.00
            """,
        ),
        SampleBill(
            "shop, total payment after the tax", "997.50",
            """
            LAKSHMI TEXTILES
            Gross Total | 950.00
            GST 5% | 47.50
            Total Payment | 997.50
            """,
        ),
        SampleBill(
            "shop, the discount shows only in the change", "450.00",
            """
            KUMAR STORES
            Total | 500.00
            Discount | 50.00
            Cash | 500.00
            Change | 50.00
            """,
        ),
        SampleBill(
            "shop, the discount is only told, not taken again", "450.00",
            """
            KUMAR STORES
            Total | 450.00
            Discount given | 50.00
            Cash | 500.00
            Change | 50.00
            """,
        ),
        SampleBill(
            "shop, round off up", "449.00",
            """
            KUMAR STORES
            Sub Total | 448.60
            Round Off | 0.40
            Grand Total | 449.00
            """,
        ),
        SampleBill(
            "shop, round off down to the net payable", "449.00",
            """
            KUMAR STORES
            Total | 449.30
            Round off | -0.30
            Net Payable | 449.00
            """,
        ),
        SampleBill(
            "shop, R/Off before the bill amount", "450.00",
            """
            KUMAR STORES
            Total | 449.60
            R/Off | 0.40
            Bill Amount | 450.00
            """,
        ),
        SampleBill(
            "shop, points turned into money", "900.00",
            """
            TRISHUL MART
            Total | 980.00
            Points Redeemed | 80.00
            Net Payable | 900.00
            UPI | 900.00
            Closing Points Balance | 1,220
            """,
        ),
        SampleBill(
            "shop, points turned into money and no sum after them", "900.00",
            """
            TRISHUL MART
            Total | 980.00
            Points Redeemed | 80.00
            Paid by UPI | 900.00
            """,
        ),
        SampleBill(
            "shop, paid part in cash and part by card", "1,250.00",
            """
            TRISHUL MART
            Grand Total | 1,250.00
            Cash | 250.00
            Card | 1,000.00
            Points earned | 12
            """,
        ),
        SampleBill(
            "shop, a discount told below the total and the bill paid two ways", "450.00",
            """
            TRISHUL MART
            Total | 450.00
            Discount | 50.00
            Card | 400.00
            Cash | 50.00
            """,
        ),
        SampleBill(
            "shop, an old debt beside the bill", "450.00",
            """
            GANESH KIRANA
            Previous Balance | 12,000.00
            Total | 450.00
            Total Outstanding | 12,450.00
            """,
        ),
        SampleBill(
            "shop, part paid and part owed", null,
            """
            GANESH KIRANA
            Total | 1,000.00
            Paid | 400.00
            Balance Due | 600.00
            """,
        ),
        SampleBill(
            "shop, handwritten whole rupees", "320.00",
            """
            GANESH KIRANA
            Sugar 2 kg | 90
            Oil 1 ltr | 230
            Total = 320/-
            """,
        ),
        SampleBill(
            "shop, rupees only", "320.00",
            """
            GANESH KIRANA
            Total Rs. 320 only
            """,
        ),
        SampleBill(
            "shop, the bill number in the total's own line", "450.00",
            """
            GANESH KIRANA
            Bill No 4821 | Total 450.00
            """,
        ),
        SampleBill(
            "shop, cash memo", "450.00",
            """
            CASH MEMO No 231
            PATEL HARDWARE
            Hinges 6 pcs | 450.00
            TOTAL | 450.00
            Rupees Four Hundred Fifty Only
            """,
        ),
        SampleBill(
            "shop, G. Total", "1,180.00",
            """
            PATEL HARDWARE
            Total | 1,000.00
            IGST 18% | 180.00
            G. Total | 1,180.00
            """,
        ),
        SampleBill(
            "clothes, an offer and the word Net", "2,997.00",
            """
            VASTRA FASHIONS
            Total | 4 | 3,996.00
            Offer Buy 3 Get 1 | 999.00
            Net | 2,997.00
            """,
        ),
        SampleBill(
            "clothes, gross, discount and net in the total's row", "950.00",
            """
            VASTRA FASHIONS
            Item | Qty | MRP | Disc | Net
            Total | 3 | 1,165.00 | 215.00 | 950.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "clothes, the same row and a net amount", "950.00",
            """
            VASTRA FASHIONS
            Item | Qty | MRP | Disc | Net
            Total | 3 | 1,165.00 | 215.00 | 950.00
            Net Amount | 950.00
            """,
        ),
        SampleBill(
            "electronics invoice, taxable, tax and total in one row", "4,495.80",
            """
            VOLTA ELECTRONICS
            Tax Invoice No: 77123
            Item | Qty | Taxable | IGST | Amount
            Headphones | 1 | 3,810.00 | 685.80 | 4,495.80
            Total | 1 | 3,810.00 | 685.80 | 4,495.80
            """,
        ),
        SampleBill(
            "electronics invoice, before and after tax", "4,495.80",
            """
            VOLTA ELECTRONICS
            Total Amount Before Tax | 3,810.00
            Add: IGST 18% | 685.80
            Total Amount After Tax | 4,495.80
            """,
        ),
        SampleBill(
            "electronics invoice, an old set handed in", "11,000.00",
            """
            VOLTA ELECTRONICS
            Total | 14,500.00
            Exchange value | -3,500.00
            Net Payable | 11,000.00
            """,
        ),
        SampleBill(
            "tailor, an advance paid before", "220.00",
            """
            STITCHWELL TAILORS
            Total Pcs | 8
            Total Amount | 420.00
            Advance | 200.00
            Balance | 220.00
            """,
        ),
        SampleBill(
            "shop, a negative discount and a total of the same trust", "1,350.00",
            """
            GREEN FARM ORGANICS
            Total | 1,500.00
            Member discount | -150.00
            Total | 1,350.00
            """,
        ),
        SampleBill(
            "shop, tax added to a total of the same trust", "1,050.00",
            """
            GREEN FARM ORGANICS
            Total | 1,000.00
            CGST 2.5% | 25.00
            SGST 2.5% | 25.00
            Total | 1,050.00
            """,
        ),
        SampleBill(
            "shop, discount after tax", "1,000.00",
            """
            GREEN FARM ORGANICS
            Total | 1,000.00
            CGST 2.5% | 25.00
            SGST 2.5% | 25.00
            Total | 1,050.00
            Discount | 50.00
            Total | 1,000.00
            """,
        ),
        SampleBill(
            "shop, the total comes back in the goods returned", "380.00",
            """
            GREEN FARM ORGANICS
            Total | 500.00
            Less: Sales return | 120.00
            Net Amount | 380.00
            """,
        ),
        SampleBill(
            "two bills in one photo", null,
            """
            KUMAR STORES
            Sugar | 420.00
            Total | 420.00
            KUMAR STORES
            Tea | 380.00
            Total | 380.00
            """,
        ),
        SampleBill(
            "the customer's and the shop's copy in one photo", "420.00",
            """
            KUMAR STORES
            Total | 420.00
            Customer copy
            KUMAR STORES
            Total | 420.00
            Merchant copy
            """,
        ),
        SampleBill(
            "a bill cut before its total", null,
            """
            KUMAR STORES
            Sugar 2 kg | ₹90.00
            Oil 1 ltr | ₹230.00
            Sub Total | ₹320.00
            Delivery | ₹30.00
            """,
        ),
        SampleBill(
            "a receipt for money given back", null,
            """
            KUMAR STORES
            REFUND
            Total | -450.00
            """,
        ),
        SampleBill(
            "a bill with the total in its heading only", null,
            """
            KUMAR STORES
            Item | Qty | Total
            Sugar 2 kg | 2 | 90.00
            Oil 1 ltr | 1 | 230.00
            """,
        ),
    )

    private val apps = listOf(
        SampleBill(
            "grocery app, bill total and wallet", "430.00",
            """
            Order summary
            Item Total | 450.00
            Delivery fee | 30.00
            Bill Total | 480.00
            Wallet | 50.00
            To Pay | 430.00
            """,
        ),
        SampleBill(
            "grocery app, bill total and credits", "430.00",
            """
            Order summary
            Item Total | 480.00
            Bill Total | 480.00
            Credits | 50.00
            To Pay | 430.00
            """,
        ),
        SampleBill(
            "grocery app, product discount and handling charge", "452.00",
            """
            Bill details
            MRP | ₹520
            Product discount | -₹70
            Item total | ₹450
            Handling charge | +₹2
            Delivery charge | ₹25 FREE
            Bill total | ₹452
            """,
        ),
        SampleBill(
            "grocery app, the old price struck out beside the new one", "452.00",
            """
            Bill summary
            Item Total | ₹520 | ₹450
            Handling Fee | ₹2
            To Pay | ₹522 | ₹452
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "grocery app, the old price struck out and paid by UPI", "452.00",
            """
            Bill summary
            Item Total | ₹520 | ₹450
            Handling Fee | ₹2
            Total | ₹522 | ₹452
            Paid by UPI | ₹452
            """,
        ),
        SampleBill(
            "shopping app, coupon and delivery", "639.00",
            """
            Order details
            Order Total | ₹699
            Coupon SAVE100 | -₹100
            Delivery | ₹40
            Amount Paid | ₹639
            """,
        ),
        SampleBill(
            "shopping app, gift card", "799.00",
            """
            Price details
            Total | ₹1,299.00
            Gift card | -₹500.00
            Amount to pay | ₹799.00
            """,
        ),
        SampleBill(
            "shopping app, pay on delivery", "509.00",
            """
            Order Total | ₹499.00
            Cash on delivery fee | ₹10.00
            Amount payable on delivery | ₹509.00
            """,
        ),
        SampleBill(
            "shopping app, a missing item given back", "600.00",
            """
            Order 4417
            Total | ₹640.00
            Refund for missing item | -₹40.00
            Final bill | ₹600.00
            """,
        ),
        SampleBill(
            "shopping app, savings and cashback told below", "430.00",
            """
            Grand Total | ₹430.00
            Your total savings | ₹88.00
            You will earn cashback of | ₹20.00
            """,
        ),
        SampleBill(
            "grocery app, cut before the total", null,
            """
            Bill details
            Item total | ₹450
            Delivery fee | ₹30
            GST | ₹5
            """,
        ),
        SampleBill(
            "food app, fees, tax and coupon", "326.25",
            """
            CURRY LEAF KITCHEN
            Item Total | ₹320.00
            Restaurant packaging | ₹15.00
            Delivery partner fee | ₹28.00
            Platform fee | ₹6.00
            GST | ₹17.25
            Coupon | -₹60.00
            Grand Total | ₹326.25
            """,
        ),
        SampleBill(
            "food app, part paid by credits, no sum after", "286.00",
            """
            CURRY LEAF KITCHEN
            Bill Total | ₹386.00
            Credits used | -₹100.00
            Paid by UPI | ₹286.00
            """,
        ),
        SampleBill(
            "food app, a tip for the rider", "410.00",
            """
            CURRY LEAF KITCHEN
            Grand Total | ₹380.00
            Delivery tip | ₹30.00
            Total Paid | ₹410.00
            """,
        ),
        SampleBill(
            "food app, paid in full from the wallet", "240.00",
            """
            CURRY LEAF KITCHEN
            Total | ₹240.00
            Paid from wallet | ₹240.00
            To pay | ₹0.00
            """,
        ),
        SampleBill(
            "food app, table booked with an offer", "1,220.00",
            """
            CURRY LEAF KITCHEN
            Bill Amount | ₹1,500.00
            Dining offer | -₹300.00
            Convenience fee | ₹20.00
            To Pay | ₹1,220.00
            """,
        ),
        SampleBill(
            "payment app, a payment that went through", "450.00",
            """
            Payment successful
            ₹450.00
            Paid to Ramesh Stores
            15 Nov 2026, 10:42 am
            UPI transaction ID 441299018273
            """,
        ),
        SampleBill(
            "payment app, amount above its number", "1,240.00",
            """
            Payment receipt
            Total Amount
            ₹1,240.00
            To | Ramesh Stores
            """,
        ),
    )

    private val restaurants = listOf(
        SampleBill(
            "restaurant, net total before the tax", "997.50",
            """
            GREEN LEAF RESTAURANT
            Net Total | 950.00
            CGST 2.5% | 23.75
            SGST 2.5% | 23.75
            Net Payable | 997.50
            """,
        ),
        SampleBill(
            "restaurant, net total before the tax, amount payable", "997.50",
            """
            GREEN LEAF RESTAURANT
            Net Total | 950.00
            CGST 2.5% | 23.75
            SGST 2.5% | 23.75
            Amount Payable | 997.50
            """,
        ),
        SampleBill(
            "restaurant, net total before the tax, bill amount", "997.50",
            """
            GREEN LEAF RESTAURANT
            Net Total | 950.00
            CGST 2.5% | 23.75
            SGST 2.5% | 23.75
            Bill Amount | 997.50
            """,
        ),
        SampleBill(
            "restaurant, net total before the tax, to pay", "997.50",
            """
            GREEN LEAF RESTAURANT
            Net Total | 950.00
            CGST 2.5% | 23.75
            SGST 2.5% | 23.75
            To Pay | 997.50
            """,
        ),
        SampleBill(
            "restaurant, sub total and taxes", "840.00",
            """
            GREEN LEAF RESTAURANT
            Table 5 | Covers 4
            Paneer Tikka | 2 | 800.00
            Sub Total | 800.00
            CGST @2.5% | 20.00
            SGST @2.5% | 20.00
            Total | 840.00
            """,
        ),
        SampleBill(
            "restaurant, service charge", "1,386.00",
            """
            GREEN LEAF RESTAURANT
            Sub Total | 1,200.00
            Service Charge 10% | 120.00
            CGST 2.5% | 33.00
            SGST 2.5% | 33.00
            Grand Total | 1,386.00
            Per person (4) | 346.50
            """,
        ),
        SampleBill(
            "restaurant, discount before tax", "945.00",
            """
            GREEN LEAF RESTAURANT
            Total | 1,000.00
            Discount 10% | 100.00
            Net Total | 900.00
            CGST 2.5% | 22.50
            SGST 2.5% | 22.50
            Net Payable | 945.00
            """,
        ),
        SampleBill(
            "restaurant, discount, then a sub total, then tax", "420.00",
            """
            GREEN LEAF RESTAURANT
            Total | 450.00
            Discount | 50.00
            Sub Total | 400.00
            CGST 2.5% | 10.00
            SGST 2.5% | 10.00
            Total | 420.00
            """,
        ),
        SampleBill(
            "restaurant, the same bill cut before its last total", null,
            """
            GREEN LEAF RESTAURANT
            Total | 450.00
            Discount | 50.00
            Sub Total | 400.00
            CGST 2.5% | 10.00
            SGST 2.5% | 10.00
            """,
        ),
        SampleBill(
            "bar, food and drinks have totals of their own", "1,280.00",
            """
            THE BREW YARD
            Food Total | 800.00
            Liquor Total | 400.00
            VAT 10% | 40.00
            CGST 2.5% | 20.00
            SGST 2.5% | 20.00
            Grand Total | 1,280.00
            """,
        ),
        SampleBill(
            "bar, the last total has no other word", "1,200.00",
            """
            THE BREW YARD
            Food Total | 800.00
            Bar Total | 400.00
            Total | 1,200.00
            """,
        ),
        SampleBill(
            "restaurant, tip on the bill", "1,486.00",
            """
            GREEN LEAF RESTAURANT
            Bill Amount | 1,386.00
            Tip | 100.00
            Total | 1,486.00
            """,
        ),
        SampleBill(
            "cafe, how many things before the total", "720.00",
            """
            CHAI JUNCTION
            Thali | 3 | 720.00
            Total | 3 | 720.00
            """,
        ),
        SampleBill(
            "cafe, one-line items and a one-line total", "160.00",
            """
            SRI SAI TIFFINS
            Masala Dosa 2 x 80 = 160
            Total 160
            """,
        ),
        SampleBill(
            "cafe, parcel charge", "250.00",
            """
            SRI SAI TIFFINS
            Total | 240.00
            Parcel | 10.00
            Total | 250.00
            """,
        ),
        SampleBill(
            "cafe, taxes included and told below", "315.00",
            """
            CHAI JUNCTION
            Total (Incl. of all taxes) | 315.00
            Taxable Amount | 300.00
            CGST 2.5% | 7.50
            SGST 2.5% | 7.50
            """,
        ),
        SampleBill(
            "cafe, tax and total in one row", "441.00",
            """
            CHAI JUNCTION
            Sub Total | 420.00
            CGST | 10.50 | SGST | 10.50
            Total GST | 21.00
            Total | 441.00
            """,
        ),
        SampleBill(
            "cafe, rounded for cash", "450.00",
            """
            CHAI JUNCTION
            Total | 449.60
            Rounded Total | 450.00
            Cash | 500.00
            Change | 50.00
            """,
        ),
        SampleBill(
            "restaurant, total printed again below the cash", "1,386.00",
            """
            GREEN LEAF RESTAURANT
            Grand Total | 1,386.00
            Cash | 1,500.00
            Balance | 114.00
            Total | 1,500.00
            """,
        ),
    )

    private val pharmacies = listOf(
        SampleBill(
            "pharmacy, gross and net", "612.00",
            """
            CITY CARE PHARMACY
            D.L.No KA-B2-10441
            Dolo 650 | DL2405 | 09/27 | 30.50
            Gross Amt | 680.00
            Disc 10% | 68.00
            Net Amt | 612.00
            """,
        ),
        SampleBill(
            "pharmacy, gross and discount, cut before the net", null,
            """
            CITY CARE PHARMACY
            Gross Amount | 680.00
            Disc 10% | 68.00
            """,
        ),
        SampleBill(
            "pharmacy, cash discount", "612.40",
            """
            CITY CARE PHARMACY
            Total | 622.40
            Cash Discount | 10.00
            Grand Total | 612.40
            """,
        ),
        SampleBill(
            "pharmacy, taxes told after the amount payable", "612.00",
            """
            CITY CARE PHARMACY
            MRP Value | 720.00
            Discount | 108.00
            Amount Payable | 612.00
            Taxable Value | 546.43
            CGST 6% | 32.79
            SGST 6% | 32.78
            """,
        ),
        SampleBill(
            "pharmacy, less, round off and net", "551.00",
            """
            CITY CARE PHARMACY
            Sub Total | 612.40
            Less | 61.24
            Round off | -0.16
            Net | 551.00
            """,
        ),
        SampleBill(
            "pharmacy, before and after tax", "612.00",
            """
            CITY CARE PHARMACY
            Total Before Tax | 546.43
            CGST 6% | 32.79
            SGST 6% | 32.78
            Total After Tax | 612.00
            """,
        ),
        SampleBill(
            "pharmacy, bill, paid and balance in one line", "345.00",
            """
            CITY CARE PHARMACY
            Total items: 4
            Bill Amt: 345.00 | Paid: 345.00 | Bal: 0.00
            """,
        ),
        SampleBill(
            "clinic, fee receipt", "500.00",
            """
            DR MEHTA CLINIC
            Received with thanks from Anil
            Consultation fee | Rs. 500.00
            Total | Rs. 500.00
            """,
        ),
        SampleBill(
            "laboratory, concession and part payment", null,
            """
            CITY DIAGNOSTICS
            Total | 2,400.00
            Concession | 400.00
            Net Payable | 2,000.00
            Amount Paid | 1,000.00
            Balance | 1,000.00
            """,
        ),
    )

    private val travel = listOf(
        SampleBill(
            "fuel slip", "500.00",
            """
            SHARMA FUELS
            Product | PETROL
            Rate/Ltr | 102.50
            Volume(L) | 4.88
            Amount(Rs) | 500.00
            """,
        ),
        SampleBill(
            "fuel slip, sale", "2,000.00",
            """
            SHARMA FUELS
            Nozzle 3 | DIESEL
            Qty | 21.30
            Rate | 93.90
            Sale Rs. | 2,000.00
            """,
        ),
        SampleBill(
            "fuel slip, a discount after the amount", "1,000.00",
            """
            SHARMA FUELS
            PETROL
            Volume | 10.25
            Price | 98.20
            Amount | 1,006.55
            Discount | 6.55
            Net Amount | 1,000.00
            """,
        ),
        SampleBill(
            "fuel slip, total sale", "500.00",
            """
            SHARMA FUELS
            MS PETROL
            Preset | 500.00
            Volume Ltr | 4.88
            Total Sale | 500.00
            """,
        ),
        SampleBill(
            "taxi app, the total is on top", "245.32",
            """
            Thanks for riding, Anil
            Total | ₹245.32
            Trip fare | ₹210.50
            Subtotal | ₹210.50
            Booking fee | ₹20.00
            GST | ₹14.82
            Payments
            UPI | ₹245.32
            """,
        ),
        SampleBill(
            "taxi app, the total on top is after a promotion", "180.00",
            """
            Total | ₹180.00
            Trip fare | ₹220.00
            Subtotal | ₹220.00
            Promotion | -₹40.00
            Cash | ₹180.00
            """,
        ),
        SampleBill(
            "bike taxi", "90.00",
            """
            Ride Charge | ₹80
            Booking Fee | ₹10
            Total | ₹90
            You paid ₹90 using cash
            """,
        ),
        SampleBill(
            "taxi, wallet and the rest in cash", "250.00",
            """
            Total Bill | ₹312.00
            Wallet | -₹62.00
            Cash to pay | ₹250.00
            """,
        ),
        SampleBill(
            "auto, printed fare", "85.00",
            """
            METER RECEIPT
            Dist 4.2 km
            Fare | Rs. 85.00
            """,
        ),
        SampleBill(
            "toll", "75.00",
            """
            NH TOLL PLAZA
            Car Single | Rs. 75.00
            """,
            mayBeEmpty = true,
            // No word says it is a sum, so the form asks the person to check it, as for a price tag.
            printed = true,
        ),
        SampleBill(
            "bus ticket, base fare", "1,102.50",
            """
            BLUE HILLS TRAVELS
            Base Fare | 1,050.00
            GST 5% | 52.50
            Total Fare | 1,102.50
            """,
        ),
        SampleBill(
            "hotel, advance paid", "3,600.00",
            """
            HOTEL SEA BREEZE
            Room 2 nights | 5,000.00
            CGST 6% | 300.00
            SGST 6% | 300.00
            Total | 5,600.00
            Advance Paid | 2,000.00
            Balance Payable | 3,600.00
            """,
        ),
        SampleBill(
            "hotel, paid by card and nothing due", "5,600.00",
            """
            HOTEL SEA BREEZE
            Grand Total | 5,600.00
            Visa Card | 5,600.00
            Balance Due | 0.00
            """,
        ),
        SampleBill(
            "hotel, all paid in advance", "5,600.00",
            """
            HOTEL SEA BREEZE
            Grand Total | 5,600.00
            Less Advance | 5,600.00
            Net Balance | 0.00
            """,
        ),
        SampleBill(
            "hotel, the rest paid in cash", "3,600.00",
            """
            HOTEL SEA BREEZE
            Total | 5,600.00
            Advance | 2,000.00
            Cash | 3,600.00
            Balance | 0.00
            """,
        ),
        SampleBill(
            "cinema", "559.00",
            """
            GALAXY CINEMAS
            Screen 3 Seat F12 F13
            Ticket price 2 x 250 | ₹500.00
            Convenience fee | ₹59.00
            Total | ₹559.00
            """,
        ),
    )

    private val slips = listOf(
        SampleBill(
            "card slip", "1,240.00",
            """
            RAMESH STORES
            TID 41002231 | MID 1002003004
            VISA **** 4242
            SALE
            AMOUNT: Rs. 1,240.00
            APPROVED
            Approval code 004512
            """,
        ),
        SampleBill(
            "a bill with the card's number and a reference below", "450.00",
            """
            RAMESH STORES
            Sub Total | 500.00
            Discount | 50.00
            Total | 450
            Card ending 4242
            Card Ref 551203
            """,
        ),
        SampleBill(
            "card slip, tip", "1,100.00",
            """
            GREEN LEAF RESTAURANT
            BASE AMT | INR 1,000.00
            TIP AMT | INR 100.00
            TOTAL AMT | INR 1,100.00
            """,
        ),
        SampleBill(
            "card slip, tip left blank", "43.50",
            """
            HARBOR GRILL
            Amount | $43.50
            Tip | ________
            Total | ________
            """,
            mayBeEmpty = true, currency = "USD",
        ),
        SampleBill(
            "card slip abroad, charged in rupees", "3,812.40",
            """
            DESERT MART
            SALE
            AMOUNT | AED 165.25
            Exchange rate 1 AED = 23.0705 INR
            TOTAL | INR 3,812.40
            """,
            currency = "INR",
        ),
        SampleBill(
            "card slip, amount above its number", "760.00",
            """
            RAMESH STORES
            SALE
            AMOUNT
            Rs. 760.00
            APPROVED
            """,
        ),
    )

    private val abroad = listOf(
        SampleBill(
            "American supermarket", "40.30",
            """
            HILLTOP MARKET
            SUBTOTAL | $38.20
            TAX | $2.10
            TOTAL | $40.30
            VISA | $40.30
            CHANGE | $0.00
            TOTAL NUMBER OF ITEMS SOLD = | 7
            YOU SAVED | $4.10
            """,
            currency = "USD",
        ),
        SampleBill(
            "American shop, balance due", "43.20",
            """
            CORNER DELI
            SUBTOTAL | 40.00
            SALES TAX | 3.20
            BALANCE DUE | 43.20
            AMOUNT TENDERED | 50.00
            CHANGE DUE | 6.80
            """,
            form = "USD",
        ),
        SampleBill(
            "American supermarket, the total is called balance", "43.20",
            """
            CORNER DELI
            SUBTOTAL | 40.00
            TAX | 3.20
            **** BALANCE | 43.20
            VISA | 43.20
            CHANGE | 0.00
            """,
            form = "USD",
        ),
        SampleBill(
            "American restaurant, tip", "51.50",
            """
            HARBOR GRILL
            Subtotal | $40.00
            Tax | $3.50
            Total | $43.50
            Tip | $8.00
            Total | $51.50
            """,
            currency = "USD",
        ),
        SampleBill(
            "American restaurant, suggested tips", "43.50",
            """
            HARBOR GRILL
            Subtotal | $40.00
            Tax | $3.50
            Total | $43.50
            Suggested gratuity
            18% = $7.20 | 20% = $8.00 | 22% = $8.80
            """,
            currency = "USD",
        ),
        SampleBill(
            "American restaurant, the tip shows in the card line", "51.50",
            """
            HARBOR GRILL
            Total | $43.50
            Tip | $8.00
            Visa | $51.50
            """,
            currency = "USD",
        ),
        SampleBill(
            "British supermarket, club savings", "22.00",
            """
            OAK & LANE
            TOTAL | £24.35
            CLUB SAVINGS | -£2.35
            TOTAL TO PAY | £22.00
            CARD | £22.00
            CHANGE | £0.00
            """,
            currency = "GBP",
        ),
        SampleBill(
            "British cafe, the VAT worked out below", "12.00",
            """
            OAK & LANE
            Total | £12.00
            Net Amount | £10.00
            VAT 20% | £2.00
            """,
            currency = "GBP",
        ),
        SampleBill(
            "British invoice, net and gross", "12.00",
            """
            OAK & LANE
            Net Total | £10.00
            VAT 20% | £2.00
            Gross Total | £12.00
            """,
            currency = "GBP",
        ),
        SampleBill(
            "German bakery", "12.50",
            """
            BÄCKEREI SONNE
            Brot | 4,70 €
            Kuchen | 7,80 €
            Summe | 12,50 €
            Gegeben BAR | 20,00 €
            Rückgeld | 7,50 €
            MwSt 7% | 0,82 € | Netto | 11,68 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "German shop, over a thousand", "1234.50",
            """
            MÖBEL LINDE
            Gesamtbetrag | 1.234,50 €
            EC-Karte | 1.234,50 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "French shop, over a thousand", "1234.50",
            """
            MEUBLES DUVAL
            TOTAL TTC | 1 234,50 €
            CB | 1 234,50 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "French cafe", "12.50",
            """
            CAFE DUVAL
            TOTAL HT | 11,36 €
            TVA 10% | 1,14 €
            TOTAL TTC | 12,50 €
            ESPECES | 20,00 €
            RENDU | 7,50 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "French cafe, the sum before tax comes last", "12.50",
            """
            CAFE DUVAL
            TOTAL TTC | 12,50 €
            Dont TVA 10% | 1,14 €
            Total HT | 11,36 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "Italian bar", "3.50",
            """
            BAR ROMA
            TOTALE COMPLESSIVO | 3,50
            di cui IVA | 0,32
            Contanti | 20,00
            Resto | 16,50
            """,
            form = "EUR",
        ),
        SampleBill(
            "Spanish shop", "8.40",
            """
            TIENDA LUNA
            TOTAL (IVA INCL.) | 8,40 €
            EFECTIVO | 10,00 €
            CAMBIO | 1,60 €
            Base imponible | 7,64 € | IVA | 0,76 €
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "Dutch shop", "8.40",
            """
            WINKEL TULP
            Totaal | 8,40
            PIN | 8,40
            """,
            form = "EUR",
        ),
        SampleBill(
            "Dubai, before and with VAT", "45.00",
            """
            DESERT MART
            Total Excl. VAT | AED 42.86
            VAT 5% | AED 2.14
            Total Incl. VAT | AED 45.00
            """,
            currency = "AED",
        ),
        SampleBill(
            "Dubai, the total in dollars too, paid in dirhams", "165.25",
            """
            DESERT MART
            Total | AED 165.25
            Total | USD 45.00
            Visa | AED 165.25
            """,
            form = "AED", currency = "AED",
        ),
        SampleBill(
            "airport shop, the total in dollars and in rupees", "3,780.00",
            """
            SKYWAY DUTY FREE
            Total | USD 45.00
            Total | INR 3,780.00
            """,
            currency = "INR",
        ),
        SampleBill(
            "airport shop, two currencies and neither is the form's", null,
            """
            SKYWAY DUTY FREE
            Total | USD 45.00
            Total | AED 165.25
            """,
        ),
        SampleBill(
            "Singapore, rounding after the total", "23.95",
            """
            LION CAFE
            Subtotal | 20.00
            Svc Chg 10% | 2.00
            GST 9% | 1.98
            Total | S$23.98
            Rounding | -0.03
            Nett Total | S$23.95
            """,
            currency = "SGD",
        ),
        SampleBill(
            "Malaysia, a rounded total", "23.45",
            """
            KEDAI MAJU
            Total | 23.47
            Rounding Adj | -0.02
            Total (Rounded) | 23.45
            Cash | 50.00
            Change | 26.55
            """,
            form = "MYR",
        ),
        SampleBill(
            "Thailand, VAT included", "350.00",
            """
            BAAN CAFE
            Total | 350.00
            VAT Included | 22.90
            Cash | 500.00
            Change | 150.00
            """,
            form = "THB",
        ),
        SampleBill(
            "Switzerland, over a thousand", "1234.50",
            """
            ALPEN SPORT
            Total CHF | 1'234.50
            """,
            currency = "CHF",
        ),
        SampleBill(
            "Indonesia, thousands with a dot", null,
            """
            WARUNG MAJU
            Total | Rp 45.000
            """,
        ),
        SampleBill(
            "Canada, two taxes", "22.40",
            """
            MAPLE DINER
            Subtotal | 20.00
            GST 5% | 1.00
            PST 7% | 1.40
            Total | CA$22.40
            Mastercard | 22.40
            """,
            currency = "CAD",
        ),
        SampleBill(
            "Australia, the tax inside the total", "18.50",
            """
            WATTLE CAFE
            TOTAL | A$18.50
            Includes GST of | A$1.68
            EFTPOS | A$18.50
            """,
            currency = "AUD",
        ),
        SampleBill(
            "Bahrain, three decimals", "4.500",
            """
            PEARL MART
            Total | BHD 4.500
            """,
            currency = "BHD",
        ),
        SampleBill(
            "Japan, a sign the app does not name", "1,200",
            """
            TOKYO RAMEN
            Total | ¥1,200
            """,
            currency = ReceiptRules.UNKNOWN_CURRENCY,
        ),
    )

    private val others = listOf(
        SampleBill(
            "electricity, arrears and a late amount", "1,540.00",
            """
            CITY POWER COMPANY
            Energy charges | 980.00
            Fixed charges | 120.00
            Electricity tax | 140.00
            Current bill | 1,240.00
            Arrears | 300.00
            Amount payable | 1,540.00
            Amount payable after due date | 1,565.00
            """,
        ),
        SampleBill(
            "phone bill, the last bill was paid", "588.82",
            """
            SPARK MOBILE
            Previous balance | 588.82
            Payment received | -588.82
            Current charges | 499.00
            Taxes | 89.82
            Total amount due | 588.82
            Due date 28/11/2026
            """,
        ),
        SampleBill(
            "school, part of the fee paid", null,
            """
            SUNRISE SCHOOL
            Total Fees | 12,000.00
            Concession | 2,000.00
            Net Payable | 10,000.00
            Amount Paid | 5,000.00
            Balance | 5,000.00
            """,
        ),
        SampleBill(
            "salon, member discount, tax and round off", "1,133.00",
            """
            GLOW SALON
            Services total | 1,200.00
            Membership discount | 240.00
            Taxable | 960.00
            GST 18% | 172.80
            Total | 1,132.80
            Round off | 0.20
            Total | 1,133.00
            """,
        ),
        SampleBill(
            "courier", "141.60",
            """
            SWIFT COURIER
            Weight | 1.250
            Charges | 120.00
            GST 18% | 21.60
            Total | 141.60
            """,
        ),
        SampleBill(
            "cooking gas", "856.00",
            """
            SURYA GAS AGENCY
            Refill price | 906.00
            Rebate | 50.00
            Amount to be paid | 856.00
            """,
        ),
        SampleBill(
            "gym, advance and what is still due", "9,000.00",
            """
            IRON HOUSE GYM
            Total | 12,000.00
            Advance | 3,000.00
            Balance due | 9,000.00
            """,
        ),
        SampleBill(
            "a pack with a nutrition table", "45.00",
            """
            CRUNCHY OATS
            Total Fat | 12 g
            Total Carbohydrate | 60 g
            Total Sugars | 8 g
            MRP Rs. 45.00
            Net Wt 200 g
            """,
            printed = true,
        ),
        SampleBill(
            "a pack with one total of its own and a net weight", "120.00",
            """
            GOLDEN GRANOLA
            Without added sugar
            Total Fat 9.5 g
            NET 500 g
            MRP Rs. 120.00
            """,
            printed = true,
        ),
        SampleBill(
            "a weighed pack", "54.00",
            """
            FRESH BASKET
            Tomato
            Net Wt | 1.200
            Rate per kg | 45.00
            Amount | 54.00
            """,
        ),
    )

    /** Written after the rules, to see how they do on bills they were not made with. */
    private val later = listOf(
        SampleBill(
            "supermarket, items and value in one row and card payment", "845.00",
            """
            METRO BAZAAR
            HSN | Particulars | Qty | N/Rate | Value
            1905 | BREAD | 1 | 45.00 | 45.00
            1006 | RICE 5KG | 1 | 800.00 | 800.00
            Items: 2 | Qty: 2 | 845.00
            GST | Taxable Amount | CGST | SGST | Total Amount
            T: | 804.76 | 20.12 | 20.12 | 845.00
            Card Payment | 845.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "supermarket, total, rounding of nothing and net amount", "612.00",
            """
            DAILY FRESH
            Total items : 4 | Total Qty : 5
            Total (Rs) | 612.00
            Rounding off | 0.00
            Net Amount | 612.00
            UPI | 612.00
            You Saved Rs 88.00
            """,
        ),
        SampleBill(
            "restaurant printer, sub total in the row of the count", "718.00",
            """
            SPICE COURT
            Paneer Butter Masala | 2 | 280.00 | 560.00
            Butter Naan | 4 | 50.00 | 200.00
            Total Qty: 6 | Sub Total | 760.00
            Discount 10% | (76.00)
            CGST 2.5% | 17.10
            SGST 2.5% | 17.10
            Round off | -0.20
            Grand Total | ₹718.00
            Paid via UPI
            """,
        ),
        SampleBill(
            "burger counter, taxes under the change", "345.00",
            """
            BURGER BARN
            2 Veg Meal | 345.00
            Total (Incl Tax) | 345.00
            Cash | 500.00
            Change | 155.00
            Taxable | 328.57
            CGST 2.5% | 8.21
            SGST 2.5% | 8.22
            """,
        ),
        SampleBill(
            "food app invoice, gross, discount, net, taxes and total in one row", "273.00",
            """
            CURRY LEAF KITCHEN
            Particulars | Gross value | Discount | Net value | CGST | SGST | Total
            Total | 320.00 | 60.00 | 260.00 | 6.50 | 6.50 | 273.00
            Amount of INR 273.00 settled through digital mode
            """,
        ),
        SampleBill(
            "shopping invoice, tax and total in one row", "299.00",
            """
            BRIGHT HOME RETAIL
            Invoice Number : IN-4417
            Phone case | 253.39 | 1 | 45.61 | 299.00
            TOTAL: | ₹45.61 | ₹299.00
            Amount in Words: Two Hundred Ninety-nine only
            """,
        ),
        SampleBill(
            "shopping invoice, a discount column", "1,199.00",
            """
            BRIGHT HOME RETAIL
            Total | 1 | 1,499.00 | -300.00 | 1,016.10 | 182.90 | 1,199.00
            Grand Total | ₹1,199.00
            Seller Registered Address: 4 MG Road
            """,
        ),
        SampleBill(
            "train ticket", "1,263.60",
            """
            INDIAN RAIL TICKET
            PNR 4412345678
            Ticket Fare | 1,245.00
            Convenience Fee (Incl. of GST) | 17.70
            Travel Insurance | 0.90
            Total Fare (all inclusive) | 1,263.60
            """,
        ),
        SampleBill(
            "cinema app", "559.00",
            """
            GALAXY CINEMAS
            Ticket amount | Rs. 500.00
            Convenience fees | Rs. 59.00
            Amount Paid | Rs. 559.00
            """,
        ),
        SampleBill(
            "pump printer with its meters", "500.00",
            """
            SHREE FUELS
            FP ID 2 Nozl 1
            Fuel : PETROL
            Preset Type : Amount
            Rate : Rs. 102.50
            Volume : 4.88 L
            Amount : Rs. 500.00
            Atot : 1234567.89
            Vtot : 98765.43
            """,
        ),
        SampleBill(
            "American fuel, prices to a thousandth", "35.45",
            """
            HILLTOP GAS
            PUMP# 4
            GALLONS | 10.250
            PRICE/GAL | $3.459
            FUEL SALE | $35.45
            """,
            currency = "USD",
        ),
        SampleBill(
            "British restaurant, service in the total", "58.50",
            """
            THE OLD MILL
            Food | 40.00
            Drinks | 12.00
            Service 12.5% | 6.50
            Total | £58.50
            Amount due | £58.50
            """,
            currency = "GBP",
        ),
        SampleBill(
            "Italian shop, sub total and cash", "12.00",
            """
            BOTTEGA LUNA
            Subtotale | 12,00
            Totale Euro | 12,00
            Pagamento contante | 20,00
            Resto | 8,00
            """,
            form = "EUR",
        ),
        SampleBill(
            "German supermarket, the tax table's own total", "12.50",
            """
            MARKT AM TOR
            SUMME | EUR | 12,50
            BAR | EUR | 20,00
            Rückgeld BAR | EUR | -7,50
            Steuer % | Netto | Steuer | Brutto
            A 7,0% | 11,68 | 0,82 | 12,50
            Gesamtbetrag | 11,68 | 0,82 | 12,50
            """,
            form = "EUR", currency = "EUR",
        ),
        SampleBill(
            "Australian cafe, GST included in total", "18.50",
            """
            WATTLE CAFE
            Total (2 items) | $18.50
            GST included in total | $1.68
            Card | $18.50
            """,
            currency = "USD",
        ),
        SampleBill(
            "Dubai cafe, net below the total", "45.00",
            """
            PALM CAFE
            TOTAL | AED 45.00
            VAT 5% INCL | 2.14
            NET | 42.86
            """,
            currency = "AED",
        ),
        SampleBill(
            "handwritten bill, advance and balance", "750.00",
            """
            SAI DECORATORS
            Total 1250
            Adv 500
            Bal 750
            """,
        ),
        SampleBill(
            "handwritten bill, received and balance", "450.00",
            """
            SAI DECORATORS
            Total amt 450.00
            Recd 500
            Bal 50
            """,
        ),
        SampleBill(
            "shop, the change is called refund", "450.00",
            """
            KUMAR STORES
            Net Amt | 450.00
            Cash Rcvd | 1,000.00
            Refund | 550.00
            """,
        ),
        SampleBill(
            "salon, tip and total collected", "850.00",
            """
            GLOW SALON
            Total | 800.00
            Tip | 50.00
            Total Collected | 850.00
            """,
        ),
        SampleBill(
            "restaurant, settled by card", "1,386.00",
            """
            SPICE COURT
            Grand Total | 1,386.00
            Settled by Card | 1,386.00
            Split 1 of 3 | 462.00
            """,
        ),
        SampleBill(
            "cafe abroad, net before the tax and a total", "19.62",
            """
            LION CAFE
            Subtotal | 20.00
            Discount | 2.00
            Net | 18.00
            GST 9% | 1.62
            Total | 19.62
            """,
            form = "SGD",
        ),
        SampleBill(
            "cafe abroad, the tax between net and total not read", "19.62",
            """
            LION CAFE
            Subtotal | 20.00
            Net | 18.00
            Total | 19.62
            """,
            mayBeEmpty = true, form = "SGD",
        ),
        SampleBill(
            "shop, payable amount with the round off in brackets", "1,249.00",
            """
            SRI BALAJI TRADERS
            Total Value | 1,248.72
            Round Off(+) | 0.28
            Payable Amt | 1,249.00
            """,
        ),
        SampleBill(
            "shop, total invoice value after taxes", "1,180.00",
            """
            SRI BALAJI TRADERS
            Taxable Value | 1,000.00
            CGST 9% | 90.00
            SGST 9% | 90.00
            Total Tax | 180.00
            Total Invoice Value (In Figure) | 1,180.00
            """,
        ),
        SampleBill(
            "medical shop, everything on two lines", "231.00",
            """
            JANATA MEDICALS
            Gross 245.60 | Disc 14.74 | R.Off 0.14
            Net Payable Rs. 231.00
            """,
        ),
        SampleBill(
            "pharmacy app, savings taken off", "412.00",
            """
            Bill summary
            Item total (MRP) | ₹520.00
            Total discount | -₹128.00
            Shipping fee | ₹20.00
            To be paid | ₹412.00
            Total savings of ₹128 on this order
            """,
        ),
        SampleBill(
            "hotel folio, debits and credits", "4,480.00",
            """
            THE GARDEN INN
            Room rent | 4,000.00
            CGST 6% | 240.00
            SGST 6% | 240.00
            Total | 4,480.00 | 0.00
            Balance | 4,480.00
            """,
        ),
        SampleBill(
            "booking site, taxes and pay at the hotel", "4,480.00",
            """
            Your booking
            Room price | ₹4,000
            Taxes and fees | ₹480
            Total price | ₹4,480
            Pay at property | ₹4,480
            """,
        ),
        SampleBill(
            "airport taxi, toll and total", "940.00",
            """
            CITY CABS
            Base fare | 100.00
            Distance fare 28 km | 700.00
            Toll | 95.00
            GST 5% | 45.00
            Net fare | 940.00
            Total bill | 940.00
            """,
        ),
        SampleBill(
            "shop, the total before a discount is not read again below", "1,800.00",
            """
            URBAN SHOES
            Total Amount | 2,000.00
            Festive discount 10% | 200.00
            Amount after discount | 1,800.00
            """,
        ),
        SampleBill(
            "shop, card charge added", "1,020.00",
            """
            URBAN SHOES
            Total | 1,000.00
            Card charges 2% | 20.00
            Total | 1,020.00
            """,
        ),
        SampleBill(
            "shop, paid by two wallets and a card, all told", "2,000.00",
            """
            URBAN SHOES
            Grand Total | 2,000.00
            UPI | 1,200.00
            Cash | 800.00
            Amount Received | 2,000.00
            """,
        ),
        SampleBill(
            "card slip, sale and total", "890.00",
            """
            NEW LIGHT ELECTRICALS
            BATCH NO: 000112 | INVOICE NO: 004410
            SALE
            CARD NO: XXXX XXXX XXXX 1881
            AMOUNT | Rs. 890.00
            TOTAL | Rs. 890.00
            I agree to pay the above total amount
            """,
        ),
        SampleBill(
            "shop, a credit note used", "700.00",
            """
            VASTRA FASHIONS
            Bill Total | 1,000.00
            Credit note adjusted | 300.00
            Net Payable | 700.00
            Card | 700.00
            """,
        ),
        SampleBill(
            "restaurant, half the bill's words misread", "655.00",
            """
            SPICE COURT
            Sub Tota | 624.00
            CGST 2.5 | 15.60
            SGST 2.5 | 15.60
            Rnd | -0.20
            Total | 655.00
            """,
        ),
        SampleBill(
            "Sri Lanka, balance is the change", "850.00",
            """
            LANKA STORES
            TOTAL | 850.00
            CASH | 1,000.00
            BALANCE | 150.00
            NO. OF ITEMS | 3
            """,
            form = "LKR",
        ),
        SampleBill(
            "American diner, tip lines to fill in", "27.35",
            """
            ROUTE 9 DINER
            Subtotal | 25.00
            Tax | 2.35
            Total | 27.35
            Suggested Tip
            15% | 3.75
            20% | 5.00
            Tip | ________
            Total | ________
            """,
            mayBeEmpty = true, form = "USD",
        ),
        SampleBill(
            "a menu, not a bill", null,
            """
            CHAI JUNCTION
            Masala Chai | ₹30
            Filter Coffee | ₹40
            Bun Maska | ₹50
            """,
        ),
        SampleBill(
            "a price tag with one price", "1,299.00",
            """
            VASTRA
            Size L
            ₹1,299.00
            """,
            printed = true,
        ),
        SampleBill(
            "kirana, items with dashes and a total", "245.00",
            """
            MAHALAXMI STORES
            Atta - 120
            Dal - 85
            Salt - 40
            Total - 245
            """,
        ),
        SampleBill(
            "internet bill, last payment and this month's amount", "943.00",
            """
            FIBERNET
            Last payment received | 943.00
            Plan charges | 799.00
            CGST 9% | 71.91
            SGST 9% | 71.91
            Total payable | 942.82
            Rounded to | 943.00
            """,
        ),
        SampleBill(
            "water bill, arrears and total", "612.00",
            """
            CITY WATER BOARD
            Current demand | 512.00
            Arrears | 100.00
            Total | 612.00
            Rebate if paid before 20/11/2026 | 10.00
            """,
        ),
    )

    /** A third set, mostly bills with nothing special about them. */
    private val ordinary = listOf(
        SampleBill(
            "ordinary, tax told below the total", "450.00",
            """
            KAVERI STORES
            Total | 450.00
            GST (included) | 21.43
            """,
        ),
        SampleBill(
            "ordinary, a discount of nothing", "1,250.00",
            """
            KAVERI STORES
            Total | 1,250.00
            Discount | 0.00
            Tip | 0.00
            """,
        ),
        SampleBill(
            "ordinary, prices with tax and no other line", "640.00",
            """
            KAVERI STORES
            Total | 640.00
            Prices inclusive of GST
            Thank you
            """,
        ),
        SampleBill(
            "ordinary, no advance and all of it due", "640.00",
            """
            SAI DECORATORS
            Total Rs. 640.00
            Adv. 0.00
            Due 640.00
            """,
        ),
        SampleBill(
            "ordinary, saving and count below the net amount", "640.00",
            """
            DAILY FRESH
            NET AMOUNT | 640.00
            YOUR SAVING | 55.00
            TOTAL QTY | 7
            """,
        ),
        SampleBill(
            "ordinary, sub total and grand total alike", "640.00",
            """
            DAILY FRESH
            Sub-Total | 640.00
            Grand Total (Rs.) | 640.00
            E. & O.E.
            """,
        ),
        SampleBill(
            "ordinary, pharmacy with a rounding of nothing", "608.00",
            """
            JANATA MEDICALS
            Total | 640.00
            Disc. | 32.00
            Rounding | 0.00
            Net Amt | 608.00
            Saved Rs. 32.00
            """,
        ),
        SampleBill(
            "ordinary, restaurant with packing", "651.00",
            """
            SRI SAI TIFFINS
            Food Total | 600.00
            Packing | 20.00
            CGST 2.5% | 15.50
            SGST 2.5% | 15.50
            Round off | 0.00
            Bill Total | 651.00
            """,
        ),
        SampleBill(
            "hospital, the insurance pays a part", "1,400.00",
            """
            CITY HOSPITAL
            Total Bill Amount | 5,400.00
            Amount Paid By Insurance | 4,000.00
            Patient Payable | 1,400.00
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "electricity, a rebate until the due date", "1,222.00",
            """
            CITY POWER COMPANY
            Net Bill Amount | 1,234.00
            Prompt payment rebate | 12.00
            Amount payable by due date | 1,222.00
            Amount payable after due date | 1,246.00
            """,
        ),
        SampleBill(
            "salon, points below the total", "1,200.00",
            """
            GLOW SALON
            Total | ₹1,200.00
            Loyalty points earned | 12
            Balance points | 240
            """,
        ),
        SampleBill(
            "ordinary, paid by an app and nothing due", "640.00",
            """
            KAVERI STORES
            Total: 640.00
            Paid (GPay): 640.00
            Due: 0
            """,
        ),
        SampleBill(
            "recharge, a fee on the amount", "1,210.00",
            """
            Recharge receipt
            Amount | ₹1,200.00
            Convenience fee | ₹10.00
            Total amount | ₹1,210.00
            """,
        ),
        SampleBill(
            "ordinary, taxes and their total below the net amount", "450.00",
            """
            KAVERI STORES
            Net Amount | 450.00
            CGST 2.5% | 10.71
            SGST 2.5% | 10.71
            Total GST | 21.42
            """,
        ),
        SampleBill(
            "ordinary, a wallet balance below", "450.00",
            """
            KAVERI STORES
            Grand Total | 450.00
            Paid amount | 450.00
            Wallet balance | 120.00
            """,
        ),
        SampleBill(
            "ordinary, less five per cent", "475.00",
            """
            PATEL HARDWARE
            Total | 500.00
            Less: 5% | 25.00
            Total | 475.00
            """,
        ),
        SampleBill(
            "gross amount with the taxes in it", "450.00",
            """
            PATEL HARDWARE
            Gross Amount | 450.00
            CGST 2.5% | 10.71
            SGST 2.5% | 10.72
            """,
        ),
        SampleBill(
            "metro ticket", "40.00",
            """
            CITY METRO
            From Central To Airport
            Fare: Rs. 40.00
            Valid till 11:59
            """,
        ),
        SampleBill(
            "two rates of tax below the total", "1,072.00",
            """
            DAILY FRESH
            TOTAL | 1,072.00
            CGST 2.5% on 500.00 | 12.50
            SGST 2.5% on 500.00 | 12.50
            CGST 6% on 420.54 | 25.23
            SGST 6% on 420.54 | 25.23
            """,
            mayBeEmpty = true,
        ),
        SampleBill(
            "the total twice, once with its sign", "560.00",
            """
            SRI SAI TIFFINS
            Total | 560.00
            Total Payable | ₹560.00
            Scan to pay
            """,
        ),
        SampleBill(
            "the last total without its word", "450.00",
            """
            KAVERI STORES
            Total | 449.60
            Round Off | 0.40
            ₹450.00
            """,
        ),
        SampleBill(
            "hire, a deposit asked for with the rent", "3,500.00",
            """
            CITY BIKES
            Rent 3 days | 1,500.00
            Total | 1,500.00
            Refundable deposit | 2,000.00
            Amount payable | 3,500.00
            """,
        ),
        SampleBill(
            "American cafe, tip chosen on the screen", "9.60",
            """
            CORNER DELI
            Subtotal | $7.50
            Sales Tax (8%) | $0.60
            Tip | $1.50
            Total | $9.60
            Credit card | $9.60
            """,
            currency = "USD",
        ),
        SampleBill(
            "American shop, coupon after the subtotal", "27.00",
            """
            HILLTOP MARKET
            SUBTOTAL | 30.00
            MFR COUPON | 5.00-
            TAX | 2.00
            TOTAL | 27.00
            DEBIT | 27.00
            TOTAL COUPONS | 5.00
            """,
            form = "USD",
        ),
        SampleBill(
            "shop, taxes on top of the total and no sum after", null,
            """
            PATEL HARDWARE
            Total | 1,000.00
            CGST 9% | 90.00
            SGST 9% | 90.00
            """,
        ),
        SampleBill(
            "grocery app, paid from two places, no sum after", "430.00",
            """
            Bill summary
            Bill Total | ₹480.00
            Wallet | -₹50.00
            """,
            mayBeEmpty = true,
        ),
    )

    val all: List<SampleBill> = shops + apps + restaurants + pharmacies + travel + slips + abroad + others + later + ordinary +
        HardBills.all + LaterBills.all + RepairedBills.all + SettledBills.all
}
