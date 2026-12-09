package com.jaypetez.byrdman

import android.os.Debug

/**
 * Counts what drawing allocates, on the calling (drawing) thread only (issue #65). The runtime's
 * `art.gc.bytes-allocated` is the whole process's, so other threads (the test runner, binder,
 * the system) made the per-frame tests flaky; ART's per-thread counter is not shared.
 * AllocationsTest checks the counter sees small objects too, not just big arrays.
 */
@Suppress("DEPRECATION") // the per-thread counters are deprecated, but ART still keeps them
object Allocations {
    /** Bytes [block] allocates on this thread. */
    fun onThisThread(block: () -> Unit): Long = counting { measure(block) }

    /**
     * Bytes per call of [frame] on this thread, over [frames] calls after [warmUp] unmeasured
     * ones. Each frame is read on its own and added up as a Long: the counter is an Int.
     */
    fun perFrame(frames: Int = 300, warmUp: Int = 50, frame: () -> Unit): Long {
        repeat(warmUp) { frame() }
        return counting {
            var total = 0L
            repeat(frames) { total += measure(frame) }
            total / frames
        }
    }

    private fun <T> counting(body: () -> T): T {
        Debug.startAllocCounting()
        try {
            return body()
        } finally {
            Debug.stopAllocCounting()
        }
    }

    /** One reading, while counting is on. */
    private fun measure(block: () -> Unit): Long {
        Debug.resetThreadAllocSize()
        block()
        val bytes = Debug.getThreadAllocSize()
        check(bytes >= 0) { "the per-thread counter wrapped: $bytes" }
        return bytes.toLong()
    }
}
