package app.puriyum.core.model

/**
 * Where a phrase selection came from. The medicine check and the history use it to know which entry point
 * led to the spoken phrase (source of truth 5.1).
 */
public enum class Source {
    /** The person spoke and the recogniser matched the phrase. */
    VOICE,

    /** The person tapped a tile on the phrase board. */
    BOARD,

    /** The person tapped a quick reply in a conversation. */
    QUICK_REPLY,

    /** The person picked the phrase again from the history. */
    HISTORY,
}
