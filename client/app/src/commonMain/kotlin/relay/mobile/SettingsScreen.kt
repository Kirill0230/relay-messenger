package relay.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsScreen(
    accountId: String,
    name: String,
    username: String,
    onProfile: () -> Unit,
    onDescription: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle("Настройки")
        Surface(onClick = onProfile, shape = MaterialTheme.shapes.extraLarge, color = colors.surface) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RelayAvatar(username, group = false, size = 56.dp, avatarId = accountId)
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { username }, style = MaterialTheme.typography.titleLarge)
                    Text("@$username", color = colors.onSurfaceVariant)
                }
                Text("›", style = MaterialTheme.typography.titleLarge, color = colors.primary)
            }
        }
        Surface(shape = MaterialTheme.shapes.large, color = colors.surface) {
            Column {
                PlatformSettingsRow("Изменить описание", onClick = onDescription)
                HorizontalDivider(Modifier.padding(start = 16.dp))
                PlatformSettingsRow("Выйти из аккаунта", destructive = true, onClick = onSignOut)
            }
        }
    }
}

@Composable
internal fun SettingsRow(title: String, onClick: () -> Unit, destructive: Boolean = false) {
    Surface(onClick = onClick, color = colors.surface, contentColor = if (destructive) colors.error else colors.onSurface) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (!destructive) Text("›", color = colors.onSurfaceVariant)
        }
    }
}
