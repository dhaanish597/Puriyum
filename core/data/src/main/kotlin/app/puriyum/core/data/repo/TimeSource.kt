package app.puriyum.core.data.repo

/** Supplies the current time so repositories can be tested with a fixed clock. */
public fun interface TimeSource {
    /** Current time in epoch milliseconds. */
    public fun nowMillis(): Long

    public companion object {
        /** The system clock. */
        public val System: TimeSource = TimeSource { java.lang.System.currentTimeMillis() }
    }
}
