package chibeve.lobby

import chibeve.lobby.domain.rules.checkedPhoto
import chibeve.shared.domain.DomainError
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PhotoTest {
    private fun jpeg(
        width: Int,
        height: Int,
        padding: Int = 0,
    ) = listOf(0xFF, 0xD8, 0xFF, 0xE0, 0, 4, 1, 1, 0xFF, 0xC0, 0, 11, 8, height / 256, height % 256, width / 256, width % 256, 1, 1, 0x11, 0)
        .map(Int::toByte)
        .toByteArray() + ByteArray(padding)

    @Test
    fun onlyASmallJpegIsAPhoto() {
        val good = jpeg(192, 192)
        assertSame(good, checkedPhoto(good))
        val svg = "<svg xmlns='http://www.w3.org/2000/svg'/>".toByteArray()
        for (bad in listOf(jpeg(60_000, 192), jpeg(192, 257), jpeg(0, 192), jpeg(192, 192, 40_000), svg, ByteArray(0), good.copyOf(9))) {
            assertThrows(DomainError::class.java) { checkedPhoto(bad) }
        }
    }
}
