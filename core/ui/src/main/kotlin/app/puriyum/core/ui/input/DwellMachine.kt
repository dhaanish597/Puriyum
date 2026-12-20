package app.puriyum.core.ui.input

/** Phases of one dwell press. */
public enum class DwellPhase {
    /** Nothing pressed. */
    IDLE,

    /** A finger is down and the fill is growing. */
    DWELLING,

    /** The dwell time passed and the action fired; waits for the finger to lift. */
    FIRED,
}

/**
 * Pure state machine behind `dwellClickable`. It has no clock of its own: the caller passes the current time in
 * milliseconds, so the timing is deterministic in tests. Every transition returns a new value.
 *
 * [fraction] is the fill progress (0..1) and [fireNow] is true for exactly one transition per press, the one that
 * crosses the dwell time.
 */
public data class DwellMachine(
    val dwellMs: Long,
    val phase: DwellPhase = DwellPhase.IDLE,
    val startMs: Long = 0L,
    val fraction: Float = 0f,
    val fireNow: Boolean = false,
) {
    private val safeDwellMs: Long get() = dwellMs.coerceAtLeast(MIN_DWELL_MS)

    /** The finger went down at [nowMs]. */
    public fun press(nowMs: Long): DwellMachine =
        copy(phase = DwellPhase.DWELLING, startMs = nowMs, fraction = 0f, fireNow = false)

    /** Time moved to [nowMs] while the finger stays down. Fires once when the dwell time has passed. */
    public fun tick(nowMs: Long): DwellMachine {
        if (phase != DwellPhase.DWELLING) return copy(fireNow = false)
        val elapsed = (nowMs - startMs).coerceAtLeast(0L)
        return if (elapsed >= safeDwellMs) {
            copy(phase = DwellPhase.FIRED, fraction = 1f, fireNow = true)
        } else {
            copy(fraction = elapsed.toFloat() / safeDwellMs, fireNow = false)
        }
    }

    /** The finger lifted or the gesture was cancelled. */
    public fun release(): DwellMachine = copy(phase = DwellPhase.IDLE, startMs = 0L, fraction = 0f, fireNow = false)

    public companion object {
        /** Smallest dwell time accepted, so a zero or negative setting cannot fire on touch-down. */
        public const val MIN_DWELL_MS: Long = 100L
    }
}
