package ru.relay.presentation.http.mapper

import ru.relay.domain.User
import ru.relay.presentation.http.dto.UserResponse

fun User.toResponse() =
    UserResponse(
        id = id,
        username = username,
        createdAt = createdAt,
    )
