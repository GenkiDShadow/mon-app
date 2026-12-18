package com.example.core

object YamiAppVisibilityTracker {
    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var openConversationId: String? = null
}
