package com.offlineshare.utils

/**
 * In-memory transfer PIN for the current process only (not persisted when session-only mode is on).
 */
object SessionPin {
    @Volatile
    var value: String = ""
        private set

    fun set(pin: String) {
        value = pin.trim()
    }

    fun clear() {
        value = ""
    }

    fun isSet(): Boolean = value.isNotBlank()
}
