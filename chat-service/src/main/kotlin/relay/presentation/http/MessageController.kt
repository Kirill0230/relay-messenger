package ru.relay.presentation.http

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.RowMapper
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import ru.relay.application.contracts.ChatService
import java.time.OffsetDateTime
import java.util.UUID

data class SendMessageRequest(
    val clientId: UUID,
    @field:NotBlank @field:Size(max = 4000) val text: String,
)

data class MessageResponse(val sequence: Long, val senderId: UUID, val text: String, val sentAt: String)

@RestController
@RequestMapping("/api/chats/{chatId}/messages")
class MessageController(private val chats: ChatService, private val jdbc: JdbcTemplate) {
    private val messageMapper = RowMapper { row, _ ->
        MessageResponse(
            row.getLong("sequence"),
            row.getObject("sender_id", UUID::class.java),
            row.getString("body"),
            row.getObject("sent_at", OffsetDateTime::class.java).toInstant().toString(),
        )
    }

    @GetMapping
    @Transactional(readOnly = true)
    fun history(
        @RequestHeader(USER_ID_HEADER) userId: UUID,
        @PathVariable chatId: UUID,
        @RequestParam(required = false) before: Long?,
    ): List<MessageResponse> {
        chats.getChat(userId, chatId)
        return jdbc.query(
            """
            SELECT sequence, sender_id, body, sent_at
            FROM chat_messages
            WHERE chat_id = ? AND sequence < ?
            ORDER BY sequence DESC LIMIT 50
            """.trimIndent(),
            messageMapper, chatId, before ?: Long.MAX_VALUE,
        ).asReversed()
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    fun markRead(
        @RequestHeader(USER_ID_HEADER) userId: UUID,
        @PathVariable chatId: UUID,
        @RequestParam through: Long,
    ) {
        chats.getChat(userId, chatId)
        jdbc.update(
            """
            INSERT INTO chat_read_state (chat_id, user_id, last_read_sequence)
            SELECT chat_id, ?, sequence FROM chat_messages WHERE chat_id = ? AND sequence = ?
            ON CONFLICT (chat_id, user_id) DO UPDATE
            SET last_read_sequence = GREATEST(chat_read_state.last_read_sequence, EXCLUDED.last_read_sequence)
            """.trimIndent(),
            userId, chatId, through,
        )
    }

    @PostMapping
    @Transactional
    fun send(
        @RequestHeader(USER_ID_HEADER) userId: UUID,
        @PathVariable chatId: UUID,
        @Valid @RequestBody request: SendMessageRequest,
    ): MessageResponse {
        chats.getChat(userId, chatId)
        val text = request.text.trim()
        jdbc.update(
            """
            INSERT INTO chat_messages (chat_id, sender_id, client_id, body)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (chat_id, sender_id, client_id) DO NOTHING
            """.trimIndent(),
            chatId, userId, request.clientId, text,
        )
        val message = jdbc.queryForObject(
            """
            SELECT sequence, sender_id, body, sent_at FROM chat_messages
            WHERE chat_id = ? AND sender_id = ? AND client_id = ?
            """.trimIndent(),
            messageMapper, chatId, userId, request.clientId,
        )!!
        if (message.text != text) throw ResponseStatusException(HttpStatus.CONFLICT)
        return message
    }
}
