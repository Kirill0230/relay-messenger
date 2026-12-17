package relay.mobile

import androidx.compose.runtime.Composable

internal actual val usesIosChrome = false

@Composable
internal actual fun PlatformHeader(
    account: String?,
    accountId: String?,
    onBack: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    onNewChat: (() -> Unit)?,
) {
    RelayHeader(account, accountId, onProfile)
}

@Composable
internal actual fun PlatformNavigation(current: Menu, enabled: Boolean, accountId: String, select: (Menu) -> Unit) {
    RelayNavigation(current, enabled, select)
}

@Composable
internal actual fun PlatformSettingsRow(title: String, onClick: () -> Unit, destructive: Boolean) {
    SettingsRow(title, onClick, destructive)
}

@Composable
internal actual fun PlatformProfileSheet(
    title: String,
    dismissEnabled: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (dismissEnabled) onDismiss() },
        title = { androidx.compose.material3.Text(title) },
        text = content,
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss, enabled = dismissEnabled) {
                androidx.compose.material3.Text("Закрыть")
            }
        },
    )
}

@Composable
internal actual fun PlatformConversationHeader(
    title: String,
    subtitle: String?,
    avatarId: String?,
    group: Boolean,
    onBack: (() -> Unit)?,
    onTitle: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    MaterialConversationHeader(title, subtitle, avatarId, group, onBack, onTitle, onSettings)
}
