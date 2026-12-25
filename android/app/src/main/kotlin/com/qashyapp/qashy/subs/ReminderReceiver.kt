package com.qashyapp.qashy.subs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.qashyapp.qashy.QashyApp

/**
 * Android wakes this for a reminder's alarm, and after a restart, an update or a clock change,
 * which all call for the alarm to be booked again.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as QashyApp).container
        val done = goAsync()
        container.inBackground {
            try {
                if (intent.action == ACTION_REMIND) container.reminders.fire() else container.reminders.schedule()
            } finally {
                done.finish()
            }
        }
    }
}
