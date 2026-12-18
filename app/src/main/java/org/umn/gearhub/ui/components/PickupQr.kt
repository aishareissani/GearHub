package org.umn.gearhub.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun QrCodeImage(content: String, modifier: Modifier = Modifier, size: Dp = 160.dp) {
    val bitmap = remember(content) {
        val matrix = QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 1)
        )
        createBitmap(matrix.width, matrix.height).also { bmp ->
            for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
                bmp[x, y] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }.asImageBitmap()
    }
    Image(
        bitmap = bitmap,
        contentDescription = "QR kode serah-terima",
        filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
        modifier = modifier.size(size)
    )
}
