package ru.relay.application

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.relay.application.abstractions.ChatEvent
import ru.relay.application.abstractions.ChatEventPublisher
import ru.relay.application.abstractions.DirectChatRepository
import ru.relay.application.abstractions.GroupChatRepository
import ru.relay.application.abstractions.UserDirectory
import ru.relay.application.contracts.ChatNotFoundException
import ru.relay.application.contracts.ChatService
import ru.relay.domain.*
import java.time.Clock
import java.time.Instant
import java.util.*

@Service
class ChatServiceImpl(
    private val directChats: DirectChatRepository,
    private val groupChats: GroupChatRepository,
    private val users: UserDirectory,
    private val events: ChatEventPublisher,
    private val clock: Clock,
) : ChatService {
    @Transactional
    override fun createGroup(
        ownerId: UUID,
        title: String,
        memberIds: List<UUID>,
    ): GroupChat {
        requireUsersExist(listOf(ownerId) + memberIds)
        val group = GroupChat(UUID.randomUUID(), now(), title, ownerId, memberIds.distinct())
        groupChats.save(group)
        publish("GROUP_CREATED", group.id, ownerId)
        log.info("Group {} created by {} with {} members", group.id, ownerId, group.members.size)
        return group
    }

    @Transactional
    override fun openDirectChat(
        userId: UUID,
        otherUserId: UUID,
    ): DirectChat {
        requireUsersExist(listOf(userId, otherUserId))
        directChats.findByUsers(userId, otherUserId)?.let { return it }
        val direct = DirectChat(UUID.randomUUID(), now(), userId, otherUserId)
        directChats.save(direct)
        val saved = directChats.findByUsers(userId, otherUserId) ?: direct
        if (saved.id == direct.id) {
            publish("DIRECT_CHAT_OPENED", direct.id, userId)
            log.info("Direct chat {} created between {} and {}", direct.id, userId, otherUserId)
        }
        return saved
    }

    @Transactional(readOnly = true)
    override fun getChat(
        userId: UUID,
        chatId: UUID,
    ): Chat {
        val chat: Chat =
            groupChats.findById(chatId)
                ?: directChats.findById(chatId)
                ?: throw ChatNotFoundException(chatId)
        if (!chat.isMember(userId)) throw NotAMemberException(userId)
        return chat
    }

    @Transactional(readOnly = true)
    override fun listChats(userId: UUID): List<Chat> =
        (directChats.findByMember(userId) + groupChats.findByMember(userId)).sortedBy { it.createdAt }

    @Transactional
    override fun renameGroup(
        actorId: UUID,
        chatId: UUID,
        newTitle: String,
    ): GroupChat = updateGroup(chatId, "renamed by $actorId") { it.rename(actorId, newTitle) }

    @Transactional
    override fun addMember(
        actorId: UUID,
        chatId: UUID,
        userId: UUID,
    ): GroupChat {
        requireUsersExist(listOf(userId))
        return updateGroup(chatId, "member $userId added by $actorId") { it.addMember(actorId, userId, now()) }
    }

    @Transactional
    override fun removeMember(
        actorId: UUID,
        chatId: UUID,
        userId: UUID,
    ): GroupChat = updateGroup(chatId, "member $userId removed by $actorId") { it.removeMember(actorId, userId) }

    @Transactional
    override fun leaveGroup(
        userId: UUID,
        chatId: UUID,
    ): GroupChat = updateGroup(chatId, "member $userId left") { it.leave(userId) }

    @Transactional
    override fun changeRole(
        actorId: UUID,
        chatId: UUID,
        userId: UUID,
        newRole: ChatRole,
    ): GroupChat = updateGroup(chatId, "role of $userId changed to $newRole by $actorId") { it.changeRole(actorId, userId, newRole) }

    @Transactional
    override fun transferOwnership(
        actorId: UUID,
        chatId: UUID,
        newOwnerId: UUID,
    ): GroupChat = updateGroup(chatId, "ownership transferred from $actorId to $newOwnerId") { it.transferOwnership(actorId, newOwnerId) }

    private fun updateGroup(
        chatId: UUID,
        action: String,
        change: (GroupChat) -> Unit,
    ): GroupChat {
        val group = groupChats.findByIdForUpdate(chatId) ?: throw groupNotFound(chatId)
        change(group)
        groupChats.save(group)
        log.info("Group {}: {}", chatId, action)
        return group
    }

    private fun groupNotFound(chatId: UUID): RuntimeException =
        if (directChats.findById(chatId) != null) {
            InvalidChatOperationException("Операция доступна только в групповом чате")
        } else {
            ChatNotFoundException(chatId)
        }

    private fun requireUsersExist(ids: List<UUID>) {
        users.requireExists(ids.distinct())
    }

    private fun publish(
        type: String,
        chatId: UUID,
        actorId: UUID,
    ) {
        events.publish(ChatEvent(type = type, chatId = chatId, actorId = actorId, occurredAt = now()))
    }

    private fun now(): Instant = Instant.now(clock)

    private companion object {
        val log = LoggerFactory.getLogger(ChatServiceImpl::class.java)
    }
}
