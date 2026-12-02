package io.github.nianztianp.yurusaka.data.google

import java.util.UUID

/**
 * Autocomplete session token holder. One token covers all keystrokes of a search plus the final
 * Place Details call; afterwards a fresh token must be used (design §9 "use session tokens").
 */
class PlacesSession(private val newToken: () -> String = { UUID.randomUUID().toString() }) {
    private var token: String = newToken()

    @Synchronized
    fun current(): String = token

    /** Call after Place Details (the session is billed as complete) or when the search is abandoned. */
    @Synchronized
    fun rotate() {
        token = newToken()
    }
}
