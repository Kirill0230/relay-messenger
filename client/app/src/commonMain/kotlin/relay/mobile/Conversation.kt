package relay.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun Conversation(
    api: RelayApi,
    chatId: String,
    title: String,
    userId: String,
    names: Map<String, String>,
    group: Boolean,
    memberCount: Int?,
    avatarId: String?,
    onBack: () -> Unit,
    onDetails: () -> Unit,
) {
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var older by remember { mutableStateOf(false) }
    var loadingOlder by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var slowSend by remember { mutableStateOf(false) }
    var lastSent by remember { mutableStateOf<Long?>(null) }
    var historyError by remember { mutableStateOf<String?>(null) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var clientId by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(sending) {
        if (sending) {
            delay(400)
            slowSend = true
        } else {
            slowSend = false
        }
    }

    val sendScale by animateFloatAsState(if (sending) 0.9f else 1f, tween(150), label = "Send button")

    fun merge(page: List<ChatMessage>) {
        messages = (messages + page).distinctBy { it.sequence }.sortedByDescending { it.sequence }
    }

    LaunchedEffect(api, chatId) {
        while (true) {
            try {
                val page = api.messages(chatId)
                if (!loaded) older = page.size == 50
                merge(page)
                loaded = true
                historyError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ResponseException) {
                historyError = failure.messageForUser()
            } catch (_: Exception) {
                historyError = "Не удалось обновить переписку. Повторяем подключение…"
            }
            delay(3_000)
        }
    }

    val newest = messages.firstOrNull()?.sequence
    val isAtLatest by remember { derivedStateOf { list.firstVisibleItemIndex == 0 } }
    LaunchedEffect(api, chatId, newest, isAtLatest) {
        if (newest == null || !isAtLatest) return@LaunchedEffect
        while (true) {
            try {
                api.markRead(chatId, newest)
                break
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                delay(3_000)
            }
        }
    }

    val goBack = rememberUpdatedState(onBack)
    val stableBack = remember { { goBack.value() } }
    Column(Modifier.fillMaxSize().iosDismissGestures(stableBack.takeUnless { sending }, null)) {
        PlatformConversationHeader(
            title = title,
            subtitle = if (group && memberCount != null) "Участников: $memberCount" else null,
            avatarId = avatarId,
            group = group,
            onBack = onBack.takeUnless { sending },
            onTitle = onDetails.takeUnless { sending },
        )
        historyError?.let { Notice(it, isError = true) }
        if (!loaded && historyError == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        val zone = TimeZone.currentSystemDefault()
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().then(
                if (usesIosChrome) Modifier.background(Color(0xFFF2F2F7))
                else Modifier.background(Brush.verticalGradient(listOf(Color(0xFFE5F2FF), Color(0xFFF2F7FC)))),
            ),
            state = list,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.Bottom),
        ) {
            itemsIndexed(messages, key = { _, message -> message.sequence }) { index, message ->
                val local = remember(message.sentAt, zone) { Instant.parse(message.sentAt).toLocalDateTime(zone) }
                val olderMessage = messages.getOrNull(index + 1)
                val olderDate = olderMessage?.let { Instant.parse(it.sentAt).toLocalDateTime(zone).date }
                val own = message.senderId == userId
                val entrance = remember(message.sequence) {
                    Animatable(if (lastSent == message.sequence) 0f else 1f)
                }
                LaunchedEffect(message.sequence, lastSent == message.sequence) {
                    if (lastSent == message.sequence) {
                        entrance.snapTo(0f)
                        entrance.animateTo(1f, tween(240))
                        if (lastSent == message.sequence) lastSent = null
                    }
                }
                val time = "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (olderDate != local.date) {
                        val date = "${local.dayOfMonth.toString().padStart(2, '0')}.${local.monthNumber.toString().padStart(2, '0')}.${local.year}"
                        Surface(
                            Modifier.align(Alignment.CenterHorizontally),
                            shape = CircleShape,
                            color = Color(0xFFD8E9FA),
                        ) {
                            Text(date, Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Surface(
                            Modifier.align(if (own) Alignment.CenterEnd else Alignment.CenterStart)
                                .widthIn(max = minOf(maxWidth * 0.80f, 480.dp))
                                .graphicsLayer {
                                    alpha = 0.65f + 0.35f * entrance.value
                                    translationY = 10.dp.toPx() * (1f - entrance.value)
                                    scaleX = 0.96f + 0.04f * entrance.value
                                    scaleY = scaleX
                                },
                            shape = RoundedCornerShape(
                                topStart = 16.dp, topEnd = 16.dp,
                                bottomStart = if (own) 16.dp else 5.dp,
                                bottomEnd = if (own) 5.dp else 16.dp,
                            ),
                            color = if (own) Color(0xFFD0EAFF) else Color.White,
                        ) {
                            Column(Modifier.width(IntrinsicSize.Max).padding(horizontal = 12.dp, vertical = 7.dp)) {
                                if (group && !own && olderMessage?.senderId != message.senderId) {
                                    Text(names[message.senderId]?.let { "@$it" } ?: "Участник",
                                        color = colors.primary, style = MaterialTheme.typography.labelMedium)
                                }
                                Text(message.text, style = MaterialTheme.typography.bodyLarge)
                                Text(time, Modifier.align(Alignment.End), color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            if (older) item {
                TextButton(enabled = !loadingOlder, onClick = {
                    val before = messages.last().sequence
                    loadingOlder = true
                    scope.launch {
                        try {
                            val page = api.messages(chatId, before)
                            merge(page)
                            older = page.size == 50
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            historyError = "Не удалось загрузить ранние сообщения. Попробуйте ещё раз."
                        } finally {
                            loadingOlder = false
                        }
                    }
                }) { Text(if (loadingOlder) "Загрузка…" else "Ранние сообщения") }
            }
            if (loaded && messages.isEmpty()) item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(color = Color.White, shape = CircleShape) {
                        Text("Напишите первое сообщение", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        sendError?.let { Notice(it, isError = true) }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().background(if (usesIosChrome) Color(0xFFF2F2F7) else Color.White)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { value ->
                    if (!sending && value.length <= 4000) {
                        draft = value
                        clientId = null
                        sendError = null
                    }
                },
                placeholder = { Text("Сообщение") },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color(0xFFF2F6FB),
                    focusedContainerColor = Color(0xFFF2F6FB),
                    unfocusedBorderColor = Color(0xFFE2EBF5),
                ),
                modifier = Modifier.weight(1f).semantics { contentDescription = "Сообщение" },
                maxLines = 4,
            )
            FilledIconButton(
                enabled = !sending && draft.isNotBlank(),
                modifier = Modifier.size(52.dp).graphicsLayer {
                    scaleX = sendScale
                    scaleY = sendScale
                }.semantics { contentDescription = "Отправить сообщение" },
                colors = IconButtonDefaults.filledIconButtonColors(
                    disabledContainerColor = if (sending) colors.primary else colors.onSurface.copy(alpha = 0.12f),
                    disabledContentColor = if (sending) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
                ),
                onClick = {
                if (sending) return@FilledIconButton
                val requestId = clientId ?: Uuid.random().toString().also { clientId = it }
                sending = true
                sendError = null
                scope.launch {
                    try {
                        val message = api.sendMessage(chatId, requestId, draft.trim())
                        lastSent = message.sequence
                        merge(listOf(message))
                        draft = ""
                        clientId = null
                        list.animateScrollToItem(0)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: ResponseException) {
                        sendError = failure.messageForUser()
                    } catch (_: Exception) {
                        sendError = "Не удалось подтвердить отправку. Нажмите «Отправить» ещё раз."
                    } finally {
                        slowSend = false
                        sending = false
                    }
                }
            }) {
                if (slowSend) CircularProgressIndicator(Modifier.size(20.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                else ConversationIcon(send = true, color = LocalContentColor.current)
            }
        }
    }
}

@Composable
private fun ConversationIcon(send: Boolean, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        if (send) {
            drawPath(Path().apply {
                moveTo(w * 0.08f, h * 0.13f)
                lineTo(w * 0.94f, h * 0.50f)
                lineTo(w * 0.08f, h * 0.87f)
                lineTo(w * 0.23f, h * 0.56f)
                lineTo(w * 0.63f, h * 0.50f)
                lineTo(w * 0.23f, h * 0.44f)
                close()
            }, color)
        } else {
            val center = Offset(w * 0.20f, h * 0.50f)
            val stroke = 2.dp.toPx()
            drawLine(color, center, Offset(w * 0.83f, h * 0.50f), stroke, StrokeCap.Round)
            drawLine(color, center, Offset(w * 0.47f, h * 0.23f), stroke, StrokeCap.Round)
            drawLine(color, center, Offset(w * 0.47f, h * 0.77f), stroke, StrokeCap.Round)
        }
    }
}


@Composable
internal fun MaterialConversationHeader(
    title: String,
    subtitle: String?,
    avatarId: String?,
    group: Boolean,
    onBack: (() -> Unit)?,
    onTitle: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    Surface(color = Color.White, shadowElevation = 1.dp) {
        Row(
            Modifier.fillMaxWidth().padding(end = 8.dp).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onBack?.invoke() },
                enabled = onBack != null,
                modifier = Modifier.semantics { contentDescription = "Назад" },
            ) { ConversationIcon(send = false, color = colors.primary) }
            Row(
                Modifier.weight(1f).then(if (onTitle != null) Modifier.clickable(onClick = onTitle) else Modifier)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onTitle != null) RelayAvatar(title, group, size = 40.dp, avatarId = avatarId)
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                }
            }
            onSettings?.let {
                IconButton(onClick = it, modifier = Modifier.semantics { contentDescription = "Настройки группы" }) {
                    RelayIcon(Menu.Settings)
                }
            }
        }
    }
}
