package ru.relay.presentation.http

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import ru.relay.domain.AccessDeniedException
import ru.relay.domain.AlreadyMemberException
import ru.relay.domain.ChatDomainException
import ru.relay.domain.InvalidChatOperationException
import ru.relay.domain.NotAMemberException

@RestControllerAdvice
class ChatExceptionHandler {
    @ExceptionHandler(ChatDomainException::class)
    fun chatDomain(e: ChatDomainException): ProblemDetail {
        val status =
            when (e) {
                is NotAMemberException, is AccessDeniedException -> HttpStatus.FORBIDDEN
                is AlreadyMemberException -> HttpStatus.CONFLICT
                is InvalidChatOperationException -> HttpStatus.UNPROCESSABLE_ENTITY
            }
        return ProblemDetail.forStatusAndDetail(status, e.message ?: status.reasonPhrase)
    }
}
