package com.kei.pulse.model

/**
 * The two rules for giving the device back, kept pure so they can be tested without the watcher service: a hand-back
 * that failed is never recorded as done, and the only record of the user's own state is never thrown away early.
 */
object HandBack {

    /** What a game-exit restore does next. */
    enum class Exit { DONE, KEEP_AND_RETRY, GIVE_UP }

    /** The compact miss for a restore: a clock write that failed is a miss, whatever the readbacks say. */
    fun miss(readbackMiss: String?, clocksOwed: Boolean, clocksWritten: Boolean): String? =
        listOfNotNull("clocks".takeIf { clocksOwed && !clocksWritten }, readbackMiss)
            .takeIf { it.isNotEmpty() }?.joinToString(",")

    /** [unproven] = the clocks were not written, or the root channel was down so nothing could be checked. */
    fun exit(unproven: Boolean, retries: Int, limit: Int): Exit = when {
        !unproven -> Exit.DONE
        retries < limit -> Exit.KEEP_AND_RETRY
        else -> Exit.GIVE_UP
    }

    enum class MasterOff { HANDED_BACK, SWITCHED_BACK_ON, FAILED }

    /** Master off: [revert] until it works, for up to [tries]; stops early if the user turns PULSE back on. */
    suspend fun masterOff(
        tries: Int,
        stillOff: suspend () -> Boolean,
        revert: suspend () -> Boolean,
        pause: suspend () -> Unit,
    ): MasterOff {
        for (attempt in 1..tries) {
            if (revert()) return MasterOff.HANDED_BACK
            if (attempt < tries) pause()
            if (!stillOff()) return MasterOff.SWITCHED_BACK_ON
        }
        return MasterOff.FAILED
    }
}
