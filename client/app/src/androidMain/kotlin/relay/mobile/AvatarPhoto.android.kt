package relay.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal actual fun rememberAvatarPicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val callback = rememberUpdatedState(onPicked)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val photo = withContext(Dispatchers.IO) {
                try {
                    val resolver = context.contentResolver
                    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                            val (width, height) = info.size.let { it.width to it.height }
                            val scale = minOf(1f, 512f / maxOf(width, height))
                            decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1),
                                (height * scale).toInt().coerceAtLeast(1))
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                    } else {
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        options.inJustDecodeBounds = false
                        options.inSampleSize = 1
                        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1024) options.inSampleSize *= 2
                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    } ?: return@withContext null
                    val scale = minOf(1f, 512f / maxOf(bitmap.width, bitmap.height))
                    val output = if (scale == 1f) bitmap else Bitmap.createScaledBitmap(
                        bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
                        (bitmap.height * scale).toInt().coerceAtLeast(1), true,
                    )
                    ByteArrayOutputStream().use {
                        if (output.compress(Bitmap.CompressFormat.JPEG, 85, it)) it.toByteArray() else null
                    }
                } catch (_: Exception) {
                    null
                }
            }
            callback.value(photo)
        }
    }
    return { picker.launch("image/*") }
}

internal actual fun decodeAvatar(bytes: ByteArray): ImageBitmap? =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()

internal actual fun cropAvatar(bytes: ByteArray, left: Int, top: Int, side: Int): ByteArray? {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val cropped = Bitmap.createBitmap(bitmap, left, top, side, side)
    return ByteArrayOutputStream().use {
        if (cropped.compress(Bitmap.CompressFormat.JPEG, 90, it)) it.toByteArray() else null
    }
}
