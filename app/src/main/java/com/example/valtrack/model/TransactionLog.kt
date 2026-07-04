package com.example.valtrack.model

import java.util.UUID

data class TransactionLog(
    val id: String = UUID.randomUUID().toString(),
    val trackedValueId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val notificationTitle: String,
    val notificationText: String,
    val amount: Double,
    val isManual: Boolean = false
)
