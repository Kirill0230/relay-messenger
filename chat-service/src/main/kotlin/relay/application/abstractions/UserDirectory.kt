package ru.relay.application.abstractions

import java.util.UUID

fun interface UserDirectory {
    fun requireExists(ids: Collection<UUID>)
}
