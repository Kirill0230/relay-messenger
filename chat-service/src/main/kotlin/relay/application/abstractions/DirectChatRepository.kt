package ru.relay.application.abstractions

import ru.relay.domain.DirectChat
import java.util.*

interface DirectChatRepository {
    fun findById(id: UUID): DirectChat?

    fun findByUsers(
        userA: UUID,
        userB: UUID,
    ): DirectChat?

    fun findByMember(userId: UUID): List<DirectChat>

    fun save(chat: DirectChat)
}
