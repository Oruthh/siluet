package dev.siluet.lexer

internal enum class EmbeddedPosition {
    NONE,
    JS_CODE,
    JS_STRING,
    JS_COMMENT,
    JS_REGEX,
    JS_AMBIGUOUS,
    CSS_VALUE,
    CSS_STRING,
    CSS_COMMENT,
    CSS_URL,
    CSS_IMPORT,
    URL_START,
    URL_PATH,
    URL_PATH_AFTER_SLASH,
    URL_QUERY,
    SRCSET_START,
    SRCSET_DESCRIPTOR,
    PING_START;

    val isUrl: Boolean
        get() = this == URL_START || this == URL_PATH ||
                this == URL_PATH_AFTER_SLASH || this == URL_QUERY ||
                this == SRCSET_START || this == SRCSET_DESCRIPTOR ||
                this == PING_START
}
