package ru.relay.presentation.http

import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.imageio.ImageIO

fun readAvatar(input: InputStream): ByteArray {
    val limit = 512 * 1024
    val bytes = input.readNBytes(limit + 1)
    if (bytes.size > limit) throw ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Фото слишком большое")
    require(validAvatar(bytes)) { "Выберите корректное фото JPEG" }
    return bytes
}

private fun validAvatar(bytes: ByteArray): Boolean = try {
    ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { input ->
        val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull()
        if (reader == null) false
        else try {
            reader.input = input
            reader.formatName.equals("JPEG", ignoreCase = true) &&
                reader.getWidth(0) in 1..512 && reader.getHeight(0) in 1..512 &&
                reader.read(0) != null
        } finally {
            reader.dispose()
        }
    }
} catch (_: java.io.IOException) {
    false
}
