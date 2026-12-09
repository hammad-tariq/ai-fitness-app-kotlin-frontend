package com.pro.aifitnesstracker.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * App-wide scopes for small jobs that must finish even after the screen that started
 * them is gone (saving to disk, deleting temp files).
 */
object AppScope {
    val io: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Runs disk writes one at a time, in the order they were started. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val serialIo = Dispatchers.IO.limitedParallelism(1)
}

/**
 * Cancellation is how a coroutine stops (e.g. the user left the screen); it is not an
 * error. Call this first in a `catch (e: Exception)` so it is passed on instead of being
 * shown to the user as a failure.
 */
fun Throwable.rethrowIfCancellation() {
    if (this is CancellationException) throw this
}

/** Like [runCatching], but lets coroutine cancellation through. */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
