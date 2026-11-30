package com.example.domain

import com.example.model.Invoice
import com.example.model.LineItem
import com.example.model.Purchase
import com.example.model.SupplyCategory
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class DocumentTotals(
    val taxableTotal: Double,
    val cgstTotal: Double,
    val sgstTotal: Double,
    val igstTotal: Double,
    val cessTotal: Double,
    val taxTotal: Double,
    val rawTotal: Double,
    val roundOff: Double,
    val grandTotal: Double
)

data class HsnSummaryRow(
    val hsnCode: String,
    val unit: String,
    val totalQuantity: Double,
    val taxableValue: Double,
    val cgst: Double,
    val sgst: Double,
    val igst: Double,
    val cess: Double,
    val totalTax: Double,
    val totalValue: Double
)

data class B2CSummaryRow(
    val stateCode: String,
    val stateName: String,
    val gstRate: Double,
    val taxableValue: Double,
    val cgst: Double,
    val sgst: Double,
    val igst: Double,
    val totalValue: Double
)

data class Gstr1Report(
    val b2bInvoices: List<Invoice>,
    val b2bTaxable: Double,
    val b2bCgst: Double,
    val b2bSgst: Double,
    val b2bIgst: Double,
    val b2bTotal: Double,
    val b2cRows: List<B2CSummaryRow>,
    val b2cTaxable: Double,
    val b2cCgst: Double,
    val b2cSgst: Double,
    val b2cIgst: Double,
    val b2cTotal: Double,
    val hsnRows: List<HsnSummaryRow>,
    val totalTaxable: Double,
    val totalTax: Double,
    val grandTotal: Double
)

data class Gstr2Report(
    val b2bPurchases: List<Purchase>,
    val unregisteredPurchases: List<Purchase>,
    val eligibleTaxable: Double,
    val eligibleCgstItc: Double,
    val eligibleSgstItc: Double,
    val eligibleIgstItc: Double,
    val eligibleCessItc: Double,
    val totalEligibleItc: Double,
    val totalPurchaseValue: Double
)

data class Gstr3bSummary(
    val outwardTaxable: Double,
    val outwardIgst: Double,
    val outwardCgst: Double,
    val outwardSgst: Double,
    val outwardCess: Double,
    val inwardItcIgst: Double,
    val inwardItcCgst: Double,
    val inwardItcSgst: Double,
    val inwardItcCess: Double,
    val netIgstPayable: Double,
    val netCgstPayable: Double,
    val netSgstPayable: Double,
    val netCessPayable: Double,
    val totalOutputTax: Double,
    val totalInputItc: Double,
    val totalNetTaxPayable: Double,
    val carriedForwardItc: Double
)

object GstCalculator {

    private val gstinRegex = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")

    fun isValidGstin(gstin: String): Boolean {
        val clean = gstin.trim().uppercase()
        return clean.isEmpty() || gstinRegex.matches(clean)
    }

    fun isInterState(companyStateCode: String, placeOfSupplyCode: String): Boolean {
        val c = companyStateCode.trim().padStart(2, '0')
        val p = placeOfSupplyCode.trim().padStart(2, '0')
        return c != p
    }

    fun round2(value: Double): Double =
        (value * 100.0).roundToLong() / 100.0

    fun calculateLineItem(
        itemId: String,
        name: String,
        hsnCode: String,
        unit: String,
        quantity: Double,
        rate: Double,
        discountPercent: Double,
        gstRate: Double,
        cessRate: Double,
        interState: Boolean,
        taxInclusive: Boolean
    ): LineItem {
        val safeQty = quantity.coerceAtLeast(0.0)
        val safeRate = rate.coerceAtLeast(0.0)
        val safeDisc = discountPercent.coerceIn(0.0, 100.0)
        val safeGst = gstRate.coerceAtLeast(0.0)
        val safeCess = cessRate.coerceAtLeast(0.0)

        val grossBeforeTaxOrIncl = safeQty * safeRate * (1.0 - safeDisc / 100.0)
        val taxableAmount = if (taxInclusive && (safeGst + safeCess) > 0.0) {
            round2(grossBeforeTaxOrIncl / (1.0 + (safeGst + safeCess) / 100.0))
        } else {
            round2(grossBeforeTaxOrIncl)
        }

        val totalGstAmount = round2(taxableAmount * safeGst / 100.0)
        val cgst = if (interState) 0.0 else round2(totalGstAmount / 2.0)
        val sgst = if (interState) 0.0 else round2(totalGstAmount - cgst)
        val igst = if (interState) totalGstAmount else 0.0
        val cess = round2(taxableAmount * safeCess / 100.0)
        val total = round2(taxableAmount + cgst + sgst + igst + cess)

        return LineItem(
            itemId = itemId,
            name = name,
            hsnCode = hsnCode,
            unit = unit,
            quantity = safeQty,
            rate = safeRate,
            discountPercent = safeDisc,
            gstRate = safeGst,
            cessRate = safeCess,
            taxableAmount = taxableAmount,
            cgstAmount = cgst,
            sgstAmount = sgst,
            igstAmount = igst,
            cessAmount = cess,
            totalAmount = total
        )
    }

