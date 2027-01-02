package chibeve.lobby.domain.rules

import chibeve.lobby.domain.error.LobbyInvalid

private const val MAX_BYTES = 40_000
private const val MAX_SIDE = 256

/**
 * The page sends a small square JPEG it has drawn itself. Whatever else comes
 * is refused: these bytes are handed to the other phones, and a few kilobytes
 * can claim to be an image of a thousand million pixels.
 */
internal fun checkedPhoto(image: ByteArray): ByteArray {
    val side = jpegSize(image)
    if (image.size > MAX_BYTES || side == null || side.first !in 1..MAX_SIDE || side.second !in 1..MAX_SIDE) {
        throw LobbyInvalid("Questa foto non va bene. Provane un’altra.")
    }
    return image
}

/** width and height as its header says, or null if it is not a JPEG */
private fun jpegSize(image: ByteArray): Pair<Int, Int>? {
    fun byte(i: Int) = image[i].toInt() and 0xFF

    fun short(i: Int) = byte(i) * 256 + byte(i + 1)
    if (image.size < 4 || short(0) != 0xFFD8) return null
    var i = 2
    while (i + 9 <= image.size && byte(i) == 0xFF) {
        val marker = byte(i + 1)
        // the frame headers: C0-CF, less the three that are tables
        if (marker in 0xC0..0xCF && marker !in setOf(0xC4, 0xC8, 0xCC)) return short(i + 7) to short(i + 5)
        i += 2 + short(i + 2)
    }
    return null
}
