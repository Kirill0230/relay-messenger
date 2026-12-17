package ru.relay.infrastructure.messaging

import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.stereotype.Component
import ru.relay.application.abstractions.ChatEvent

@Component
class ChatAuditListener {
    @KafkaListener(topics = ["\${relay.kafka.topic:chat-events}"], groupId = "relay-audit")
    fun consume(event: ChatEvent) {
        log.info(
            "AUDIT eventId={} type={} chatId={} actorId={} occurredAt={}",
            event.eventId,
            event.type,
            event.chatId,
            event.actorId,
            event.occurredAt,
        )
    }

    private companion object {
        val log = LoggerFactory.getLogger(ChatAuditListener::class.java)
    }
}
