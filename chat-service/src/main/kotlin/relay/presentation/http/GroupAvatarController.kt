package ru.relay.presentation.http

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import ru.relay.application.contracts.ChatService
import ru.relay.domain.ChatRole
import ru.relay.domain.GroupChat
import java.util.UUID

@RestController
@RequestMapping("/api/chats/{chatId}/avatar")
class GroupAvatarController(private val chats: ChatService, private val jdbc: JdbcClient) {
    @GetMapping(produces = [MediaType.IMAGE_JPEG_VALUE])
    fun avatar(
        @RequestHeader(USER_ID_HEADER) userId: UUID,
        @PathVariable chatId: UUID,
    ): ResponseEntity<ByteArray> {
        requireGroup(userId, chatId)
        val image = jdbc.sql(
            """
            SELECT c.avatar FROM group_chats c JOIN group_members m ON c.id = m.chat_id
            WHERE c.id = :id AND m.user_id = :user AND c.avatar IS NOT NULL
            """.trimIndent(),
        ).param("id", chatId).param("user", userId).query(ByteArray::class.java).optional()
        return image.map { ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(it) }
            .orElseGet { ResponseEntity.noContent().build() }
    }

    @PutMapping(consumes = [MediaType.IMAGE_JPEG_VALUE])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun updateAvatar(
        @RequestHeader(USER_ID_HEADER) userId: UUID,
        @PathVariable chatId: UUID,
        request: HttpServletRequest,
    ) {
        val role = requireGroup(userId, chatId).memberOf(userId).role
        if (role != ChatRole.OWNER && role != ChatRole.ADMIN) throw ResponseStatusException(HttpStatus.FORBIDDEN)
        val image = readAvatar(request.inputStream)
        val updated = jdbc.sql(
            """
            UPDATE group_chats SET avatar = :image WHERE id = :id AND EXISTS (
                SELECT 1 FROM group_members
                WHERE chat_id = :id AND user_id = :user AND role IN ('OWNER', 'ADMIN')
            )
            """.trimIndent(),
        ).param("id", chatId).param("user", userId).param("image", image).update()
        if (updated == 0) throw ResponseStatusException(HttpStatus.FORBIDDEN)
    }

    private fun requireGroup(userId: UUID, chatId: UUID): GroupChat =
        chats.getChat(userId, chatId) as? GroupChat ?: throw ResponseStatusException(HttpStatus.NOT_FOUND)
}
