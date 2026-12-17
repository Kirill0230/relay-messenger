package relay.mobile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun IosRefreshSpinner() {
    val steps = 12
    val phase by rememberInfiniteTransition(label = "Refresh spinner").animateFloat(
        initialValue = 0f,
        targetValue = steps.toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 840, easing = LinearEasing)),
        label = "Spinner phase",
    )
    Canvas(Modifier.size(24.dp)) {
        val inner = size.minDimension * 0.26f
        val outer = size.minDimension * 0.44f
        for (index in 0 until steps) {
            val angle = 2 * PI * index / steps
            val vector = Offset(cos(angle).toFloat(), sin(angle).toFloat())
            val age = (phase.toInt() - index + steps) % steps
            drawLine(
                color = colors.onSurfaceVariant.copy(alpha = 1f - age / steps.toFloat() * 0.85f),
                start = center + vector * inner,
                end = center + vector * outer,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
