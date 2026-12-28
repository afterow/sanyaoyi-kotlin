package com.afterow.sanyaoyi.data

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * 二维码编解码：只做「文本 → 位图」和「位图 → 文本」，不碰相机。
 *
 * 用 zxing core（纯 Java）而不是 Android 版：分享卡片只需要生成码，
 * 导入只需要从相册挑一张图来识别，省掉相机权限与 CameraX 依赖。
 *
 * 容错等级用 M：卡片可能被二次压缩上传，M 在容量与抗污损之间比较平衡。
 */
object QrCode {

    /** 生成二维码位图；[sizePx] 是目标边长，实际按整数倍放大，保证像素边界锐利 */
    fun encode(text: String, sizePx: Int = 600): Bitmap {
        val matrix = matrix(text)
        // 向上取整：模块数不能整除时向下取整会让出图比请求尺寸小，贴到固定画框里就留白不均
        val scale = maxOf(1, (sizePx + matrix.width - 1) / matrix.width)
        val width = matrix.width * scale
        val height = matrix.height * scale
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val row = (y / scale) * matrix.width
            for (x in 0 until width) {
                pixels[y * width + x] = if (matrix.get(x / scale, y / scale)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** 只取码点矩阵，供绘制与单测使用（不依赖 Bitmap） */
    fun matrix(text: String): BitMatrix {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
        return QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    }

    /** 从位图识别二维码文本；识别不出返回 null（不抛异常给 UI） */
    fun decode(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val reader = MultiFormatReader()
        return try {
            reader.setHints(hints)
            reader.decodeWithState(binary)?.text
        } catch (t: Throwable) {
            null
        } finally {
            reader.reset()
        }
    }
}
