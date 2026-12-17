package relay.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun GroupAvatarSetting(api: RelayApi, chatId: String, name: String, enabled: Boolean) {
    var photo by remember(chatId) { mutableStateOf<ByteArray?>(null) }
    var error by remember(chatId) { mutableStateOf<String?>(null) }
    var uploading by remember(chatId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pick = rememberAvatarPicker { selected ->
        photo = selected
        error = if (selected == null) "Не удалось открыть выбранное фото." else null
    }

    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        RelayAvatar(name, group = true, size = 64.dp, avatarId = chatId)
        OutlinedButton(enabled = enabled && !uploading, onClick = pick) { Text("Выбрать фото группы") }
    }
    if (uploading) LinearProgressIndicator()
    if (photo == null) error?.let { Notice(it, isError = true) }
    photo?.let { selected ->
        AvatarCropDialog(
            photo = selected,
            busy = uploading,
            error = error,
            onCancel = {
                photo = null
                error = null
            },
            onInstall = { cropped ->
                if (!uploading && cropped == null) error = "Не удалось обрезать фото."
                if (!uploading && cropped != null) {
                    uploading = true
                    error = null
                    scope.launch {
                        try {
                            api.uploadAvatar(cropped, groupId = chatId)
                            photo = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: ResponseException) {
                            error = failure.messageForUser()
                        } catch (_: Exception) {
                            error = "Не удалось загрузить фото. Попробуйте ещё раз."
                        } finally {
                            uploading = false
                        }
                    }
                }
            },
        )
    }
}
