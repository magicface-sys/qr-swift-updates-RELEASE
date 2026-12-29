package com.example.domain.qr

import com.google.zxing.BarcodeFormat

/** What the Scan screen reads. Barcodes only is the default; the person can change it on the Scan screen. */
enum class ScanMode(val label: String, val formats: List<BarcodeFormat>) {
    BARCODES(
        "Barcodes",
        listOf(
            BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.ITF, BarcodeFormat.CODABAR
        )
    ),
    QR("QR codes", listOf(BarcodeFormat.QR_CODE)),
    ALL("All", BARCODES_AND_QR());

    companion object {
        val DEFAULT = BARCODES
        fun fromName(name: String?): ScanMode = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

@Suppress("FunctionName")
private fun BARCODES_AND_QR(): List<BarcodeFormat> = listOf(
    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
    BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.ITF, BarcodeFormat.CODABAR,
    BarcodeFormat.QR_CODE
)
