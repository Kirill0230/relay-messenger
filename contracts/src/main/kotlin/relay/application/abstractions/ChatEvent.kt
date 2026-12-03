package ru.relay.application.abstractions

import java.time.Instant
import java.util.UUID

data class ChatEvent(
    val eventId: UUID = UUID.randomUUID(),
    val type: String,
    val chatId: UUID,
    val actorId: UUID,
    val occurredAt: Instant,
)
