package relay.mobile

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun AvatarCropDialog(
    photo: ByteArray,
    busy: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onInstall: (ByteArray?) -> Unit,
) {
    val image = remember(photo) { decodeAvatar(photo) }
    var zoom by remember(photo) { mutableFloatStateOf(1f) }
    var offset by remember(photo) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableIntStateOf(0) }

    fun move(scale: Float, position: Offset) {
        val bitmap = image ?: return
        val short = minOf(bitmap.width, bitmap.height).toFloat()
        val limitX = (bitmap.width * scale / short - 1f) / 2f
        val limitY = (bitmap.height * scale / short - 1f) / 2f
        zoom = scale
        offset = Offset(position.x.coerceIn(-limitX, limitX), position.y.coerceIn(-limitY, limitY))
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text("Кадрировать аватар") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (image != null) {
                    BoxWithConstraints(
                        Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f)
                            .onSizeChanged { viewport = it.width }
                            .border(2.dp, colors.primary, CircleShape)
                            .clip(CircleShape)
                            .pointerInput(photo, busy) {
                                if (!busy) detectTransformGestures { _, pan, scale, _ ->
                                    if (viewport > 0) {
                                        move((zoom * scale).coerceIn(1f, 4f),
                                            offset + Offset(pan.x / viewport, pan.y / viewport))
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val short = minOf(image.width, image.height).toFloat()
                        Image(
                            image, contentDescription = "Предпросмотр круглого аватара",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.requiredSize(maxWidth * (image.width / short), maxWidth * (image.height / short))
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offset.x * viewport
                                    translationY = offset.y * viewport
                                },
                        )
                    }
                    Text("Сдвиньте фото, чтобы выбрать область.")
                    Slider(value = zoom, onValueChange = { move(it, offset) }, valueRange = 1f..4f,
                        enabled = !busy)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                (error ?: if (image == null) "Не удалось открыть выбранное фото." else null)
                    ?.let { Notice(it, isError = true) }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onCancel) { Text("Отмена") } },
        confirmButton = {
            RelayButton(enabled = !busy && image != null, onClick = {
                val bitmap = image ?: return@RelayButton
                val side = (minOf(bitmap.width, bitmap.height) / zoom).roundToInt().coerceAtLeast(1)
                val left = ((bitmap.width - side) / 2f - offset.x * side).roundToInt()
                    .coerceIn(0, bitmap.width - side)
                val top = ((bitmap.height - side) / 2f - offset.y * side).roundToInt()
                    .coerceIn(0, bitmap.height - side)
                onInstall(cropAvatar(photo, left, top, side))
            }) { Text("Установить") }
        },
    )
}
