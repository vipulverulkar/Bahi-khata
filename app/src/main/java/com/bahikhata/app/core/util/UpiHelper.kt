package com.bahikhata.app.core.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.bahikhata.app.core.common.Constants
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object UpiHelper {

    fun buildUpiUri(
        upiId: String,
        merchantName: String,
        amount: String,
        note: String
    ): Uri = Uri.Builder()
        .scheme("upi")
        .authority("pay")
        .appendQueryParameter("pa", upiId)
        .appendQueryParameter("pn", merchantName)
        .appendQueryParameter("am", amount)
        .appendQueryParameter("cu", Constants.UPI_CURRENCY)
        .appendQueryParameter("tn", note)
        .build()

    fun paymentIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW, uri)

    /** Renders a QR bitmap for the given content. Runs on the calling thread. */
    fun qrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    fun isUpiAppAvailable(context: Context, uri: Uri): Boolean {
        val intent = paymentIntent(uri)
        return intent.resolveActivity(context.packageManager) != null
    }

    private val UPI_ID_PATTERN = Regex("^[\\w.\\-]{2,}@[a-zA-Z]{2,}$")

    /** Basic `name@bank` shape check; the UPI app verifies ownership. */
    fun isValidUpiId(upiId: String): Boolean =
        UPI_ID_PATTERN.matches(upiId.trim())
}
