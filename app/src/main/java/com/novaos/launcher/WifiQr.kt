package com.novaos.launcher

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.Locale

/** Standard Wi-Fi QR payload that phone cameras offer to join: WIFI:T:WPA;S:ssid;P:password;; */
fun wifiQrPayload(wifi: Wifi): String {
    val security = wifi.security.trim().uppercase(Locale.ROOT)
    val type = when {
        wifi.password.isEmpty() || security in setOf("NONE", "OPEN", "NOPASS") -> "nopass"
        security == "WEP" -> "WEP"
        else -> "WPA" // WPA, WPA2, WPA3 and anything unknown
    }
    val password = if (type == "nopass") "" else "P:${escapeWifi(wifi.password)};"
    return "WIFI:T:$type;S:${escapeWifi(wifi.ssid)};$password;"
}

private fun escapeWifi(value: String) = buildString {
    for (c in value) {
        if (c in "\\;,:\"") append('\\')
        append(c)
    }
}

fun qrImageBitmap(content: String, sizePx: Int): ImageBitmap {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 1,
    )
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val width = matrix.width
    val height = matrix.height
    val pixels = IntArray(width * height) { if (matrix.get(it % width, it / width)) Color.BLACK else Color.WHITE }
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    return bitmap.asImageBitmap()
}
