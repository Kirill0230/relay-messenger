package ru.relay.infrastructure.messaging

import org.springframework.beans.factory.annotation.Value
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import ru.relay.application.abstractions.ChatEvent
import ru.relay.application.abstractions.ChatEventPublisher
import ru.relay.application.contracts.DependencyUnavailableException
import java.time.Duration
import java.util.concurrent.TimeUnit

@Component
class KafkaChatEventPublisher(
    private val kafka: KafkaTemplate<String, ChatEvent>,
    @Value("\${relay.kafka.topic:chat-events}") private val topic: String,
    @Value("\${relay.kafka.send-timeout:2s}") private val timeout: Duration,
) : ChatEventPublisher {
    override fun publish(event: ChatEvent) {
        try {
            kafka
                .send(topic, event.chatId.toString(), event)
                .get(timeout.toMillis(), TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            throw DependencyUnavailableException("Kafka", e)
        }
    }
}
