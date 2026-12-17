package ru.relay.application

import io.grpc.ManagedChannel
import io.grpc.Server
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.grpc.inprocess.InProcessChannelBuilder
import io.grpc.inprocess.InProcessServerBuilder
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import ru.relay.application.abstractions.ChatEventPublisher
import ru.relay.application.abstractions.UserDirectory
import ru.relay.application.contracts.UserNotFoundException
import ru.relay.infrastructure.grpc.UserDirectoryGrpcService
import ru.relay.users.v1.GetUserRequest
import ru.relay.users.v1.UserDirectoryGrpc
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

class CrossServiceScenarioTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC)
    private val userRepository = InMemoryUserRepository()
    private val userService = UserServiceImpl(userRepository, clock)
    private lateinit var server: Server
    private lateinit var channel: ManagedChannel
    private lateinit var chatService: ChatServiceImpl

    @BeforeEach
    fun startGrpcBoundary() {
        val serverName = InProcessServerBuilder.generateName()
        server =
            InProcessServerBuilder
                .forName(serverName)
                .directExecutor()
                .addService(UserDirectoryGrpcService(userService))
                .build()
                .start()
        channel = InProcessChannelBuilder.forName(serverName).directExecutor().build()
        val stub = UserDirectoryGrpc.newBlockingStub(channel)
        val directory =
            UserDirectory { ids ->
                ids.forEach { id ->
                    try {
                        stub
                            .withDeadlineAfter(500, TimeUnit.MILLISECONDS)
                            .getUser(GetUserRequest.newBuilder().setId(id.toString()).build())
                    } catch (e: StatusRuntimeException) {
                        if (e.status.code == Status.Code.NOT_FOUND) throw UserNotFoundException(id)
                        throw e
                    }
                }
            }
        chatService =
            ChatServiceImpl(
                InMemoryDirectChatRepository(),
                InMemoryGroupChatRepository(),
                directory,
                ChatEventPublisher { },
                clock,
            )
    }

    @AfterEach
    fun stopGrpcBoundary() {
        channel.shutdownNow()
        server.shutdownNow()
    }

    @Test
    fun `registered users are validated through grpc and group is created`() {
        val owner = userService.register("owner")
        val member = userService.register("member")

        val group = chatService.createGroup(owner.id, "Backend", listOf(member.id))

        assertEquals(listOf(owner.id, member.id), group.members.map { it.userId })
    }

    @Test
    fun `grpc not found prevents group creation`() {
        val owner = userService.register("owner")

        assertThrows<UserNotFoundException> {
            chatService.createGroup(owner.id, "Backend", listOf(UUID.randomUUID()))
        }
        assertEquals(emptyList(), chatService.listChats(owner.id))
    }
}
