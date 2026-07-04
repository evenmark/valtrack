package com.example.valtrack.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.valtrack.model.TrackedValue
import com.example.valtrack.model.TransactionLog
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ValtrackRepository private constructor(private val context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val gson = Gson()

    private val _trackedValues = MutableStateFlow<List<TrackedValue>>(emptyList())
    val trackedValues: StateFlow<List<TrackedValue>> = _trackedValues.asStateFlow()

    private val _transactionLogs = MutableStateFlow<List<TransactionLog>>(emptyList())
    val transactionLogs: StateFlow<List<TransactionLog>> = _transactionLogs.asStateFlow()

    init {
        loadData()
    }

    private fun loadData() {
        val valuesJson = prefs.getString(KEY_TRACKED_VALUES, null)
        val logsJson = prefs.getString(KEY_TRANSACTION_LOGS, null)

        val valuesType = object : TypeToken<List<TrackedValue>>() {}.type
        val logsType = object : TypeToken<List<TransactionLog>>() {}.type

        val values: List<TrackedValue> = if (valuesJson != null) {
            try {
                gson.fromJson(valuesJson, valuesType)
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        val logs: List<TransactionLog> = if (logsJson != null) {
            try {
                gson.fromJson(logsJson, logsType)
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }

        _trackedValues.value = values
        _transactionLogs.value = logs
    }

    private fun saveData() {
        prefs.edit().apply {
            putString(KEY_TRACKED_VALUES, gson.toJson(_trackedValues.value))
            putString(KEY_TRANSACTION_LOGS, gson.toJson(_transactionLogs.value))
            apply()
        }
        updateWidgets()
    }

    private fun updateWidgets() {
        try {
            val intent = android.content.Intent(context, Class.forName("com.example.valtrack.widget.ValtrackWidgetProvider")).apply {
                action = android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE
                val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
                val ids = appWidgetManager.getAppWidgetIds(
                    android.content.ComponentName(context, Class.forName("com.example.valtrack.widget.ValtrackWidgetProvider"))
                )
                putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            // Widget provider class might not be compiled yet
            e.printStackTrace()
        }
    }

    fun addTrackedValue(name: String, targetPackage: String, targetAppName: String, initialValue: Double, keywords: List<String>, customRegex: String?, currencySymbol: String = "$") {
        val newValue = TrackedValue(
            name = name,
            currentValue = initialValue,
            targetPackageName = targetPackage,
            targetAppName = targetAppName,
            keywords = keywords,
            customRegex = customRegex,
            currencySymbol = currencySymbol
        )
        _trackedValues.value = _trackedValues.value + newValue
        saveData()

        if (initialValue != 0.0) {
            addLog(
                TransactionLog(
                    trackedValueId = newValue.id,
                    notificationTitle = "Initial Value",
                    notificationText = "Manual initialization of tracking value",
                    amount = initialValue,
                    isManual = true
                )
            )
        }
    }

    fun updateTrackedValue(updated: TrackedValue) {
        _trackedValues.value = _trackedValues.value.map {
            if (it.id == updated.id) updated else it
        }
        saveData()
    }

    fun deleteTrackedValue(id: String) {
        _trackedValues.value = _trackedValues.value.filter { it.id != id }
        _transactionLogs.value = _transactionLogs.value.filter { it.trackedValueId != id }
        saveData()
    }

    fun resetValue(id: String) {
        val target = _trackedValues.value.find { it.id == id } ?: return
        val current = target.currentValue
        if (current == 0.0) return

        val updated = target.copy(currentValue = 0.0)
        _trackedValues.value = _trackedValues.value.map {
            if (it.id == id) updated else it
        }
        addLog(
            TransactionLog(
                trackedValueId = id,
                notificationTitle = "Reset Total",
                notificationText = "Cleared tracking total to $0.00",
                amount = -current,
                isManual = true
            )
        )
        saveData()
    }

    fun adjustValueManually(id: String, amount: Double, note: String = "Manual Adjustment") {
        val target = _trackedValues.value.find { it.id == id } ?: return
        val updated = target.copy(currentValue = target.currentValue + amount)
        _trackedValues.value = _trackedValues.value.map {
            if (it.id == id) updated else it
        }
        addLog(
            TransactionLog(
                trackedValueId = id,
                notificationTitle = "Manual Adjustment",
                notificationText = note,
                amount = amount,
                isManual = true
            )
        )
        saveData()
    }

    fun overrideValue(id: String, newValue: Double) {
        val target = _trackedValues.value.find { it.id == id } ?: return
        val difference = newValue - target.currentValue
        val updated = target.copy(currentValue = newValue)
        _trackedValues.value = _trackedValues.value.map {
            if (it.id == id) updated else it
        }
        addLog(
            TransactionLog(
                trackedValueId = id,
                notificationTitle = "Manual Override",
                notificationText = "Value set directly to $newValue",
                amount = difference,
                isManual = true
            )
        )
        saveData()
    }

    fun addLog(log: TransactionLog) {
        _transactionLogs.value = listOf(log) + _transactionLogs.value
        saveData()
    }

    fun deleteLog(logId: String) {
        val log = _transactionLogs.value.find { it.id == logId } ?: return
        
        val target = _trackedValues.value.find { it.id == log.trackedValueId }
        if (target != null) {
            val updated = target.copy(currentValue = target.currentValue - log.amount)
            _trackedValues.value = _trackedValues.value.map {
                if (it.id == target.id) updated else it
            }
        }

        _transactionLogs.value = _transactionLogs.value.filter { it.id != logId }
        saveData()
    }

    fun clearLogsForValue(valueId: String) {
        _transactionLogs.value = _transactionLogs.value.filter { it.trackedValueId != valueId }
        saveData()
    }

    fun recordNotificationPurchase(packageName: String, amount: Double, title: String, text: String) {
        val targets = _trackedValues.value.filter { it.targetPackageName == packageName }
        if (targets.isEmpty()) return

        for (target in targets) {
            val updated = target.copy(currentValue = target.currentValue + amount)
            _trackedValues.value = _trackedValues.value.map {
                if (it.id == target.id) updated else it
            }
            addLog(
                TransactionLog(
                    trackedValueId = target.id,
                    notificationTitle = title,
                    notificationText = text,
                    amount = amount,
                    isManual = false
                )
            )
        }
        saveData()
    }

    fun getKeywordSuggestions(): List<String> {
        val suggestionsJson = prefs.getString("keyword_suggestions", null)
        if (suggestionsJson.isNullOrEmpty()) {
            return listOf("spent", "purchase", "paid", "charged", "transaction", "transfer", "card", "cost", "total")
        }
        val type = object : TypeToken<List<String>>() {}.type
        return try {
            gson.fromJson(suggestionsJson, type)
        } catch (e: Exception) {
            listOf("spent", "purchase", "paid", "charged", "transaction", "transfer", "card", "cost", "total")
        }
    }

    fun addKeywordSuggestion(keyword: String) {
        val trimmed = keyword.trim().lowercase()
        if (trimmed.isEmpty()) return
        val current = getKeywordSuggestions().toMutableList()
        current.remove(trimmed)
        current.add(trimmed)
        while (current.size > 12) {
            current.removeAt(0)
        }
        prefs.edit().putString("keyword_suggestions", gson.toJson(current)).apply()
    }

    companion object {
        private const val PREFS_NAME = "valtrack_prefs"
        private const val KEY_TRACKED_VALUES = "tracked_values"
        private const val KEY_TRANSACTION_LOGS = "transaction_logs"

        @Volatile
        private var INSTANCE: ValtrackRepository? = null

        fun getInstance(context: Context): ValtrackRepository {
            return INSTANCE ?: synchronized(this) {
                val instance = ValtrackRepository(context)
                INSTANCE = instance
                instance
            }
        }
    }
}