    fun recalculateLines(items: List<LineItem>, interState: Boolean): List<LineItem> {
        return items.map { item ->
            val totalTax = round2(item.taxableAmount * item.gstRate / 100.0)
            val cgst = if (interState) 0.0 else round2(totalTax / 2.0)
            val sgst = if (interState) 0.0 else round2(totalTax - cgst)
            val igst = if (interState) totalTax else 0.0
            val cess = round2(item.taxableAmount * item.cessRate / 100.0)
            item.copy(
                cgstAmount = cgst,
                sgstAmount = sgst,
                igstAmount = igst,
                cessAmount = cess,
                totalAmount = round2(item.taxableAmount + cgst + sgst + igst + cess)
            )
        }
    }

    fun calculateTotals(items: List<LineItem>, autoRoundOff: Boolean = true): DocumentTotals {
        val taxable = round2(items.sumOf { it.taxableAmount })
        val cgst = round2(items.sumOf { it.cgstAmount })
        val sgst = round2(items.sumOf { it.sgstAmount })
        val igst = round2(items.sumOf { it.igstAmount })
        val cess = round2(items.sumOf { it.cessAmount })
        val taxTotal = round2(cgst + sgst + igst + cess)
        val raw = round2(taxable + taxTotal)
        val grand = if (autoRoundOff) raw.roundToLong().toDouble() else raw
        val roundOff = round2(grand - raw)
        return DocumentTotals(
            taxableTotal = taxable,
            cgstTotal = cgst,
            sgstTotal = sgst,
            igstTotal = igst,
            cessTotal = cess,
            taxTotal = taxTotal,
            rawTotal = raw,
            roundOff = roundOff,
            grandTotal = grand
        )
    }

    fun generateGstr1(invoices: List<Invoice>): Gstr1Report {
        val b2b = invoices.filter { it.supplyCategory == SupplyCategory.B2B.name && it.partyGstin.trim().length == 15 }
        val b2c = invoices.filter { !(it.supplyCategory == SupplyCategory.B2B.name && it.partyGstin.trim().length == 15) }

        val b2cGroupMap = linkedMapOf<Triple<String, String, Double>, B2CSummaryRow>()
        b2c.forEach { inv ->
            inv.items.forEach { item ->
                val key = Triple(inv.placeOfSupplyCode, inv.placeOfSupplyName, item.gstRate)
                val existing = b2cGroupMap[key]
                b2cGroupMap[key] = if (existing == null) {
                    B2CSummaryRow(
                        stateCode = inv.placeOfSupplyCode,
                        stateName = inv.placeOfSupplyName,
                        gstRate = item.gstRate,
                        taxableValue = item.taxableAmount,
                        cgst = item.cgstAmount,
                        sgst = item.sgstAmount,
                        igst = item.igstAmount,
                        totalValue = item.totalAmount
                    )
                } else {
                    existing.copy(
                        taxableValue = round2(existing.taxableValue + item.taxableAmount),
                        cgst = round2(existing.cgst + item.cgstAmount),
                        sgst = round2(existing.sgst + item.sgstAmount),
                        igst = round2(existing.igst + item.igstAmount),
                        totalValue = round2(existing.totalValue + item.totalAmount)
                    )
                }
            }
        }

        val hsnMap = linkedMapOf<Pair<String, String>, HsnSummaryRow>()
        invoices.forEach { inv ->
            inv.items.forEach { item ->
                val hsn = item.hsnCode.ifBlank { "NA" }
                val key = hsn to item.unit
                val existing = hsnMap[key]
                val itemTax = round2(item.cgstAmount + item.sgstAmount + item.igstAmount + item.cessAmount)
                hsnMap[key] = if (existing == null) {
                    HsnSummaryRow(
                        hsnCode = hsn,
                        unit = item.unit,
                        totalQuantity = item.quantity,
                        taxableValue = item.taxableAmount,
                        cgst = item.cgstAmount,
                        sgst = item.sgstAmount,
                        igst = item.igstAmount,
                        cess = item.cessAmount,
                        totalTax = itemTax,
                        totalValue = item.totalAmount
                    )
                } else {
                    existing.copy(
                        totalQuantity = round2(existing.totalQuantity + item.quantity),
                        taxableValue = round2(existing.taxableValue + item.taxableAmount),
                        cgst = round2(existing.cgst + item.cgstAmount),
                        sgst = round2(existing.sgst + item.sgstAmount),
                        igst = round2(existing.igst + item.igstAmount),
                        cess = round2(existing.cess + item.cessAmount),
                        totalTax = round2(existing.totalTax + itemTax),
                        totalValue = round2(existing.totalValue + item.totalAmount)
                    )
                }
            }
        }

        val b2bTaxable = round2(b2b.sumOf { it.taxableTotal })
        val b2bCgst = round2(b2b.sumOf { it.cgstTotal })
        val b2bSgst = round2(b2b.sumOf { it.sgstTotal })
        val b2bIgst = round2(b2b.sumOf { it.igstTotal })
        val b2bTotal = round2(b2b.sumOf { it.grandTotal })

        val b2cTaxable = round2(b2c.sumOf { it.taxableTotal })
        val b2cCgst = round2(b2c.sumOf { it.cgstTotal })
        val b2cSgst = round2(b2c.sumOf { it.sgstTotal })
        val b2cIgst = round2(b2c.sumOf { it.igstTotal })
        val b2cTotal = round2(b2c.sumOf { it.grandTotal })

        val totalTaxable = round2(b2bTaxable + b2cTaxable)
        val totalTax = round2(invoices.sumOf { it.cgstTotal + it.sgstTotal + it.igstTotal + it.cessTotal })
        val grandTotal = round2(invoices.sumOf { it.grandTotal })

        return Gstr1Report(
            b2bInvoices = b2b,
            b2bTaxable = b2bTaxable,
            b2bCgst = b2bCgst,
            b2bSgst = b2bSgst,
            b2bIgst = b2bIgst,
            b2bTotal = b2bTotal,
            b2cRows = b2cGroupMap.values.toList(),
            b2cTaxable = b2cTaxable,
            b2cCgst = b2cCgst,
            b2cSgst = b2cSgst,
            b2cIgst = b2cIgst,
            b2cTotal = b2cTotal,
            hsnRows = hsnMap.values.toList(),
            totalTaxable = totalTaxable,
            totalTax = totalTax,
            grandTotal = grandTotal
        )
    }

