package ru.relay.infrastructure.grpc

import io.grpc.Status
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import net.devh.boot.grpc.client.inject.GrpcClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import ru.relay.application.abstractions.UserDirectory
import ru.relay.application.contracts.DependencyUnavailableException
import ru.relay.application.contracts.UserNotFoundException
import ru.relay.users.v1.GetUserRequest
import ru.relay.users.v1.UserDirectoryGrpc
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit

@Component
class GrpcUserDirectory(
    @Value("\${relay.user-client.timeout:800ms}") private val timeout: Duration,
    @Value("\${relay.user-client.max-attempts:3}") private val maxAttempts: Int,
    @Value("\${relay.user-client.retry-delay:100ms}") private val retryDelay: Duration,
) : UserDirectory {
    @GrpcClient("user-service")
    private lateinit var users: UserDirectoryGrpc.UserDirectoryBlockingStub

    override fun requireExists(ids: Collection<UUID>) {
        try {
            runBlocking {
                withTimeout(timeout.multipliedBy(maxAttempts.toLong()).plusSeconds(1).toMillis()) {
                    coroutineScope {
                        ids.map { id -> async(Dispatchers.IO) { requireUser(id) } }.awaitAll()
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            throw DependencyUnavailableException("user-service", e)
        }
    }

    private suspend fun requireUser(id: UUID) {
        var lastFailure: Throwable? = null
        repeat(maxAttempts) { attempt ->
            try {
                withContext(Dispatchers.IO) {
                    users
                        .withDeadlineAfter(timeout.toMillis(), TimeUnit.MILLISECONDS)
                        .getUser(GetUserRequest.newBuilder().setId(id.toString()).build())
                }
                return
            } catch (e: StatusRuntimeException) {
                if (e.status.code == Status.Code.NOT_FOUND) throw UserNotFoundException(id)
                if (e.status.code !in RETRYABLE_CODES) {
                    throw DependencyUnavailableException("user-service", e)
                }
                lastFailure = e
                if (attempt + 1 < maxAttempts) delay(retryDelay.toMillis() * (attempt + 1))
            }
        }
        throw DependencyUnavailableException("user-service", lastFailure)
    }

    private companion object {
        val RETRYABLE_CODES = setOf(Status.Code.UNAVAILABLE, Status.Code.DEADLINE_EXCEEDED)
    }
}
