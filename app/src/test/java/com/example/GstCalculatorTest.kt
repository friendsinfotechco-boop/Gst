package com.example

import com.example.domain.GstCalculator
import com.example.model.Invoice
import com.example.model.Purchase
import com.example.model.SupplyCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GstCalculatorTest {

    @Test
    fun intraStateLine_splitsEquallyIntoCgstAndSgst() {
        val line = GstCalculator.calculateLineItem(
            itemId = "1",
            name = "POS Printer",
            hsnCode = "8443",
            unit = "PCS",
            quantity = 2.0,
            rate = 5000.0,
            discountPercent = 10.0,
            gstRate = 18.0,
            cessRate = 0.0,
            interState = false,
            taxInclusive = false
        )
        assertEquals(9000.0, line.taxableAmount, 0.01)
        assertEquals(810.0, line.cgstAmount, 0.01)
        assertEquals(810.0, line.sgstAmount, 0.01)
        assertEquals(0.0, line.igstAmount, 0.01)
        assertEquals(10620.0, line.totalAmount, 0.01)
    }

    @Test
    fun interStateTaxInclusiveLine_computesIgstOnly() {
        val line = GstCalculator.calculateLineItem(
            itemId = "2",
            name = "Scanner",
            hsnCode = "8471",
            unit = "PCS",
            quantity = 1.0,
            rate = 1180.0,
            discountPercent = 0.0,
            gstRate = 18.0,
            cessRate = 0.0,
            interState = true,
            taxInclusive = true
        )
        assertEquals(1000.0, line.taxableAmount, 0.01)
        assertEquals(0.0, line.cgstAmount, 0.01)
        assertEquals(0.0, line.sgstAmount, 0.01)
        assertEquals(180.0, line.igstAmount, 0.01)
        assertEquals(1180.0, line.totalAmount, 0.01)
    }

    @Test
    fun gstr1_gstr2_gstr3b_aggregationAndSetOff() {
        val invLine = GstCalculator.calculateLineItem(
            itemId = "1", name = "Item A", hsnCode = "8443", unit = "PCS",
            quantity = 1.0, rate = 10000.0, discountPercent = 0.0,
            gstRate = 18.0, cessRate = 0.0, interState = false, taxInclusive = false
        )
        val purLine = GstCalculator.calculateLineItem(
            itemId = "1", name = "Item A", hsnCode = "8443", unit = "PCS",
            quantity = 1.0, rate = 5000.0, discountPercent = 0.0,
            gstRate = 18.0, cessRate = 0.0, interState = true, taxInclusive = false
        )
        val invoice = Invoice(
            id = "inv1",
            invoiceNumber = "INV-0001",
            dateMillis = 1000L,
            partyName = "Acme Corp",
            partyGstin = "27AAACM1234B1Z9",
            placeOfSupplyCode = "27",
            placeOfSupplyName = "Maharashtra",
            supplyCategory = SupplyCategory.B2B.name,
            interState = false,
            items = listOf(invLine),
            taxableTotal = 10000.0,
            cgstTotal = 900.0,
            sgstTotal = 900.0,
            igstTotal = 0.0,
            grandTotal = 11800.0
        )
        val purchase = Purchase(
            id = "pur1",
            billNumber = "PUR-0001",
            supplierInvoiceNo = "SUP-1",
            dateMillis = 1000L,
            partyName = "Tech Supply",
            partyGstin = "29AAACT1234B1Z2",
            placeOfSupplyCode = "29",
            placeOfSupplyName = "Karnataka",
            supplyCategory = SupplyCategory.B2B.name,
            interState = true,
            itcEligible = true,
            items = listOf(purLine),
            taxableTotal = 5000.0,
            cgstTotal = 0.0,
            sgstTotal = 0.0,
            igstTotal = 900.0,
            grandTotal = 5900.0
        )

        val g1 = GstCalculator.generateGstr1(listOf(invoice))
        assertEquals(1, g1.b2bInvoices.size)
        assertEquals(10000.0, g1.totalTaxable, 0.01)
        assertEquals(1, g1.hsnRows.size)

        val g2 = GstCalculator.generateGstr2(listOf(purchase))
        assertEquals(900.0, g2.totalEligibleItc, 0.01)

        val g3b = GstCalculator.generateGstr3b(listOf(invoice), listOf(purchase))
        assertEquals(1800.0, g3b.totalOutputTax, 0.01)
        assertEquals(900.0, g3b.totalInputItc, 0.01)
        // IGST ITC (900) offsets CGST (900), leaving SGST (900) payable
        assertEquals(0.0, g3b.netCgstPayable, 0.01)
        assertEquals(900.0, g3b.netSgstPayable, 0.01)
        assertEquals(900.0, g3b.totalNetTaxPayable, 0.01)
    }

    @Test
    fun gstinValidation_and_amountInWords() {
        assertTrue(GstCalculator.isValidGstin("27AABCU9603R1ZM"))
        assertTrue(GstCalculator.isValidGstin(""))
        assertFalse(GstCalculator.isValidGstin("INVALID123"))
        assertEquals("Rupees Ten Thousand Six Hundred Twenty Only", GstCalculator.amountInWords(10620.0))
    }
}
