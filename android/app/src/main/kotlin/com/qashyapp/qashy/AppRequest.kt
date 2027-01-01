package com.qashyapp.qashy

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** What something outside the app, such as a widget, asked it to show. */
enum class AppRequest {
    Home, Budget, Subs, NewExpense;

    val action: String get() = "com.qashyapp.qashy.$name"

    companion object {
        fun of(action: String?): AppRequest? = entries.firstOrNull { it.action == action }

        fun named(name: String?): AppRequest? = entries.firstOrNull { it.name == name }
    }
}

/** What a tap on a widget or a notification does: brings the one running app back, and shows [request]. */
fun Context.opening(request: AppRequest?): PendingIntent = PendingIntent.getActivity(
    this,
    0,
    Intent(this, MainActivity::class.java)
        .setAction(request?.action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
