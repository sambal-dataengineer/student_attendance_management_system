package com.sambal.attendancetracker.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sambal.attendancetracker.domain.model.Answer
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles Attended, Absent, and Undo action button taps directly from a check-in notification.
 */
class AnswerActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        val checkInId = intent.getStringExtra(EXTRA_CHECK_IN_ID) ?: return
        val appContext = context.applicationContext
        val entryPoint =
            EntryPointAccessors.fromApplication(appContext, BackgroundEntryPoint::class.java)
        val pendingResult: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val processor = entryPoint.actionProcessor()
                when (action) {
                    ACTION_ATTENDED -> processor.handleAnswerAction(checkInId, Answer.ATTENDED)
                    ACTION_ABSENT -> processor.handleAnswerAction(checkInId, Answer.ABSENT)
                    ACTION_UNDO -> processor.handleUndoAction(checkInId)
                }
            } catch (_: Exception) {
                // Keep receiver crash-safe.
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_ATTENDED = "com.sambal.attendancetracker.action.ANSWER_ATTENDED"
        const val ACTION_ABSENT = "com.sambal.attendancetracker.action.ANSWER_ABSENT"
        const val ACTION_UNDO = "com.sambal.attendancetracker.action.ANSWER_UNDO"
        const val EXTRA_CHECK_IN_ID = "extra_check_in_id"

        fun createIntent(
            context: Context,
            action: String,
            checkInId: String,
        ): Intent =
            Intent(context, AnswerActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_CHECK_IN_ID, checkInId)
            }
    }
}
