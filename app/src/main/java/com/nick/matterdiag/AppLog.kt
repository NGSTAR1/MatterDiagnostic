package com.nick.matterdiag

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {

    private const val PREFS_NAME =
        "matter_diagnostic_logs"

    private const val KEY_LOGS =
        "logs"

    private const val MAX_CHARS =
        120000

    @Synchronized
    fun add(
        context: Context,
        message: String
    ) {

        val prefs =
            context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )

        val oldLogs =
            prefs.getString(
                KEY_LOGS,
                ""
            ).orEmpty()

        val timestamp =
            SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                Locale.getDefault()
            ).format(
                Date()
            )

        var newLogs =
            oldLogs +
                "[$timestamp] $message\n"

        if (
            newLogs.length >
            MAX_CHARS
        ) {

            newLogs =
                newLogs.takeLast(
                    MAX_CHARS
                )
        }

        prefs.edit()
            .putString(
                KEY_LOGS,
                newLogs
            )
            .apply()
    }

    fun get(
        context: Context
    ): String {

        return context
            .getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            .getString(
                KEY_LOGS,
                ""
            )
            .orEmpty()
    }

    fun clear(
        context: Context
    ) {

        context
            .getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
            )
            .edit()
            .remove(
                KEY_LOGS
            )
            .apply()
    }
}