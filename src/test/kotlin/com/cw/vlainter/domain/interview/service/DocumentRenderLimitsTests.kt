package com.cw.vlainter.domain.interview.service

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import javax.imageio.ImageIO

class DocumentRenderLimitsTests {

    @Test
    fun `일반 A4 페이지는 요청한 해상도를 유지한다`() {
        assertThat(DocumentRenderLimits.pdfDpi(595f, 842f, 140f)).isEqualTo(140f)
        assertThat(DocumentRenderLimits.pdfDpi(595f, 842f, 300f)).isEqualTo(300f)
    }

    @Test
    fun `비정상적으로 큰 페이지는 픽셀 상한 안으로 줄인다`() {
        val dpi = DocumentRenderLimits.pdfDpi(14_400f, 14_400f, 140f)

        val pixels = (14_400.0 / 72 * dpi) * (14_400.0 / 72 * dpi)
        assertThat(pixels).isLessThanOrEqualTo(DocumentRenderLimits.MAX_RENDER_PIXELS * 1.001)
        assertThat(DocumentRenderLimits.scale(1_280, 720, 1.0)).isEqualTo(1.0)
        assertThat(DocumentRenderLimits.scale(50_000, 50_000, 1.0)).isLessThan(0.1)
    }

    @Test
    fun `정상 이미지는 읽고 형식을 모르면 null을 돌려준다`() {
        val bytes = png(20, 10)

        assertThat(DocumentRenderLimits.imageSize(bytes)).isEqualTo(20 to 10)
        assertThat(DocumentRenderLimits.readImage(bytes)?.width).isEqualTo(20)
        assertThat(DocumentRenderLimits.readImage("not an image".toByteArray())).isNull()
    }

    @Test
    fun `크기를 부풀린 이미지는 디코딩하기 전에 거절한다`() {
        val exception = assertThrows<ResponseStatusException> {
            DocumentRenderLimits.readImage(withDeclaredSize(png(1, 1), 30_000, 30_000))
        }

        assertThat(exception.statusCode).isEqualTo(HttpStatus.BAD_REQUEST)
    }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", it)
    }.toByteArray()

    /** PNG IHDR(오프셋 12~28)의 가로·세로만 바꾸고 CRC를 다시 계산한다. */
    private fun withDeclaredSize(source: ByteArray, width: Int, height: Int): ByteArray {
        val bytes = source.copyOf()
        ByteBuffer.wrap(bytes).putInt(16, width).putInt(20, height)
        val crc = CRC32().apply { update(bytes, 12, 17) }.value.toInt()
        ByteBuffer.wrap(bytes).putInt(29, crc)
        return bytes
    }
}