    fun generateGstr2(purchases: List<Purchase>): Gstr2Report {
        val b2b = purchases.filter { it.supplyCategory == SupplyCategory.B2B.name && it.partyGstin.trim().length == 15 }
        val unreg = purchases.filter { !(it.supplyCategory == SupplyCategory.B2B.name && it.partyGstin.trim().length == 15) }
        val eligible = purchases.filter { it.itcEligible }
        val eligTaxable = round2(eligible.sumOf { it.taxableTotal })
        val eligCgst = round2(eligible.sumOf { it.cgstTotal })
        val eligSgst = round2(eligible.sumOf { it.sgstTotal })
        val eligIgst = round2(eligible.sumOf { it.igstTotal })
        val eligCess = round2(eligible.sumOf { it.cessTotal })
        return Gstr2Report(
            b2bPurchases = b2b,
            unregisteredPurchases = unreg,
            eligibleTaxable = eligTaxable,
            eligibleCgstItc = eligCgst,
            eligibleSgstItc = eligSgst,
            eligibleIgstItc = eligIgst,
            eligibleCessItc = eligCess,
            totalEligibleItc = round2(eligCgst + eligSgst + eligIgst + eligCess),
            totalPurchaseValue = round2(purchases.sumOf { it.grandTotal })
        )
    }

