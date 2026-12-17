package ru.relay.presentation.http

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import ru.relay.application.contracts.UserService
import java.util.UUID

data class AccountRegistration(
    val name: String,
    val username: String,
    val password: String,
    val confirmation: String,
)

data class AccountLogin(
    val username: String,
    val password: String,
)

data class AccountUser(
    val id: UUID,
    val username: String,
    val name: String,
    val bio: String = "",
)

data class UpdateBio(val bio: String)

data class AccountSession(
    val user: AccountUser,
    val token: String,
)

@RestController
class AccountController(
    private val users: UserService,
    private val jdbc: JdbcClient,
    private val sessions: RelaySessions,
) {
    private val encoder = BCryptPasswordEncoder()
    private val dummyHash = encoder.encode(UUID.randomUUID().toString())

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    fun register(
        @RequestBody request: AccountRegistration,
    ): AccountSession {
        val name = request.name.trim()
        require(name.length in 1..80) { "Введите имя длиной до 80 символов" }
        require(request.password.length >= 8 && request.password.toByteArray().size <= 72) {
            "Пароль должен содержать минимум 8 символов и не более 72 байт"
        }
        require(request.password == request.confirmation) { "Пароли не совпадают" }
        val hash = encoder.encode(request.password)
        val user = users.register(request.username)
        jdbc
            .sql("UPDATE users SET display_name = :name, password_hash = :hash WHERE id = :id")
            .param("name", name)
            .param("hash", hash)
            .param("id", user.id)
            .update()
        return AccountSession(AccountUser(user.id, user.username, name), sessions.issue(user.id))
    }

    @PostMapping("/api/auth/login")
    fun login(
        @RequestBody request: AccountLogin,
    ): AccountSession {
        val invalid = ResponseStatusException(HttpStatus.UNAUTHORIZED, "Неверный никнейм или пароль")
        if (request.password.toByteArray().size > 72) throw invalid
        val account =
            jdbc
                .sql("SELECT id, username, display_name, password_hash FROM users WHERE username = :username")
                .param("username", request.username)
                .query { rs, _ ->
                    AccountUser(
                        rs.getObject("id", UUID::class.java),
                        rs.getString("username"),
                        rs.getString("display_name") ?: rs.getString("username"),
                    ) to rs.getString("password_hash")
                }.optional()
                .orElse(null)
        val matches = encoder.matches(request.password, account?.second ?: dummyHash)
        if (account?.second == null || !matches) throw invalid
        return AccountSession(account.first, sessions.issue(account.first.id))
    }

    @GetMapping("/api/users/{id}/profile")
    fun profile(
        @RequestHeader("Authorization", required = false) authorization: String?,
        @PathVariable id: UUID,
    ): AccountUser {
        authenticatedUser(authorization)
        return loadProfile(id)
    }

    @PatchMapping("/api/users/me/profile")
    @Transactional
    fun updateBio(
        @RequestHeader("Authorization", required = false) authorization: String?,
        @RequestBody request: UpdateBio,
    ): AccountUser {
        val id = authenticatedUser(authorization)
        val bio = request.bio.trim()
        require(bio.length <= 300) { "Описание может содержать до 300 символов" }
        jdbc.sql("UPDATE users SET bio = :bio WHERE id = :id")
            .param("bio", bio).param("id", id).update()
        return loadProfile(id)
    }

    @GetMapping("/api/users/{id}/avatar", produces = [MediaType.IMAGE_JPEG_VALUE])
    fun avatar(
        @RequestHeader("Authorization", required = false) authorization: String?,
        @PathVariable id: UUID,
    ): ResponseEntity<ByteArray> {
        authenticatedUser(authorization)
        val bytes = jdbc.sql("SELECT avatar FROM users WHERE id = :id AND avatar IS NOT NULL")
            .param("id", id).query(ByteArray::class.java).optional()
        return bytes.map { ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(it) }
            .orElseGet { ResponseEntity.noContent().build() }
    }

    @PutMapping("/api/users/me/avatar", consumes = [MediaType.IMAGE_JPEG_VALUE])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun updateAvatar(
        @RequestHeader("Authorization", required = false) authorization: String?,
        request: HttpServletRequest,
    ) {
        val id = authenticatedUser(authorization)
        val bytes = readAvatar(request.inputStream)
        val updated = jdbc.sql("UPDATE users SET avatar = :avatar WHERE id = :id")
            .param("avatar", bytes).param("id", id).update()
        if (updated == 0) throw ResponseStatusException(HttpStatus.NOT_FOUND)
    }

    private fun loadProfile(id: UUID): AccountUser =
        jdbc.sql("SELECT id, username, display_name, bio FROM users WHERE id = :id")
            .param("id", id)
            .query { row, _ ->
                AccountUser(
                    row.getObject("id", UUID::class.java),
                    row.getString("username"),
                    row.getString("display_name") ?: row.getString("username"),
                    row.getString("bio"),
                )
            }.optional().orElseThrow { ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден") }

    private fun authenticatedUser(authorization: String?): UUID =
        authorization?.takeIf { it.startsWith("Bearer ") }?.substring(7)?.let(sessions::verify)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

    @GetMapping("/api/users/search")
    fun search(
        @RequestHeader("Authorization") authorization: String,
        @RequestParam query: String,
    ): List<AccountUser> {
        val id = authenticatedUser(authorization)
        val term = query.trim()
        require(term.length in 1..80) { "Введите имя или никнейм" }
        return jdbc
            .sql(
                """
                SELECT id, username, display_name FROM users
                WHERE id <> :id AND
                      (strpos(lower(username), lower(:term)) > 0 OR strpos(lower(display_name), lower(:term)) > 0)
                ORDER BY username LIMIT 20
                """.trimIndent(),
            ).param("id", id)
            .param("term", term)
            .query { rs, _ ->
                AccountUser(
                    rs.getObject("id", UUID::class.java),
                    rs.getString("username"),
                    rs.getString("display_name") ?: rs.getString("username"),
                )
            }.list()
    }
}
