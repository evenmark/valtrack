package com.example.valtrack.service

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.valtrack.repository.ValtrackRepository

class ValtrackNotificationService : NotificationListenerService() {

    private lateinit var repository: ValtrackRepository

    override fun onCreate() {
        super.onCreate()
        repository = ValtrackRepository.getInstance(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        var packageName = sbn.packageName

        // Support simulated spoofing for test notifications
        val simPackage = extras.getString("valtrack_sim_package")
        if (!simPackage.isNullOrEmpty()) {
            packageName = simPackage
            Log.d(TAG, "Intercepted simulated notification. Spoofing package as: $packageName")
        }

        val title = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val fullText = "$title $text"

        Log.d(TAG, "Notification received from $packageName: Title='$title', Text='$text'")

        // Retrieve current tracked values
        val trackedValues = repository.trackedValues.value
        val matchingTargets = trackedValues.filter { it.targetPackageName == packageName }

        if (matchingTargets.isEmpty()) {
            Log.d(TAG, "No tracked values configured for package: $packageName")
            return
        }

        for (target in matchingTargets) {
            val amount = parseAmount(fullText, target.customRegex, target.keywords, target.currencySymbol ?: "$")
            if (amount != null) {
                Log.d(TAG, "Successfully parsed transaction amount: $amount for target: ${target.name}")
                repository.recordNotificationPurchase(packageName, amount, title, text)
            } else {
                Log.d(TAG, "Matched package $packageName, but failed to parse transaction amount from: '$fullText'")
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Not used, but required by NotificationListenerService
    }

    companion object {
        private const val TAG = "ValtrackService"

        // Helper to parse double out of raw text using hybrid strategy
        fun parseAmount(text: String, customRegexStr: String?, keywords: List<String>, currencySymbol: String = "$"): Double? {
            // 1. Keyword check
            if (keywords.isNotEmpty()) {
                val hasKeyword = keywords.any { text.contains(it, ignoreCase = true) }
                if (!hasKeyword) return null
            }

            // 2. Custom Regex check
            if (!customRegexStr.isNullOrBlank()) {
                try {
                    val customRegex = Regex(customRegexStr, RegexOption.IGNORE_CASE)
                    val match = customRegex.find(text)
                    if (match != null) {
                        val valueStr = if (match.groupValues.size > 1) match.groupValues[1] else match.value
                        return cleanAndParseDouble(valueStr)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error applying custom regex: $customRegexStr", e)
                }
            }

            // 3. Currency regex check using the specified currency symbol
            val escapedSymbol = Regex.escape(currencySymbol)
            // Match the specified currency symbol or other common standards
            val currencyRegex = Regex(
                "(?:$escapedSymbol|[\\$\\u00A2-\\u00A5\\u20A0-\\u20C0]|USD|EUR|GBP|AUD|CAD)\\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)",
                RegexOption.IGNORE_CASE
            )
            val match = currencyRegex.find(text)
            if (match != null) {
                val valueStr = match.groupValues[1]
                return cleanAndParseDouble(valueStr)
            }

            // 4. Fallback check for any standard decimal pattern (e.g. 45.20) if keywords matched
            val fallbackRegex = Regex("\\b\\d+(?:\\.\\d{2})\\b")
            val fallbackMatch = fallbackRegex.find(text)
            if (fallbackMatch != null) {
                return cleanAndParseDouble(fallbackMatch.value)
            }

            return null
        }

        private fun cleanAndParseDouble(str: String): Double? {
            val cleaned = str.replace(",", "")
            return cleaned.toDoubleOrNull()
        }
    }
}
