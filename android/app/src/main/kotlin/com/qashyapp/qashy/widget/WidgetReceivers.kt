package com.qashyapp.qashy.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.qashyapp.qashy.QashyApp

/**
 * Android's calls about a widget: placed, resized, removed, the phone restarted or its clock
 * changed. Each just has the widgets redrawn.
 */
abstract class WidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as QashyApp).container
        val removed = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            .takeIf { intent.action == AppWidgetManager.ACTION_APPWIDGET_DELETED }
        val pending = goAsync()
        container.inBackground {
            try {
                removed?.let { container.settings.forgetWidgetLooks(intArrayOf(it)) }
                container.widgets.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}

class BudgetWidget : WidgetReceiver()

class SubsWidget : WidgetReceiver()
