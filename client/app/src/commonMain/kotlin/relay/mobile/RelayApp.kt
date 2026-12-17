package relay.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private val usernamePattern = Regex("[a-z0-9_]{3,32}")


internal enum class Menu(val label: String) {
    Chats("Чаты"), Search("Люди"), Group("Группа"), Settings("Настройки"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RelayApp(usersUrl: String, chatsUrl: String) {
    var userId by remember { mutableStateOf<String?>(null) }
    var username by rememberSaveable { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var registering by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(Menu.Chats) }
    var searchResult by remember { mutableStateOf<List<User>?>(null) }
    var chats by remember { mutableStateOf<List<Chat>?>(null) }
    var selected by remember { mutableStateOf<Chat?>(null) }
    var names by remember { mutableStateOf(emptyMap<String, String>()) }
    var directName by rememberSaveable { mutableStateOf("") }
    var chatQuery by rememberSaveable { mutableStateOf("") }
    var groupTitle by rememberSaveable { mutableStateOf("") }
    var groupQuery by rememberSaveable { mutableStateOf("") }
    var groupResults by remember { mutableStateOf<List<User>?>(null) }
    var invited by remember { mutableStateOf<List<User>>(emptyList()) }
    var memberQuery by rememberSaveable(selectedId) { mutableStateOf("") }
    var memberResults by remember(selectedId) { mutableStateOf<List<User>?>(null) }
    var newTitle by rememberSaveable { mutableStateOf("") }
    var confirmLeave by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var refreshingChats by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val api = remember(usersUrl, chatsUrl) {
        RelayApi(usersUrl.trim().trimEnd('/'), chatsUrl.trim().trimEnd('/'))
    }
    DisposableEffect(api) { onDispose { api.close() } }

    fun request(refreshChats: Boolean = false, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        refreshingChats = refreshChats
        error = null
        scope.launch {
            try {
                val completed = withTimeoutOrNull(20_000) {
                    action()
                    true
                }
                if (completed == null) error = "Сервер долго отвечает. Проверьте подключение и обновите данные."
            } catch (error: CancellationException) {
                throw error
            } catch (failure: ResponseException) {
                error = failure.messageForUser()
            } catch (_: HttpRequestTimeoutException) {
                error = "Сервер не ответил вовремя. Проверьте подключение и обновите данные."
            } catch (failure: IllegalArgumentException) {
                error = failure.message ?: "Проверьте введённые данные."
            } catch (_: Exception) {
                error = "Не удалось выполнить запрос. Проверьте подключение к сети."
            } finally {
                refreshingChats = false
                busy = false
            }
        }
    }

    suspend fun loadNames(ids: List<String>) = coroutineScope {
        val missing = ids.distinct().filterNot { it in names }
        val users = missing.map { memberId -> async { api.user(memberId) } }.awaitAll()
        names = names + users.associate { it.id to it.username }
    }

    suspend fun loadChats(id: String) {
        val list = api.chats()
        chats = list
        loadNames(list.filter { it.type == "DIRECT" }.flatMap { chat ->
            chat.members.map { it.userId }.filterNot { it == id }
        })
    }

    fun updateChat(chat: Chat) {
        selected = chat
        chats = chats?.let { list ->
            if (list.any { it.id == chat.id }) list.map { if (it.id == chat.id) chat else it }
            else list + chat
        }
    }

    suspend fun loadChat(id: String, chatId: String) {
        val chat = api.chat(chatId)
        updateChat(chat)
        loadNames(chat.members.map { it.userId }.filterNot { it == id })
    }

    val id = userId
    var profileId by remember { mutableStateOf<String?>(null) }
    var editDescription by remember { mutableStateOf(false) }
    var showDetails by remember(selectedId) { mutableStateOf(false) }
    var showGroupSettings by remember(selectedId) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var chatSearchFocused by remember { mutableStateOf(false) }
    val wantsKeyboardDismiss = keyboardOpen || (selectedId == null && menu == Menu.Chats && chatSearchFocused)
    val hideKeyboard = remember(keyboard, focusManager) {
        {
            focusManager.clearFocus()
            keyboard?.hide()
            Unit
        }
    }
    val chatId = selectedId
    LaunchedEffect(api, id, chatId, menu, busy) {
        if (id == null || chatId != null || menu != Menu.Chats || busy) return@LaunchedEffect
        while (true) {
            delay(3_000)
            try {
                loadChats(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the last successful list. Pulling to refresh reports request errors.
            }
        }
    }

    fun signOut() {
        profileId = null
        api.token = null
        userId = null
        selectedId = null
        selected = null
        chats = null
        names = emptyMap()
        searchResult = null
        directName = ""
        chatQuery = ""
        groupTitle = ""
        groupQuery = ""
        groupResults = null
        invited = emptyList()
        name = ""
        error = null
        editDescription = false
        menu = Menu.Chats
    }

    fun chatTitle(chat: Chat): String = chat.title
        ?: chat.members.firstOrNull { it.userId != id }?.let { names[it.userId] }
        ?: "Личный чат"

    val canGoBack = usesIosChrome && id != null && !busy && profileId == null &&
        (showDetails || (chatId == null && menu != Menu.Chats))
    val currentBack = rememberUpdatedState {
        hideKeyboard()
        error = null
        when {
            showGroupSettings -> showGroupSettings = false
            showDetails -> showDetails = false
            else -> menu = Menu.Chats
        }
    }
    val goBack = remember { { currentBack.value() } }

    CompositionLocalProvider(LocalAvatarApi provides api) {
        MaterialTheme(colorScheme = colors) {
            val background = if (usesIosChrome) Color(0xFFF2F2F7) else colors.background
            Surface(color = background, modifier = Modifier.fillMaxSize()) {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding()
                        .iosDismissGestures(goBack.takeIf { canGoBack }, hideKeyboard.takeIf { wantsKeyboardDismiss })
                        .imePadding(),
                ) {
                    if (chatId == null && !(usesIosChrome && menu == Menu.Settings)) PlatformHeader(
                        account = id?.let { "@$username" },
                        accountId = id,
                        onBack = goBack.takeIf { canGoBack },
                        onProfile = id?.takeUnless { busy }?.let { accountId -> { profileId = accountId } },
                        onNewChat = if (usesIosChrome && id != null && menu == Menu.Chats) {
                            {
                                if (!busy) {
                                    menu = Menu.Group
                                    error = null
                                }
                            }
                        } else null,
                    )
                    if (showDetails && chatId != null && id != null) {
                        val role = selected?.members?.firstOrNull { it.userId == id }?.role
                        val canManage = selected?.type == "GROUP" && (role == "OWNER" || role == "ADMIN")
                        PlatformConversationHeader(
                            title = if (showGroupSettings) "Настройки группы" else "О группе",
                            subtitle = null,
                            avatarId = null,
                            group = true,
                            onBack = goBack.takeUnless { busy },
                            onTitle = null,
                            onSettings = if (canManage && !showGroupSettings && !busy) {
                                {
                                    newTitle = selected?.title.orEmpty()
                                    showGroupSettings = true
                                }
                            } else null,
                        )
                    }
                    AnimatedVisibility(busy && !refreshingChats) { RequestStatus() }
                    if (id != null && chatId != null && !showDetails) {
                        key(chatId) {
                            Conversation(
                                api, chatId, selected?.let(::chatTitle) ?: "Чат", id, names,
                                group = selected?.type == "GROUP",
                                memberCount = selected?.members?.size,
                                avatarId = selected?.let { chat ->
                                    if (chat.type == "GROUP") chat.id
                                    else chat.members.firstOrNull { it.userId != id }?.userId
                                },
                                onBack = {
                                    selectedId = null
                                    selected = null
                                    newTitle = ""
                                    request { loadChats(id) }
                                },
                                onDetails = {
                                    val chat = selected
                                    val partner = chat?.members?.firstOrNull { it.userId != id }
                                    if (chat?.type == "DIRECT" && partner != null) profileId = partner.userId
                                    else showDetails = true
                                },
                            )
                        }
                    } else if (id != null && chatId == null && menu == Menu.Chats) {
                        val pullState = rememberPullToRefreshState()
                        val indicatorSpace by animateFloatAsState(
                            targetValue = if (refreshingChats) 1f else pullState.distanceFraction.coerceIn(0f, 1f),
                            label = "Refresh indicator space",
                        )
                        PullToRefreshBox(
                            state = pullState,
                            indicator = {},
                            isRefreshing = refreshingChats,
                            onRefresh = { request(refreshChats = true) { loadChats(id) } },
                            modifier = Modifier.weight(1f).align(Alignment.CenterHorizontally)
                                .widthIn(max = 560.dp).fillMaxWidth(),
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                                        .padding(horizontal = 24.dp, vertical = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    ScreenTitle("Чаты")
                                    val query = chatQuery.trim().removePrefix("@").trim()
                                    OutlinedTextField(
                                        value = chatQuery,
                                        onValueChange = { chatQuery = it },
                                        modifier = Modifier.fillMaxWidth().onFocusChanged { chatSearchFocused = it.isFocused },
                                        placeholder = { Text("Поиск чатов и людей") },
                                        leadingIcon = { RelayIcon(Menu.Search) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { hideKeyboard() }),
                                        shape = CircleShape,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            unfocusedContainerColor = Color(0xFFE5E5EA),
                                            focusedContainerColor = Color(0xFFE5E5EA),
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedBorderColor = colors.primary,
                                        ),
                                        isError = query.length > 80,
                                        supportingText = if (query.length > 80) ({ Text("Максимум 80 символов") }) else null,
                                    )
                                    if (query.isNotBlank()) {
                                        TextButton(enabled = !busy && query.length <= 80, onClick = {
                                            focusManager.clearFocus()
                                            directName = query
                                            searchResult = null
                                            menu = Menu.Search
                                            request { searchResult = api.search(query) }
                                        }) { Text("Найти людей") }
                                    }
                                    if (indicatorSpace > 0f) {
                                        Box(
                                            Modifier.fillMaxWidth().height(40.dp * indicatorSpace).clipToBounds(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (usesIosChrome) {
                                                IosRefreshSpinner()
                                            } else if (refreshingChats) {
                                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                            } else {
                                                CircularProgressIndicator(
                                                    progress = { pullState.distanceFraction.coerceIn(0f, 1f) },
                                                    modifier = Modifier.size(22.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            }
                                        }
                                    }
                                    error?.let { Notice(it, isError = true) }
                                    val list = chats?.filter { query.isBlank() || chatTitle(it).contains(query, ignoreCase = true) }
                                    if (list?.isEmpty() == true) {
                                        Notice(
                                            if (query.isBlank()) "Здесь появятся ваши чаты. Найдите человека по имени или создайте группу."
                                            else "Чаты не найдены.",
                                        )
                                    }
                                    Column {
                                        list?.forEach { chat ->
                                            key(chat.id) {
                                                DirectoryRow(
                                                    title = chatTitle(chat),
                                                    subtitle = chat.lastMessage?.let { message ->
                                                        val text = message.text.lineSequence().first()
                                                        if (message.senderId == id) "Вы: $text" else text
                                                    } ?: "Пока нет сообщений",
                                                    showChevron = false,
                                                    unreadCount = chat.unreadCount,
                                                    avatarId = if (chat.type == "GROUP") chat.id
                                                        else chat.members.firstOrNull { it.userId != id }?.userId,
                                                    group = chat.type == "GROUP",
                                                    enabled = !busy,
                                                    onClick = {
                                                        selected = chat
                                                        selectedId = chat.id
                                                        newTitle = chat.title.orEmpty()
                                                        request { loadChat(id, chat.id) }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    if (usesIosChrome && !keyboardOpen) Spacer(Modifier.height(64.dp))
                                }
                            }
                        }
                    } else if (id != null && menu == Menu.Settings && chatId == null) {
                        Column(
                            modifier = Modifier.weight(1f).align(Alignment.CenterHorizontally)
                                .widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp, vertical = 20.dp),
                        ) {
                            SettingsScreen(
                                id, name, username,
                                onProfile = {
                                    editDescription = false
                                    profileId = id
                                },
                                onDescription = {
                                    editDescription = true
                                    profileId = id
                                },
                                onSignOut = ::signOut,
                            )
                        }
                    } else
                    key(id, chatId, menu, registering) {
                        val scroll = rememberScrollState()
                        val entrance = remember { Animatable(0f) }
                        LaunchedEffect(Unit) { entrance.animateTo(1f, tween(280)) }

                        Column(
                            modifier = Modifier.weight(1f).align(Alignment.CenterHorizontally)
                                .widthIn(max = 560.dp).fillMaxWidth()
                                .graphicsLayer {
                                    alpha = entrance.value
                                    translationY = 18.dp.toPx() * (1f - entrance.value)
                                }
                                .verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            error?.let { Notice(it, isError = true) }

                            when {
                                id == null -> {
                                    RelayHero(
                                        if (registering) "Создайте аккаунт" else "Вход в Relay",
                                        if (registering) "По никнейму вас смогут найти в Relay."
                                        else "Найдите друзей и соберите свою группу.",
                                    )
                                    val nicknameError = usernameError(username)
                                    if (registering) Field(
                                        "Имя", name, { name = it }, !busy,
                                        when {
                                            name.isNotEmpty() && name.isBlank() -> "Введите имя"
                                            name.trim().length > 80 -> "Максимум 80 символов"
                                            else -> null
                                        },
                                    )
                                    Field("Никнейм", username, { username = it }, !busy, nicknameError)
                                    val passwordError = if (registering && password.isNotEmpty() &&
                                        (password.length < 8 || password.encodeToByteArray().size > 72)
                                    ) "Минимум 8 символов, максимум 72 байта" else null
                                    Field("Пароль", password, { password = it }, !busy, passwordError, masked = true)
                                    val confirmationError =
                                        if (confirmation.isNotEmpty() && confirmation != password) "Пароли не совпадают" else null
                                    if (registering) {
                                        Field("Повторите пароль", confirmation, { confirmation = it }, !busy,
                                            confirmationError, masked = true)
                                    }
                                    val canSubmit = !busy && username.isNotEmpty() && nicknameError == null &&
                                        password.isNotEmpty() && (!registering ||
                                        (name.isNotBlank() && name.trim().length <= 80 && passwordError == null &&
                                            confirmation == password))
                                    RelayButton(modifier = Modifier.fillMaxWidth(), enabled = canSubmit, onClick = {
                                        request {
                                            val session = if (registering) {
                                                api.register(name.trim(), username, password, confirmation)
                                            } else {
                                                api.login(username, password)
                                            }
                                            api.token = session.token
                                            userId = session.user.id
                                            username = session.user.username
                                            name = session.user.name
                                            password = ""
                                            confirmation = ""
                                            registering = false
                                            menu = Menu.Chats
                                            loadChats(session.user.id)
                                        }
                                    }) { Text(if (registering) "Создать аккаунт" else "Войти") }
                                    TextButton(enabled = !busy, onClick = {
                                        registering = !registering
                                        password = ""
                                        confirmation = ""
                                        error = null
                                    }) { Text(if (registering) "Назад ко входу" else "Зарегистрироваться") }
                                }

                                chatId == null -> {
                                    if (menu == Menu.Search) {
                                        ScreenTitle("Поиск людей", "Введите имя или никнейм, чтобы открыть личный чат.")
                                        Field("Имя или никнейм", directName, {
                                            directName = it
                                            searchResult = null
                                        }, !busy, if (directName.trim().length > 80) "Максимум 80 символов" else null)
                                        RelayButton(enabled = !busy && directName.isNotBlank() && directName.trim().length <= 80,
                                            onClick = { request { searchResult = api.search(directName.trim()) } },
                                        ) { Text("Найти") }
                                        val results = searchResult
                                        if (results?.isEmpty() == true) Notice("Никого не нашли. Проверьте написание или попробуйте другое имя.")
                                        results?.forEach { other ->
                                            DirectoryRow(other.name, "@${other.username} · Открыть чат", enabled = !busy, avatarId = other.id, onClick = {
                                                request {
                                                    val chat = api.direct(other.id)
                                                    names = names + (other.id to other.username)
                                                    updateChat(chat)
                                                    selectedId = chat.id
                                                    menu = Menu.Chats
                                                }
                                            })
                                        }
                                    } else {
                                        ScreenTitle("Новая группа", "Введите название и добавьте хотя бы одного человека.")
                                        val groupError = titleError(groupTitle)
                                        Field("Название группы", groupTitle, { groupTitle = it }, !busy, groupError)
                                        if (invited.isNotEmpty()) {
                                            Text("Выбрано: ${invited.size}", style = MaterialTheme.typography.titleMedium)
                                            invited.forEach { person ->
                                                DirectoryRow(
                                                    person.name.ifBlank { person.username },
                                                    "@${person.username} · Убрать",
                                                    enabled = !busy,
                                                    avatarId = person.id,
                                                    onClick = { invited = invited.filterNot { it.id == person.id } },
                                                )
                                            }
                                        }
                                        MemberSearch(
                                            query = groupQuery,
                                            onQueryChange = {
                                                groupQuery = it
                                                groupResults = null
                                            },
                                            results = groupResults?.filterNot { person -> invited.any { it.id == person.id } },
                                            busy = busy,
                                            onSearch = { query -> request { groupResults = api.search(query) } },
                                            onAdd = { person ->
                                                if (invited.none { it.id == person.id }) invited = invited + person
                                            },
                                        )
                                        RelayButton(
                                            enabled = !busy && groupTitle.isNotBlank() && groupError == null && invited.isNotEmpty(),
                                            onClick = {
                                                request {
                                                    val chat = api.group(groupTitle.trim(), invited.map { it.id })
                                                    names = names + invited.associate { it.id to it.username }
                                                    menu = Menu.Chats
                                                    updateChat(chat)
                                                    selectedId = chat.id
                                                    newTitle = chat.title.orEmpty()
                                                    groupTitle = ""
                                                    groupQuery = ""
                                                    groupResults = null
                                                    invited = emptyList()
                                                }
                                            },
                                        ) { Text("Создать группу") }
                                    }
                                }

                                else -> {
                                    selected?.let { chat ->
                                        val role = chat.members.firstOrNull { it.userId == id }?.role
                                        val canManage = chat.type == "GROUP" && (role == "OWNER" || role == "ADMIN")
                                        if (showGroupSettings && canManage) {
                                            GroupAvatarSetting(api, chat.id, chatTitle(chat), enabled = !busy)
                                            HorizontalDivider()
                                            Text("Название группы", style = MaterialTheme.typography.titleMedium)
                                            val renameError = titleError(newTitle)
                                            Field("Название", newTitle, { newTitle = it }, !busy, renameError)
                                            RelayButton(
                                                enabled = !busy && newTitle.isNotBlank() && renameError == null &&
                                                    newTitle.trim() != chat.title,
                                                onClick = { request { updateChat(api.rename(chatId, newTitle.trim())) } },
                                            ) { Text("Сохранить название") }

                                            HorizontalDivider()
                                            Text("Добавить участника", style = MaterialTheme.typography.titleMedium)
                                            MemberSearch(
                                                query = memberQuery,
                                                onQueryChange = {
                                                    memberQuery = it
                                                    memberResults = null
                                                },
                                                results = memberResults?.filterNot { person -> chat.members.any { it.userId == person.id } },
                                                busy = busy,
                                                onSearch = { query -> request { memberResults = api.search(query) } },
                                                onAdd = { person ->
                                                    request {
                                                        updateChat(api.add(chatId, person.id))
                                                        names = names + (person.id to person.username)
                                                    }
                                                },
                                            )
                                        } else {
                                            Column(
                                                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                RelayAvatar(chatTitle(chat), group = true, size = 72.dp, avatarId = chat.id)
                                                Text(chatTitle(chat), style = MaterialTheme.typography.headlineSmall)
                                            }
                                            Text("Участники", style = MaterialTheme.typography.titleMedium)
                                            chat.members.forEach { member ->
                                                val name = if (member.userId == id) "Вы (@$username)"
                                                else names[member.userId]?.let { "@$it" } ?: member.userId
                                                val role = when (member.role) {
                                                    "OWNER" -> "Владелец"
                                                    "ADMIN" -> "Администратор"
                                                    else -> "Участник"
                                                }
                                                DirectoryRow(
                                                    name, role.takeIf { chat.type == "GROUP" },
                                                    avatarId = member.userId,
                                                    onClick = { profileId = member.userId },
                                                )
                                            }

                                            if (chat.type == "GROUP" && role != "OWNER") {
                                                OutlinedButton(enabled = !busy, onClick = { confirmLeave = true }) {
                                                    Text("Покинуть группу")
                                                }
                                            }
                                        }
                                    }

                                    if (confirmLeave) {
                                        AlertDialog(
                                            onDismissRequest = { confirmLeave = false },
                                            title = { Text("Покинуть группу?") },
                                            text = { Text("Чтобы вернуться, попросите снова добавить вас в группу.") },
                                            dismissButton = {
                                                TextButton(onClick = { confirmLeave = false }) { Text("Отмена") }
                                            },
                                            confirmButton = {
                                                RelayButton(onClick = {
                                                    confirmLeave = false
                                                    request {
                                                        api.leave(chatId)
                                                        chats = chats?.filterNot { it.id == chatId }
                                                        selected = null
                                                        selectedId = null
                                                        newTitle = ""
                                                        loadChats(id)
                                                    }
                                                }) { Text("Покинуть") }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!usesIosChrome && id != null && chatId == null && menu == Menu.Chats) {
                        RelayButton(
                            modifier = Modifier.align(Alignment.End).padding(end = 24.dp, bottom = 12.dp),
                            enabled = !busy,
                            onClick = {
                                menu = Menu.Group
                                error = null
                            },
                        ) { Text("+  Новая группа") }
                    }
                    if (id != null && chatId == null && !(usesIosChrome && keyboardOpen)) {
                        if (usesIosChrome && menu != Menu.Chats) Spacer(Modifier.height(66.dp))
                        PlatformNavigation(menu, !busy, id) {
                            hideKeyboard()
                            menu = it
                            error = null
                        }
                    }
                    profileId?.let { targetId ->
                        key(targetId) {
                            ProfileDialog(
                                api, targetId, own = targetId == id, startEditing = editDescription,
                                onClose = {
                                    profileId = null
                                    editDescription = false
                                },
                                onSignOut = ::signOut,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    change: (String) -> Unit,
    enabled: Boolean,
    error: String?,
    masked: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        shape = MaterialTheme.shapes.medium,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            focusManager.clearFocus()
            keyboard?.hide()
        }),
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
        isError = error != null,
        supportingText = if (error == null) null else ({ Text(error) }),
    )
}

private fun usernameError(value: String): String? =
    if (value.isEmpty() || usernamePattern.matches(value)) null else "3–32 символа: a–z, 0–9 и _"

private fun titleError(value: String): String? =
    if (value.isEmpty() || value.trim().length in 1..100) null else "Введите от 1 до 100 символов"


@Composable
private fun MemberSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<User>?,
    busy: Boolean,
    onSearch: (String) -> Unit,
    onAdd: (User) -> Unit,
) {
    val term = query.trim().removePrefix("@").trim()
    val error = if (term.length > 80) "Максимум 80 символов" else null
    Field("Имя или @ник", query, onQueryChange, !busy, error)
    OutlinedButton(enabled = !busy && term.isNotBlank() && error == null, onClick = { onSearch(term) }) {
        Text("Найти людей")
    }
    if (results?.isEmpty() == true) {
        Text("Подходящих пользователей нет.", color = colors.onSurfaceVariant)
    }
    results?.forEach { person ->
        DirectoryRow(
            person.name.ifBlank { person.username },
            "@${person.username} · Добавить",
            enabled = !busy,
            avatarId = person.id,
            onClick = { onAdd(person) },
        )
    }
}
