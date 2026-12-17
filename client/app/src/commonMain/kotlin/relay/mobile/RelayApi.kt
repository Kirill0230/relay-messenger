package relay.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.accept
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class User(val id: String, val username: String, val name: String = "", val bio: String = "")

@Serializable
internal data class Session(val user: User, val token: String)

@Serializable
internal data class Chat(
    val id: String,
    val type: String,
    val title: String?,
    val members: List<Member>,
    val lastMessage: MessagePreview? = null,
    val unreadCount: Long = 0,
)

@Serializable
internal data class MessagePreview(val sequence: Long, val senderId: String, val text: String)

@Serializable
private data class CreateGroup(val title: String, val memberIds: List<String>)

@Serializable
internal data class Member(val userId: String, val role: String)

@Serializable
internal data class ChatMessage(val sequence: Long, val senderId: String, val text: String, val sentAt: String)

@Serializable
internal data class Problem(val detail: String? = null)

internal class RelayApi(private val users: String, private val chats: String) {
    var token: String? = null
    var avatarRevision by mutableIntStateOf(0)
        private set

    private val http = HttpClient {
        expectSuccess = true
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        install(HttpTimeout) {
            requestTimeoutMillis = 10_000
            connectTimeoutMillis = 5_000
        }
    }

    suspend fun user(id: String): User = http.get("$users/api/users/$id").body()

    suspend fun register(name: String, username: String, password: String, confirmation: String): Session =
        post(
            "$users/api/auth/register",
            mapOf("name" to name, "username" to username, "password" to password, "confirmation" to confirmation),
        ).body()

    suspend fun login(username: String, password: String): Session =
        post("$users/api/auth/login", mapOf("username" to username, "password" to password)).body()

    suspend fun search(query: String): List<User> =
        http.get("$users/api/users/search") {
            bearerAuth(requireNotNull(token))
            parameter("query", query)
        }.body()

    suspend fun profile(id: String): User =
        http.get("$users/api/users/$id/profile") { bearerAuth(requireNotNull(token)) }.body()

    suspend fun updateBio(bio: String): User =
        http.patch("$users/api/users/me/profile") {
            bearerAuth(requireNotNull(token))
            contentType(ContentType.Application.Json)
            setBody(mapOf("bio" to bio))
        }.body()

    suspend fun avatar(id: String, group: Boolean = false): ByteArray? {
        val url = if (group) "$chats/api/chats/$id/avatar" else "$users/api/users/$id/avatar"
        val response = http.get(url) {
            bearerAuth(requireNotNull(token))
            accept(ContentType.Image.JPEG)
        }
        return if (response.status.value == 204) null else response.bodyAsBytes()
    }

    suspend fun uploadAvatar(photo: ByteArray, groupId: String? = null) {
        val url = if (groupId == null) "$users/api/users/me/avatar" else "$chats/api/chats/$groupId/avatar"
        http.put(url) {
            bearerAuth(requireNotNull(token))
            contentType(ContentType.Image.JPEG)
            setBody(photo)
        }
        avatarRevision++
    }

    suspend fun chats(): List<Chat> =
        http.get("$chats/api/chats") { bearerAuth(requireNotNull(token)) }.body()

    suspend fun chat(chatId: String): Chat =
        http.get("$chats/api/chats/$chatId") { bearerAuth(requireNotNull(token)) }.body()

    suspend fun messages(chatId: String, before: Long? = null): List<ChatMessage> =
        http.get("$chats/api/chats/$chatId/messages") {
            bearerAuth(requireNotNull(token))
            before?.let { parameter("before", it) }
        }.body()

    suspend fun markRead(chatId: String, through: Long) {
        http.put("$chats/api/chats/$chatId/messages/read") {
            bearerAuth(requireNotNull(token))
            parameter("through", through)
        }
    }

    suspend fun sendMessage(chatId: String, clientId: String, text: String): ChatMessage =
        post("$chats/api/chats/$chatId/messages", mapOf("clientId" to clientId, "text" to text)).body()

    suspend fun direct(otherId: String): Chat =
        post("$chats/api/chats/direct", mapOf("userId" to otherId)).body()

    suspend fun group(title: String, memberIds: List<String>): Chat =
        http.post("$chats/api/chats/groups") {
            bearerAuth(requireNotNull(token))
            contentType(ContentType.Application.Json)
            setBody(CreateGroup(title, memberIds))
        }.body()

    suspend fun add(chatId: String, memberId: String): Chat =
        post("$chats/api/chats/$chatId/members", mapOf("userId" to memberId)).body()

    suspend fun rename(chatId: String, title: String): Chat =
        http.patch("$chats/api/chats/$chatId/title") {
            bearerAuth(requireNotNull(token))
            contentType(ContentType.Application.Json)
            setBody(mapOf("title" to title))
        }.body()

    suspend fun leave(chatId: String) {
        post("$chats/api/chats/$chatId/leave")
    }

    private suspend fun post(url: String, data: Map<String, String>? = null) =
        http.post(url) {
            token?.let { bearerAuth(it) }
            if (data != null) {
                contentType(ContentType.Application.Json)
                setBody(data)
            }
        }

    fun close() = http.close()
}

internal suspend fun ResponseException.messageForUser(): String {
    val detail = try {
        response.body<Problem>().detail
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
    return when (response.status.value) {
        401 -> "Неверные данные или сеанс закончился. Проверьте пароль или войдите снова."
        in 500..599 -> "Сервер временно недоступен. Попробуйте ещё раз."
        else -> detail ?: "Запрос отклонён. Проверьте данные и попробуйте ещё раз."
    }
}
