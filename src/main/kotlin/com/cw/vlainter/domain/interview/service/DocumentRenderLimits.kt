package com.cw.vlainter.domain.interview.service

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 업로드 문서가 선언한 페이지 수·크기를 그대로 믿고 렌더링하면 작은 파일로도 메모리를 고갈시킬 수 있어 상한을 둔다.
 */
internal object DocumentRenderLimits {
    const val MAX_OCR_PAGES = 60
    const val MAX_VISUAL_PAGES = 150
    const val MAX_RENDER_PIXELS = 12_000_000L
    const val MAX_SOURCE_IMAGE_PIXELS = 40_000_000L
    private const val POINTS_PER_INCH = 72.0

    fun pdfDpi(widthPoints: Float, heightPoints: Float, requestedDpi: Float): Float {
        val squareInches = (widthPoints / POINTS_PER_INCH) * (heightPoints / POINTS_PER_INCH)
        if (!squareInches.isFinite() || squareInches <= 0.0) return requestedDpi
        return min(requestedDpi.toDouble(), sqrt(MAX_RENDER_PIXELS / squareInches)).toFloat()
    }

    fun scale(width: Int, height: Int, requestedScale: Double): Double {
        val pixels = max(1L, width.toLong() * height.toLong())
        return min(requestedScale, sqrt(MAX_RENDER_PIXELS.toDouble() / pixels))
    }

    /** 픽셀을 디코딩하지 않고 헤더에서 크기만 읽는다. 지원하지 않는 형식이면 null. */
    fun imageSize(bytes: ByteArray): Pair<Int, Int>? {
        ImageIO.createImageInputStream(ByteArrayInputStream(bytes))?.use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return null
            try {
                reader.input = input
                return reader.getWidth(0) to reader.getHeight(0)
            } finally {
                reader.dispose()
            }
        }
        return null
    }

    fun readImage(bytes: ByteArray): BufferedImage? {
        val (width, height) = imageSize(bytes) ?: return null
        if (width.toLong() * height.toLong() > MAX_SOURCE_IMAGE_PIXELS) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "이미지 해상도가 너무 큽니다.")
        }
        return ByteArrayInputStream(bytes).use(ImageIO::read)
    }
}
