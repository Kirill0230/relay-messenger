package relay.mobile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

internal val colors = lightColorScheme(
    primary = Color(0xFF0863D1),
    primaryContainer = Color(0xFFD8EDFF),
    onPrimaryContainer = Color(0xFF063B73),
    secondaryContainer = Color(0xFFDDF3FF),
    onSecondaryContainer = Color(0xFF064574),
    background = Color(0xFFF3F8FF),
    onBackground = Color(0xFF182237),
    surface = Color.White,
    onSurface = Color(0xFF182237),
    onSurfaceVariant = Color(0xFF47536A),
    outline = Color(0xFF727C90),
    outlineVariant = Color(0xFFDFE5F0),
)

private val ink = Color(0xFF092752)
private val sky = Color(0xFFBDE8FF)

@Composable
internal fun RelayHeader(account: String?, accountId: String?, onProfile: (() -> Unit)?) {
    Surface(color = ink, contentColor = Color.White) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RelayIcon(Menu.Chats)
            Text("Relay", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (account != null) {
                    TextButton(
                        onClick = { onProfile?.invoke() },
                        enabled = onProfile != null,
                        contentPadding = PaddingValues(vertical = 8.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = sky),
                    ) {
                        RelayAvatar(account, group = false, size = 28.dp, avatarId = accountId)
                        Spacer(Modifier.width(8.dp))
                        Text(account, modifier = Modifier.weight(1f, fill = false), maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RelayHero(title: String, description: String) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = ink, contentColor = Color.White) {
        Column(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(ink, Color(0xFF0963BF))),
            ).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(shape = CircleShape, color = sky, contentColor = ink) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) { RelayIcon(Menu.Chats) }
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(description, color = sky, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun RelayIcon(menu: Menu) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24f
        fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, point(x1, y1), point(x2, y2), 1.8f * unit, StrokeCap.Round)
        }
        val stroke = Stroke(1.8f * unit)
        when (menu) {
            Menu.Chats -> {
                drawRoundRect(color, point(3f, 4f), Size(18f * unit, 13f * unit), CornerRadius(4f * unit),
                    style = stroke)
                line(7f, 17f, 7f, 21f)
                line(7f, 21f, 12f, 17f)
                line(8f, 10.5f, 16f, 10.5f)
            }
            Menu.Search -> {
                drawCircle(color, 6f * unit, point(10f, 10f), style = stroke)
                line(14.5f, 14.5f, 20f, 20f)
            }
            Menu.Group -> {
                drawCircle(color, 8.5f * unit, point(12f, 12f), style = stroke)
                line(8f, 12f, 16f, 12f)
                line(12f, 8f, 12f, 16f)
            }
            Menu.Settings -> {
                drawCircle(color, 6.5f * unit, point(12f, 12f), style = stroke)
                drawCircle(color, 2.2f * unit, point(12f, 12f), style = stroke)
                line(12f, 3f, 12f, 5f)
                line(12f, 19f, 12f, 21f)
                line(3f, 12f, 5f, 12f)
                line(19f, 12f, 21f, 12f)
                line(5.5f, 5.5f, 7f, 7f)
                line(17f, 17f, 18.5f, 18.5f)
                line(5.5f, 18.5f, 7f, 17f)
                line(17f, 7f, 18.5f, 5.5f)
            }
        }
    }
}

@Composable
internal fun RelayNavigation(current: Menu, enabled: Boolean, select: (Menu) -> Unit) {
    HorizontalDivider()
    NavigationBar(containerColor = colors.surface, windowInsets = WindowInsets(0)) {
        Menu.entries.forEach { menu ->
            NavigationBarItem(
                selected = current == menu,
                enabled = enabled,
                onClick = { select(menu) },
                icon = { RelayIcon(menu) },
                label = { Text(menu.label) },
                colors = NavigationBarItemDefaults.colors(indicatorColor = colors.primaryContainer),
            )
        }
    }
}

@Composable
internal fun ScreenTitle(title: String, description: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        description?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun RelayAvatar(title: String, group: Boolean, size: Dp = 48.dp, avatarId: String? = null) {
    val api = LocalAvatarApi.current
    val revision = api?.avatarRevision
    val photo by produceState<ImageBitmap?>(null, avatarId to group, api, revision) {
        if (api != null && avatarId != null) {
            try {
                value = api.avatar(avatarId, group)?.let(::decodeAvatar)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Initials remain available if the image cannot be loaded.
            }
        }
    }
    photo?.let {
        Image(it, contentDescription = null, modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop)
        return
    }
    val tones = if (group) listOf(Color(0xFF1776E2), Color(0xFF004399)) else {
        val palettes = listOf(
            listOf(Color(0xFF3267B1), Color(0xFF254687)),
            listOf(Color(0xFF188174), Color(0xFF116157)),
            listOf(Color(0xFFA74577), Color(0xFF81315E)),
        )
        palettes[(title.hashCode() and Int.MAX_VALUE) % palettes.size]
    }
    Box(
        Modifier.size(size).background(Brush.linearGradient(tones), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(title.trim().removePrefix("@").take(1).uppercase(), color = Color.White,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DirectoryRow(
    title: String,
    subtitle: String?,
    group: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    unreadCount: Long = 0,
    avatarId: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RelayAvatar(title, group, avatarId = avatarId)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            UnreadBadge(unreadCount)
            if (onClick != null && showChevron) Text("›", style = MaterialTheme.typography.titleLarge, color = colors.primary)
        }
    }
    val interaction = remember { MutableInteractionSource() }
    if (onClick == null) Surface(Modifier.fillMaxWidth(), color = Color.Transparent, content = content)
    else Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().pressMotion(interaction),
        color = Color.Transparent,
        shape = MaterialTheme.shapes.large,
        enabled = enabled,
        interactionSource = interaction,
        content = content,
    )
    HorizontalDivider(color = colors.outlineVariant, modifier = Modifier.padding(start = 64.dp))
}

@Composable
private fun UnreadBadge(count: Long) {
    AnimatedVisibility(
        visible = count > 0,
        enter = fadeIn() + scaleIn(initialScale = 0.65f),
        exit = fadeOut() + scaleOut(targetScale = 0.65f),
    ) {
        Surface(color = colors.primary, contentColor = Color.White, shape = CircleShape) {
            AnimatedContent(
                targetState = count,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut() },
                label = "Unread count",
            ) { unread ->
                Box(
                    Modifier.defaultMinSize(minWidth = 26.dp, minHeight = 26.dp)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                        .semantics { contentDescription = "Непрочитанных сообщений: $unread" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (unread > 99) "99+" else unread.toString(),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun Notice(message: String, isError: Boolean = false) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (isError) colors.errorContainer else colors.primaryContainer,
        contentColor = if (isError) colors.onErrorContainer else colors.onPrimaryContainer,
    ) {
        Text(message, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Modifier.pressMotion(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = 650f))
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun RelayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.pressMotion(interaction).heightIn(min = 48.dp),
        enabled = enabled,
        interactionSource = interaction,
        content = content,
    )
}

@Composable
internal fun RequestStatus() {
    Surface(color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Ждём ответ сервера…", style = MaterialTheme.typography.labelLarge)
        }
    }
}
