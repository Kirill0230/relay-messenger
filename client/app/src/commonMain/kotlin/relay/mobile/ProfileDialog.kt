package relay.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProfileDialog(
    api: RelayApi,
    profileId: String,
    own: Boolean,
    startEditing: Boolean,
    onClose: () -> Unit,
    onSignOut: () -> Unit,
) {
    var profile by remember { mutableStateOf<User?>(null) }
    var bio by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var selectedPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun loadProfile() {
        busy = true
        error = null
        try {
            profile = api.profile(profileId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: ResponseException) {
            error = failure.messageForUser()
        } catch (_: Exception) {
            error = "Не удалось загрузить профиль. Попробуйте ещё раз."
        } finally {
            busy = false
        }
    }

    val pickAvatar = rememberAvatarPicker { photo ->
        if (photo == null) error = "Не удалось открыть выбранное фото."
        else if (!busy && own) {
            error = null
            selectedPhoto = photo
        }
    }

    LaunchedEffect(profileId) {
        loadProfile()
        if (startEditing && own && profile != null) {
            bio = profile?.bio.orEmpty()
            editing = true
        }
    }

    fun editBio() {
        bio = profile?.bio.orEmpty()
        editing = true
    }

    fun saveBio() {
        if (busy || bio.length > 300) return
        busy = true
        error = null
        scope.launch {
            try {
                profile = api.updateBio(bio.trim())
                editing = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ResponseException) {
                error = failure.messageForUser()
            } catch (_: Exception) {
                error = "Не удалось сохранить описание. Попробуйте ещё раз."
            } finally {
                busy = false
            }
        }
    }

    val crop: @Composable (ByteArray) -> Unit = { photo ->
        AvatarCropDialog(
            photo = photo,
            busy = busy,
            error = error,
            onCancel = {
                selectedPhoto = null
                error = null
            },
            onInstall = { cropped ->
                if (!busy && cropped == null) error = "Не удалось обрезать фото."
                if (!busy && cropped != null) {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            api.uploadAvatar(cropped)
                            selectedPhoto = null
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: ResponseException) {
                            error = failure.messageForUser()
                        } catch (_: Exception) {
                            error = "Не удалось загрузить фото. Попробуйте ещё раз."
                        } finally {
                            busy = false
                        }
                    }
                }
            },
        )
    }

    if (usesIosChrome) {
        PlatformProfileSheet(
            title = if (editing) "О себе" else if (own) "Мой профиль" else "Профиль",
            dismissEnabled = !busy,
            onDismiss = onClose,
        ) {
            CompositionLocalProvider(LocalAvatarApi provides api) {
                MaterialTheme(colorScheme = colors) {
                    Surface(color = Color(0xFFF2F2F7), modifier = Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            profile?.let { user ->
                                if (editing) {
                                    OutlinedTextField(
                                        value = bio, onValueChange = { bio = it },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("Расскажите о себе") },
                                        supportingText = { Text("${bio.length} / 300") },
                                        enabled = !busy, isError = bio.length > 300, minLines = 3,
                                    )
                                    Surface(shape = MaterialTheme.shapes.large) {
                                        Column {
                                            if (!busy && bio.length <= 300) PlatformSettingsRow("Сохранить", ::saveBio)
                                            PlatformSettingsRow("Отмена", { if (!busy) { editing = false; error = null } })
                                        }
                                    }
                                } else {
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        RelayAvatar(user.username, group = false, size = 84.dp, avatarId = user.id)
                                        Text(user.name.ifBlank { user.username }, style = MaterialTheme.typography.headlineSmall)
                                        Text("@${user.username}", color = colors.onSurfaceVariant)
                                    }
                                    Surface(shape = MaterialTheme.shapes.large) {
                                        Column {
                                            Text(
                                                user.bio.ifBlank { "Описание пока не добавлено." },
                                                Modifier.fillMaxWidth().padding(16.dp),
                                            )
                                            if (own && !busy) {
                                                HorizontalDivider()
                                                PlatformSettingsRow("Изменить описание", ::editBio)
                                                HorizontalDivider()
                                                PlatformSettingsRow("Выбрать фото", pickAvatar)
                                            }
                                        }
                                    }
                                    if (own && !busy) {
                                        Surface(shape = MaterialTheme.shapes.large) {
                                            PlatformSettingsRow("Выйти из аккаунта", onSignOut, destructive = true)
                                        }
                                    }
                                }
                            }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            error?.takeIf { selectedPhoto == null }?.let { Notice(it, isError = true) }
                            if (profile == null && !busy) {
                                PlatformSettingsRow("Повторить", { scope.launch { loadProfile() } })
                            }
                        }
                    }
                    selectedPhoto?.let { crop(it) }
                }
            }
        }
        return
    }

    selectedPhoto?.let {
        crop(it)
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text(if (own) "Мой профиль" else "Профиль") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                profile?.let { user ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RelayAvatar(user.username, group = false, size = 56.dp, avatarId = user.id)
                        Column {
                            Text(user.name.ifBlank { user.username }, style = MaterialTheme.typography.titleMedium)
                            Text("@${user.username}", color = colors.onSurfaceVariant)
                        }
                    }
                    if (own && !editing) {
                        OutlinedButton(onClick = pickAvatar, enabled = !busy) { Text("Выбрать фото") }
                    }
                    if (editing) {
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("О себе") },
                            supportingText = { Text("${bio.length} / 300") },
                            isError = bio.length > 300,
                            enabled = !busy,
                            minLines = 2,
                            maxLines = 4,
                        )
                    } else {
                        Text(user.bio.ifBlank { "Описание пока не добавлено." })
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Notice(it, isError = true) }
                if (own && !editing) {
                    TextButton(onClick = onSignOut, colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                        Text("Выйти из аккаунта")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                if (editing) {
                    editing = false
                    error = null
                } else onClose()
            }) { Text(if (editing) "Отмена" else "Закрыть") }
        },
        confirmButton = {
            when {
                editing -> RelayButton(enabled = !busy && bio.length <= 300, onClick = ::saveBio) {
                    Text("Сохранить")
                }
                own && profile != null -> TextButton(onClick = ::editBio) { Text("Изменить описание") }
                profile == null && !busy -> TextButton(onClick = { scope.launch { loadProfile() } }) {
                    Text("Повторить")
                }
            }
        },
    )
}
