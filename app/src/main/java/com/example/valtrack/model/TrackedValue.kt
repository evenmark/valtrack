package com.example.valtrack.model

import java.util.UUID

data class TrackedValue(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val currentValue: Double = 0.0,
    val targetPackageName: String,
    val targetAppName: String,
    val keywords: List<String> = listOf("spent"),
    val customRegex: String? = null,
    val currencySymbol: String? = "$"
)
