package ru.relay.infrastructure

import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import ru.relay.application.abstractions.DirectChatRepository
import ru.relay.domain.DirectChat
import java.time.OffsetDateTime
import java.util.*

@Repository
class JdbcDirectChatRepository(
    private val jdbc: JdbcClient,
) : DirectChatRepository {
    override fun findById(id: UUID): DirectChat? =
        jdbc
            .sql("SELECT id, user_a, user_b, created_at FROM direct_chats WHERE id = :id")
            .param("id", id)
            .query(directChatMapper)
            .optional()
            .orElse(null)

    override fun findByUsers(
        userA: UUID,
        userB: UUID,
    ): DirectChat? =
        jdbc
            .sql(
                """
            SELECT id, user_a, user_b, created_at FROM direct_chats
            WHERE user_a = LEAST(:userA::uuid, :userB::uuid) AND user_b = GREATEST(:userA::uuid, :userB::uuid)
            """,
            ).param("userA", userA)
            .param("userB", userB)
            .query(directChatMapper)
            .optional()
            .orElse(null)

    override fun findByMember(userId: UUID): List<DirectChat> =
        jdbc
            .sql(
                """
            SELECT id, user_a, user_b, created_at FROM direct_chats
            WHERE user_a = :userId OR user_b = :userId
            ORDER BY created_at
            """,
            ).param("userId", userId)
            .query(directChatMapper)
            .list()

    override fun save(chat: DirectChat) {
        jdbc
            .sql(
                """
            INSERT INTO direct_chats (id, user_a, user_b, created_at)
            VALUES (:id, LEAST(:userA::uuid, :userB::uuid), GREATEST(:userA::uuid, :userB::uuid), :createdAt)
            ON CONFLICT (user_a, user_b) DO NOTHING
            """,
            ).param("id", chat.id)
            .param("userA", chat.userA)
            .param("userB", chat.userB)
            .param("createdAt", chat.createdAt.toOffsetDateTime())
            .update()
    }

    private val directChatMapper =
        RowMapper { rs, _ ->
            DirectChat(
                id = rs.getObject("id", UUID::class.java),
                createdAt = rs.getObject("created_at", OffsetDateTime::class.java).toInstant(),
                userA = rs.getObject("user_a", UUID::class.java),
                userB = rs.getObject("user_b", UUID::class.java),
            )
        }
}
