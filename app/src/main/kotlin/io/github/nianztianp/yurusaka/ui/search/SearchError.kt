package io.github.nianztianp.yurusaka.ui.search

/** Why the last search action failed; mapped to a Japanese message in the UI layer. */
sealed interface SearchError {
    data object KeyMissing : SearchError
    data object Network : SearchError
    data class Api(val httpCode: Int, val status: String? = null) : SearchError

    /** The text in 「どこの近く」 matched no place. */
    data object AnchorNotFound : SearchError

    /** 「現在地」 was needed but there is no permission or fix. */
    data object NoLocation : SearchError

    /** A nearby search without any anchor to search around. */
    data object NoAnchor : SearchError
}
