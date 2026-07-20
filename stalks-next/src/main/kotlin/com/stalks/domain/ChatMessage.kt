package com.stalks.domain

import java.time.Instant

/** Uma mensagem de chat projetada para a UI. Imutável. */
data class ChatMessage(
    val id: String,
    val author: String,
    val body: String,
    val timestamp: Instant,
    val own: Boolean,
)
