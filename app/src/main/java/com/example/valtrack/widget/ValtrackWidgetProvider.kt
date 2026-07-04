package com.example.valtrack.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.valtrack.R
import com.example.valtrack.repository.ValtrackRepository
import java.text.NumberFormat
import java.util.Locale

class ValtrackWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val repository = ValtrackRepository.getInstance(context)
        val trackedValues = repository.trackedValues.value

        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId, trackedValues)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        for (appWidgetId in appWidgetIds) {
            edit.remove(KEY_WIDGET_PREFIX + appWidgetId)
        }
        edit.apply()
    }

    companion object {
        private const val WIDGET_PREFS = "valtrack_widget_prefs"
        private const val KEY_WIDGET_PREFIX = "widget_"

        fun getTrackedValueIdForWidget(context: Context, appWidgetId: Int): String? {
            val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            return prefs.getString(KEY_WIDGET_PREFIX + appWidgetId, null)
        }

        fun saveTrackedValueIdForWidget(context: Context, appWidgetId: Int, valueId: String) {
            val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_WIDGET_PREFIX + appWidgetId, valueId).apply()
        }

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            trackedValues: List<com.example.valtrack.model.TrackedValue>
        ) {
            val valueId = getTrackedValueIdForWidget(context, appWidgetId)
            val trackedValue = trackedValues.find { it.id == valueId }

            val views = RemoteViews(context.packageName, R.layout.valtrack_widget)

            if (trackedValue != null) {
                views.setTextViewText(R.id.widget_title_text, trackedValue.name)
                
                val symbol = trackedValue.currencySymbol ?: "$"
                val absValue = java.lang.Math.abs(trackedValue.currentValue)
                val formattedAmount = String.format(Locale.getDefault(), "%.2f", absValue)
                val prefix = if (trackedValue.currentValue < 0) "-" else ""
                views.setTextViewText(R.id.widget_value_text, "$prefix$symbol$formattedAmount")
                views.setTextViewText(R.id.widget_app_text, trackedValue.targetAppName)

                val actionIntent = Intent(context, Class.forName("com.example.valtrack.MainActivity")).apply {
                    putExtra("extra_value_id", trackedValue.id)
                    action = "com.example.valtrack.ACTION_WIDGET_TAP_$appWidgetId"
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    actionIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            } else {
                views.setTextViewText(R.id.widget_title_text, "Valtrack")
                views.setTextViewText(R.id.widget_value_text, "Select card...")
                views.setTextViewText(R.id.widget_app_text, "Tap to configure")

                val configIntent = Intent(context, WidgetConfigActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    configIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
