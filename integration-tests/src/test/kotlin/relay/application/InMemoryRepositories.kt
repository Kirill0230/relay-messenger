package ru.relay.application

import ru.relay.application.abstractions.DirectChatRepository
import ru.relay.application.abstractions.GroupChatRepository
import ru.relay.application.abstractions.UserDirectory
import ru.relay.application.abstractions.UserRepository
import ru.relay.application.contracts.UserNotFoundException
import ru.relay.domain.DirectChat
import ru.relay.domain.GroupChat
import ru.relay.domain.User
import java.util.*

class InMemoryUserRepository :
    UserRepository,
    UserDirectory {
    private val byId = LinkedHashMap<UUID, User>()

    override fun findById(id: UUID) = byId[id]?.copy()

    override fun findByUsername(username: String) = byId.values.firstOrNull { it.username == username }?.copy()

    override fun save(user: User) {
        byId[user.id] = user.copy()
    }

    override fun requireExists(ids: Collection<UUID>) {
        ids.forEach { id -> if (id !in byId) throw UserNotFoundException(id) }
    }

    private fun User.copy() = User(id, username, createdAt)
}

class InMemoryDirectChatRepository : DirectChatRepository {
    private val byId = LinkedHashMap<UUID, DirectChat>()

    override fun findById(id: UUID) = byId[id]?.copy()

    override fun findByUsers(
        userA: UUID,
        userB: UUID,
    ) = byId.values.firstOrNull { it.isMember(userA) && it.isMember(userB) }?.copy()

    override fun findByMember(userId: UUID) = byId.values.filter { it.isMember(userId) }.map { it.copy() }

    override fun save(chat: DirectChat) {
        if (findByUsers(chat.userA, chat.userB) == null) byId[chat.id] = chat.copy()
    }

    private fun DirectChat.copy() = DirectChat(id, createdAt, userA, userB)
}

class InMemoryGroupChatRepository : GroupChatRepository {
    private val byId = LinkedHashMap<UUID, GroupChat>()

    override fun findById(id: UUID) = byId[id]?.copy()

    override fun findByIdForUpdate(id: UUID) = findById(id)

    override fun findByMember(userId: UUID) = byId.values.filter { it.isMember(userId) }.map { it.copy() }

    override fun save(chat: GroupChat) {
        byId[chat.id] = chat.copy()
    }

    private fun GroupChat.copy() = GroupChat(id, createdAt, title, members)
}
