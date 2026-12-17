package relay.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap

internal val LocalAvatarApi = staticCompositionLocalOf<RelayApi?> { null }

@Composable
internal expect fun rememberAvatarPicker(onPicked: (ByteArray?) -> Unit): () -> Unit

internal expect fun decodeAvatar(bytes: ByteArray): ImageBitmap?

internal expect fun cropAvatar(bytes: ByteArray, left: Int, top: Int, side: Int): ByteArray?
