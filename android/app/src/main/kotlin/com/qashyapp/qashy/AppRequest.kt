package com.qashyapp.qashy

/** What something outside the app, such as a widget, asked it to show. */
enum class AppRequest {
    Home, Budget, Subs, NewExpense;

    val action: String get() = "com.qashyapp.qashy.$name"

    companion object {
        fun of(action: String?): AppRequest? = entries.firstOrNull { it.action == action }
    }
}