    fun generateGstr3b(invoices: List<Invoice>, purchases: List<Purchase>): Gstr3bSummary {
        val outTaxable = round2(invoices.sumOf { it.taxableTotal })
        val outIgst = round2(invoices.sumOf { it.igstTotal })
        val outCgst = round2(invoices.sumOf { it.cgstTotal })
        val outSgst = round2(invoices.sumOf { it.sgstTotal })
        val outCess = round2(invoices.sumOf { it.cessTotal })

        val eligiblePurchases = purchases.filter { it.itcEligible }
        val itcIgst = round2(eligiblePurchases.sumOf { it.igstTotal })
        val itcCgst = round2(eligiblePurchases.sumOf { it.cgstTotal })
        val itcSgst = round2(eligiblePurchases.sumOf { it.sgstTotal })
        val itcCess = round2(eligiblePurchases.sumOf { it.cessTotal })

        // Standard GST ITC Utilization Order:
        // 1. IGST credit first against IGST, then CGST, then SGST
        var remIgstItc = itcIgst
        val igstUsedOnIgst = minOf(outIgst, remIgstItc)
        remIgstItc = round2(remIgstItc - igstUsedOnIgst)
        var remOutIgst = round2(outIgst - igstUsedOnIgst)

        val igstUsedOnCgst = minOf(outCgst, remIgstItc)
        remIgstItc = round2(remIgstItc - igstUsedOnCgst)
        var remOutCgst = round2(outCgst - igstUsedOnCgst)

        val igstUsedOnSgst = minOf(outSgst, remIgstItc)
        remIgstItc = round2(remIgstItc - igstUsedOnSgst)
        var remOutSgst = round2(outSgst - igstUsedOnSgst)

        // 2. CGST credit against CGST, then IGST
        var remCgstItc = itcCgst
        val cgstUsedOnCgst = minOf(remOutCgst, remCgstItc)
        remCgstItc = round2(remCgstItc - cgstUsedOnCgst)
        remOutCgst = round2(remOutCgst - cgstUsedOnCgst)

        val cgstUsedOnIgst = minOf(remOutIgst, remCgstItc)
        remCgstItc = round2(remCgstItc - cgstUsedOnIgst)
        remOutIgst = round2(remOutIgst - cgstUsedOnIgst)

        // 3. SGST credit against SGST, then IGST
        var remSgstItc = itcSgst
        val sgstUsedOnSgst = minOf(remOutSgst, remSgstItc)
        remSgstItc = round2(remSgstItc - sgstUsedOnSgst)
        remOutSgst = round2(remOutSgst - sgstUsedOnSgst)

        val sgstUsedOnIgst = minOf(remOutIgst, remSgstItc)
        remSgstItc = round2(remSgstItc - sgstUsedOnIgst)
        remOutIgst = round2(remOutIgst - sgstUsedOnIgst)

        val netCess = round2((outCess - itcCess).coerceAtLeast(0.0))
        val carriedCess = round2((itcCess - outCess).coerceAtLeast(0.0))

        val totalOutput = round2(outIgst + outCgst + outSgst + outCess)
        val totalItc = round2(itcIgst + itcCgst + itcSgst + itcCess)
        val totalNetPayable = round2(remOutIgst + remOutCgst + remOutSgst + netCess)
        val totalCarriedItc = round2(remIgstItc + remCgstItc + remSgstItc + carriedCess)

        return Gstr3bSummary(
            outwardTaxable = outTaxable,
            outwardIgst = outIgst,
            outwardCgst = outCgst,
            outwardSgst = outSgst,
            outwardCess = outCess,
            inwardItcIgst = itcIgst,
            inwardItcCgst = itcCgst,
            inwardItcSgst = itcSgst,
            inwardItcCess = itcCess,
            netIgstPayable = remOutIgst,
            netCgstPayable = remOutCgst,
            netSgstPayable = remOutSgst,
            netCessPayable = netCess,
            totalOutputTax = totalOutput,
            totalInputItc = totalItc,
            totalNetTaxPayable = totalNetPayable,
            carriedForwardItc = totalCarriedItc
        )
    }

    fun formatInr(amount: Double): String {
        val locale = Locale("en", "IN")
        val nf = NumberFormat.getCurrencyInstance(locale)
        nf.minimumFractionDigits = 2
        nf.maximumFractionDigits = 2
        return nf.format(amount)
    }

    fun formatCompactNumber(value: Double): String {
        return if (abs(value - value.toLong()) < 0.001) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun amountInWords(amount: Double): String {
        val rupees = amount.toLong().coerceAtLeast(0L)
        val paise = ((amount - rupees) * 100.0).roundToLong().coerceIn(0L, 99L)
        val rupeeWords = convertNumberToIndianWords(rupees)
        return if (paise > 0) {
            "Rupees $rupeeWords and ${convertNumberToIndianWords(paise)} Paise Only"
        } else {
            "Rupees $rupeeWords Only"
        }
    }

    private val units = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

    private fun twoDigits(n: Int): String = when {
        n < 20 -> units[n]
        else -> tens[n / 10] + if (n % 10 > 0) " ${units[n % 10]}" else ""
    }

    private fun convertNumberToIndianWords(n: Long): String {
        if (n == 0L) return "Zero"
        val sb = StringBuilder()
        val crores = (n / 10000000L).toInt()
        val lakhs = ((n / 100000L) % 100L).toInt()
        val thousands = ((n / 1000L) % 100L).toInt()
        val hundreds = ((n / 100L) % 10L).toInt()
        val rest = (n % 100L).toInt()

        if (crores > 0) sb.append("${convertNumberToIndianWords(crores.toLong())} Crore ")
        if (lakhs > 0) sb.append("${twoDigits(lakhs)} Lakh ")
        if (thousands > 0) sb.append("${twoDigits(thousands)} Thousand ")
        if (hundreds > 0) sb.append("${units[hundreds]} Hundred ")
        if (rest > 0) sb.append(twoDigits(rest))
        return sb.toString().trim()
    }
}
