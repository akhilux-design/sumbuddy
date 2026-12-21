package com.expenses.app.photo

import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Waits for a Google Play services [Task] without blocking: its result, or its exception thrown. A task that Play
 * services cancelled throws [TaskCancelledException], an ordinary failure (not the coroutine's own cancellation).
 * Cancelling the coroutine stops the wait only; the task itself runs on (ML Kit and Play services cannot stop one).
 * Written here so the app needs no extra library for it (`spec-F.md` F2).
 */
internal suspend fun <T> Task<T>.await(): T {
    if (isComplete) return resultOf(this)
    return suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (!continuation.isActive) return@addOnCompleteListener
            val exception = task.exception
            when {
                task.isCanceled -> continuation.resumeWithException(TaskCancelledException())
                exception != null -> continuation.resumeWithException(exception)
                else -> continuation.resume(task.result)
            }
        }
    }
}

/** A Play services task ended without a result because Play services cancelled it. */
internal class TaskCancelledException : Exception("The task was cancelled")

private fun <T> resultOf(task: Task<T>): T {
    if (task.isCanceled) throw TaskCancelledException()
    task.exception?.let { throw it }
    return task.result
}
