package ru.relay.application.abstractions

fun interface ChatEventPublisher {
    fun publish(event: ChatEvent)
}
