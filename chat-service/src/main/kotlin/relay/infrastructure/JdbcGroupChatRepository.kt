package ru.relay.infrastructure

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import ru.relay.application.abstractions.GroupChatRepository
import ru.relay.domain.ChatMember
import ru.relay.domain.ChatRole
import ru.relay.domain.GroupChat
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.*

@Repository
class JdbcGroupChatRepository(
    private val jdbc: JdbcClient,
    private val namedJdbc: NamedParameterJdbcTemplate,
) : GroupChatRepository {
    @Transactional(readOnly = true)
    override fun findById(id: UUID): GroupChat? = loadGroup(id, forUpdate = false)

    @Transactional
    override fun findByIdForUpdate(id: UUID): GroupChat? = loadGroup(id, forUpdate = true)

    @Transactional(readOnly = true)
    override fun findByMember(userId: UUID): List<GroupChat> {
        val rows =
            jdbc
                .sql(
                    """
            SELECT g.id, g.title, g.created_at
            FROM group_chats g
            JOIN group_members m ON m.chat_id = g.id
            WHERE m.user_id = :userId
            ORDER BY g.created_at
            """,
                ).param("userId", userId)
                .query { rs, _ -> GroupRow.from(rs) }
                .list()
        if (rows.isEmpty()) return emptyList()

        val membersByChat = loadMembers(rows.map { it.id })
        return rows.map { it.toGroup(membersByChat[it.id].orEmpty()) }
    }

    @Transactional
    override fun save(chat: GroupChat) {
        jdbc
            .sql(
                """
            INSERT INTO group_chats (id, title, created_at)
            VALUES (:id, :title, :createdAt)
            ON CONFLICT (id) DO UPDATE SET title = EXCLUDED.title
            """,
            ).param("id", chat.id)
            .param("title", chat.title)
            .param("createdAt", chat.createdAt.toOffsetDateTime())
            .update()

        jdbc
            .sql("DELETE FROM group_members WHERE chat_id = :chatId")
            .param("chatId", chat.id)
            .update()

        val batch =
            chat.members.map { member ->
                MapSqlParameterSource()
                    .addValue("chatId", chat.id)
                    .addValue("userId", member.userId)
                    .addValue("role", member.role.name)
                    .addValue("joinedAt", member.joinedAt.toOffsetDateTime())
            }
        namedJdbc.batchUpdate(
            """
            INSERT INTO group_members (chat_id, user_id, role, joined_at)
            VALUES (:chatId, :userId, :role, :joinedAt)
            """,
            batch.toTypedArray(),
        )
    }

    private fun loadGroup(
        id: UUID,
        forUpdate: Boolean,
    ): GroupChat? {
        val lock = if (forUpdate) " FOR UPDATE" else ""
        val row =
            jdbc
                .sql("SELECT id, title, created_at FROM group_chats WHERE id = :id$lock")
                .param("id", id)
                .query { rs, _ -> GroupRow.from(rs) }
                .optional()
                .orElse(null)
                ?: return null
        return row.toGroup(loadMembers(listOf(id))[id].orEmpty())
    }

    private fun loadMembers(chatIds: List<UUID>): Map<UUID, List<ChatMember>> =
        jdbc
            .sql(
                """
            SELECT chat_id, user_id, role, joined_at
            FROM group_members
            WHERE chat_id IN (:chatIds)
            ORDER BY joined_at, user_id
            """,
            ).param("chatIds", chatIds)
            .query { rs, _ ->
                rs.getObject("chat_id", UUID::class.java) to
                    ChatMember(
                        userId = rs.getObject("user_id", UUID::class.java),
                        role = ChatRole.valueOf(rs.getString("role")),
                        joinedAt = rs.getObject("joined_at", OffsetDateTime::class.java).toInstant(),
                    )
            }.list()
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })

    private data class GroupRow(
        val id: UUID,
        val title: String,
        val createdAt: OffsetDateTime,
    ) {
        fun toGroup(members: List<ChatMember>) = GroupChat(id, createdAt.toInstant(), title, members)

        companion object {
            fun from(rs: ResultSet) =
                GroupRow(
                    id = rs.getObject("id", UUID::class.java),
                    title = rs.getString("title"),
                    createdAt = rs.getObject("created_at", OffsetDateTime::class.java),
                )
        }
    }
}
