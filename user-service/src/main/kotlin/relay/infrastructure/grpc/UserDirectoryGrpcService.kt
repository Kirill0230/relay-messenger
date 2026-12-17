package ru.relay.infrastructure.grpc

import io.grpc.Status
import io.grpc.stub.StreamObserver
import net.devh.boot.grpc.server.service.GrpcService
import ru.relay.application.contracts.UserNotFoundException
import ru.relay.application.contracts.UserService
import ru.relay.users.v1.GetUserRequest
import ru.relay.users.v1.UserDirectoryGrpc
import ru.relay.users.v1.UserReply
import java.util.UUID

@GrpcService
class UserDirectoryGrpcService(
    private val users: UserService,
) : UserDirectoryGrpc.UserDirectoryImplBase() {
    override fun getUser(
        request: GetUserRequest,
        responseObserver: StreamObserver<UserReply>,
    ) {
        try {
            val id = UUID.fromString(request.id)
            val user = users.getById(id)
            responseObserver.onNext(
                UserReply
                    .newBuilder()
                    .setId(user.id.toString())
                    .setUsername(user.username)
                    .build(),
            )
            responseObserver.onCompleted()
        } catch (_: IllegalArgumentException) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription("Некорректный UUID").asRuntimeException())
        } catch (e: UserNotFoundException) {
            responseObserver.onError(Status.NOT_FOUND.withDescription(e.message).asRuntimeException())
        }
    }
}
