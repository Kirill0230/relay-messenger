package ru.relay.application.abstractions

import ru.relay.domain.GroupChat
import java.util.*

interface GroupChatRepository {
    fun findById(id: UUID): GroupChat?

    fun findByIdForUpdate(id: UUID): GroupChat?

    fun findByMember(userId: UUID): List<GroupChat>

    fun save(chat: GroupChat)
}
