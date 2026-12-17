package dev.siluet.lexer

internal enum class EmbeddedPosition {
    NONE,
    JS_CODE,
    JS_STRING,
    JS_COMMENT,
    JS_REGEX,
    CSS_VALUE,
    CSS_STRING,
    CSS_COMMENT,
    CSS_URL
}
