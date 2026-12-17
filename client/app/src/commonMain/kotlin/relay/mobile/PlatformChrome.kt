package relay.mobile

import androidx.compose.runtime.Composable

internal expect val usesIosChrome: Boolean

@Composable
internal expect fun PlatformHeader(
    account: String?,
    accountId: String?,
    onBack: (() -> Unit)?,
    onProfile: (() -> Unit)?,
    onNewChat: (() -> Unit)?,
)

@Composable
internal expect fun PlatformNavigation(current: Menu, enabled: Boolean, accountId: String, select: (Menu) -> Unit)

@Composable
internal expect fun PlatformSettingsRow(title: String, onClick: () -> Unit, destructive: Boolean = false)

@Composable
internal expect fun PlatformProfileSheet(
    title: String,
    dismissEnabled: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
)

@Composable
internal expect fun PlatformConversationHeader(
    title: String,
    subtitle: String?,
    avatarId: String?,
    group: Boolean,
    onBack: (() -> Unit)?,
    onTitle: (() -> Unit)?,
    onSettings: (() -> Unit)? = null,
)
