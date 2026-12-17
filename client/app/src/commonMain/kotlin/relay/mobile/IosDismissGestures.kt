package relay.mobile

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun Modifier.iosDismissGestures(
    onBack: (() -> Unit)?,
    onHideKeyboard: (() -> Unit)?,
): Modifier {
    if (!usesIosChrome || (onBack == null && onHideKeyboard == null)) return this
    return pointerInput(onBack, onHideKeyboard) {
        val edgeWidth = 28.dp.toPx()
        val backDistance = 70.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val canSwipeRight = onBack != null && down.position.x <= edgeWidth
            val canSwipeLeft = onHideKeyboard != null ||
                (onBack != null && down.position.x >= size.width - edgeWidth)
            var dismiss: (() -> Unit)? = null
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val drag = event.changes.firstOrNull { it.id == down.id } ?: break
                val delta = drag.position - down.position
                if (dismiss == null && abs(delta.x) > abs(delta.y) * 1.5f) {
                    if (canSwipeRight && delta.x >= backDistance) dismiss = onHideKeyboard ?: onBack
                    if (canSwipeLeft && delta.x <= -backDistance) dismiss = onHideKeyboard ?: onBack
                }
                if (dismiss != null) {
                    drag.consume()
                    if (!drag.pressed) {
                        dismiss()
                        break
                    }
                } else if (!drag.pressed) break
            }
        }
    }
}
